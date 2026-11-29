package com.cybertrace.india.dto;

import java.time.OffsetDateTime;

public class InvestigatorHistoryItemResponse {

    private Long historyId;
    private Long reportId;
    private String caseReference;
    private String scamCategory;
    private String status;
    private String actionType;
    private boolean currentlyAssigned;
    private OffsetDateTime assignedAt;
    private String notes;

    public Long getHistoryId() { return historyId; }
    public void setHistoryId(Long historyId) { this.historyId = historyId; }
    public Long getReportId() { return reportId; }
    public void setReportId(Long reportId) { this.reportId = reportId; }
    public String getCaseReference() { return caseReference; }
    public void setCaseReference(String caseReference) { this.caseReference = caseReference; }
    public String getScamCategory() { return scamCategory; }
    public void setScamCategory(String scamCategory) { this.scamCategory = scamCategory; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getActionType() { return actionType; }
    public void setActionType(String actionType) { this.actionType = actionType; }
    public boolean isCurrentlyAssigned() { return currentlyAssigned; }
    public void setCurrentlyAssigned(boolean currentlyAssigned) { this.currentlyAssigned = currentlyAssigned; }
    public OffsetDateTime getAssignedAt() { return assignedAt; }
    public void setAssignedAt(OffsetDateTime assignedAt) { this.assignedAt = assignedAt; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
