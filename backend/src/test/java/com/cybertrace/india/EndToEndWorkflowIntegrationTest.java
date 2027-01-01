package com.cybertrace.india;

import com.cybertrace.india.entity.User;
import com.cybertrace.india.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
        "app.jwt.secret=dGVzdC1qd3Qtc2VjcmV0LWtleS1mb3ItY3liZXJ0cmFjZS1pbmRpYS10ZXN0cy0yNTZiaXQ=",
        "app.jwt.expiration-ms=3600000"
})
class EndToEndWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String loginWithRole(String email, String role, String password) throws Exception {
        Map<String, String> login = Map.of("email", email, "password", password);
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String createAdminAndLogin(String email) throws Exception {
        User admin = new User();
        admin.setEmail(email);
        admin.setPasswordHash(passwordEncoder.encode("StrongPass@123"));
        admin.setRole("ADMIN");
        admin.setAccountStatus("ACTIVE");
        userRepository.save(admin);
        return loginWithRole(email, "ADMIN", "StrongPass@123");
    }

    private String registerCitizen(String email, String mobile) throws Exception {
        Map<String, String> payload = Map.of(
                "fullName", "E2E Citizen",
                "email", email,
                "mobile", mobile,
                "password", "StrongPass@123"
        );
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private JsonNode submitReport(
            String citizenToken,
            String category,
            String description,
            double financialLoss,
            String phoneValue) throws Exception {
        Map<String, Object> report = Map.of(
                "scamCategory", category,
                "description", description,
                "financialLoss", financialLoss,
                "platform", "Phone / UPI",
                "incidentDate", "2026-12-20",
                "identifiers", List.of(Map.of("type", "PHONE", "value", phoneValue))
        );
        MvcResult res = mockMvc.perform(post("/api/citizen/reports")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(report)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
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

    @Test
    void fullCrossRoleWorkflowFromCitizenSubmissionThroughReassignment() throws Exception {
        // ── A. CITIZEN ───────────────────────────────────────────────────────
        String citizenToken = registerCitizen("e2e.citizen@example.com", "9876500111");
        String desc1 = "Received fake bank KYC call asking for OTP; transferred Rs 5,000 via UPI.";
        String desc2 = "Same caller threatened account block; second transfer of Rs 10,500 requested.";

        JsonNode r1 = submitReport(citizenToken, "UPI Fraud", desc1, 5000.00, "+91 98765-43210");
        JsonNode r2 = submitReport(citizenToken, "Job Scam", desc2, 10500.00, "+919876543210");
        long report1Id = r1.get("id").asLong();
        long report2Id = r2.get("id").asLong();
        long phoneIndicatorId = r1.get("identifiers").get(0).get("id").asLong();

        MockMultipartFile file = new MockMultipartFile(
                "file", "upi-receipt.txt", "text/plain",
                "UPI transaction receipt content".getBytes(StandardCharsets.UTF_8));
        MvcResult uploadRes = mockMvc.perform(multipart("/api/citizen/reports/" + report1Id + "/evidence")
                        .file(file)
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.originalFilename").value("upi-receipt.txt"))
                .andReturn();
        long evidenceId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/citizen/reports")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // ── B. ADMIN ─────────────────────────────────────────────────────────
        String adminToken = createAdminAndLogin("e2e.admin@cybertrace.in");

        mockMvc.perform(get("/api/admin/reports/unassigned")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/admin/reports/" + report1Id + "/evidence")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].originalFilename").value("upi-receipt.txt"));

        mockMvc.perform(get("/api/admin/reports/" + report1Id + "/evidence/" + evidenceId + "/download")
                        .param("disposition", "attachment")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("UPI transaction receipt content")));

        JsonNode invA = createInvestigator(adminToken, "e2e.inva@cybertrace.in", "CYB-E2E-A", "BDG-E2E-A");
        JsonNode invB = createInvestigator(adminToken, "e2e.invb@cybertrace.in", "CYB-E2E-B", "BDG-E2E-B");
        long invAId = invA.get("id").asLong();
        long invBId = invB.get("id").asLong();

        mockMvc.perform(post("/api/admin/reports/" + report1Id + "/assign")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "investigatorId", invAId,
                                "notes", "Initial assignment to Investigator A"))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/admin/reports/" + report2Id + "/assign")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "investigatorId", invAId,
                                "notes", "Second assignment to Investigator A"))))
                .andExpect(status().isCreated());

        // ── C. INVESTIGATOR A ────────────────────────────────────────────────
        String invAToken = loginWithRole("e2e.inva@cybertrace.in", "INVESTIGATOR", "InvPass@123");

        mockMvc.perform(get("/api/investigator/cases")
                        .header("Authorization", "Bearer " + invAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/investigator/cases/" + report1Id)
                        .header("Authorization", "Bearer " + invAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value(desc1));

        mockMvc.perform(get("/api/investigator/cases/" + report1Id + "/evidence")
                        .header("Authorization", "Bearer " + invAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        String statusReason = "Confirmed UPI trail and initiated bank verification.";
        mockMvc.perform(patch("/api/investigator/cases/" + report1Id + "/status")
                        .header("Authorization", "Bearer " + invAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "UNDER_INVESTIGATION",
                                "reason", statusReason))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_INVESTIGATION"));

        String internalNote = "INTERNAL_NOTE_SECRET_TOKEN_99";
        mockMvc.perform(post("/api/investigator/cases/" + report1Id + "/notes")
                        .header("Authorization", "Bearer " + invAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", internalNote))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/investigator/cases/" + report1Id + "/activity")
                        .header("Authorization", "Bearer " + invAToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(statusReason)));

        // Scoped Fraud Intelligence for Investigator A detects shared PHONE across both assigned reports
        mockMvc.perform(get("/api/intelligence/overview")
                        .header("Authorization", "Bearer " + invAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReportsAnalyzed").value(2))
                .andExpect(jsonPath("$.totalMatchedIndicators").value(1))
                .andExpect(jsonPath("$.totalLinkedReports").value(2));

        mockMvc.perform(get("/api/intelligence/indicators")
                        .header("Authorization", "Bearer " + invAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].identifierType").value("PHONE"))
                .andExpect(jsonPath("$.content[0].linkedReportCount").value(2));

        // ── D. INVESTIGATOR B (ISOLATION) ────────────────────────────────────
        String invBToken = loginWithRole("e2e.invb@cybertrace.in", "INVESTIGATOR", "InvPass@123");

        mockMvc.perform(get("/api/investigator/cases/" + report1Id)
                        .header("Authorization", "Bearer " + invBToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/intelligence/overview")
                        .header("Authorization", "Bearer " + invBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReportsAnalyzed").value(0))
                .andExpect(jsonPath("$.totalMatchedIndicators").value(0));

        mockMvc.perform(get("/api/intelligence/indicators/PHONE/" + phoneIndicatorId)
                        .header("Authorization", "Bearer " + invBToken))
                .andExpect(status().isNotFound());

        // ── E. CITIZEN AGAIN ─────────────────────────────────────────────────
        mockMvc.perform(get("/api/citizen/reports/" + report1Id)
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_INVESTIGATION"))
                .andExpect(content().string(not(containsString(internalNote))));

        // ── F. ADMIN REASSIGNMENT ────────────────────────────────────────────
        mockMvc.perform(put("/api/admin/reports/" + report2Id + "/reassign")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "investigatorId", invBId,
                                "notes", "Workload balancing reassignment to Investigator B"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/reports/" + report2Id + "/assignment-history")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // ── G. FRAUD INTELLIGENCE AFTER REASSIGNMENT ─────────────────────────
        // Neither Investigator A nor B now has 2 reports sharing the phone number
        mockMvc.perform(get("/api/intelligence/overview")
                        .header("Authorization", "Bearer " + invAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReportsAnalyzed").value(1))
                .andExpect(jsonPath("$.totalMatchedIndicators").value(0))
                .andExpect(jsonPath("$.totalLinkedReports").value(0));

        mockMvc.perform(get("/api/intelligence/overview")
                        .header("Authorization", "Bearer " + invBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReportsAnalyzed").value(1))
                .andExpect(jsonPath("$.totalMatchedIndicators").value(0))
                .andExpect(jsonPath("$.totalLinkedReports").value(0));
    }
}
