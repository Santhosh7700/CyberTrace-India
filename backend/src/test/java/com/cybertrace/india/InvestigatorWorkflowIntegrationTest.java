package com.cybertrace.india;

import com.cybertrace.india.entity.User;
import com.cybertrace.india.repository.ScamReportRepository;
import com.cybertrace.india.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
        "app.jwt.secret=dGVzdC1qd3Qtc2VjcmV0LWtleS1mb3ItY3liZXJ0cmFjZS1pbmRpYS10ZXN0cy0yNTZiaXQ=",
        "app.jwt.expiration-ms=3600000"
})
class InvestigatorWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ScamReportRepository scamReportRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    // ─── Helper methods ───────────────────────────────────────────────────────

    private String loginWithRole(String email, String role) throws Exception {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("StrongPass@123"));
        user.setRole(role);
        user.setAccountStatus("ACTIVE");
        userRepository.save(user);

        Map<String, String> login = Map.of("email", email, "password", "StrongPass@123");
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String registerCitizen(String email) throws Exception {
        Map<String, String> payload = Map.of(
                "fullName", "Test Citizen",
                "email", email,
                "mobile", "9876543210",
                "password", "StrongPass@123"
        );
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private long submitReport(String citizenToken) throws Exception {
        Map<String, Object> report = Map.of(
                "scamCategory", "Phishing",
                "description", "Fake bank KYC SMS link leading to credential theft.",
                "financialLoss", 7500.00,
                "platform", "SMS",
                "incidentDate", "2026-11-20"
        );
        MvcResult res = mockMvc.perform(post("/api/citizen/reports")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(report)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private JsonNode createInvestigator(String adminToken, String email, String cyberId, String badge) throws Exception {
        Map<String, String> payload = Map.of(
                "email", email,
                "password", "InvPass@123",
                "cyberId", cyberId,
                "badgeNumber", badge,
                "displayName", "Inspector " + cyberId,
                "rankTitle", "Inspector",
                "department", "Cyber Crime Cell"
        );
        MvcResult res = mockMvc.perform(post("/api/admin/investigators")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private String loginInvestigator(String email) throws Exception {
        Map<String, String> login = Map.of("email", email, "password", "InvPass@123");
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private void assignReport(String adminToken, long reportId, long investigatorId) throws Exception {
        mockMvc.perform(post("/api/admin/reports/" + reportId + "/assign")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("investigatorId", investigatorId))))
                .andExpect(status().isCreated());
    }

    private long uploadTextEvidence(String citizenToken, long reportId, String filename, String body) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                filename,
                "text/plain",
                body.getBytes(StandardCharsets.UTF_8)
        );
        MvcResult res = mockMvc.perform(multipart("/api/citizen/reports/" + reportId + "/evidence")
                        .file(file)
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    // ─── Tests ────────────────────────────────────────────────────────────────

    @Test
    void investigatorCanViewOwnAssignedCases() throws Exception {
        String adminToken = loginWithRole("admin.wf1@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.wf1@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv = createInvestigator(adminToken, "inv.wf1@cybertrace.in", "CYB-WF1", "BDG-WF1");
        long invId = inv.get("id").asLong();
        String invToken = loginInvestigator("inv.wf1@cybertrace.in");

        // No cases yet
        mockMvc.perform(get("/api/investigator/cases")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Assign report
        assignReport(adminToken, reportId, invId);

        // Now investigator sees one case
        mockMvc.perform(get("/api/investigator/cases")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].reportId").value(reportId))
                .andExpect(jsonPath("$[0].scamCategory").value("Phishing"));
    }

    @Test
    void investigatorCannotViewAnotherInvestigatorsCase() throws Exception {
        String adminToken = loginWithRole("admin.wf2@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.wf2@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv1 = createInvestigator(adminToken, "inv.wf2a@cybertrace.in", "CYB-WF2A", "BDG-WF2A");
        createInvestigator(adminToken, "inv.wf2b@cybertrace.in", "CYB-WF2B", "BDG-WF2B");
        String inv2Token = loginInvestigator("inv.wf2b@cybertrace.in");

        // Assign report to inv1
        assignReport(adminToken, reportId, inv1.get("id").asLong());

        // inv2 should not see the case
        mockMvc.perform(get("/api/investigator/cases/" + reportId)
                        .header("Authorization", "Bearer " + inv2Token))
                .andExpect(status().isNotFound());

        // inv2's assigned list is empty
        mockMvc.perform(get("/api/investigator/cases")
                        .header("Authorization", "Bearer " + inv2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void investigatorCannotAccessUnassignedCase() throws Exception {
        String adminToken = loginWithRole("admin.wf3@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.wf3@example.com");
        long reportId = submitReport(citizenToken);

        createInvestigator(adminToken, "inv.wf3@cybertrace.in", "CYB-WF3", "BDG-WF3");
        String invToken = loginInvestigator("inv.wf3@cybertrace.in");

        // Report exists but is not assigned to this investigator
        mockMvc.perform(get("/api/investigator/cases/" + reportId)
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void investigatorCanViewEvidenceMetadataForAssignedCase() throws Exception {
        String adminToken = loginWithRole("admin.wf4@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.wf4@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv = createInvestigator(adminToken, "inv.wf4@cybertrace.in", "CYB-WF4", "BDG-WF4");
        assignReport(adminToken, reportId, inv.get("id").asLong());
        String invToken = loginInvestigator("inv.wf4@cybertrace.in");

        // No evidence yet — empty list
        mockMvc.perform(get("/api/investigator/cases/" + reportId + "/evidence")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void investigatorCanUpdateStatusWithValidTransition() throws Exception {
        String adminToken = loginWithRole("admin.wf5@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.wf5@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv = createInvestigator(adminToken, "inv.wf5@cybertrace.in", "CYB-WF5", "BDG-WF5");
        assignReport(adminToken, reportId, inv.get("id").asLong());
        String invToken = loginInvestigator("inv.wf5@cybertrace.in");

        // After admin assignment, report is UNDER_REVIEW. Investigator advances to UNDER_INVESTIGATION with reason.
        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "UNDER_INVESTIGATION",
                                "reason", "Starting active investigation"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_INVESTIGATION"));

        // Backward transitions are allowed with a reason
        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "UNDER_REVIEW",
                                "reason", "Returning to review for verification"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_REVIEW"));
    }

    @Test
    void missingBlankAndOversizedReasonAreRejected() throws Exception {
        String adminToken = loginWithRole("admin.wf6@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.wf6@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv = createInvestigator(adminToken, "inv.wf6@cybertrace.in", "CYB-WF6", "BDG-WF6");
        assignReport(adminToken, reportId, inv.get("id").asLong());
        String invToken = loginInvestigator("inv.wf6@cybertrace.in");

        // Missing reason
        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "UNDER_INVESTIGATION"))))
                .andExpect(status().isBadRequest());

        // Blank reason
        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "UNDER_INVESTIGATION", "reason", "   "))))
                .andExpect(status().isBadRequest());

        // Oversized reason (> 1000 chars)
        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "UNDER_INVESTIGATION", "reason", "a".repeat(1001)))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void investigatorCannotSetInvalidStatus() throws Exception {
        String adminToken = loginWithRole("admin.wf7@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.wf7@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv = createInvestigator(adminToken, "inv.wf7@cybertrace.in", "CYB-WF7", "BDG-WF7");
        assignReport(adminToken, reportId, inv.get("id").asLong());
        String invToken = loginInvestigator("inv.wf7@cybertrace.in");

        // CLOSED and SUBMITTED are not allowed for investigators
        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "CLOSED", "reason", "Attempt close"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "SUBMITTED", "reason", "Attempt submit"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void statusChangeIsRecordedInActivityLog() throws Exception {
        String adminToken = loginWithRole("admin.wf8@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.wf8@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv = createInvestigator(adminToken, "inv.wf8@cybertrace.in", "CYB-WF8", "BDG-WF8");
        assignReport(adminToken, reportId, inv.get("id").asLong());
        String invToken = loginInvestigator("inv.wf8@cybertrace.in");

        // Update status
        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "UNDER_INVESTIGATION",
                                "reason", "New evidence received"))))
                .andExpect(status().isOk());

        // Activity log should have the status update entry (plus the original CASE_ASSIGNED from admin)
        mockMvc.perform(get("/api/investigator/cases/" + reportId + "/activity")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].activityType").value("STATUS_UPDATED"))
                .andExpect(jsonPath("$[0].actorRole").value("INVESTIGATOR"))
                .andExpect(jsonPath("$[0].description").value(
                        "Investigation status changed from UNDER_REVIEW to UNDER_INVESTIGATION. Reason: New evidence received"));
    }

    @Test
    void investigatorCanAddNoteAndRetrieveIt() throws Exception {
        String adminToken = loginWithRole("admin.wf9@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.wf9@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv = createInvestigator(adminToken, "inv.wf9@cybertrace.in", "CYB-WF9", "BDG-WF9");
        assignReport(adminToken, reportId, inv.get("id").asLong());
        String invToken = loginInvestigator("inv.wf9@cybertrace.in");

        // Add a note
        mockMvc.perform(post("/api/investigator/cases/" + reportId + "/notes")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "Suspect identified via IP trace."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activityType").value("INVESTIGATION_NOTE"))
                .andExpect(jsonPath("$.description").value("Suspect identified via IP trace."))
                .andExpect(jsonPath("$.actorRole").value("INVESTIGATOR"));

        // Activity log includes the note
        mockMvc.perform(get("/api/investigator/cases/" + reportId + "/activity")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].activityType").value("INVESTIGATION_NOTE"));
    }

    @Test
    void emptyNoteIsRejected() throws Exception {
        String adminToken = loginWithRole("admin.wf10@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.wf10@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv = createInvestigator(adminToken, "inv.wf10@cybertrace.in", "CYB-WF10", "BDG-WF10");
        assignReport(adminToken, reportId, inv.get("id").asLong());
        String invToken = loginInvestigator("inv.wf10@cybertrace.in");

        mockMvc.perform(post("/api/investigator/cases/" + reportId + "/notes")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", ""))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void investigatorHistoryReturnsAssignmentRecords() throws Exception {
        String adminToken = loginWithRole("admin.wf11@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.wf11@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv = createInvestigator(adminToken, "inv.wf11@cybertrace.in", "CYB-WF11", "BDG-WF11");
        assignReport(adminToken, reportId, inv.get("id").asLong());
        String invToken = loginInvestigator("inv.wf11@cybertrace.in");

        mockMvc.perform(get("/api/investigator/history")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].reportId").value(reportId));
    }

    @Test
    void citizenTokenIsRejectedFromInvestigatorEndpoints() throws Exception {
        String citizenToken = registerCitizen("citizen.wf12@example.com");

        mockMvc.perform(get("/api/investigator/cases")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminTokenIsRejectedFromInvestigatorEndpoints() throws Exception {
        String adminToken = loginWithRole("admin.wf13@example.com", "ADMIN");

        mockMvc.perform(get("/api/investigator/cases")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/investigator/cases"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void investigatorCanViewInlineAndDownloadEvidenceForAssignedCase() throws Exception {
        String adminToken = loginWithRole("admin.ev1@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.ev1@example.com");
        long reportId = submitReport(citizenToken);
        long evidenceId = uploadTextEvidence(citizenToken, reportId, "chat-log.txt", "Scammer requested OTP.");

        JsonNode inv1 = createInvestigator(adminToken, "inv.ev1@cybertrace.in", "CYB-EV1", "BDG-EV1");
        createInvestigator(adminToken, "inv.ev2@cybertrace.in", "CYB-EV2", "BDG-EV2");
        assignReport(adminToken, reportId, inv1.get("id").asLong());

        String inv1Token = loginInvestigator("inv.ev1@cybertrace.in");
        String inv2Token = loginInvestigator("inv.ev2@cybertrace.in");

        // Inline view
        mockMvc.perform(get("/api/investigator/cases/" + reportId + "/evidence/" + evidenceId + "/download")
                        .param("disposition", "inline")
                        .header("Authorization", "Bearer " + inv1Token))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("inline;")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("filename*=UTF-8''chat-log.txt")))
                .andExpect(content().string("Scammer requested OTP."));

        // Attachment download
        mockMvc.perform(get("/api/investigator/cases/" + reportId + "/evidence/" + evidenceId + "/download")
                        .param("disposition", "attachment")
                        .header("Authorization", "Bearer " + inv1Token))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment;")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("filename*=UTF-8''chat-log.txt")))
                .andExpect(content().string("Scammer requested OTP."));

        // Invalid disposition rejected
        mockMvc.perform(get("/api/investigator/cases/" + reportId + "/evidence/" + evidenceId + "/download")
                        .param("disposition", "invalid")
                        .header("Authorization", "Bearer " + inv1Token))
                .andExpect(status().isBadRequest());

        // Missing evidence returns 404
        mockMvc.perform(get("/api/investigator/cases/" + reportId + "/evidence/999999/download")
                        .header("Authorization", "Bearer " + inv1Token))
                .andExpect(status().isNotFound());

        // Evidence ID belonging to a different report returns 404
        long otherReportId = submitReport(citizenToken);
        assignReport(adminToken, otherReportId, inv1.get("id").asLong());
        mockMvc.perform(get("/api/investigator/cases/" + otherReportId + "/evidence/" + evidenceId + "/download")
                        .header("Authorization", "Bearer " + inv1Token))
                .andExpect(status().isNotFound());

        // Another investigator cannot download evidence
        mockMvc.perform(get("/api/investigator/cases/" + reportId + "/evidence/" + evidenceId + "/download")
                        .header("Authorization", "Bearer " + inv2Token))
                .andExpect(status().isNotFound());

        // Task 13 citizen evidence download continues to work
        mockMvc.perform(get("/api/citizen/evidence/" + evidenceId + "/download")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(content().string("Scammer requested OTP."));
    }

    @Test
    void investigatorHistoryIncludesReassignmentsAndIsolatesByInvestigator() throws Exception {
        String adminToken = loginWithRole("admin.hist1@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.hist1@example.com");
        long reportId = submitReport(citizenToken);

        long inv1Id = createInvestigator(adminToken, "inv.hist1@cybertrace.in", "CYB-H1", "BDG-H1").get("id").asLong();
        long inv2Id = createInvestigator(adminToken, "inv.hist2@cybertrace.in", "CYB-H2", "BDG-H2").get("id").asLong();
        long inv3Id = createInvestigator(adminToken, "inv.hist3@cybertrace.in", "CYB-H3", "BDG-H3").get("id").asLong();

        assignReport(adminToken, reportId, inv1Id);
        mockMvc.perform(put("/api/admin/reports/" + reportId + "/reassign")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("investigatorId", inv2Id, "notes", "Escalated"))))
                .andExpect(status().isOk());

        String inv1Token = loginInvestigator("inv.hist1@cybertrace.in");
        String inv2Token = loginInvestigator("inv.hist2@cybertrace.in");
        String inv3Token = loginInvestigator("inv.hist3@cybertrace.in");

        // Investigator 1 sees both INITIAL_ASSIGNMENT and REASSIGNMENT (as previous investigator), currentlyAssigned=false
        mockMvc.perform(get("/api/investigator/history")
                        .header("Authorization", "Bearer " + inv1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].actionType").value("REASSIGNMENT"))
                .andExpect(jsonPath("$[0].currentlyAssigned").value(false))
                .andExpect(jsonPath("$[1].actionType").value("INITIAL_ASSIGNMENT"))
                .andExpect(jsonPath("$[1].currentlyAssigned").value(false));

        // Investigator 2 sees REASSIGNMENT (as new investigator), currentlyAssigned=true
        mockMvc.perform(get("/api/investigator/history")
                        .header("Authorization", "Bearer " + inv2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].actionType").value("REASSIGNMENT"))
                .andExpect(jsonPath("$[0].currentlyAssigned").value(true));

        // Investigator 3 has no history
        mockMvc.perform(get("/api/investigator/history")
                        .header("Authorization", "Bearer " + inv3Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void backwardTransitionFromResolvedToUnderInvestigationIsAllowedAndRecorded() throws Exception {
        String adminToken = loginWithRole("admin.bw1@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.bw1@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv = createInvestigator(adminToken, "inv.bw1@cybertrace.in", "CYB-BW1", "BDG-BW1");
        assignReport(adminToken, reportId, inv.get("id").asLong());
        String invToken = loginInvestigator("inv.bw1@cybertrace.in");

        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "RESOLVED",
                                "reason", "Initial resolution"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "UNDER_INVESTIGATION",
                                "reason", "New transaction evidence received"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_INVESTIGATION"));

        mockMvc.perform(get("/api/investigator/cases/" + reportId + "/activity")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].activityType").value("STATUS_UPDATED"))
                .andExpect(jsonPath("$[0].description").value(
                        "Investigation status changed from RESOLVED to UNDER_INVESTIGATION. Reason: New transaction evidence received"));
    }

    @Test
    void backwardTransitionFromEvidenceVerificationToUnderInvestigationIsAllowedAndRecorded() throws Exception {
        String adminToken = loginWithRole("admin.bw2@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.bw2@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv = createInvestigator(adminToken, "inv.bw2@cybertrace.in", "CYB-BW2", "BDG-BW2");
        assignReport(adminToken, reportId, inv.get("id").asLong());
        String invToken = loginInvestigator("inv.bw2@cybertrace.in");

        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "EVIDENCE_VERIFICATION",
                                "reason", "Checking uploaded receipts"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EVIDENCE_VERIFICATION"));

        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "UNDER_INVESTIGATION",
                                "reason", "Further tracing required"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_INVESTIGATION"));

        mockMvc.perform(get("/api/investigator/cases/" + reportId + "/activity")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].activityType").value("STATUS_UPDATED"))
                .andExpect(jsonPath("$[0].description").value(
                        "Investigation status changed from EVIDENCE_VERIFICATION to UNDER_INVESTIGATION. Reason: Further tracing required"));
    }

    @Test
    void investigatorCannotReopenClosedCase() throws Exception {
        String adminToken = loginWithRole("admin.bw3@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.bw3@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode inv = createInvestigator(adminToken, "inv.bw3@cybertrace.in", "CYB-BW3", "BDG-BW3");
        assignReport(adminToken, reportId, inv.get("id").asLong());
        String invToken = loginInvestigator("inv.bw3@cybertrace.in");

        var report = scamReportRepository.findById(reportId).orElseThrow();
        report.setStatus("CLOSED");
        scamReportRepository.saveAndFlush(report);

        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "UNDER_INVESTIGATION",
                                "reason", "Attempt to reopen closed case"))))
                .andExpect(status().isBadRequest());

        // Status remains CLOSED and no STATUS_UPDATED activity was recorded
        mockMvc.perform(get("/api/investigator/cases/" + reportId)
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        mockMvc.perform(get("/api/investigator/cases/" + reportId + "/activity")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].activityType").value("CASE_ASSIGNED"));
    }

    @Test
    void anotherInvestigatorCannotUpdateStatusOfUnownedCase() throws Exception {
        String adminToken = loginWithRole("admin.bw4@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.bw4@example.com");
        long reportId = submitReport(citizenToken);

        JsonNode invA = createInvestigator(adminToken, "inv.bw4a@cybertrace.in", "CYB-BW4A", "BDG-BW4A");
        createInvestigator(adminToken, "inv.bw4b@cybertrace.in", "CYB-BW4B", "BDG-BW4B");
        assignReport(adminToken, reportId, invA.get("id").asLong());

        String invAToken = loginInvestigator("inv.bw4a@cybertrace.in");
        String invBToken = loginInvestigator("inv.bw4b@cybertrace.in");

        mockMvc.perform(patch("/api/investigator/cases/" + reportId + "/status")
                        .header("Authorization", "Bearer " + invBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "UNDER_INVESTIGATION",
                                "reason", "Unauthorized update attempt"))))
                .andExpect(status().isNotFound());

        // Verify Investigator A's case status and activity remain unchanged
        mockMvc.perform(get("/api/investigator/cases/" + reportId)
                        .header("Authorization", "Bearer " + invAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_REVIEW"));

        mockMvc.perform(get("/api/investigator/cases/" + reportId + "/activity")
                        .header("Authorization", "Bearer " + invAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].activityType").value("CASE_ASSIGNED"));
    }

    @Test
    void assignedInvestigatorReceivesFullDescriptionAndUnownedInvestigatorIsBlocked() throws Exception {
        String adminToken = loginWithRole("admin.desc@example.com", "ADMIN");
        String citizenToken = registerCitizen("citizen.desc@example.com");
        long reportId = submitReport(citizenToken);

        String fullDescription = "Detailed multi-line fraud statement: transferred funds via UPI after receiving spoofed bank call.";
        var report = scamReportRepository.findById(reportId).orElseThrow();
        report.setDescription(fullDescription);
        scamReportRepository.saveAndFlush(report);

        JsonNode invA = createInvestigator(adminToken, "inv.desca@cybertrace.in", "CYB-DESCA", "BDG-DESCA");
        createInvestigator(adminToken, "inv.descb@cybertrace.in", "CYB-DESCB", "BDG-DESCB");
        assignReport(adminToken, reportId, invA.get("id").asLong());

        String invAToken = loginInvestigator("inv.desca@cybertrace.in");
        String invBToken = loginInvestigator("inv.descb@cybertrace.in");

        // List endpoint returns full description for assigned Investigator A
        mockMvc.perform(get("/api/investigator/cases")
                        .header("Authorization", "Bearer " + invAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].description").value(fullDescription));

        // Detail endpoint returns full description for assigned Investigator A
        mockMvc.perform(get("/api/investigator/cases/" + reportId)
                        .header("Authorization", "Bearer " + invAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value(fullDescription));

        // Another Investigator cannot access that report's description
        mockMvc.perform(get("/api/investigator/cases/" + reportId)
                        .header("Authorization", "Bearer " + invBToken))
                .andExpect(status().isNotFound());
    }
}
