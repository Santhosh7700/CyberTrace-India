package com.cybertrace.india.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class UpdateCaseStatusRequest {

    @NotBlank(message = "Status must not be blank")
    private String status;

    @NotBlank(message = "Reason is required for status changes")
    @Size(max = 1000, message = "Reason must not exceed 1000 characters")
    private String reason;

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
