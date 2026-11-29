package com.cybertrace.india.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AddNoteRequest {

    @NotBlank(message = "Note content must not be blank")
    @Size(max = 5000, message = "Note content must not exceed 5000 characters")
    private String content;

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
}
