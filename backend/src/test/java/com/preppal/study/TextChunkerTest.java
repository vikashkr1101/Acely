package com.preppal.study;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextChunkerTest {
    private static final String PASSAGE =
            ("normalization reduces redundancy and prevents anomalies through functional dependencies.\n").repeat(20);

    @Test
    void firstChunkNamedForHeadingIsNotAContinuation() {
        var chunks = TextChunker.usefulChunks("# Introduction\nA short overview.\n# 1. Normalization\n"
                + PASSAGE.repeat(3));

        assertEquals("Introduction", chunks.get(0).heading());
        assertEquals("1. Normalization", chunks.get(1).heading());
        assertEquals("1. Normalization (cont.)", chunks.get(2).heading());
    }

    @Test
    void firstUsefulChunkIsNotAContinuationAfterFiltering() {
        var chunks = TextChunker.usefulChunks("# 1. Normalization\n" + "1234567890.\n".repeat(150)
                + PASSAGE.repeat(3));

        assertEquals(1, chunks.get(0).ordinal());
        assertEquals("1. Normalization", chunks.get(0).heading());
        assertEquals("1. Normalization (cont.)", chunks.get(1).heading());
    }
}
