package com.cybertrace.india.controller;

import com.cybertrace.india.dto.AdminReportSummaryResponse;
import com.cybertrace.india.dto.AssignCaseRequest;
import com.cybertrace.india.dto.AssignmentHistoryResponse;
import com.cybertrace.india.dto.CaseAssignmentResponse;
import com.cybertrace.india.dto.EvidenceMetadataResponse;
import com.cybertrace.india.exception.BadRequestException;
import com.cybertrace.india.service.AdminCaseAllocationService;
import com.cybertrace.india.service.AdminCaseAllocationService.AdminEvidenceDownload;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/admin/reports")
public class AdminCaseAllocationController {

    private final AdminCaseAllocationService adminCaseAllocationService;

    public AdminCaseAllocationController(AdminCaseAllocationService adminCaseAllocationService) {
        this.adminCaseAllocationService = adminCaseAllocationService;
    }

    @GetMapping
    public ResponseEntity<List<AdminReportSummaryResponse>> getAllReports() {
        return ResponseEntity.ok(adminCaseAllocationService.getAllReports());
    }

    @GetMapping("/unassigned")
    public ResponseEntity<List<AdminReportSummaryResponse>> getUnassignedReports() {
        return ResponseEntity.ok(adminCaseAllocationService.getUnassignedReports());
    }

    @GetMapping("/assigned")
    public ResponseEntity<List<AdminReportSummaryResponse>> getAssignedReports() {
        return ResponseEntity.ok(adminCaseAllocationService.getAssignedReports());
    }

    @GetMapping("/{reportId}")
    public ResponseEntity<AdminReportSummaryResponse> getReportDetails(@PathVariable Long reportId) {
        return ResponseEntity.ok(adminCaseAllocationService.getReportDetails(reportId));
    }

    @PostMapping("/{reportId}/assign")
    public ResponseEntity<CaseAssignmentResponse> assignReport(
            Authentication authentication,
            @PathVariable Long reportId,
            @Valid @RequestBody AssignCaseRequest request) {
        CaseAssignmentResponse response = adminCaseAllocationService.assignReport(
                authentication.getName(), reportId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{reportId}/reassign")
    public ResponseEntity<CaseAssignmentResponse> reassignReport(
            Authentication authentication,
            @PathVariable Long reportId,
            @Valid @RequestBody AssignCaseRequest request) {
        return ResponseEntity.ok(adminCaseAllocationService.reassignReport(
                authentication.getName(), reportId, request));
    }

    @GetMapping("/{reportId}/assignment-history")
    public ResponseEntity<List<AssignmentHistoryResponse>> getAssignmentHistory(@PathVariable Long reportId) {
        return ResponseEntity.ok(adminCaseAllocationService.getAssignmentHistory(reportId));
    }

    @GetMapping("/{reportId}/evidence")
    public ResponseEntity<List<EvidenceMetadataResponse>> getReportEvidence(@PathVariable Long reportId) {
        return ResponseEntity.ok(adminCaseAllocationService.getReportEvidence(reportId));
    }

    @GetMapping("/{reportId}/evidence/{evidenceId}/download")
    public ResponseEntity<Resource> downloadOrPreviewEvidence(
            @PathVariable Long reportId,
            @PathVariable Long evidenceId,
            @RequestParam(name = "disposition", defaultValue = "inline") String disposition) {
        String normalizedDisposition = disposition == null ? "" : disposition.trim().toLowerCase();
        if (!"inline".equals(normalizedDisposition) && !"attachment".equals(normalizedDisposition)) {
            throw new BadRequestException("Invalid disposition. Allowed values: inline, attachment");
        }
        AdminEvidenceDownload download = adminCaseAllocationService.loadEvidenceForDownload(reportId, evidenceId);
        String safeFilename = sanitizeHeaderFilename(download.originalFilename());
        ContentDisposition contentDisposition = ContentDisposition.builder(normalizedDisposition)
                .filename(safeFilename, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
                .body(download.resource());
    }

    private String sanitizeHeaderFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "evidence";
        }
        String sanitized = filename.replaceAll("[\\r\\n\"\\\\]", "_").trim();
        return sanitized.isEmpty() ? "evidence" : sanitized;
    }
}
