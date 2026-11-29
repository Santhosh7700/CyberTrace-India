package com.cybertrace.india.dto;

import java.util.List;

public class MatchedIndicatorResponse {

    private Long indicatorId;
    private String identifierType;
    private String normalizedValue;
    private int linkedReportCount;
    private List<String> caseReferences;
    private List<String> scamCategories;

    public Long getIndicatorId() { return indicatorId; }
    public void setIndicatorId(Long indicatorId) { this.indicatorId = indicatorId; }
    public String getIdentifierType() { return identifierType; }
    public void setIdentifierType(String identifierType) { this.identifierType = identifierType; }
    public String getNormalizedValue() { return normalizedValue; }
    public void setNormalizedValue(String normalizedValue) { this.normalizedValue = normalizedValue; }
    public int getLinkedReportCount() { return linkedReportCount; }
    public void setLinkedReportCount(int linkedReportCount) { this.linkedReportCount = linkedReportCount; }
    public List<String> getCaseReferences() { return caseReferences; }
    public void setCaseReferences(List<String> caseReferences) { this.caseReferences = caseReferences; }
    public List<String> getScamCategories() { return scamCategories; }
    public void setScamCategories(List<String> scamCategories) { this.scamCategories = scamCategories; }
}
