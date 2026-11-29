package com.cybertrace.india.dto;

public class IntelligenceOverviewResponse {

    private long totalReportsAnalyzed;
    private long totalUniqueIndicators;
    private long totalMatchedIndicators;
    private long totalLinkedReports;

    public IntelligenceOverviewResponse() {}

    public IntelligenceOverviewResponse(
            long totalReportsAnalyzed,
            long totalUniqueIndicators,
            long totalMatchedIndicators,
            long totalLinkedReports) {
        this.totalReportsAnalyzed = totalReportsAnalyzed;
        this.totalUniqueIndicators = totalUniqueIndicators;
        this.totalMatchedIndicators = totalMatchedIndicators;
        this.totalLinkedReports = totalLinkedReports;
    }

    public long getTotalReportsAnalyzed() { return totalReportsAnalyzed; }
    public void setTotalReportsAnalyzed(long totalReportsAnalyzed) { this.totalReportsAnalyzed = totalReportsAnalyzed; }
    public long getTotalUniqueIndicators() { return totalUniqueIndicators; }
    public void setTotalUniqueIndicators(long totalUniqueIndicators) { this.totalUniqueIndicators = totalUniqueIndicators; }
    public long getTotalMatchedIndicators() { return totalMatchedIndicators; }
    public void setTotalMatchedIndicators(long totalMatchedIndicators) { this.totalMatchedIndicators = totalMatchedIndicators; }
    public long getTotalLinkedReports() { return totalLinkedReports; }
    public void setTotalLinkedReports(long totalLinkedReports) { this.totalLinkedReports = totalLinkedReports; }
}
