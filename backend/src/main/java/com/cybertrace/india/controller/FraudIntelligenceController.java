package com.cybertrace.india.controller;

import com.cybertrace.india.dto.CategoryIntelligenceResponse;
import com.cybertrace.india.dto.IndicatorDetailResponse;
import com.cybertrace.india.dto.IntelligenceOverviewResponse;
import com.cybertrace.india.dto.MatchedIndicatorResponse;
import com.cybertrace.india.dto.PagedResponse;
import com.cybertrace.india.service.FraudIntelligenceService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Fraud Intelligence endpoints scoped to the authenticated INVESTIGATOR's assigned cases.
 * Access is enforced in SecurityConfig (/api/intelligence/** -> INVESTIGATOR).
 */
@RestController
@RequestMapping("/api/intelligence")
public class FraudIntelligenceController {

    private final FraudIntelligenceService fraudIntelligenceService;

    public FraudIntelligenceController(FraudIntelligenceService fraudIntelligenceService) {
        this.fraudIntelligenceService = fraudIntelligenceService;
    }

    @GetMapping("/overview")
    public ResponseEntity<IntelligenceOverviewResponse> getOverview(Authentication authentication) {
        return ResponseEntity.ok(fraudIntelligenceService.getOverview(authentication.getName()));
    }

    @GetMapping("/indicators")
    public ResponseEntity<PagedResponse<MatchedIndicatorResponse>> getMatchedIndicators(
            Authentication authentication,
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok(fraudIntelligenceService.getMatchedIndicators(
                authentication.getName(), type, category, page, size));
    }

    @GetMapping("/indicators/{type}/{indicatorId}")
    public ResponseEntity<IndicatorDetailResponse> getIndicatorDetail(
            Authentication authentication,
            @PathVariable String type,
            @PathVariable Long indicatorId) {
        return ResponseEntity.ok(fraudIntelligenceService.getIndicatorDetail(
                authentication.getName(), type, indicatorId));
    }

    @GetMapping("/categories")
    public ResponseEntity<List<CategoryIntelligenceResponse>> getCategoryDistribution(
            Authentication authentication) {
        return ResponseEntity.ok(fraudIntelligenceService.getCategoryDistribution(authentication.getName()));
    }
}
