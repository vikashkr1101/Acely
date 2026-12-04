package com.preppal.ai;

import java.util.List;

/**
 * What the model read out of a resume: the role it targets and the claims an interviewer would test.
 * {@code mapped} is false when no provider could read it (the resume is still saved and usable as
 * context — the user can re-run the mapping later).
 */
public record ResumeReading(String role, List<Claim> claims, boolean mapped) {

    /** kind: PROJECT | SKILL | EXPERIENCE | ACHIEVEMENT. */
    public record Claim(String kind, String label, String detail) {
    }

    public static ResumeReading unavailable() {
        return new ResumeReading(null, List.of(), false);
    }
}
