package com.cybertrace.india.controller;

import com.cybertrace.india.dto.ActivityLogResponse;
import com.cybertrace.india.dto.AddNoteRequest;
import com.cybertrace.india.dto.EvidenceMetadataResponse;
import com.cybertrace.india.dto.InvestigatorCaseSummaryResponse;
import com.cybertrace.india.dto.InvestigatorHistoryItemResponse;
import com.cybertrace.india.dto.UpdateCaseStatusRequest;
import com.cybertrace.india.exception.BadRequestException;
import com.cybertrace.india.service.InvestigatorCaseService;
import com.cybertrace.india.service.InvestigatorCaseService.EvidenceDownload;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Investigator-only endpoints for case workflow and history.
 * All endpoints require the INVESTIGATOR role (enforced by SecurityConfig).
 * Investigator identity is always resolved from the authenticated JWT principal —
 * never accepted from client-supplied parameters.
 */
@RestController
@RequestMapping("/api/investigator")
public class InvestigatorCaseController {

    private final InvestigatorCaseService service;

    public InvestigatorCaseController(InvestigatorCaseService service) {
        this.service = service;
    }

    // GET /api/investigator/cases
    @GetMapping("/cases")
    public ResponseEntity<List<InvestigatorCaseSummaryResponse>> getAssignedCases(
            @AuthenticationPrincipal UserDetails principal) {
        return ResponseEntity.ok(service.getAssignedCases(principal.getUsername()));
    }

    // GET /api/investigator/cases/{reportId}
    @GetMapping("/cases/{reportId}")
    public ResponseEntity<InvestigatorCaseSummaryResponse> getCaseDetail(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable Long reportId) {
        return ResponseEntity.ok(service.getCaseDetail(principal.getUsername(), reportId));
    }

    // GET /api/investigator/cases/{reportId}/evidence
    @GetMapping("/cases/{reportId}/evidence")
    public ResponseEntity<List<EvidenceMetadataResponse>> getEvidence(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable Long reportId) {
        return ResponseEntity.ok(service.getEvidence(principal.getUsername(), reportId));
    }

    // GET /api/investigator/cases/{reportId}/evidence/{evidenceId}/download
    @GetMapping("/cases/{reportId}/evidence/{evidenceId}/download")
    public ResponseEntity<Resource> downloadOrPreviewEvidence(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable Long reportId,
            @PathVariable Long evidenceId,
            @RequestParam(name = "disposition", defaultValue = "inline") String disposition) {
        String normalizedDisposition = disposition == null ? "" : disposition.trim().toLowerCase();
        if (!"inline".equals(normalizedDisposition) && !"attachment".equals(normalizedDisposition)) {
            throw new BadRequestException("Invalid disposition. Allowed values: inline, attachment");
        }
        EvidenceDownload download = service.loadEvidenceForDownload(principal.getUsername(), reportId, evidenceId);
        String safeFilename = sanitizeHeaderFilename(download.originalFilename());
        ContentDisposition contentDisposition = ContentDisposition.builder(normalizedDisposition)
                .filename(safeFilename, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
                .body(download.resource());
    }

    // PATCH /api/investigator/cases/{reportId}/status
    @PatchMapping("/cases/{reportId}/status")
    public ResponseEntity<InvestigatorCaseSummaryResponse> updateStatus(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable Long reportId,
            @Valid @RequestBody UpdateCaseStatusRequest request) {
        return ResponseEntity.ok(service.updateStatus(principal.getUsername(), reportId, request));
    }

    // POST /api/investigator/cases/{reportId}/notes
    @PostMapping("/cases/{reportId}/notes")
    public ResponseEntity<ActivityLogResponse> addNote(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable Long reportId,
            @Valid @RequestBody AddNoteRequest request) {
        return ResponseEntity.ok(service.addNote(principal.getUsername(), reportId, request));
    }

    // GET /api/investigator/cases/{reportId}/activity
    @GetMapping("/cases/{reportId}/activity")
    public ResponseEntity<List<ActivityLogResponse>> getCaseActivity(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable Long reportId) {
        return ResponseEntity.ok(service.getCaseActivity(principal.getUsername(), reportId));
    }

    // GET /api/investigator/history
    @GetMapping("/history")
    public ResponseEntity<List<InvestigatorHistoryItemResponse>> getHistory(
            @AuthenticationPrincipal UserDetails principal) {
        return ResponseEntity.ok(service.getInvestigatorHistory(principal.getUsername()));
    }

    private String sanitizeHeaderFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "evidence";
        }
        String sanitized = filename.replaceAll("[\\r\\n\"\\\\]", "_").trim();
        return sanitized.isEmpty() ? "evidence" : sanitized;
    }
}
