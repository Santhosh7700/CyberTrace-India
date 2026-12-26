package com.cybertrace.india.service;

import com.cybertrace.india.dto.CategoryIntelligenceResponse;
import com.cybertrace.india.dto.IndicatorDetailResponse;
import com.cybertrace.india.dto.IndicatorDetailResponse.LinkedReportSummary;
import com.cybertrace.india.dto.IntelligenceOverviewResponse;
import com.cybertrace.india.dto.MatchedIndicatorResponse;
import com.cybertrace.india.dto.PagedResponse;
import com.cybertrace.india.entity.CaseAssignment;
import com.cybertrace.india.entity.InvestigatorProfile;
import com.cybertrace.india.entity.ReportIdentifier;
import com.cybertrace.india.entity.ScamReport;
import com.cybertrace.india.entity.User;
import com.cybertrace.india.exception.BadRequestException;
import com.cybertrace.india.exception.ResourceNotFoundException;
import com.cybertrace.india.repository.CaseAssignmentRepository;
import com.cybertrace.india.repository.InvestigatorProfileRepository;
import com.cybertrace.india.repository.ReportIdentifierRepository;
import com.cybertrace.india.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class FraudIntelligenceService {

    private static final Set<String> VALID_TYPES = Set.of("PHONE", "UPI", "EMAIL", "URL");

    private final ReportIdentifierRepository reportIdentifierRepository;
    private final UserRepository userRepository;
    private final InvestigatorProfileRepository investigatorProfileRepository;
    private final CaseAssignmentRepository caseAssignmentRepository;

    public FraudIntelligenceService(
            ReportIdentifierRepository reportIdentifierRepository,
            UserRepository userRepository,
            InvestigatorProfileRepository investigatorProfileRepository,
            CaseAssignmentRepository caseAssignmentRepository) {
        this.reportIdentifierRepository = reportIdentifierRepository;
        this.userRepository = userRepository;
        this.investigatorProfileRepository = investigatorProfileRepository;
        this.caseAssignmentRepository = caseAssignmentRepository;
    }

    @Transactional(readOnly = true)
    public IntelligenceOverviewResponse getOverview(String investigatorEmail) {
        List<ScamReport> assignedReports = resolveAssignedReports(investigatorEmail);
        if (assignedReports.isEmpty()) {
            return new IntelligenceOverviewResponse(0, 0, 0, 0);
        }

        Set<Long> assignedReportIds = extractReportIds(assignedReports);
        Map<IndicatorKey, IndicatorGroup> groups = loadGroupedIndicators(assignedReportIds);

        long totalUniqueIndicators = groups.size();
        long totalMatchedIndicators = 0;
        Set<Long> linkedReportIds = new HashSet<>();

        for (IndicatorGroup group : groups.values()) {
            if (group.reportsById.size() >= 2) {
                totalMatchedIndicators++;
                linkedReportIds.addAll(group.reportsById.keySet());
            }
        }

        return new IntelligenceOverviewResponse(
                assignedReports.size(),
                totalUniqueIndicators,
                totalMatchedIndicators,
                linkedReportIds.size()
        );
    }

    @Transactional(readOnly = true)
    public PagedResponse<MatchedIndicatorResponse> getMatchedIndicators(
            String investigatorEmail, String typeFilter, String categoryFilter, int page, int size) {
        String normalizedType = null;
        if (typeFilter != null && !typeFilter.isBlank()) {
            normalizedType = validateType(typeFilter);
        }
        String normalizedCategory = (categoryFilter != null && !categoryFilter.isBlank())
                ? categoryFilter.trim().toLowerCase()
                : null;

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        List<ScamReport> assignedReports = resolveAssignedReports(investigatorEmail);
        if (assignedReports.isEmpty()) {
            return new PagedResponse<>(List.of(), safePage, safeSize, 0, 0);
        }
        Set<Long> assignedReportIds = extractReportIds(assignedReports);

        Page<Object[]> aggregatePage = reportIdentifierRepository.findMatchedIndicatorAggregatesByReportIds(
                assignedReportIds, normalizedType, normalizedCategory, PageRequest.of(safePage, safeSize));

        List<Object[]> rows = aggregatePage.getContent();
        if (rows.isEmpty()) {
            return new PagedResponse<>(
                    List.of(),
                    aggregatePage.getNumber(),
                    aggregatePage.getSize(),
                    aggregatePage.getTotalElements(),
                    aggregatePage.getTotalPages());
        }

        List<String> compositeKeys = rows.stream()
                .map(r -> r[1] + "|" + r[2])
                .distinct()
                .toList();

        Map<IndicatorKey, Set<String>> caseRefsByKey = new HashMap<>();
        Map<IndicatorKey, Set<String>> categoriesByKey = new HashMap<>();
        for (Object[] detailRow : reportIdentifierRepository.findCaseAndCategoryByCompositeKeysAndReportIds(
                compositeKeys, assignedReportIds)) {
            IndicatorKey key = new IndicatorKey((String) detailRow[0], (String) detailRow[1]);
            caseRefsByKey.computeIfAbsent(key, k -> new LinkedHashSet<>()).add((String) detailRow[2]);
            categoriesByKey.computeIfAbsent(key, k -> new LinkedHashSet<>()).add((String) detailRow[3]);
        }

        List<MatchedIndicatorResponse> content = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            Long indicatorId = ((Number) row[0]).longValue();
            String type = (String) row[1];
            String normalizedValue = (String) row[2];
            int linkedReportCount = ((Number) row[3]).intValue();
            IndicatorKey key = new IndicatorKey(type, normalizedValue);

            MatchedIndicatorResponse item = new MatchedIndicatorResponse();
            item.setIndicatorId(indicatorId);
            item.setIdentifierType(type);
            item.setNormalizedValue(normalizedValue);
            item.setLinkedReportCount(linkedReportCount);
            item.setCaseReferences(new ArrayList<>(caseRefsByKey.getOrDefault(key, Set.of())));
            item.setScamCategories(categoriesByKey.getOrDefault(key, Set.of()).stream().sorted().toList());
            content.add(item);
        }

        return new PagedResponse<>(
                content,
                aggregatePage.getNumber(),
                aggregatePage.getSize(),
                aggregatePage.getTotalElements(),
                aggregatePage.getTotalPages());
    }

    @Transactional(readOnly = true)
    public IndicatorDetailResponse getIndicatorDetail(String investigatorEmail, String type, Long indicatorId) {
        String normalizedType = validateType(type);
        List<ScamReport> assignedReports = resolveAssignedReports(investigatorEmail);
        if (assignedReports.isEmpty()) {
            throw new ResourceNotFoundException("Indicator not found");
        }
        Set<Long> assignedReportIds = extractReportIds(assignedReports);

        ReportIdentifier anchor = reportIdentifierRepository.findByIdAndIdentifierType(indicatorId, normalizedType)
                .orElseThrow(() -> new ResourceNotFoundException("Indicator not found"));

        Map<IndicatorKey, IndicatorGroup> groups = loadGroupedIndicators(assignedReportIds);
        IndicatorGroup group = groups.get(new IndicatorKey(normalizedType, anchor.getNormalizedValue()));
        if (group == null || group.reportsById.isEmpty()) {
            throw new ResourceNotFoundException("Indicator not found");
        }

        IndicatorDetailResponse detail = new IndicatorDetailResponse();
        detail.setIndicatorId(anchor.getId());
        detail.setIdentifierType(normalizedType);
        detail.setNormalizedValue(anchor.getNormalizedValue());
        detail.setLinkedReportCount(group.reportsById.size());
        detail.setScamCategories(group.reportsById.values().stream()
                .map(LinkedReportSummary::getScamCategory)
                .distinct()
                .sorted()
                .toList());
        detail.setLinkedReports(new ArrayList<>(group.reportsById.values()));
        return detail;
    }

    @Transactional(readOnly = true)
    public List<CategoryIntelligenceResponse> getCategoryDistribution(String investigatorEmail) {
        List<ScamReport> assignedReports = resolveAssignedReports(investigatorEmail);
        if (assignedReports.isEmpty()) {
            return List.of();
        }
        Set<Long> assignedReportIds = extractReportIds(assignedReports);

        Map<String, Long> totalByCategory = new HashMap<>();
        for (ScamReport r : assignedReports) {
            totalByCategory.merge(r.getScamCategory(), 1L, Long::sum);
        }

        Map<IndicatorKey, IndicatorGroup> groups = loadGroupedIndicators(assignedReportIds);
        Map<String, Set<Long>> linkedReportsByCategory = new HashMap<>();
        Map<String, Set<IndicatorKey>> matchedIndicatorsByCategory = new HashMap<>();

        for (IndicatorGroup group : groups.values()) {
            if (group.reportsById.size() < 2) {
                continue;
            }
            for (LinkedReportSummary report : group.reportsById.values()) {
                String cat = report.getScamCategory();
                linkedReportsByCategory.computeIfAbsent(cat, k -> new HashSet<>()).add(report.getReportId());
                matchedIndicatorsByCategory.computeIfAbsent(cat, k -> new HashSet<>()).add(group.key);
            }
        }

        return totalByCategory.entrySet().stream()
                .map(e -> {
                    String cat = e.getKey();
                    long total = e.getValue();
                    long linked = linkedReportsByCategory.getOrDefault(cat, Set.of()).size();
                    long matchedInd = matchedIndicatorsByCategory.getOrDefault(cat, Set.of()).size();
                    return new CategoryIntelligenceResponse(cat, total, linked, matchedInd);
                })
                .sorted(Comparator.comparingLong(CategoryIntelligenceResponse::getTotalReports).reversed()
                        .thenComparing(CategoryIntelligenceResponse::getScamCategory))
                .toList();
    }

    private List<ScamReport> resolveAssignedReports(String investigatorEmail) {
        User user = userRepository.findByEmailIgnoreCase(investigatorEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Investigator user not found"));
        InvestigatorProfile profile = investigatorProfileRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Investigator profile not found"));
        return caseAssignmentRepository.findByInvestigatorIdOrderByAssignedAtDesc(profile.getId())
                .stream()
                .map(CaseAssignment::getReport)
                .toList();
    }

    private Set<Long> extractReportIds(List<ScamReport> reports) {
        Set<Long> ids = new HashSet<>();
        for (ScamReport r : reports) {
            ids.add(r.getId());
        }
        return ids;
    }

    private Map<IndicatorKey, IndicatorGroup> loadGroupedIndicators(Set<Long> assignedReportIds) {
        if (assignedReportIds.isEmpty()) {
            return Map.of();
        }
        List<Object[]> rows = reportIdentifierRepository.findIdentifierReportRowsByReportIds(assignedReportIds);
        Map<IndicatorKey, IndicatorGroup> groups = new LinkedHashMap<>();

        for (Object[] row : rows) {
            Long indicatorId = (Long) row[0];
            String type = (String) row[1];
            String normalizedValue = (String) row[2];
            Long reportId = (Long) row[3];
            String caseReference = (String) row[4];
            String scamCategory = (String) row[5];
            String status = (String) row[6];
            OffsetDateTime submittedAt = (OffsetDateTime) row[7];
            BigDecimal financialLoss = (BigDecimal) row[8];

            IndicatorKey key = new IndicatorKey(type, normalizedValue);
            IndicatorGroup group = groups.computeIfAbsent(key, k -> new IndicatorGroup(indicatorId, k));

            group.reportsById.computeIfAbsent(reportId, id -> {
                LinkedReportSummary summary = new LinkedReportSummary();
                summary.setReportId(reportId);
                summary.setCaseReference(caseReference);
                summary.setScamCategory(scamCategory);
                summary.setStatus(status);
                summary.setSubmittedAt(submittedAt);
                summary.setFinancialLoss(financialLoss);
                return summary;
            });
        }

        return groups;
    }

    private String validateType(String type) {
        String normalized = type.trim().toUpperCase();
        if (!VALID_TYPES.contains(normalized)) {
            throw new BadRequestException("Invalid indicator type. Allowed: PHONE, UPI, EMAIL, URL");
        }
        return normalized;
    }

    private record IndicatorKey(String type, String normalizedValue) {}

    private static class IndicatorGroup {
        final Long representativeId;
        final IndicatorKey key;
        final Map<Long, LinkedReportSummary> reportsById = new LinkedHashMap<>();

        IndicatorGroup(Long representativeId, IndicatorKey key) {
            this.representativeId = representativeId;
            this.key = key;
        }
    }
}
