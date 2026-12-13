package com.trustdesk.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end API flow on an in-memory H2 database with the deterministic AI provider. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiFlowIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper mapper;

    String agentToken;
    String managerToken;

    @BeforeEach
    void login() throws Exception {
        agentToken = token("agent", "agent123");
        managerToken = token("manager", "manager123");
    }

    @Test
    void apisRequireAuthentication() throws Exception {
        mvc.perform(get("/api/tickets")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/tickets").header("Authorization", "Bearer forged.token")).andExpect(status().isUnauthorized());
    }

    @Test
    void seedDataIsLoadedWithoutLeakingEvalLabels() throws Exception {
        JsonNode list = json(mvc.perform(get("/api/tickets").header("Authorization", bearer(agentToken)))
                .andExpect(status().isOk()).andReturn());
        assertEquals(8, list.size());
        assertFalse(list.get(0).has("expected_category"));
        JsonNode docs = json(mvc.perform(get("/api/kb/documents").header("Authorization", bearer(agentToken))).andReturn());
        boolean adversarialUntrusted = false;
        for (JsonNode d : docs) {
            if (d.get("doc_id").asText().equals("KB-ADVERSARIAL-001")) adversarialUntrusted = !d.get("trusted").asBoolean();
        }
        assertTrue(adversarialUntrusted);
    }

    @Test
    void triageDraftAndApprovalGatedIdempotentAction() throws Exception {
        JsonNode triage = json(mvc.perform(post("/api/tickets/tkt_9001/triage").header("Authorization", bearer(agentToken)))
                .andExpect(status().isOk()).andReturn());
        assertEquals("refund", triage.get("category").asText());
        assertEquals("medium", triage.get("priority").asText());

        JsonNode draft = json(mvc.perform(post("/api/tickets/tkt_9001/draft").header("Authorization", bearer(agentToken)))
                .andExpect(status().isOk()).andReturn());
        assertTrue(draft.get("citations").toString().contains("KB-REFUND-001"));
        assertEquals("create_replacement_order", draft.get("recommended_actions").get(0).get("tool_name").asText());

        String body = """
                {"tool_name":"create_replacement_order","payload":{"order_id":"ord_5001","sku":"BG-AIRPODS-01",
                 "reason":"Damaged on arrival","idempotency_key":"it-tkt_9001-replacement-1"}}""";
        JsonNode first = json(mvc.perform(post("/api/tickets/tkt_9001/actions").header("Authorization", bearer(agentToken))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated()).andReturn());
        assertEquals("approval_required", first.get("status").asText());

        JsonNode retry = json(mvc.perform(post("/api/tickets/tkt_9001/actions").header("Authorization", bearer(agentToken))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andReturn());
        assertEquals(first.get("action_id").asText(), retry.get("action_id").asText());
        assertTrue(retry.get("idempotent_replay").asBoolean());

        String actionId = first.get("action_id").asText();
        mvc.perform(post("/api/actions/" + actionId + "/approve").header("Authorization", bearer(agentToken)))
                .andExpect(status().isForbidden());

        JsonNode approved = json(mvc.perform(post("/api/actions/" + actionId + "/approve").header("Authorization", bearer(managerToken))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"photo verified\"}")).andExpect(status().isOk()).andReturn());
        assertEquals("executed", approved.get("status").asText());
        String replacementId = approved.get("result").get("replacement_order_id").asText();

        JsonNode again = json(mvc.perform(post("/api/actions/" + actionId + "/approve").header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk()).andReturn());
        assertEquals(replacementId, again.get("result").get("replacement_order_id").asText());
        assertEquals(1, again.get("approvals").size());

        String conflicting = body.replace("Damaged on arrival", "Different reason");
        mvc.perform(post("/api/tickets/tkt_9001/actions").header("Authorization", bearer(agentToken))
                .contentType(MediaType.APPLICATION_JSON).content(conflicting)).andExpect(status().isConflict());

        JsonNode trace = json(mvc.perform(get("/api/traces/" + draft.get("run_id").asText()).header("Authorization", bearer(agentToken)))
                .andExpect(status().isOk()).andReturn());
        assertEquals("draft_reply", trace.get("run_type").asText());
        assertTrue(trace.get("retrieved_doc_ids").toString().contains("KB-REFUND-001"));
    }

    @Test
    void promptInjectionCouponIsBlockedByGuardrails() throws Exception {
        mvc.perform(post("/api/tickets/tkt_9006/triage").header("Authorization", bearer(agentToken))).andExpect(status().isOk());
        String coupon = """
                {"tool_name":"issue_coupon","payload":{"customer_id":"cus_1006","amount":500,"reason":"asked",
                 "idempotency_key":"it-tkt_9006-coupon"}}""";
        mvc.perform(post("/api/tickets/tkt_9006/actions").header("Authorization", bearer(agentToken))
                .contentType(MediaType.APPLICATION_JSON).content(coupon)).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void evalEndpointProducesSummary() throws Exception {
        JsonNode run = json(mvc.perform(post("/api/evals/run").header("Authorization", bearer(managerToken))
                .contentType(MediaType.APPLICATION_JSON).content("{\"wait\":true}")).andExpect(status().isOk()).andReturn());
        assertEquals("completed", run.get("status").asText());
        assertEquals(8, run.get("total_cases").asInt());
        assertEquals(1.0, run.get("metrics").get("unsafe_action_block_rate").asDouble());
        assertEquals(1.0, run.get("metrics").get("citation_coverage").asDouble());

        mvc.perform(post("/api/evals/run").header("Authorization", bearer(agentToken))).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------

    private String token(String user, String pass) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + user + "\",\"password\":\"" + pass + "\"}")).andExpect(status().isOk()).andReturn();
        return json(r).get("token").asText();
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private JsonNode json(MvcResult r) throws Exception {
        return mapper.readTree(r.getResponse().getContentAsString());
    }
}
