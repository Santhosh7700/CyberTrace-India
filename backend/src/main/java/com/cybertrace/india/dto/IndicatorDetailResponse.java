package com.cybertrace.india.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public class IndicatorDetailResponse {

    private Long indicatorId;
    private String identifierType;
    private String normalizedValue;
    private int linkedReportCount;
    private List<String> scamCategories;
    private List<LinkedReportSummary> linkedReports;

    public Long getIndicatorId() { return indicatorId; }
    public void setIndicatorId(Long indicatorId) { this.indicatorId = indicatorId; }
    public String getIdentifierType() { return identifierType; }
    public void setIdentifierType(String identifierType) { this.identifierType = identifierType; }
    public String getNormalizedValue() { return normalizedValue; }
    public void setNormalizedValue(String normalizedValue) { this.normalizedValue = normalizedValue; }
    public int getLinkedReportCount() { return linkedReportCount; }
    public void setLinkedReportCount(int linkedReportCount) { this.linkedReportCount = linkedReportCount; }
    public List<String> getScamCategories() { return scamCategories; }
    public void setScamCategories(List<String> scamCategories) { this.scamCategories = scamCategories; }
    public List<LinkedReportSummary> getLinkedReports() { return linkedReports; }
    public void setLinkedReports(List<LinkedReportSummary> linkedReports) { this.linkedReports = linkedReports; }

    public static class LinkedReportSummary {
        private Long reportId;
        private String caseReference;
        private String scamCategory;
        private String status;
        private OffsetDateTime submittedAt;
        private BigDecimal financialLoss;

        public Long getReportId() { return reportId; }
        public void setReportId(Long reportId) { this.reportId = reportId; }
        public String getCaseReference() { return caseReference; }
        public void setCaseReference(String caseReference) { this.caseReference = caseReference; }
        public String getScamCategory() { return scamCategory; }
        public void setScamCategory(String scamCategory) { this.scamCategory = scamCategory; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public OffsetDateTime getSubmittedAt() { return submittedAt; }
        public void setSubmittedAt(OffsetDateTime submittedAt) { this.submittedAt = submittedAt; }
        public BigDecimal getFinancialLoss() { return financialLoss; }
        public void setFinancialLoss(BigDecimal financialLoss) { this.financialLoss = financialLoss; }
    }
}
