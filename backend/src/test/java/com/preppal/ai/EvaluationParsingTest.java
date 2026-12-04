package com.preppal.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** An incomplete AI evaluation must be rejected, never turned into a score. */
class EvaluationParsingTest {

    private static final ObjectMapper M = new ObjectMapper();
    private static final String RUBRIC = """
            [{"key":"correctness","label":"Correctness","weight":0.4},
             {"key":"depth","label":"Depth","weight":0.2},
             {"key":"tradeoffs","label":"Trade-offs","weight":0.2},
             {"key":"communication","label":"Communication","weight":0.2}]""";

    private static JsonNode json(String s) throws Exception {
        return M.readTree(s);
    }

    @Test
    void emptyEvaluationIsRejected() {
        assertThrows(IllegalStateException.class, () -> LlmClient.readScores(json("{}"), json(RUBRIC)));
    }

    @Test
    void oneDimensionAloneIsRejected() {
        assertThrows(IllegalStateException.class, () -> LlmClient.readScores(
                json("{\"dimensions\":[{\"key\":\"communication\",\"score\":95}]}"), json(RUBRIC)));
    }

    @Test
    void dimensionWithoutANumberIsRejected() {
        assertThrows(IllegalStateException.class, () -> LlmClient.readScores(json("""
                {"dimensions":[{"key":"correctness","score":"high"},{"key":"depth","score":50},
                 {"key":"tradeoffs","score":50},{"key":"communication","score":50}]}"""), json(RUBRIC)));
    }

    @Test
    void completeEvaluationIsReadWhateverTheKeyCasingOrLabel() throws Exception {
        Map<String, Integer> scores = LlmClient.readScores(json("""
                {"dimensions":[{"key":"Correctness","score":30},{"key":"DEPTH","score":"45/100"},
                 {"key":"Trade-offs","score":50.4},{"key":"communication","score":130}]}"""), json(RUBRIC));
        assertEquals(Map.of("correctness", 30, "depth", 45, "tradeoffs", 50, "communication", 100), scores);
    }

    @Test
    void repeatingTheQuestionIsNotAnAnswer() {
        String q = "What is a foreign key and how does it maintain referential integrity?";
        assertTrue(LlmClient.repeatsQuestion(q, q));
        assertTrue(LlmClient.repeatsQuestion(q, "um what is a foreign key and how does it maintain referential integrity"));
        assertFalse(LlmClient.repeatsQuestion(q, "It links tables."));
        assertFalse(LlmClient.repeatsQuestion(q, "Yes it maintains referential integrity"));
        assertFalse(LlmClient.repeatsQuestion(q, "What is a foreign key and how does it maintain referential integrity? "
                + "It is a column that points at the primary key of another table, so the database rejects an order "
                + "for a customer that does not exist."));
    }
}
