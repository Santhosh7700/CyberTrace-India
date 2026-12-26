package com.cybertrace.india.repository;

import com.cybertrace.india.entity.ReportIdentifier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReportIdentifierRepository extends JpaRepository<ReportIdentifier, Long> {
    List<ReportIdentifier> findByReportIdOrderByIdAsc(Long reportId);

    Optional<ReportIdentifier> findByIdAndIdentifierType(Long id, String identifierType);

    @Query("""
            SELECT ri.id, ri.identifierType, ri.normalizedValue,
                   r.id, r.caseReference, r.scamCategory, r.status, r.submittedAt, r.financialLoss
            FROM ReportIdentifier ri
            JOIN ri.report r
            WHERE r.id IN :reportIds
            ORDER BY ri.id ASC
            """)
    List<Object[]> findIdentifierReportRowsByReportIds(@Param("reportIds") Collection<Long> reportIds);

    @Query(value = """
            SELECT MIN(ri.id) AS indicatorId,
                   ri.identifier_type AS identifierType,
                   ri.normalized_value AS normalizedValue,
                   COUNT(DISTINCT r.id) AS linkedReportCount
            FROM report_identifiers ri
            JOIN scam_reports r ON r.id = ri.report_id
            WHERE r.id IN (:reportIds)
              AND (:typeFilter IS NULL OR ri.identifier_type = :typeFilter)
              AND (:categoryFilter IS NULL OR EXISTS (
                    SELECT 1 FROM report_identifiers ri2
                    JOIN scam_reports r2 ON r2.id = ri2.report_id
                    WHERE r2.id IN (:reportIds)
                      AND ri2.identifier_type = ri.identifier_type
                      AND ri2.normalized_value = ri.normalized_value
                      AND LOWER(r2.scam_category) = :categoryFilter
              ))
            GROUP BY ri.identifier_type, ri.normalized_value
            HAVING COUNT(DISTINCT r.id) >= 2
            ORDER BY COUNT(DISTINCT r.id) DESC, ri.identifier_type ASC, ri.normalized_value ASC
            """,
            countQuery = """
            SELECT COUNT(*) FROM (
                SELECT ri.identifier_type, ri.normalized_value
                FROM report_identifiers ri
                JOIN scam_reports r ON r.id = ri.report_id
                WHERE r.id IN (:reportIds)
                  AND (:typeFilter IS NULL OR ri.identifier_type = :typeFilter)
                  AND (:categoryFilter IS NULL OR EXISTS (
                        SELECT 1 FROM report_identifiers ri2
                        JOIN scam_reports r2 ON r2.id = ri2.report_id
                        WHERE r2.id IN (:reportIds)
                          AND ri2.identifier_type = ri.identifier_type
                          AND ri2.normalized_value = ri.normalized_value
                          AND LOWER(r2.scam_category) = :categoryFilter
                  ))
                GROUP BY ri.identifier_type, ri.normalized_value
                HAVING COUNT(DISTINCT r.id) >= 2
            ) sub
            """,
            nativeQuery = true)
    Page<Object[]> findMatchedIndicatorAggregatesByReportIds(
            @Param("reportIds") Collection<Long> reportIds,
            @Param("typeFilter") String typeFilter,
            @Param("categoryFilter") String categoryFilter,
            Pageable pageable);

    @Query("""
            SELECT ri.identifierType, ri.normalizedValue, r.caseReference, r.scamCategory
            FROM ReportIdentifier ri
            JOIN ri.report r
            WHERE r.id IN :reportIds
              AND CONCAT(ri.identifierType, '|', ri.normalizedValue) IN :compositeKeys
            ORDER BY r.id ASC
            """)
    List<Object[]> findCaseAndCategoryByCompositeKeysAndReportIds(
            @Param("compositeKeys") List<String> compositeKeys,
            @Param("reportIds") Collection<Long> reportIds);
}
