package com.cybertrace.india.service;

import com.cybertrace.india.dto.ActivityLogResponse;
import com.cybertrace.india.dto.AddNoteRequest;
import com.cybertrace.india.dto.EvidenceMetadataResponse;
import com.cybertrace.india.dto.InvestigatorCaseSummaryResponse;
import com.cybertrace.india.dto.InvestigatorHistoryItemResponse;
import com.cybertrace.india.dto.UpdateCaseStatusRequest;
import com.cybertrace.india.entity.AssignmentHistory;
import com.cybertrace.india.entity.CaseActivityLog;
import com.cybertrace.india.entity.CaseAssignment;
import com.cybertrace.india.entity.EvidenceFile;
import com.cybertrace.india.entity.InvestigatorProfile;
import com.cybertrace.india.entity.ScamReport;
import com.cybertrace.india.entity.User;
import com.cybertrace.india.exception.BadRequestException;
import com.cybertrace.india.exception.ResourceNotFoundException;
import com.cybertrace.india.repository.AssignmentHistoryRepository;
import com.cybertrace.india.repository.CaseActivityLogRepository;
import com.cybertrace.india.repository.CaseAssignmentRepository;
import com.cybertrace.india.repository.EvidenceFileRepository;
import com.cybertrace.india.repository.InvestigatorProfileRepository;
import com.cybertrace.india.repository.ScamReportRepository;
import com.cybertrace.india.repository.UserRepository;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class InvestigatorCaseService {

    private static final Set<String> INVESTIGATOR_ALLOWED_TARGET_STATUSES =
            Set.of("UNDER_REVIEW", "UNDER_INVESTIGATION", "EVIDENCE_VERIFICATION", "RESOLVED");

    private final UserRepository userRepository;
    private final InvestigatorProfileRepository investigatorProfileRepository;
    private final CaseAssignmentRepository caseAssignmentRepository;
    private final ScamReportRepository scamReportRepository;
    private final EvidenceFileRepository evidenceFileRepository;
    private final CaseActivityLogRepository caseActivityLogRepository;
    private final AssignmentHistoryRepository assignmentHistoryRepository;
    private final StorageService storageService;

    public InvestigatorCaseService(
            UserRepository userRepository,
            InvestigatorProfileRepository investigatorProfileRepository,
            CaseAssignmentRepository caseAssignmentRepository,
            ScamReportRepository scamReportRepository,
            EvidenceFileRepository evidenceFileRepository,
            CaseActivityLogRepository caseActivityLogRepository,
            AssignmentHistoryRepository assignmentHistoryRepository,
            StorageService storageService) {
        this.userRepository = userRepository;
        this.investigatorProfileRepository = investigatorProfileRepository;
        this.caseAssignmentRepository = caseAssignmentRepository;
        this.scamReportRepository = scamReportRepository;
        this.evidenceFileRepository = evidenceFileRepository;
        this.caseActivityLogRepository = caseActivityLogRepository;
        this.assignmentHistoryRepository = assignmentHistoryRepository;
        this.storageService = storageService;
    }

    @Transactional(readOnly = true)
    public List<InvestigatorCaseSummaryResponse> getAssignedCases(String investigatorEmail) {
        InvestigatorProfile profile = resolveInvestigatorProfile(investigatorEmail);
        return caseAssignmentRepository
                .findByInvestigatorIdOrderByAssignedAtDesc(profile.getId())
                .stream()
                .map(a -> toSummary(a.getReport(), a))
                .toList();
    }

    @Transactional(readOnly = true)
    public InvestigatorCaseSummaryResponse getCaseDetail(String investigatorEmail, Long reportId) {
        InvestigatorProfile profile = resolveInvestigatorProfile(investigatorEmail);
        CaseAssignment assignment = resolveOwnedAssignment(profile, reportId);
        return toSummary(assignment.getReport(), assignment);
    }

    @Transactional(readOnly = true)
    public List<EvidenceMetadataResponse> getEvidence(String investigatorEmail, Long reportId) {
        InvestigatorProfile profile = resolveInvestigatorProfile(investigatorEmail);
        CaseAssignment assignment = resolveOwnedAssignment(profile, reportId);
        ScamReport report = assignment.getReport();
        return evidenceFileRepository
                .findByReportIdOrderByUploadedAtDesc(report.getId())
                .stream()
                .map(ev -> toEvidenceResponse(ev, report))
                .toList();
    }

    @Transactional(readOnly = true)
    public EvidenceDownload loadEvidenceForDownload(String investigatorEmail, Long reportId, Long evidenceId) {
        InvestigatorProfile profile = resolveInvestigatorProfile(investigatorEmail);
        resolveOwnedAssignment(profile, reportId);
        EvidenceFile evidence = evidenceFileRepository.findByIdAndReportId(evidenceId, reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence file not found"));
        Resource resource = storageService.loadAsResource(evidence.getStoragePath());
        return new EvidenceDownload(resource, evidence.getOriginalFilename(), evidence.getFileType());
    }

    @Transactional
    public InvestigatorCaseSummaryResponse updateStatus(
            String investigatorEmail, Long reportId, UpdateCaseStatusRequest request) {

        InvestigatorProfile profile = resolveInvestigatorProfile(investigatorEmail);
        CaseAssignment assignment = resolveOwnedAssignment(profile, reportId);
        ScamReport report = assignment.getReport();

        String newStatus = request.getStatus().trim().toUpperCase();
        String reason = request.getReason().trim();
        if (!INVESTIGATOR_ALLOWED_TARGET_STATUSES.contains(newStatus)) {
            throw new BadRequestException(
                    "Invalid status. Investigators may set: UNDER_REVIEW, UNDER_INVESTIGATION, EVIDENCE_VERIFICATION, RESOLVED");
        }

        String currentStatus = report.getStatus();
        validateStatusTransition(currentStatus, newStatus);

        report.setStatus(newStatus);
        report.setUpdatedAt(OffsetDateTime.now());
        scamReportRepository.save(report);

        recordActivity(report, profile.getUser(),
                "STATUS_UPDATED",
                "Investigation status changed from " + currentStatus + " to " + newStatus + ". Reason: " + reason);

        return toSummary(report, assignment);
    }

    @Transactional
    public ActivityLogResponse addNote(
            String investigatorEmail, Long reportId, AddNoteRequest request) {

        InvestigatorProfile profile = resolveInvestigatorProfile(investigatorEmail);
        CaseAssignment assignment = resolveOwnedAssignment(profile, reportId);
        ScamReport report = assignment.getReport();

        String content = request.getContent().trim();
        CaseActivityLog log = recordActivity(report, profile.getUser(),
                "INVESTIGATION_NOTE", content);

        return toActivityResponse(log, report);
    }

    @Transactional(readOnly = true)
    public List<ActivityLogResponse> getCaseActivity(String investigatorEmail, Long reportId) {
        InvestigatorProfile profile = resolveInvestigatorProfile(investigatorEmail);
        CaseAssignment assignment = resolveOwnedAssignment(profile, reportId);
        ScamReport report = assignment.getReport();

        return caseActivityLogRepository
                .findByReportIdOrderByCreatedAtDesc(report.getId())
                .stream()
                .map(log -> toActivityResponse(log, report))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InvestigatorHistoryItemResponse> getInvestigatorHistory(String investigatorEmail) {
        InvestigatorProfile profile = resolveInvestigatorProfile(investigatorEmail);
        Set<Long> currentlyAssignedReportIds = caseAssignmentRepository
                .findByInvestigatorIdOrderByAssignedAtDesc(profile.getId())
                .stream()
                .map(a -> a.getReport().getId())
                .collect(Collectors.toSet());

        return assignmentHistoryRepository
                .findByNewInvestigatorIdOrPreviousInvestigatorIdOrderByAssignedAtDesc(
                        profile.getId(), profile.getId())
                .stream()
                .map(h -> toHistoryItem(h, currentlyAssignedReportIds.contains(h.getReport().getId())))
                .toList();
    }

    private InvestigatorProfile resolveInvestigatorProfile(String email) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("Investigator user not found"));
        return investigatorProfileRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Investigator profile not found"));
    }

    private CaseAssignment resolveOwnedAssignment(InvestigatorProfile profile, Long reportId) {
        if (!scamReportRepository.existsById(reportId)) {
            throw new ResourceNotFoundException("Case not found");
        }
        return caseAssignmentRepository
                .findByReportIdAndInvestigatorId(reportId, profile.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Case not found or not assigned to you"));
    }

    private void validateStatusTransition(String current, String next) {
        if ("CLOSED".equalsIgnoreCase(current)) {
            throw new BadRequestException(
                    "CLOSED cases cannot be reopened directly by an investigator.");
        }
        if (current != null && current.equalsIgnoreCase(next)) {
            throw new BadRequestException(
                    "Case is already in status " + current);
        }
        if (!INVESTIGATOR_ALLOWED_TARGET_STATUSES.contains(current)) {
            throw new BadRequestException(
                    "Cannot transition from " + current + " to " + next);
        }
    }

    private CaseActivityLog recordActivity(ScamReport report, User actor,
                                           String activityType, String description) {
        CaseActivityLog log = new CaseActivityLog();
        log.setReport(report);
        log.setActorUser(actor);
        log.setActorRole("INVESTIGATOR");
        log.setActivityType(activityType);
        log.setDescription(description);
        return caseActivityLogRepository.save(log);
    }

    private InvestigatorCaseSummaryResponse toSummary(ScamReport report, CaseAssignment assignment) {
        InvestigatorCaseSummaryResponse r = new InvestigatorCaseSummaryResponse();
        r.setReportId(report.getId());
        r.setCaseReference(report.getCaseReference());
        r.setScamCategory(report.getScamCategory());
        r.setDescription(report.getDescription());
        r.setPlatform(report.getPlatform());
        r.setIncidentDate(report.getIncidentDate());
        r.setSubmittedAt(report.getSubmittedAt());
        r.setPriority(report.getPriority());
        r.setStatus(report.getStatus());
        r.setUpdatedAt(report.getUpdatedAt());
        r.setFinancialLoss(report.getFinancialLoss());
        r.setAssignedAt(assignment.getAssignedAt());
        return r;
    }

    private EvidenceMetadataResponse toEvidenceResponse(EvidenceFile ev, ScamReport report) {
        return new EvidenceMetadataResponse(
                ev.getId(),
                report.getId(),
                report.getCaseReference(),
                ev.getOriginalFilename(),
                ev.getFileType(),
                ev.getFileSize(),
                ev.getUploadedAt()
        );
    }

    private ActivityLogResponse toActivityResponse(CaseActivityLog log, ScamReport report) {
        ActivityLogResponse r = new ActivityLogResponse();
        r.setId(log.getId());
        r.setReportId(report.getId());
        r.setCaseReference(report.getCaseReference());
        r.setActorUserId(log.getActorUser() != null ? log.getActorUser().getId() : null);
        r.setActorRole(log.getActorRole());
        r.setActivityType(log.getActivityType());
        r.setDescription(log.getDescription());
        r.setCreatedAt(log.getCreatedAt());
        return r;
    }

    private InvestigatorHistoryItemResponse toHistoryItem(AssignmentHistory history, boolean currentlyAssigned) {
        ScamReport report = history.getReport();
        InvestigatorHistoryItemResponse item = new InvestigatorHistoryItemResponse();
        item.setHistoryId(history.getId());
        item.setReportId(report.getId());
        item.setCaseReference(report.getCaseReference());
        item.setScamCategory(report.getScamCategory());
        item.setStatus(report.getStatus());
        item.setActionType(history.getActionType());
        item.setCurrentlyAssigned(currentlyAssigned);
        item.setAssignedAt(history.getAssignedAt());
        item.setNotes(history.getNotes());
        return item;
    }

    public record EvidenceDownload(Resource resource, String originalFilename, String contentType) {}
}
