package com.cybertrace.india.controller;

import com.cybertrace.india.dto.CategoryIntelligenceResponse;
import com.cybertrace.india.dto.IndicatorDetailResponse;
import com.cybertrace.india.dto.IntelligenceOverviewResponse;
import com.cybertrace.india.dto.MatchedIndicatorResponse;
import com.cybertrace.india.dto.PagedResponse;
import com.cybertrace.india.service.FraudIntelligenceService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Fraud Intelligence endpoints for INVESTIGATOR and ADMIN roles.
 * Access is enforced in SecurityConfig (/api/intelligence/** -> INVESTIGATOR, ADMIN).
 */
@RestController
@RequestMapping("/api/intelligence")
public class FraudIntelligenceController {

    private final FraudIntelligenceService fraudIntelligenceService;

    public FraudIntelligenceController(FraudIntelligenceService fraudIntelligenceService) {
        this.fraudIntelligenceService = fraudIntelligenceService;
    }

    @GetMapping("/overview")
    public ResponseEntity<IntelligenceOverviewResponse> getOverview() {
        return ResponseEntity.ok(fraudIntelligenceService.getOverview());
    }

    @GetMapping("/indicators")
    public ResponseEntity<PagedResponse<MatchedIndicatorResponse>> getMatchedIndicators(
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok(fraudIntelligenceService.getMatchedIndicators(type, category, page, size));
    }

    @GetMapping("/indicators/{type}/{indicatorId}")
    public ResponseEntity<IndicatorDetailResponse> getIndicatorDetail(
            @PathVariable String type,
            @PathVariable Long indicatorId) {
        return ResponseEntity.ok(fraudIntelligenceService.getIndicatorDetail(type, indicatorId));
    }

    @GetMapping("/categories")
    public ResponseEntity<List<CategoryIntelligenceResponse>> getCategoryDistribution() {
        return ResponseEntity.ok(fraudIntelligenceService.getCategoryDistribution());
    }
}
