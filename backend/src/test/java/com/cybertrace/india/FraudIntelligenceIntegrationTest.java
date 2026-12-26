package com.cybertrace.india;

import com.cybertrace.india.entity.CaseAssignment;
import com.cybertrace.india.entity.InvestigatorProfile;
import com.cybertrace.india.entity.ScamReport;
import com.cybertrace.india.entity.User;
import com.cybertrace.india.repository.CaseAssignmentRepository;
import com.cybertrace.india.repository.InvestigatorProfileRepository;
import com.cybertrace.india.repository.ScamReportRepository;
import com.cybertrace.india.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
class FraudIntelligenceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private InvestigatorProfileRepository investigatorProfileRepository;

    @Autowired
    private CaseAssignmentRepository caseAssignmentRepository;

    @Autowired
    private ScamReportRepository scamReportRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private record InvestigatorSession(String token, InvestigatorProfile profile, User user) {}

    private InvestigatorSession createInvestigatorSession(String email, String badgeNumber) throws Exception {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("StrongPass@123"));
        user.setRole("INVESTIGATOR");
        user.setAccountStatus("ACTIVE");
        user = userRepository.save(user);

        InvestigatorProfile profile = new InvestigatorProfile();
        profile.setUser(user);
        profile.setCyberId("CYB-" + badgeNumber);
        profile.setDisplayName("Investigator " + badgeNumber);
        profile.setBadgeNumber(badgeNumber);
        profile.setDepartment("Cyber Crime Unit");
        profile.setAvailabilityStatus("AVAILABLE");
        profile = investigatorProfileRepository.save(profile);

        Map<String, String> login = Map.of("email", email, "password", "StrongPass@123");
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
        return new InvestigatorSession(token, profile, user);
    }

    private void assignReportTo(JsonNode reportNode, InvestigatorProfile profile, User assignedBy) {
        Long reportId = reportNode.get("id").asLong();
        ScamReport report = scamReportRepository.findById(reportId).orElseThrow();
        CaseAssignment assignment = new CaseAssignment();
        assignment.setReport(report);
        assignment.setInvestigator(profile);
        assignment.setAssignedByAdmin(assignedBy);
        caseAssignmentRepository.save(assignment);
    }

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

    private String registerCitizen(String email, String mobile) throws Exception {
        Map<String, String> payload = Map.of(
                "fullName", "Citizen Reporter",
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

    private JsonNode submitReport(String citizenToken, String category, List<Map<String, String>> identifiers) throws Exception {
        Map<String, Object> report = Map.of(
                "scamCategory", category,
                "description", "Fraudulent transaction reported.",
                "financialLoss", 12000.00,
                "platform", "UPI",
                "incidentDate", "2026-11-25",
                "identifiers", identifiers
        );
        MvcResult res = mockMvc.perform(post("/api/citizen/reports")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(report)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    @Test
    void matchesNormalizedIndicatorsExcludesUnmatchedAndSupportsFiltersAndDetails() throws Exception {
        String c1 = registerCitizen("c1.intel@example.com", "9876543211");
        String c2 = registerCitizen("c2.intel@example.com", "9876543212");
        InvestigatorSession inv = createInvestigatorSession("inv.intel@cybertrace.in", "BADGE-INTEL-1");
        String invToken = inv.token();

        // Report 1: PHONE (+91 98765-00001), duplicate PHONE in same report, EMAIL (fraud@example.com), unmatched UPI
        JsonNode r1 = submitReport(c1, "UPI Fraud", List.of(
                Map.of("type", "PHONE", "value", "+91 98765-00001"),
                Map.of("type", "PHONE", "value", "+919876500001"),
                Map.of("type", "EMAIL", "value", "Fraud@Example.com"),
                Map.of("type", "UPI", "value", "unique1@upi")
        ));

        // Report 2: same normalized PHONE (+919876500001), URL with same text as EMAIL (must NOT match EMAIL), unmatched UPI
        JsonNode r2 = submitReport(c2, "Phishing", List.of(
                Map.of("type", "PHONE", "value", "+919876500001"),
                Map.of("type", "URL", "value", "fraud@example.com"),
                Map.of("type", "UPI", "value", "unique2@upi")
        ));

        assignReportTo(r1, inv.profile(), inv.user());
        assignReportTo(r2, inv.profile(), inv.user());

        // Overview: 2 reports, 5 unique indicators (PHONE, EMAIL, URL, unique1, unique2), 1 matched (PHONE), 2 linked reports
        mockMvc.perform(get("/api/intelligence/overview")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReportsAnalyzed").value(2))
                .andExpect(jsonPath("$.totalUniqueIndicators").value(5))
                .andExpect(jsonPath("$.totalMatchedIndicators").value(1))
                .andExpect(jsonPath("$.totalLinkedReports").value(2));

        // Matched indicators: only PHONE (+919876500001) with linkedReportCount=2 (duplicate in report 1 deduplicated)
        MvcResult listRes = mockMvc.perform(get("/api/intelligence/indicators")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].identifierType").value("PHONE"))
                .andExpect(jsonPath("$.content[0].normalizedValue").value("+919876500001"))
                .andExpect(jsonPath("$.content[0].linkedReportCount").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andReturn();

        long indicatorId = objectMapper.readTree(listRes.getResponse().getContentAsString())
                .get("content").get(0).get("indicatorId").asLong();

        // Filter by type=EMAIL -> 0 results (EMAIL and URL did not cross-match)
        mockMvc.perform(get("/api/intelligence/indicators")
                        .param("type", "EMAIL")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        // Filter by category=Phishing -> 1 result
        mockMvc.perform(get("/api/intelligence/indicators")
                        .param("category", "Phishing")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        // Indicator detail returns both linked reports and does NOT expose citizen PII or storage paths
        mockMvc.perform(get("/api/intelligence/indicators/PHONE/" + indicatorId)
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linkedReportCount").value(2))
                .andExpect(jsonPath("$.linkedReports.length()").value(2))
                .andExpect(content().string(not(containsString("c1.intel@example.com"))))
                .andExpect(content().string(not(containsString("9876543211"))))
                .andExpect(content().string(not(containsString("storagePath"))));

        // Categories distribution
        mockMvc.perform(get("/api/intelligence/categories")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void enforcesRoleBasedAccessControlOnIntelligenceEndpoints() throws Exception {
        String citizenToken = registerCitizen("c3.intel@example.com", "9876543213");
        String adminToken = loginWithRole("admin.rbac@cybertrace.in", "ADMIN");
        InvestigatorSession inv = createInvestigatorSession("inv.rbac@cybertrace.in", "BADGE-RBAC-1");
        String invToken = inv.token();

        mockMvc.perform(get("/api/intelligence/overview")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/intelligence/overview")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/intelligence/indicators")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/intelligence/overview")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/intelligence/overview"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void urlNormalizationMatchesHostnameCaseAndPreservesPathAndQueryCase() throws Exception {
        String c1 = registerCitizen("c1.url@example.com", "9876543221");
        String c2 = registerCitizen("c2.url@example.com", "9876543222");
        InvestigatorSession inv = createInvestigatorSession("inv.url@cybertrace.in", "BADGE-URL-1");
        String invToken = inv.token();

        // Hostname case differs, path & query case identical -> should match
        // Path case differs (AbC vs abc) -> should remain distinct
        // Query param value case differs (TokenA vs tokena) -> should remain distinct
        JsonNode r1 = submitReport(c1, "Phishing", List.of(
                Map.of("type", "URL", "value", "HTTPS://Evil-Site.COM/Pay?ref=TokenA"),
                Map.of("type", "URL", "value", "https://bit.ly/AbC")
        ));
        JsonNode r2 = submitReport(c2, "Phishing", List.of(
                Map.of("type", "URL", "value", "https://evil-site.com/Pay?ref=TokenA"),
                Map.of("type", "URL", "value", "https://bit.ly/abc"),
                Map.of("type", "URL", "value", "https://evil-site.com/Pay?ref=tokena")
        ));

        assignReportTo(r1, inv.profile(), inv.user());
        assignReportTo(r2, inv.profile(), inv.user());

        mockMvc.perform(get("/api/intelligence/indicators")
                        .param("type", "URL")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].normalizedValue").value("https://evil-site.com/Pay?ref=TokenA"))
                .andExpect(jsonPath("$.content[0].linkedReportCount").value(2));
    }

    @Test
    void indicatorDetailRejectsInvalidTypeNonexistentIdAndMismatchedType() throws Exception {
        String c1 = registerCitizen("c1.neg@example.com", "9876543231");
        InvestigatorSession inv = createInvestigatorSession("inv.neg@cybertrace.in", "BADGE-NEG-1");
        String invToken = inv.token();

        JsonNode report = submitReport(c1, "Phishing", List.of(
                Map.of("type", "PHONE", "value", "+919876500099")
        ));
        assignReportTo(report, inv.profile(), inv.user());
        long phoneIndicatorId = report.get("identifiers").get(0).get("id").asLong();

        // Invalid type -> 400
        mockMvc.perform(get("/api/intelligence/indicators/INVALID_TYPE/" + phoneIndicatorId)
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isBadRequest());

        // Nonexistent ID -> 404
        mockMvc.perform(get("/api/intelligence/indicators/PHONE/999999")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isNotFound());

        // Indicator ID belonging to another type -> 404
        mockMvc.perform(get("/api/intelligence/indicators/EMAIL/" + phoneIndicatorId)
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void isolatesIntelligenceStrictlyToAuthenticatedInvestigatorAssignments() throws Exception {
        String c1 = registerCitizen("c1.scope@example.com", "9876543241");
        String c2 = registerCitizen("c2.scope@example.com", "9876543242");
        InvestigatorSession invA = createInvestigatorSession("inv.a.scope@cybertrace.in", "BADGE-SCOPE-A");
        InvestigatorSession invB = createInvestigatorSession("inv.b.scope@cybertrace.in", "BADGE-SCOPE-B");

        // Same phone number appears in 1 report assigned to A and 1 assigned to B
        JsonNode reportA = submitReport(c1, "Job Scam", List.of(
                Map.of("type", "PHONE", "value", "+919999900001")
        ));
        JsonNode reportB = submitReport(c2, "UPI Fraud", List.of(
                Map.of("type", "PHONE", "value", "+919999900001"),
                Map.of("type", "UPI", "value", "only.b@upi")
        ));
        long onlyBIndicatorId = reportB.get("identifiers").get(1).get("id").asLong();

        assignReportTo(reportA, invA.profile(), invA.user());
        assignReportTo(reportB, invB.profile(), invB.user());

        // Investigator A: 1 assigned report, 0 matched indicators (B's report must NOT cross-match)
        mockMvc.perform(get("/api/intelligence/overview")
                        .header("Authorization", "Bearer " + invA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReportsAnalyzed").value(1))
                .andExpect(jsonPath("$.totalMatchedIndicators").value(0))
                .andExpect(jsonPath("$.totalLinkedReports").value(0));

        mockMvc.perform(get("/api/intelligence/indicators")
                        .header("Authorization", "Bearer " + invA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        // Categories include isolated assigned report for Investigator A only
        mockMvc.perform(get("/api/intelligence/categories")
                        .header("Authorization", "Bearer " + invA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].scamCategory").value("Job Scam"))
                .andExpect(jsonPath("$[0].totalReports").value(1));

        // Investigator A requesting indicator linked only to Investigator B's report -> 404
        mockMvc.perform(get("/api/intelligence/indicators/UPI/" + onlyBIndicatorId)
                        .header("Authorization", "Bearer " + invA.token()))
                .andExpect(status().isNotFound());
    }
}
