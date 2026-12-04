package com.preppal.resume;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The Resume tab: the user's resume as a map of claims, each with where it currently stands.
 * {@code present=false} means nothing is uploaded yet (everything else is empty).
 */
public record ResumeDto(
        boolean present,
        String fileName,
        String role,
        Instant updatedAt,
        boolean mapped,          // false = uploaded, but the AI couldn't read it into claims yet (retry)
        int defended,
        int shaky,
        int atRisk,
        int untested,
        List<Claim> claims,
        List<UUID> nextRound) {  // the highlights "Start a resume round" would ask about now, in order

    /**
     * status: UNTESTED (never asked) · DEFENDED (≥70) · SHAKY (40–69) · AT_RISK (&lt;40) — from the most
     * recent scored answer about this claim. Same bands as every score colour in the app.
     */
    public record Claim(UUID id, String kind, String label, String detail,
                        String status, Integer score, Instant testedAt, UUID sessionId,
                        boolean hidden) {   // hidden = the user asked not to be questioned on it
    }

    public static ResumeDto none() {
        return new ResumeDto(false, null, null, null, false, 0, 0, 0, 0, List.of(), List.of());
    }
}
