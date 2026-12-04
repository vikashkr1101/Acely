package com.preppal.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Prose written by a model is cleaned of long dashes before anyone reads it, and the JSON it arrives in is never broken. */
class PlainTextTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void longDashBecomesAComma() {
        assertEquals("Explain indexing, the part you would debug.", LlmClient.plain("Explain indexing — the part you would debug."));
        assertEquals("fast, but costly", LlmClient.plain("fast—but costly"));
        assertEquals("keys, expiry, eviction", LlmClient.plain("keys – expiry – eviction —"));
    }

    @Test
    void rangesMinusSignsAndCompoundWordsKeepAHyphen() {
        assertEquals("0-1 years", LlmClient.plain("0–1 years"));
        assertEquals("a final-year student", LlmClient.plain("a final‑year student"));
        assertEquals("a result of -5", LlmClient.plain("a result of –5"));
        assertEquals("x - 3", LlmClient.plain("x – 3"));
    }

    @Test
    void theJsonStillParsesAndItsProseHoldsNoLongDash() throws Exception {
        String raw = "Here you go:\n{\"questions\":[{\"text\":\"Your resume mentions Redis — how did you use it?\",\"covers\":\"keys – expiry – eviction —\"}],\"askThem\":[\"What is the team like — and how big?\"]}";
        String json = LlmClient.extractJson(raw);
        assertFalse(json.contains("—") || json.contains("–"));
        JsonNode root = MAPPER.readTree(json);
        assertEquals("Your resume mentions Redis, how did you use it?", root.path("questions").get(0).path("text").asText());
        assertEquals("keys, expiry, eviction", root.path("questions").get(0).path("covers").asText());
        assertEquals("What is the team like, and how big?", root.path("askThem").get(0).asText());
    }

    /** The case a raw find-and-replace got wrong: a backslash followed by "u2014" is ordinary text, not a dash. */
    @Test
    void aLiteralBackslashBeforeU2014IsLeftAloneAndTheJsonStaysValid() throws Exception {
        String raw = "{\"text\":\"print \\\\u2014 here\"}";          // JSON text: print \\u2014 here
        assertEquals("print \\u2014 here", MAPPER.readTree(raw).path("text").asText());
        String json = LlmClient.extractJson(raw);
        assertEquals("print \\u2014 here", MAPPER.readTree(json).path("text").asText());
    }

    @Test
    void anEscapedDashIsStillCleaned() throws Exception {
        String json = LlmClient.extractJson("{\"text\":\"good \\u2014 clear\"}");   // JSON escape for the real character
        assertEquals("good, clear", MAPPER.readTree(json).path("text").asText());
    }

    @Test
    void aQuoteOfTheCandidatesOwnWordsIsNeverEdited() throws Exception {
        String raw = "{\"dimensions\":[{\"key\":\"clarity\",\"score\":70,\"evidence\":\"I used JPA — with lazy fetch\"}],\"feedback\":\"Clear — well done\"}";
        JsonNode root = MAPPER.readTree(LlmClient.extractJson(raw));
        assertEquals("I used JPA — with lazy fetch", root.path("dimensions").get(0).path("evidence").asText());
        assertEquals("Clear, well done", root.path("feedback").asText());
        assertEquals(70, root.path("dimensions").get(0).path("score").asInt());
    }

    @Test
    void somethingThatIsNotJsonIsHandedBackUntouched() {
        assertEquals("{not json — at all", LlmClient.extractJson("{not json — at all"));
    }
}
