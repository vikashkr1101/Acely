package com.preppal.resume;

import com.preppal.ai.AiService;
import com.preppal.ai.GeneratedQuestion;
import com.preppal.ai.ResumeReading;
import com.preppal.common.InvalidInputException;
import com.preppal.grounding.GroundingService;
import com.preppal.ingest.TextCleaner;
import com.preppal.interview.InterviewService;
import com.preppal.interview.InterviewType;
import com.preppal.interview.Question;
import com.preppal.interview.QuestionRepository;
import com.preppal.interview.SessionPlan;
import com.preppal.interview.dto.InterviewDto;
import com.preppal.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Resume Defense. A resume is read into the CLAIMS an interviewer would test; every answer about a
 * claim then moves it between Untested → At risk / Shaky / Defended. The user sees their own resume
 * as a map of what they can and can't yet back up.
 *
 * No retrieval here on purpose: a resume is 1–2 pages and is read whole. (Search belongs to Study,
 * where the material is too long to send with every call.)
 */
@Service
@RequiredArgsConstructor
public class ResumeService {

    /** Below this it isn't a resume — usually a scan or a failed extraction. */
    private static final int MIN_CHARS = 150;   // keep in step with MIN_PASTE in the Resume page
    /** Above this it isn't a resume either (≈6 dense pages). */
    private static final int MAX_CHARS = 20_000;
    /** What we send the model when reading it (matches the prompt cap used for generation). */
    private static final int READ_CHARS = 9_000;

    private static final int DEFAULT_CLAIMS_PER_SESSION = 5;
    private static final int MAX_CLAIMS_PER_SESSION = 6;
    /** Drilling ONE claim: what → why/how → trade-off. */
    private static final int QUESTIONS_FOR_ONE_CLAIM = 3;

    private static final List<String> KIND_ORDER = List.of("PROJECT", "SKILL", "EXPERIENCE", "ACHIEVEMENT");

    private final ResumeRepository resumes;
    private final ResumeClaimRepository claims;
    private final QuestionRepository questions;
    private final AiService ai;
    private final GroundingService grounding;
    private final InterviewService interviews;
    private final TransactionTemplate tx;

    // ── Upload / replace ────────────────────────────────────────────────────
    public ResumeDto save(User user, String fileName, String rawText, boolean pasted) {
        String text = TextCleaner.redactContactDetails(TextCleaner.normalize(rawText));
        if (text.length() < MIN_CHARS) {
            // A short paste is simply short; only a file can be a scan we couldn't read.
            throw new InvalidInputException(pasted
                    ? "That's too short for us to ask about. Add your education, projects and skills, then try again."
                    : "We could only read a few words from that. If it's a scanned PDF, "
                    + "upload a text-based one or paste the text instead.");
        }
        if (text.length() > MAX_CHARS) {
            throw new InvalidInputException("That's much longer than a resume. Upload just your CV (up to about 6 pages).");
        }
        // Read it BEFORE opening a transaction (no DB connection held across the AI call). If the model
        // says it isn't a resume this throws and nothing is saved.
        ResumeReading reading = ai.readResume(user.getId(), promptSafe(text));
        // Replacing a resume we already understand with one we couldn't read would throw away the user's
        // lines and all their progress for nothing. Keep what they have and let them try again.
        if (!reading.mapped() && Boolean.TRUE.equals(tx.execute(status ->
                resumes.existsById(user.getId()) && !claims.findByUserIdOrderByOrdinalAsc(user.getId()).isEmpty()))) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "We couldn't read the new resume right now, so your current one is unchanged. Please try again in a few minutes.");
        }

        tx.executeWithoutResult(status -> {
            Resume r = resumes.findById(user.getId()).orElseGet(() -> new Resume(user.getId()));
            r.setFileName(clip(fileName, 160));
            r.setContent(text);
            r.setUpdatedAt(Instant.now());
            // A new resume means new claims — even if the read failed, the old map no longer describes it.
            r.setHeadlineRole(clip(reading.role(), 160));
            resumes.save(r);
            replaceClaims(user.getId(), reading);
        });
        return get(user);
    }

    /** Re-run the claim reading on the stored resume (used when it was saved while AI was unavailable). */
    public ResumeDto remap(User user) {
        Resume r = resumes.findById(user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Upload your resume first."));
        ResumeReading reading = ai.readResume(user.getId(), promptSafe(r.getContent()));
        if (!reading.mapped()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Resume analysis is temporarily unavailable. Try again in a few minutes.");
        }
        tx.executeWithoutResult(status -> {
            r.setHeadlineRole(clip(reading.role(), 160));
            resumes.save(r);
            replaceClaims(user.getId(), reading);
        });
        return get(user);
    }

    private void replaceClaims(UUID userId, ResumeReading reading) {
        claims.deleteAllForUser(userId);
        int ordinal = 1;
        for (ResumeReading.Claim c : reading.claims()) {
            claims.save(new ResumeClaim(userId, ordinal++, c.kind(), clip(c.label(), 160), c.detail()));
        }
    }

    @Transactional
    public void delete(User user) {
        claims.deleteAllForUser(user.getId());
        resumes.deleteById(user.getId());
    }

    // ── The map ─────────────────────────────────────────────────────────────
    @Transactional(readOnly = true)
    public ResumeDto get(User user) {
        Resume r = resumes.findById(user.getId()).orElse(null);
        if (r == null) return ResumeDto.none();

        Map<UUID, Question> latest = latestByClaim(user.getId());
        List<ResumeDto.Claim> out = new ArrayList<>();
        int defended = 0, shaky = 0, atRisk = 0, untested = 0;
        List<ResumeClaim> all = claims.findByUserIdOrderByOrdinalAsc(user.getId());
        for (ResumeClaim c : all) {
            Question q = latest.get(c.getId());
            String status = statusFor(q == null ? null : q.getScore());
            if (!c.isHidden()) {   // a hidden highlight isn't part of the picture
                switch (status) {
                    case "DEFENDED" -> defended++;
                    case "SHAKY" -> shaky++;
                    case "AT_RISK" -> atRisk++;
                    default -> untested++;
                }
            }
            out.add(new ResumeDto.Claim(c.getId(), c.getKind(), c.getLabel(), c.getDetail(), status,
                    q == null ? null : q.getScore(),
                    q == null ? null : q.getSession().getCreatedAt(),
                    q == null ? null : q.getSession().getId(), c.isHidden()));
        }
        // Exactly what "Start a resume round" would pick right now, so the screen can say why.
        List<UUID> next = mostInNeed(user.getId(), all.stream().filter(c -> !c.isHidden()).toList(),
                DEFAULT_CLAIMS_PER_SESSION).stream().map(ResumeClaim::getId).toList();
        return new ResumeDto(true, r.getFileName(), r.getHeadlineRole(), r.getUpdatedAt(), !out.isEmpty(),
                defended, shaky, atRisk, untested, out, next);
    }

    /** Hide a highlight (never asked about) or show it again. */
    @Transactional
    public ResumeDto setHidden(User user, UUID claimId, boolean hidden) {
        ResumeClaim c = claims.findById(claimId).filter(x -> x.getUserId().equals(user.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "That resume line no longer exists."));
        c.setHidden(hidden);
        claims.save(c);
        return get(user);
    }

    /** claim id → the most recent scored question about it (the query returns oldest first, so the last write wins). */
    private Map<UUID, Question> latestByClaim(UUID userId) {
        Map<UUID, Question> latest = new HashMap<>();
        for (Question q : questions.scoredClaimQuestions(userId)) latest.put(q.getClaimId(), q);
        return latest;
    }

    /** The app-wide score bands (green ≥70 · amber 40–69 · red <40), named for a resume line. */
    static String statusFor(Integer score) {
        if (score == null) return "UNTESTED";
        if (score >= 70) return "DEFENDED";
        if (score >= 40) return "SHAKY";
        return "AT_RISK";
    }

    // ── Start a defense session ─────────────────────────────────────────────
    /**
     * @param claimId drill this one claim (3 escalating questions); null = a mixed round across the
     *                claims that most need it (untested first, then the weakest)
     * @param count   how many claims a mixed round covers (one question each)
     * @param readyMadeOk the user was told the AI is busy and chose ready-made questions about these lines
     */
    public InterviewDto defend(User user, UUID claimId, Integer count, boolean readyMadeOk) {
        GroundingService.ResumePack pack = grounding.resumePack(user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Upload your resume first."));
        if (pack.claims().isEmpty()) {
            boolean allHidden = !claims.findByUserIdOrderByOrdinalAsc(user.getId()).isEmpty();
            throw new ResponseStatusException(HttpStatus.CONFLICT, allHidden
                    ? "Every highlight is hidden. Show at least one to start a round."
                    : "Select “Map my resume” before starting a round.");
        }
        interviews.assertQuota(user);   // before spending an AI call

        List<ResumeClaim> targets;
        int perClaim;
        if (claimId != null) {
            ResumeClaim one = pack.claims().stream().filter(c -> c.getId().equals(claimId)).findFirst()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "That resume line no longer exists."));
            targets = List.of(one);
            perClaim = QUESTIONS_FOR_ONE_CLAIM;
        } else {
            int n = Math.max(1, Math.min(count == null ? DEFAULT_CLAIMS_PER_SESSION : count, MAX_CLAIMS_PER_SESSION));
            targets = mostInNeed(user.getId(), pack.claims(), n);
            perClaim = 1;
        }

        // Number each target by its position in the pack, so the model's "claim": n maps straight back.
        Map<Integer, ResumeClaim> byNumber = new LinkedHashMap<>();
        StringBuilder targetLines = new StringBuilder();
        for (ResumeClaim c : targets) {
            int number = pack.claims().indexOf(c) + 1;
            byNumber.put(number, c);
            targetLines.append(number).append(". [").append(c.getKind()).append("] ")
                    .append(TextCleaner.defuseTags(c.line())).append('\n');
        }

        String role = pack.headlineRole() == null || pack.headlineRole().isBlank() ? "Software Developer" : pack.headlineRole();
        var level = interviews.recentLevel(user.getId());
        final int per = perClaim;
        List<GeneratedQuestion> generated = ai.generateDefense(user.getId(), role, level, pack.block(),
                targetLines.toString(), per, readyMadeOk ? () -> offlineQuestions(byNumber, per) : null);

        // Keep only questions that point at a real target, in target order, at most `per` each.
        List<SessionPlan.Item> items = new ArrayList<>();
        for (var e : byNumber.entrySet()) {
            ResumeClaim c = e.getValue();
            generated.stream().filter(g -> e.getKey().equals(g.ref())).limit(per)
                    .forEach(g -> items.add(new SessionPlan.Item(g.text(),
                            c.isSkill() ? InterviewType.TECHNICAL : InterviewType.PROJECT, c.getId(), null)));
        }
        if (items.isEmpty()) {   // the model answered but tagged nothing usable
            if (!readyMadeOk) throw new com.preppal.ai.AiBusyException();   // ready-made only if they chose it
            for (GeneratedQuestion g : offlineQuestions(byNumber, per)) {
                ResumeClaim c = byNumber.get(g.ref());
                items.add(new SessionPlan.Item(g.text(),
                        c.isSkill() ? InterviewType.TECHNICAL : InterviewType.PROJECT, c.getId(), null));
            }
        }
        // type = null: each question carries its own rubric (a skill is judged on correctness, a project
        // on ownership), and the report shows the two as separate bars.
        return interviews.createPlanned(user, new SessionPlan(role, null, level, "RESUME", null, items));
    }

    /**
     * The n claims that most need a question: never-tested first, then the lowest scores. Within the
     * same standing we alternate kinds (first project, first skill, first job, …) so a round isn't
     * five questions about the same thing.
     */
    private List<ResumeClaim> mostInNeed(UUID userId, List<ResumeClaim> all, int n) {
        Map<UUID, Question> latest = latestByClaim(userId);
        Map<String, Integer> seenOfKind = new HashMap<>();
        Map<UUID, Integer> rankInKind = new HashMap<>();
        for (ResumeClaim c : all) rankInKind.put(c.getId(), seenOfKind.merge(c.getKind(), 1, Integer::sum));

        return all.stream().sorted(Comparator
                        .comparingInt((ResumeClaim c) -> need(latest.get(c.getId())))
                        .thenComparingInt(c -> latest.get(c.getId()) == null ? 0 : latest.get(c.getId()).getScore())
                        .thenComparingInt(c -> rankInKind.get(c.getId()))
                        .thenComparingInt(c -> Math.max(0, KIND_ORDER.indexOf(c.getKind())))
                        .thenComparingInt(ResumeClaim::getOrdinal))
                .limit(n).toList();
    }

    private static int need(Question latest) {
        return switch (statusFor(latest == null ? null : latest.getScore())) {
            case "UNTESTED" -> 0;
            case "AT_RISK" -> 1;
            case "SHAKY" -> 2;
            default -> 3;
        };
    }

    /** Deterministic questions for when every AI provider is down — a drill can always start. */
    private static List<GeneratedQuestion> offlineQuestions(Map<Integer, ResumeClaim> byNumber, int perClaim) {
        List<GeneratedQuestion> out = new ArrayList<>();
        for (var e : byNumber.entrySet()) {
            List<String> templates = com.preppal.ai.StaticQuestionBank.forResumeLine(
                    new com.preppal.ai.StaticQuestionBank.ResumeLine(e.getValue().getLabel(), e.getValue().isSkill()));
            for (int i = 0; i < Math.min(perClaim, templates.size()); i++) {
                out.add(new GeneratedQuestion(templates.get(i), null, e.getKey()));
            }
        }
        return out;
    }

    private static String promptSafe(String text) {
        return TextCleaner.defuseTags(text.length() > READ_CHARS ? text.substring(0, READ_CHARS) : text);
    }

    private static String clip(String s, int max) {
        if (s == null) return null;
        String t = s.strip();
        return t.length() <= max ? t : t.substring(0, max);
    }
}
