package com.preppal.interview.dto;

/**
 * What a question is grounded in, shown to the user next to it.
 * kind: NOTES (a passage of their notes) or RESUME (the resume line being tested).
 */
public record SourceDto(String kind, String label, String excerpt) {
}
