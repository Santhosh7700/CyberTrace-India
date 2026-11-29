package com.cybertrace.india.dto;

public class CategoryIntelligenceResponse {

    private String scamCategory;
    private long totalReports;
    private long linkedReports;
    private long matchedIndicatorCount;

    public CategoryIntelligenceResponse() {}

    public CategoryIntelligenceResponse(
            String scamCategory,
            long totalReports,
            long linkedReports,
            long matchedIndicatorCount) {
        this.scamCategory = scamCategory;
        this.totalReports = totalReports;
        this.linkedReports = linkedReports;
        this.matchedIndicatorCount = matchedIndicatorCount;
    }

    public String getScamCategory() { return scamCategory; }
    public void setScamCategory(String scamCategory) { this.scamCategory = scamCategory; }
    public long getTotalReports() { return totalReports; }
    public void setTotalReports(long totalReports) { this.totalReports = totalReports; }
    public long getLinkedReports() { return linkedReports; }
    public void setLinkedReports(long linkedReports) { this.linkedReports = linkedReports; }
    public long getMatchedIndicatorCount() { return matchedIndicatorCount; }
    public void setMatchedIndicatorCount(long matchedIndicatorCount) { this.matchedIndicatorCount = matchedIndicatorCount; }
}
