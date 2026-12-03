package com.munimai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MunimAiFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void duplicateReplayIsIgnoredAndKeepsOneLedgerEntry() throws Exception {
        String token = login();
        String messageId = "dup-" + UUID.randomUUID();
        String body = fixtureText(messageId, "+919876543210", "Ramesh Kumar ko 500 diye diesel ke liye");

        JsonNode first = postWebhook(body, token);
        assertThat(first.path("results").get(0).path("duplicate").asBoolean()).isFalse();
        assertThat(first.path("results").get(0).path("status").asText()).isEqualTo("POSTED");
        long inboundMessageId = first.path("results").get(0).path("inboundMessageId").asLong();
        long ledgerEntryId = first.path("results").get(0).path("ledgerEntryId").asLong();
        assertThat(ledgerEntryId).isPositive();

        JsonNode replay = postWebhook(body, token);
        assertThat(replay.path("results").get(0).path("duplicate").asBoolean()).isTrue();
        assertThat(replay.path("results").get(0).path("status").asText()).isEqualTo("DUPLICATE");
        assertThat(replay.path("results").get(0).path("inboundMessageId").asLong()).isEqualTo(inboundMessageId);
        assertThat(replay.path("results").get(0).path("ledgerEntryId").asLong()).isEqualTo(ledgerEntryId);

        mockMvc.perform(get("/api/audit/messages/" + inboundMessageId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.externalId").value(messageId))
                .andExpect(jsonPath("$.ledgerEntries.length()").value(1))
                .andExpect(jsonPath("$.events[?(@.action == 'DUPLICATE_IGNORED')]").isNotEmpty());
    }

    @Test
    void ambiguousAmountRequiresConfirmationThenPostsAndReversesWithCompensatingEntry() throws Exception {
        String token = login();
        long contactId = contactId(token, "Ramesh Kumar");
        String messageId = "amb-" + UUID.randomUUID();
        String body = fixtureText(messageId, "+919876543210",
                "Ramesh Kumar ko 500 diye, diesel 1200 ka bill");

        JsonNode pendingResult = postWebhook(body, token);
        JsonNode result = pendingResult.path("results").get(0);
        assertThat(result.path("status").asText()).isEqualTo("PENDING_CONFIRMATION");
        String confirmationToken = result.path("confirmationToken").asText();
        assertThat(confirmationToken).isNotBlank();

        mockMvc.perform(get("/api/confirmations/" + confirmationToken)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.proposedAmount").value(500.00))
                .andExpect(jsonPath("$.transcript").value("Ramesh Kumar ko 500 diye, diesel 1200 ka bill"));

        String confirmBody = objectMapper.writeValueAsString(objectMapper.createObjectNode()
                .put("contactId", contactId)
                .put("amount", 500)
                .put("direction", "DEBIT")
                .put("category", "fuel")
                .put("note", "Confirmed by integration test"));

        MvcResult confirmResult = mockMvc.perform(post("/api/confirmations/" + confirmationToken + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(confirmBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.ledgerEntry.amount").value(500.00))
                .andExpect(jsonPath("$.ledgerEntry.direction").value("DEBIT"))
                .andReturn();

        JsonNode confirmed = objectMapper.readTree(confirmResult.getResponse().getContentAsString());
        long entryId = confirmed.path("ledgerEntry").path("id").asLong();

        // A confirmation cannot be confirmed twice.
        mockMvc.perform(post("/api/confirmations/" + confirmationToken + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(confirmBody))
                .andExpect(status().isConflict());

        MvcResult reverseResult = mockMvc.perform(post("/api/ledger/" + entryId + "/reverse")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Demo reversal\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalEntry.status").value("REVERSED"))
                .andExpect(jsonPath("$.compensatingEntry.entryType").value("REVERSAL"))
                .andExpect(jsonPath("$.compensatingEntry.direction").value("CREDIT"))
                .andExpect(jsonPath("$.compensatingEntry.reversesEntryId").value(entryId))
                .andExpect(jsonPath("$.currentBalance").value(0.00))
                .andReturn();

        JsonNode reversal = objectMapper.readTree(reverseResult.getResponse().getContentAsString());
        long reversalId = reversal.path("compensatingEntry").path("id").asLong();

        JsonNode ledger = getJson("/api/contacts/" + contactId + "/ledger", token);
        JsonNode originalView = findByField(ledger.path("entries"), "id", entryId);
        JsonNode reversalView = findByField(ledger.path("entries"), "id", reversalId);
        assertThat(originalView.path("status").asText()).isEqualTo("REVERSED");
        assertThat(reversalView.path("entryType").asText()).isEqualTo("REVERSAL");

        JsonNode events = getJson("/api/audit/events?entityType=LEDGER_ENTRY", token);
        assertThat(hasAction(events, "LEDGER_REVERSED")).isTrue();
        assertThat(hasAction(events, "LEDGER_REVERSAL_POSTED")).isTrue();
    }

    @Test
    void audioFixtureIsTranscribedAndPostedToTheRightContact() throws Exception {
        String token = login();
        String messageId = "audio-" + UUID.randomUUID();
        String body = objectMapper.writeValueAsString(objectMapper.createObjectNode()
                .put("messageId", messageId)
                .put("from", "+919812345678")
                .put("senderName", "Sunita Devi")
                .put("type", "audio")
                .put("timestamp", "2026-12-03T09:30:00Z")
                .set("audio", objectMapper.createObjectNode()
                        .put("id", "media-" + messageId)
                        .put("transcript", "Sunita Devi ne 750 diye")));

        JsonNode response = postWebhook(body, token);
        JsonNode result = response.path("results").get(0);
        assertThat(result.path("status").asText()).isEqualTo("POSTED");
        assertThat(result.path("ledgerEntryId").asLong()).isPositive();

        JsonNode audit = getJson("/api/audit/messages/" + result.path("inboundMessageId").asLong(), token);
        assertThat(audit.path("messageType").asText()).isEqualTo("AUDIO");
        assertThat(audit.path("transcript").asText()).isEqualTo("Sunita Devi ne 750 diye");
        assertThat(audit.path("transcriptEngine").asText()).isEqualTo("fixture-whisper");
        assertThat(audit.path("ledgerEntries").get(0).path("direction").asText()).isEqualTo("CREDIT");
        assertThat(audit.path("ledgerEntries").get(0).path("amount").decimalValue())
                .isEqualByComparingTo("750.00");
    }

    @Test
    void nonAllowlistedSenderIsRejectedWithoutWritingToTheLedger() throws Exception {
        String token = login();
        long before = getJson("/api/ledger", token).size();
        String messageId = "denied-" + UUID.randomUUID();
        String body = fixtureText(messageId, "+15550001111", "Ramesh Kumar ko 900 diye");

        mockMvc.perform(post("/api/webhooks/whatsapp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.results[0].status").value("DENIED"));

        long after = getJson("/api/ledger", token).size();
        assertThat(after).isEqualTo(before);
    }

    private JsonNode postWebhook(String body, String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/webhooks/whatsapp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode getJson(String path, String token) throws Exception {
        MvcResult result = mockMvc.perform(get(path).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private long contactId(String token, String name) throws Exception {
        JsonNode contacts = getJson("/api/contacts", token);
        for (JsonNode contact : contacts) {
            if (name.equals(contact.path("name").asText())) {
                return contact.path("id").asLong();
            }
        }
        throw new IllegalStateException("Contact not found: " + name);
    }

    private JsonNode findByField(JsonNode array, String field, long value) {
        for (JsonNode node : array) {
            if (node.path(field).asLong() == value) {
                return node;
            }
        }
        throw new IllegalStateException("No element with " + field + "=" + value);
    }

    private boolean hasAction(JsonNode events, String action) {
        for (JsonNode event : events) {
            if (action.equals(event.path("action").asText())) {
                return true;
            }
        }
        return false;
    }

    private String fixtureText(String messageId, String sender, String text) throws Exception {
        return objectMapper.writeValueAsString(objectMapper.createObjectNode()
                .put("messageId", messageId)
                .put("from", sender)
                .put("senderName", "Fixture Sender")
                .put("type", "text")
                .put("text", text)
                .put("timestamp", "2026-12-03T09:30:00Z"));
    }

    private String login() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"owner\",\"password\":\"munimai123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("token").asText();
    }
}
