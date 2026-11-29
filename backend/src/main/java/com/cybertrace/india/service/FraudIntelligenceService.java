package com.cybertrace.india.service;

import com.cybertrace.india.dto.CategoryIntelligenceResponse;
import com.cybertrace.india.dto.IndicatorDetailResponse;
import com.cybertrace.india.dto.IndicatorDetailResponse.LinkedReportSummary;
import com.cybertrace.india.dto.IntelligenceOverviewResponse;
import com.cybertrace.india.dto.MatchedIndicatorResponse;
import com.cybertrace.india.dto.PagedResponse;
import com.cybertrace.india.entity.ReportIdentifier;
import com.cybertrace.india.entity.ScamReport;
import com.cybertrace.india.exception.BadRequestException;
import com.cybertrace.india.exception.ResourceNotFoundException;
import com.cybertrace.india.repository.ReportIdentifierRepository;
import com.cybertrace.india.repository.ScamReportRepository;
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
    private final ScamReportRepository scamReportRepository;

    public FraudIntelligenceService(
            ReportIdentifierRepository reportIdentifierRepository,
            ScamReportRepository scamReportRepository) {
        this.reportIdentifierRepository = reportIdentifierRepository;
        this.scamReportRepository = scamReportRepository;
    }

    @Transactional(readOnly = true)
    public IntelligenceOverviewResponse getOverview() {
        long totalReportsAnalyzed = scamReportRepository.count();
        Map<IndicatorKey, IndicatorGroup> groups = loadGroupedIndicators();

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
                totalReportsAnalyzed,
                totalUniqueIndicators,
                totalMatchedIndicators,
                linkedReportIds.size()
        );
    }

    @Transactional(readOnly = true)
    public PagedResponse<MatchedIndicatorResponse> getMatchedIndicators(
            String typeFilter, String categoryFilter, int page, int size) {
        String normalizedType = null;
        if (typeFilter != null && !typeFilter.isBlank()) {
            normalizedType = validateType(typeFilter);
        }
        String normalizedCategory = (categoryFilter != null && !categoryFilter.isBlank())
                ? categoryFilter.trim().toLowerCase()
                : null;

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        Page<Object[]> aggregatePage = reportIdentifierRepository.findMatchedIndicatorAggregates(
                normalizedType, normalizedCategory, PageRequest.of(safePage, safeSize));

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
        for (Object[] detailRow : reportIdentifierRepository.findCaseAndCategoryByCompositeKeys(compositeKeys)) {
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
    public IndicatorDetailResponse getIndicatorDetail(String type, Long indicatorId) {
        String normalizedType = validateType(type);
        ReportIdentifier anchor = reportIdentifierRepository.findByIdAndIdentifierType(indicatorId, normalizedType)
                .orElseThrow(() -> new ResourceNotFoundException("Indicator not found"));

        Map<IndicatorKey, IndicatorGroup> groups = loadGroupedIndicators();
        IndicatorGroup group = groups.get(new IndicatorKey(normalizedType, anchor.getNormalizedValue()));
        if (group == null) {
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
    public List<CategoryIntelligenceResponse> getCategoryDistribution() {
        List<ScamReport> allReports = scamReportRepository.findAllByOrderBySubmittedAtDesc();
        Map<String, Long> totalByCategory = new HashMap<>();
        for (ScamReport r : allReports) {
            totalByCategory.merge(r.getScamCategory(), 1L, Long::sum);
        }

        Map<IndicatorKey, IndicatorGroup> groups = loadGroupedIndicators();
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

    private Map<IndicatorKey, IndicatorGroup> loadGroupedIndicators() {
        List<Object[]> rows = reportIdentifierRepository.findAllIdentifierReportRows();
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
