package com.preppal.interview;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.preppal.ai.AiService;
import com.preppal.ai.AnswerScore;
import com.preppal.ai.GeneratedQuestion;
import com.preppal.ai.Rubric;
import com.preppal.ai.RubricService;
import com.preppal.ai.SessionAnalysis;
import com.preppal.grounding.GroundingService;
import com.preppal.interview.dto.*;
import com.preppal.metric.MetricPhase;
import com.preppal.metric.SessionMetric;
import com.preppal.metric.SessionMetricRepository;
import com.preppal.user.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class InterviewService {

    private final InterviewSessionRepository sessions;
    private final QuestionRepository questions;
    private final SessionMetricRepository metrics;
    private final AiService ai;
    private final RubricService rubrics;
    private final AnswerAttemptRepository attempts;
    private final ReadinessService readinessService;
    private final com.preppal.user.UserRepository users;
    private final GroundingService grounding;
    private final com.preppal.ai.StaticQuestionBank bank;
    private final com.preppal.plan.InterviewPlanRepository plans;
    private final org.springframework.transaction.support.TransactionTemplate tx;

    @Value("${preppal.free.monthly-mocks}")
    private int freeMonthlyMocks;

    /** Max adaptive follow-ups generated per mock (0 disables). */
    @Value("${preppal.interview.followups-per-session:2}")
    private int followupsPerSession;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** If scoring an answer took longer than this, skip the optional follow-up question. */
    private static final long FOLLOW_UP_BUDGET_MS = 45_000;

    /** Fixed checkpoint length (~2 per section) so every checkpoint is a comparable measurement. */
    private static final int CHECKPOINT_QUESTIONS = 8;

    /** Project mocks open by having the candidate pick and describe a real project; follow-ups drill in. */
    private static final String PROJECT_OPENER =
            "To start, walk me through a project you've built or contributed to: what it does, "
            + "your specific role, and the main technologies you used.";

    /** A full mixed interview opens like the real thing — a gentle "tell me about yourself" warm-up. */
    private static final String TMAY_OPENER =
            "To start, tell me a bit about yourself: your background, what you've worked on, "
            + "and what you're looking for in this role.";

    // ── Create a mock: enforce quota, generate questions, persist ───────────
    @Transactional
    public InterviewDto create(User user, CreateInterviewRequest req) {
        enforceQuota(user);

        // Checkpoint = a STANDARDIZED mixed measurement (fixed Hard, single-shot, fixed length).
        // Mock Interview = a MIXED session spanning sections. Practice = a single focused section.
        boolean checkpoint = req.isCheckpoint();
        boolean mixed = checkpoint || req.scoringModeOrDefault() == ScoringMode.INTERVIEW;
        int count = checkpoint ? CHECKPOINT_QUESTIONS : req.countOrDefault();

        InterviewSession session = new InterviewSession(
                user.getId(), req.role().trim(), req.jd(), req.modeOrDefault());
        session.setInterviewType(mixed ? null : req.typeOrDefault());
        session.setExperienceLevel(req.levelOrDefault());
        session.setScoringMode(checkpoint ? ScoringMode.INTERVIEW : req.scoringModeOrDefault());
        session.setDifficulty(checkpoint ? Difficulty.HARD : req.difficultyOrDefault());
        session.setCheckpoint(checkpoint);
        session.setPromptVersion("eval-v1");

        // Checkpoints are STANDARDIZED to the user's benchmark TRACK (+ stack). Capture it the first time
        // (or when they deliberately change it), persist to the profile, and stamp it on THIS session.
        String trackHint = null;
        if (checkpoint) {
            if (req.track() != null && (req.track() != user.getPrimaryTrack()
                    || !java.util.Objects.equals(req.stack(), user.getPrimaryStack()))) {
                user.setPrimaryTrack(req.track());
                user.setPrimaryStack(req.stack());
                users.save(user);
            }
            InterviewTrack track = InterviewTrack.orGeneral(user.getPrimaryTrack());
            session.setTrack(track);
            session.setStack(user.getPrimaryStack());
            trackHint = "This is a STANDARDIZED " + track.label() + " benchmark. Focus the TECHNICAL and"
                    + " PROJECT questions specifically on " + track.focus()
                    + (session.getStack() != null && !session.getStack().isBlank()
                        ? ", using the candidate's stack: " + session.getStack() : "")
                    + ". Keep HR and BEHAVIORAL questions general (not track-specific).";
        }

        // Personalize generation: a checkpoint uses its standardized trackHint; a Practice/Mock Interview
        // uses the candidate's saved stack. Company type (product/service/startup) flavours all of them.
        String companyGuidance = CompanyType.orGeneral(req.companyType()).guidance();
        String genHint;
        if (checkpoint) {
            genHint = trackHint + (companyGuidance.isBlank() ? "" : " " + companyGuidance);
        } else {
            // Precedence JD > stack > general: the client sends a stack ONLY in "My stack" mode (and a JD
            // only in "From a JD" mode), so simply honouring whatever's present gives the right behaviour.
            // This is a per-session stack (not the profile benchmark) — stamp it on the session, not the user.
            StringBuilder h = new StringBuilder();
            String stack = req.stack();
            if (stack != null && !stack.isBlank()) {
                session.setStack(stack.trim());
                h.append("The candidate is preparing with the ").append(stack.trim())
                 .append(" stack, where it fits the section, tailor the TECHNICAL and PROJECT questions to it. ");
            }
            if (!companyGuidance.isBlank()) h.append(companyGuidance);
            genHint = h.length() == 0 ? null : h.toString().trim();
        }

        // "Use my resume": the interviewer is holding the candidate's resume, so project / technical
        // questions name what it actually says. Never for a Readiness Check — that stays standardized.
        GroundingService.ResumePack resume = req.wantsResume()
                ? grounding.resumePack(user.getId()).orElse(null) : null;
        String resumeBlock = resume == null ? null : resume.block();

        sessions.save(session); // assign id + createdAt before generating

        // If every AI provider fails: with the user's go-ahead, ready-made questions (about their own
        // resume lines when they asked for that); without it, AiBusyException rolls this whole session back.
        List<com.preppal.ai.StaticQuestionBank.ResumeLine> lines = resume == null ? List.of()
                : resume.claims().stream()
                        .map(c -> new com.preppal.ai.StaticQuestionBank.ResumeLine(c.getLabel(), c.isSkill())).toList();
        java.util.function.Supplier<List<GeneratedQuestion>> readyMade = !req.acceptsReadyMade() ? null
                : () -> bank.standard(mixed, session.getInterviewType(), count, lines);

        List<GeneratedQuestion> generated = mixed
                ? ai.generateMixed(user.getId(), session.getId(), session.getRole(), session.getJd(),
                        count, session.getExperienceLevel(), session.getDifficulty(), genHint, resumeBlock, readyMade)
                : ai.generateQuestions(user.getId(), session.getId(), session.getRole(), session.getJd(),
                        count, session.getInterviewType(), session.getExperienceLevel(), session.getDifficulty(),
                        genHint, resumeBlock, readyMade);

        int ordinal = 1;
        for (GeneratedQuestion g : generated) {
            Question q = new Question(ordinal++, g.text());
            // Mixed: each question carries its own section. Single-type: the session's type.
            q.setQuestionType(g.type() != null ? g.type() : session.getInterviewType());
            // A question that tests one resume line is linked to it: scored against that line, and
            // its result updates the Resume Defense map.
            if (resume != null && resume.claim(g.ref()) != null) q.setClaimId(resume.claim(g.ref()).getId());
            session.addQuestion(q);
        }
        // Single-type Project mocks open with the generic "walk me through a project" question — unless
        // we have the resume, where the questions already name the candidate's real projects.
        if (!mixed && resume == null && session.getInterviewType() == InterviewType.PROJECT
                && !session.getQuestions().isEmpty()) {
            session.getQuestions().get(0).setQuestionText(PROJECT_OPENER);
        }
        // A full mixed interview (Mock Interview / Readiness Check) opens with a gentle intro warm-up.
        if (mixed && !session.getQuestions().isEmpty()) {
            Question opener = session.getQuestions().get(0);
            opener.setQuestionText(TMAY_OPENER);
            opener.setQuestionType(InterviewType.HR);
            opener.setClaimId(null);
        }
        sessions.save(session);
        return dto(session);
    }

    /**
     * Create a practice session from questions written elsewhere (Resume Defense, Study). It's an
     * ordinary PRACTICE session from here on — score-as-you-go, retries, follow-ups, report — and, like
     * all practice, never touches the readiness measurement.
     */
    @Transactional
    public InterviewDto createPlanned(User user, SessionPlan plan) {
        enforceQuota(user);
        return createPlanned(user, plan, null, null);
    }

    /**
     * One step of an Interview Tomorrow plan. The plan was charged when it was made, so its steps are
     * not: this does not check or use the monthly allowance.
     */
    @Transactional
    public InterviewDto createPlanStep(User user, SessionPlan plan, UUID planId, int step) {
        return createPlanned(user, plan, planId, step);
    }

    private InterviewDto createPlanned(User user, SessionPlan plan, UUID planId, Integer step) {
        InterviewSession session = new InterviewSession(user.getId(), plan.role(), null, InterviewMode.TEXT);
        session.setInterviewType(plan.type());
        session.setExperienceLevel(ExperienceLevel.orDefault(plan.level()));
        session.setScoringMode(ScoringMode.PRACTICE);
        session.setDifficulty(Difficulty.NORMAL);
        session.setCheckpoint(false);
        session.setPromptVersion("eval-v1-grounded");
        session.setOrigin(plan.origin());
        session.setDocumentId(plan.documentId());
        session.setPlanId(planId);
        session.setPlanStep(step);

        int ordinal = 1;
        for (SessionPlan.Item item : plan.items()) {
            Question q = new Question(ordinal++, item.text());
            q.setQuestionType(item.type() != null ? item.type() : plan.type());
            q.setClaimId(item.claimId());
            q.setSourceChunkId(item.chunkId());
            q.setMarks(item.marks());
            session.addQuestion(q);
        }
        sessions.save(session);
        return dto(session);
    }

    /** Fails with 402 unless the user has {@code cost} sessions left this month (an Interview Tomorrow plan costs more than one). */
    public void assertQuota(User user, int cost) {
        if ("PRO".equalsIgnoreCase(user.getPlan())) return;
        long left = freeMonthlyMocks - mocksThisMonth(user.getId());
        if (left < cost) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, left <= 0
                    ? "You've used all " + freeMonthlyMocks + " free sessions this month: they reset next month. 💜"
                    : "This uses " + cost + " of your monthly sessions and you have " + left + " left. They reset next month. 💜");
        }
    }

    /** Fails with 402 if the user is out of free mocks — call BEFORE spending an AI call on generation. */
    public void assertQuota(User user) {
        enforceQuota(user);
    }

    /** The experience level the user last practised at (so Resume / Study sessions grade consistently). */
    @Transactional(readOnly = true)
    public ExperienceLevel recentLevel(UUID userId) {
        return sessions.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(InterviewSession::getExperienceLevel)
                .filter(java.util.Objects::nonNull)
                .findFirst().orElse(ExperienceLevel.FRESHER);
    }

    /** Session DTO including, per question, what it's grounded in (notes passage / resume line). */
    private InterviewDto dto(InterviewSession session) {
        return InterviewDto.from(session, grounding.sourcesFor(session.getQuestions()));
    }

    @Transactional(readOnly = true)
    public InterviewDto get(User user, UUID sessionId) {
        return dto(ownedSession(user, sessionId));
    }

    @Transactional(readOnly = true)
    public List<InterviewDto> list(User user) {
        return sessions.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream().map(InterviewDto::from).toList();
    }

    // ── Answer a question ───────────────────────────────────────────────────
    // Practice mode: score it now. Interview mode: just store it (scored at complete()).
    //
    // Two separate steps, each in its own transaction:
    //   1. score + store the answer — committed before anything else happens;
    //   2. the optional follow-up question.
    // A follow-up is a nice-to-have. Whatever goes wrong while making one (a provider stalls, a save
    // fails), the user must still get the answer they just gave, scored — so step 2 can only ever add
    // to step 1's result, never undo it.
    public AnswerFeedbackDto answer(User user, AnswerRequest req) {
        long startedAt = System.currentTimeMillis();
        Stored stored = tx.execute(status -> storeAnswer(user, req));
        // The providers are struggling (offline score, or scoring took very long): give the user their
        // result now instead of making them wait on one more AI call.
        if (!stored.followUpWorthTrying() || System.currentTimeMillis() - startedAt > FOLLOW_UP_BUDGET_MS) {
            return stored.feedback();
        }
        try {
            return tx.execute(status -> {
                Question q = ownedQuestion(user, req.questionId());
                AnswerFeedbackDto feedback = withFollowUp(user, q.getSession(), q, req.transcript(), stored.feedback());
                if (feedback.followUp() != null) rememberFeedback(q, feedback);
                return feedback;
            });
        } catch (RuntimeException e) {
            log.warn("Follow-up skipped for question {} — the scored answer is already saved", req.questionId(), e);
            return stored.feedback();
        }
    }

    private record Stored(AnswerFeedbackDto feedback, boolean followUpWorthTrying) {
    }

    /** Step 1 of {@link #answer}: store the answer and, in practice mode, score it. */
    private Stored storeAnswer(User user, AnswerRequest req) {
        // A question has one initial submission. Explicit practice retries use a separate endpoint.
        Question q = questions.lockOwned(req.questionId(), user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));
        if (q.getAnswerTranscript() != null) {
            if (q.getInitialFeedbackJson() == null || !req.transcript().equals(q.getAnswerTranscript())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "An answer is already saved. Reload the round to continue.");
            }
            try {
                return new Stored(MAPPER.readValue(q.getInitialFeedbackJson(), AnswerFeedbackDto.class), false);
            } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
                throw new IllegalStateException("Could not read saved answer feedback", ex);
            }
        }
        InterviewSession session = q.getSession();

        if (session.getScoringMode() == ScoringMode.INTERVIEW) {
            q.setAnswerTranscript(req.transcript());
            // NB: do NOT reset questionType here — it was set at creation (a mixed session's per-question
            // section would otherwise be wiped to null, breaking the per-section report + breakdown).
            questions.save(q);
            AnswerFeedbackDto feedback = AnswerFeedbackDto.pending(q.getId());
            rememberFeedback(q, feedback);
            return new Stored(feedback, true);
        }

        AnswerScore score = evaluateAndStore(user, session, q, req.transcript(),
                req.paceWpm(), req.fillerWords(), req.speechClarity());
        AnswerFeedbackDto feedback = AnswerFeedbackDto.from(q.getId(), score)
                .withSource(grounding.sourceFor(q)).withMarks(q);
        rememberFeedback(q, feedback);
        return new Stored(feedback, !score.estimated());
    }

    private void rememberFeedback(Question question, AnswerFeedbackDto feedback) {
        try {
            question.setInitialFeedbackJson(MAPPER.writeValueAsString(feedback));
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("Could not save answer feedback", ex);
        }
    }

    /** Attach one grounded follow-up (if warranted + under budget) to the feedback, inserting it after the answered question. */
    private AnswerFeedbackDto withFollowUp(User user, InterviewSession session, Question answered,
                                           String transcript, AnswerFeedbackDto base) {
        if (followupsPerSession <= 0) return base;
        if (session.isCheckpoint()) return base;                                 // checkpoints are fixed-length (comparable)
        if (answered.getFollowUpOf() != null) return base;                       // never follow up a follow-up
        if (answered.getMarks() != null) return base;                            // an exam paper is fixed: no extra questions
        if (session.getPlanId() != null) return base;                            // a plan step is a fixed, timed set of questions
        if (transcript == null || transcript.trim().length() < 25) return base;  // too thin to build on
        long existing = session.getQuestions().stream().filter(x -> x.getFollowUpOf() != null).count();
        if (existing >= followupsPerSession) return base;

        InterviewType fuType = answered.getQuestionType() != null ? answered.getQuestionType() : session.getInterviewType();
        String text = ai.followUp(user.getId(), session.getId(), session.getRole(),
                fuType, session.getExperienceLevel(), answered.getQuestionText(), transcript);
        if (text == null || text.isBlank()) return base;

        Question fu = insertFollowUp(session, answered, text.trim());
        return base.withFollowUp(QuestionDto.from(fu, grounding.sourceFor(fu)));
    }

    /** Insert a follow-up right after its parent, shifting later ordinals so the list stays linear. */
    private Question insertFollowUp(InterviewSession session, Question parent, String text) {
        int at = parent.getOrdinal();
        for (Question x : session.getQuestions()) {
            if (x.getOrdinal() > at) x.setOrdinal(x.getOrdinal() + 1);
        }
        Question fu = new Question(at + 1, text);
        // Inherit the PARENT's section (so a follow-up in a mixed interview keeps drilling that section).
        fu.setQuestionType(parent.getQuestionType() != null ? parent.getQuestionType() : session.getInterviewType());
        fu.setFollowUpOf(parent.getId());
        // …and what the parent was grounded in, so the follow-up is judged against the same notes / resume line.
        fu.setClaimId(parent.getClaimId());
        fu.setSourceChunkId(parent.getSourceChunkId());
        session.addQuestion(fu); // wires the session relationship + keeps the in-memory list consistent
        // Persist the question directly (and flush) so its generated id is populated before we build
        // the DTO the client answers against — a cascade save didn't reliably assign it.
        return questions.saveAndFlush(fu);
    }

    // ── Retry a question: re-answer, re-evaluate, keep the attempt history ──
    @Transactional
    public AnswerFeedbackDto retry(User user, AnswerRequest req) {
        Question q = ownedQuestion(user, req.questionId());
        if (q.getSession().isCheckpoint()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A readiness check is a single-shot measurement: it can't be retried. Take a fresh one anytime.");
        }
        AnswerScore score = evaluateAndStore(user, q.getSession(), q, req.transcript(),
                req.paceWpm(), req.fillerWords(), req.speechClarity());
        return AnswerFeedbackDto.from(q.getId(), score).withSource(grounding.sourceFor(q)).withMarks(q);
    }

    /**
     * "Retry scoring": score the answer that is already saved, when no provider could score it the first
     * time. Nothing is retyped, no new attempt is added and no session is used. Calling it twice, or on
     * an answer that is already scored, changes nothing. Works on a finished round too: the round's
     * overall score is recalculated, and its summary is rewritten once every answer has a real score.
     */
    @Transactional
    public AnswerFeedbackDto rescore(User user, UUID sessionId, UUID questionId) {
        Question q = ownedQuestion(user, questionId);
        InterviewSession session = q.getSession();
        if (!session.getId().equals(sessionId)) {   // the address names one round; the question must be in it
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "That question isn't part of this round.");
        }
        if (q.getAnswerTranscript() == null || q.getAnswerTranscript().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "There's no saved answer to score yet.");
        }
        // A Mock Interview or Readiness Check is scored when it ends. Until then there is nothing to
        // "retry", and scoring one answer now would reveal feedback in the middle of the round.
        if (session.getScoringMode() == ScoringMode.INTERVIEW && session.getStatus() == SessionStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This round is scored when you finish it.");
        }
        if (q.isEvaluated()) {   // already has a real score — leave it exactly as it is
            return new AnswerFeedbackDto(q.getId(), true, q.getScore(), 0, 0, 0, 0, q.getFeedback(),
                    q.getModelAnswer(), null, grounding.sourceFor(q), q.getMarks(), q.marksAwarded(), false);
        }
        AnswerScore score = evaluateAndStore(user, session, q, q.getAnswerTranscript(), null, null, null);
        if (!score.estimated() && session.getStatus() == SessionStatus.COMPLETED) {
            int[] scores = session.getQuestions().stream()
                    .map(Question::getScore).filter(s -> s != null).mapToInt(Integer::intValue).toArray();
            int overall = overallOf(session, scores);
            session.setOverallScore(overall);
            if (!session.isHasEstimated()) {   // every answer is now really scored: the summary can be trusted
                try {
                    SessionAnalysis analysis = ai.analyzeSession(user.getId(), session.getId(), session.getRole(),
                            session.getInterviewType(), session.getExperienceLevel(), perQuestionSummary(session), overall);
                    if (analysis.coachNote() != null && !analysis.coachNote().isBlank()) session.setSummary(analysis.coachNote());
                    session.setAnalysisJson(MAPPER.writeValueAsString(analysis));
                } catch (Exception e) {
                    log.warn("Couldn't refresh the summary after rescoring session {}: {}", session.getId(), e.toString());
                }
            }
        }
        sessions.save(session);
        return AnswerFeedbackDto.from(q.getId(), score).withSource(grounding.sourceFor(q)).withMarks(q);
    }

    /** A round's overall score: the average, or for an exam paper, marks earned out of the paper's total. */
    private static int overallOf(InterviewSession session, int[] scores) {
        int overall = Math.round((float) java.util.Arrays.stream(scores).average().orElse(0));
        // An exam paper is marked like one: marks earned out of the paper's total, so a 10-mark answer
        // counts five times a 2-mark one and a question left blank earns nothing.
        int paperTotal = session.getQuestions().stream().filter(x -> x.getMarks() != null).mapToInt(Question::getMarks).sum();
        if (paperTotal > 0) {
            double earned = session.getQuestions().stream()
                    .map(Question::marksAwarded).filter(java.util.Objects::nonNull).mapToDouble(Double::doubleValue).sum();
            overall = (int) Math.round(earned * 100 / paperTotal);
        }
        return overall;
    }

    /** Evaluate an answer, record the attempt, update the question, and (first attempt only) the metrics. */
    private AnswerScore evaluateAndStore(User user, InterviewSession session, Question q, String transcript,
                                         Integer paceWpm, Integer fillerWords, Integer speechClarity) {
        // Mixed sessions score each answer on ITS section's rubric; single-type uses the session type.
        InterviewType scoreType = q.getQuestionType() != null ? q.getQuestionType() : session.getInterviewType();
        Rubric rubric = rubrics.forType(scoreType);
        // Grounded questions are judged against their source (the notes passage / the resume line under
        // test) — passed to the SAME single evaluation call, so it's still one AI call per answer.
        AnswerScore score = ai.scoreAnswer(user.getId(), session.getId(), q.getQuestionText(), transcript,
                scoreType, session.getExperienceLevel(), rubric, session.getDifficulty(),
                grounding.referenceFor(q));
        // If the latest attempt is a placeholder (saved, but no provider could score it), this result
        // replaces it. A placeholder is never a real earlier attempt, so it must not show up as one
        // ("64 → 85") once the answer is finally scored.
        List<AnswerAttempt> prior = attempts.findByQuestionIdOrderByAttemptNoAsc(q.getId());
        AnswerAttempt lastAttempt = prior.isEmpty() ? null : prior.get(prior.size() - 1);
        boolean replacing = lastAttempt != null && lastAttempt.getRubricJson() == null;
        AnswerAttempt attempt = replacing ? lastAttempt : new AnswerAttempt(q.getId(), prior.size() + 1, transcript);
        int attemptNo = attempt.getAttemptNo();
        attempt.setTranscript(transcript);
        attempt.setScore(score.overall());
        attempt.setRubricJson(score.rubricJson());
        attempt.setFeedback(score.feedback());
        attempt.setModelAnswer(score.modelAnswer());
        attempts.save(attempt);

        // Question reflects the LATEST attempt, so the report/DTO code stays unchanged.
        q.setAnswerTranscript(transcript);
        q.setFeedback(score.feedback());
        q.setModelAnswer(score.modelAnswer());
        q.setScore(score.overall());
        q.setRubricJson(score.rubricJson()); // questionType stays as set at creation (per-section for mixed)
        questions.save(q);
        // The session is flagged while ANY answered question is still unscored, and un-flagged once the
        // last one is recovered (a flagged Readiness Check is left out of the readiness score).
        session.setHasEstimated(session.getQuestions().stream()
                .anyMatch(x -> x.getScore() != null && !x.isEvaluated()));

        // Only the FIRST attempt feeds the dashboard competency history (retries update the shown
        // score, not the averaged bars — refined in Phase 1.6 analytics). A placeholder's made-up
        // numbers never do; they are recorded when the answer is really scored.
        if (attemptNo == 1) {
            UUID sid = session.getId();
            if (!score.estimated()) {
                saveMetric(sid, "communication", score.communication());
                saveMetric(sid, "technical_depth", score.technicalDepth());
                saveMetric(sid, "relevance", score.relevance());
                saveMetric(sid, "clarity", score.clarity());
            }
            if (!replacing) {
                if (paceWpm != null) saveMetric(sid, "pace_wpm", paceWpm);
                if (fillerWords != null) saveMetric(sid, "filler_words", fillerWords);
                if (speechClarity != null) saveMetric(sid, "speech_clarity", speechClarity);
            }
        }
        return score;
    }

    // ── Record the nervousness check-in (before / after) ────────────────────
    @Transactional
    public void recordNerves(User user, UUID sessionId, NervesRequest req) {
        ownedSession(user, sessionId); // authorises
        metrics.save(new SessionMetric(sessionId, "nervousness", req.phase(),
                BigDecimal.valueOf(req.nervousness())));
    }

    // ── Complete a mock: compute the overall score + a kind summary ─────────
    @Transactional
    public InterviewDto complete(User user, UUID sessionId) {
        InterviewSession session = ownedSession(user, sessionId);

        // Interview mode: answers were stored but not scored — score them now (sequential;
        // provider failover absorbs Gemini rate limits). Only answered, unscored questions.
        if (session.getScoringMode() == ScoringMode.INTERVIEW) {
            for (Question q : session.getQuestions()) {
                if (q.getScore() == null && q.getAnswerTranscript() != null && !q.getAnswerTranscript().isBlank()) {
                    evaluateAndStore(user, session, q, q.getAnswerTranscript(), null, null, null);
                }
            }
        }

        int[] scores = session.getQuestions().stream()
                .map(Question::getScore).filter(s -> s != null).mapToInt(Integer::intValue).toArray();

        // No scored answers → this was abandoned, not completed. Mark it so it never becomes a phantom
        // measurement (a 0/null that would drag readiness/averages down) and stays out of the trends.
        if (scores.length == 0) {
            session.setOverallScore(null);
            session.setSummary(summaryFor(null));
            session.setStatus(SessionStatus.ABANDONED);
            session.setCompletedAt(Instant.now());
            sessions.save(session);
            return InterviewDto.from(session);
        }

        int overall = overallOf(session, scores);
        session.setOverallScore(overall);

        // Grounded, instruction-driven debrief (real coach note + specifics) — computed once, here.
        SessionAnalysis analysis = ai.analyzeSession(user.getId(), sessionId, session.getRole(),
                session.getInterviewType(), session.getExperienceLevel(), perQuestionSummary(session), overall);
        session.setSummary(analysis.coachNote() == null || analysis.coachNote().isBlank()
                ? summaryFor(overall) : analysis.coachNote());
        try {
            session.setAnalysisJson(MAPPER.writeValueAsString(analysis));
        } catch (Exception ignored) { /* keep the coach note; skip the JSON */ }

        session.setStatus(SessionStatus.COMPLETED);
        session.setCompletedAt(Instant.now());
        sessions.save(session);
        return InterviewDto.from(session);
    }

    /** Discard an unfinished session (browser closed, changed their mind) — kept out of trends, not deleted. */
    @Transactional
    public InterviewDto abandon(User user, UUID sessionId) {
        InterviewSession session = ownedSession(user, sessionId);
        if (session.getStatus() == SessionStatus.IN_PROGRESS) {
            session.setStatus(SessionStatus.ABANDONED);
            session.setCompletedAt(Instant.now());
            sessions.save(session);
        }
        return InterviewDto.from(session);
    }

    /**
     * Permanently delete an unfinished mock ("Discard"). Cascades to questions/metrics/attempts
     * (DB ON DELETE CASCADE) and nulls the ai_usage/feedback references. Completed mocks are protected
     * so a stray call can never erase a report that counts toward the readiness trend.
     */
    @Transactional
    public void delete(User user, UUID sessionId) {
        InterviewSession session = ownedSession(user, sessionId);
        if (session.getStatus() == SessionStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A completed mock can't be discarded.");
        }
        sessions.delete(session);
    }

    // ── Incremental end-of-interview scoring ────────────────────────────────
    // The client calls this per answer (one short request each) instead of one long batch — avoids
    // gateway timeouts and paces the LLM calls under free-tier rate limits.
    @Transactional
    public ScoreProgress scoreNext(User user, UUID sessionId) {
        InterviewSession session = ownedSession(user, sessionId);
        List<Question> answered = session.getQuestions().stream()
                .filter(q -> q.getAnswerTranscript() != null && !q.getAnswerTranscript().isBlank())
                .toList();
        int total = answered.size();
        long scored = answered.stream().filter(q -> q.getScore() != null).count();
        Question next = answered.stream().filter(q -> q.getScore() == null).findFirst().orElse(null);
        if (next == null) return new ScoreProgress(true, (int) scored, total);
        evaluateAndStore(user, session, next, next.getAnswerTranscript(), null, null, null);
        return new ScoreProgress(false, (int) scored + 1, total);
    }

    // ── Free-trial usage ────────────────────────────────────────────────────
    @Transactional(readOnly = true)
    public UsageDto usage(User user) {
        long used = mocksThisMonth(user.getId());
        boolean pro = "PRO".equalsIgnoreCase(user.getPlan());
        long remaining = pro ? -1 : Math.max(0, freeMonthlyMocks - used);
        // Auto-ramp reads the SAME readiness as the dashboard (measurements-only); 0 until measured.
        Integer readiness = readinessService.forUser(user.getId()).score();
        return new UsageDto(user.getPlan(), used, pro ? -1 : freeMonthlyMocks, remaining,
                readiness == null ? 0 : readiness);
    }

    // ── Rich report: overall + sub-scores + nerves + per-question ───────────
    @Transactional(readOnly = true)
    public ReportDto report(User user, UUID sessionId) {
        InterviewSession s = ownedSession(user, sessionId);
        List<SessionMetric> ms = metrics.findBySessionId(sessionId);
        SessionAnalysis a = parseAnalysis(s.getAnalysisJson());

        // Per-question dims come from EACH question's own section rubric (labels), matched to the
        // scores/evidence in its rubric_json. A MIXED session (Mock Interview / Checkpoint, type null)
        // shows per-SECTION summary bars; a single-type session shows that type's real dimensions.
        // Legacy sessions with no dims fall back to the canonical-4 bars on the frontend.
        boolean mixed = s.getInterviewType() == null;
        Map<InterviewType, List<String[]>> defsByType = new HashMap<>();
        java.util.function.Function<InterviewType, List<String[]>> defsFor = t ->
                t == null ? List.of() : defsByType.computeIfAbsent(t, k -> rubricDims(rubrics.forType(k)));

        List<String[]> sessionDefs = mixed ? List.of() : defsFor.apply(s.getInterviewType());
        Map<String, List<Integer>> dimAgg = new HashMap<>();                 // single-type: normKey -> scores
        for (String[] d : sessionDefs) dimAgg.put(normKey(d[0]), new ArrayList<>());
        Map<InterviewType, List<Integer>> sectionAgg = new LinkedHashMap<>(); // mixed: section -> overalls

        Map<UUID, SourceDto> sources = grounding.sourcesFor(s.getQuestions());
        List<QuestionDto> qdtos = new ArrayList<>();
        for (Question q : s.getQuestions()) {
            InterviewType qt = q.getQuestionType() != null ? q.getQuestionType() : s.getInterviewType();
            Map<String, JsonNode> scored = parseDims(q.getRubricJson());
            List<DimensionScoreDto> qdims = new ArrayList<>();
            for (String[] d : defsFor.apply(qt)) {
                JsonNode node = scored.get(normKey(d[0]));
                Integer sc = (node != null && node.has("score")) ? node.get("score").asInt() : null;
                String ev = node == null ? null : node.path("evidence").asText("");
                if (sc != null && !mixed) dimAgg.get(normKey(d[0])).add(sc);
                qdims.add(new DimensionScoreDto(d[0], d[1], sc, (ev == null || ev.isBlank()) ? null : ev));
            }
            if (mixed && qt != null && q.getScore() != null) {
                sectionAgg.computeIfAbsent(qt, k -> new ArrayList<>()).add(q.getScore());
            }
            List<AttemptDto> atts = attempts.findByQuestionIdOrderByAttemptNoAsc(q.getId()).stream()
                    .map(at -> new AttemptDto(at.getAttemptNo(), at.getTranscript(), at.getScore()))
                    .toList();
            qdtos.add(QuestionDto.forReport(q, qdims, atts).withSource(sources.get(q.getId())));
        }

        // Summary bars — per-section for mixed, per-dimension for single-type.
        List<DimensionScoreDto> sessionDims = new ArrayList<>();
        if (mixed) {
            for (InterviewType t : InterviewType.values()) {
                List<Integer> vals = sectionAgg.get(t);
                if (vals == null || vals.isEmpty()) continue;
                int avg = (int) Math.round(vals.stream().mapToInt(Integer::intValue).average().orElse(0));
                sessionDims.add(new DimensionScoreDto(t.name(), sectionLabel(t), avg, null));
            }
        } else {
            for (String[] d : sessionDefs) {
                List<Integer> vals = dimAgg.get(normKey(d[0]));
                Integer avg = vals.isEmpty() ? null
                        : (int) Math.round(vals.stream().mapToInt(Integer::intValue).average().orElse(0));
                sessionDims.add(new DimensionScoreDto(d[0], d[1], avg, null));
            }
        }

        List<RecommendationDto> recommendations = buildRecommendations(user, s, mixed, sessionDims, a);

        return new ReportDto(s.getId(), s.getRole(), s.getMode(),
                s.getInterviewType() == null ? null : s.getInterviewType().name(),
                s.getExperienceLevel() == null ? null : s.getExperienceLevel().name(),
                s.getScoringMode() == null ? null : s.getScoringMode().name(),
                s.getDifficulty() == null ? null : s.getDifficulty().name(),
                s.isCheckpoint(),
                s.getTrack() == null ? null : s.getTrack().label(),
                s.getStack(),
                s.isHasEstimated(),
                s.getOverallScore(), s.getSummary(),
                metricAvg(ms, "communication"), metricAvg(ms, "technical_depth"),
                metricAvg(ms, "clarity"), metricAvg(ms, "relevance"),
                sessionDims,
                nerve(ms, MetricPhase.BEFORE), nerve(ms, MetricPhase.AFTER), s.getCreatedAt(),
                a.strengths(), a.focus(), a.patterns(),
                recommendations,
                qdtos,
                s.getOrigin(), s.getDocumentId());
    }

    // ── "Before your next interview" — a ranked, deterministic recommendation engine ────────────
    // Each rule fires only if THIS session shows the signal; we sort by impact and keep the top few
    // so it's never a wall. One clear PRIMARY action, plus context the run actually earned.
    private record Rec(int priority, String kind, String text, String cta, String ctaType) {}

    /** How many mocks before we nudge a fresh Readiness Check (matches the dashboard). */
    private static final int CHECKPOINT_DUE_AFTER = 6;

    private List<RecommendationDto> buildRecommendations(User user, InterviewSession s, boolean mixed,
                                                         List<DimensionScoreDto> sessionDims, SessionAnalysis a) {
        if (s.getOverallScore() == null) return List.of();   // nothing to advise on an empty run
        List<Rec> recs = new ArrayList<>();

        // 1. Offline-scored → re-take (highest: it's about the accuracy of the whole reading).
        if (s.isHasEstimated()) {
            recs.add(new Rec(150, "retake",
                    "Some answers were scored offline, so this reading is approximate: re-take for an accurate score.",
                    "Re-take accurately", "RETAKE"));
        }

        // 2. The single highest-leverage coaching action, from the grounded session analysis.
        String focus = (a.focus() != null && !a.focus().isEmpty()) ? a.focus().get(0) : null;
        boolean haveFocus = focus != null && !focus.isBlank();
        if (haveFocus) recs.add(new Rec(120, "focus", focus, null, null));

        // 3. Weakest area → a concrete next mock. Mixed: the lagging SECTION; single-type: its lowest dimension.
        DimensionScoreDto weak = sessionDims.stream()
                .filter(d -> d.score() != null)
                .min(Comparator.comparingInt(DimensionScoreDto::score)).orElse(null);
        if (mixed && weak != null && weak.score() < 65) {
            recs.add(new Rec(100, "section",
                    "Practice your weakest section: " + weak.label() + " (" + weak.score() + ").",
                    "Start a " + weak.label() + " mock", weak.key()));
        } else if (!mixed && !haveFocus && weak != null && weak.score() < 60) {
            recs.add(new Rec(100, "focus",
                    "Sharpen " + weak.label().toLowerCase() + ": it was your lowest dimension this run.", null, null));
        }

        // 4. Several very short answers → the "say more" nudge (no AI, pure heuristic).
        long shortCount = s.getQuestions().stream()
                .filter(q -> q.getScore() != null && q.getAnswerTranscript() != null)
                .filter(q -> q.getMarks() == null)   // an exam answer is meant to be as short as its marks
                .filter(q -> wordCount(q.getAnswerTranscript()) < 30)
                .count();
        if (shortCount >= 2) {
            recs.add(new Rec(70, "short",
                    "A few answers were brief: practise saying what you did, why you chose it, and the result.", null, null));
        }

        // 5. A Readiness Check is due (only nudged from non-checkpoint sessions).
        boolean studyRound = "NOTES".equals(s.getOrigin()) || "SUBJECT".equals(s.getOrigin());
        if (!s.isCheckpoint() && !studyRound) {
            List<InterviewSession> mine = sessions.findByUserIdOrderByCreatedAtDesc(user.getId());
            InterviewSession lastCp = mine.stream()
                    .filter(x -> x.isCheckpoint() && x.getStatus() == SessionStatus.COMPLETED)
                    .findFirst().orElse(null);
            long since = lastCp == null
                    ? mine.stream().filter(x -> x.getStatus() == SessionStatus.COMPLETED).count()
                    : mine.stream().filter(x -> x.getCreatedAt().isAfter(lastCp.getCreatedAt())).count();
            boolean due = lastCp == null ? since >= 3 : since >= CHECKPOINT_DUE_AFTER;
            if (due) {
                recs.add(new Rec(60, "checkpoint",
                        lastCp == null
                                ? "You've built a base: take a Readiness Check to see where you truly stand."
                                : "You've done " + since + " mocks since your last check: a Readiness Check shows how far you've climbed.",
                        "Take a Readiness Check", "CHECKPOINT"));
            }
        }

        return recs.stream()
                .sorted(Comparator.comparingInt(Rec::priority).reversed())
                .limit(3)
                .map(r -> new RecommendationDto(r.kind(), r.text(), r.cta(), r.ctaType()))
                .toList();
    }

    private static int wordCount(String s) {
        String t = s == null ? "" : s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }

    /** Ordered (key, label) pairs from a rubric's dimensions JSON; empty when there's no rubric. */
    private List<String[]> rubricDims(Rubric rubric) {
        List<String[]> out = new ArrayList<>();
        if (rubric == null) return out;
        try {
            for (JsonNode d : MAPPER.readTree(rubric.getDimensions())) {
                out.add(new String[]{d.path("key").asText(), d.path("label").asText()});
            }
        } catch (Exception ignored) { /* malformed rubric → no dimension bars */ }
        return out;
    }

    /** normKey -> node{score, evidence} parsed from one answer's stored rubric_json. */
    private Map<String, JsonNode> parseDims(String rubricJson) {
        Map<String, JsonNode> out = new HashMap<>();
        if (rubricJson == null || rubricJson.isBlank()) return out;
        try {
            JsonNode dims = MAPPER.readTree(rubricJson).path("dimensions");
            if (dims.isArray()) for (JsonNode d : dims) {
                String nk = normKey(d.path("key").asText());
                if (!nk.isBlank()) out.put(nk, d);
            }
        } catch (Exception ignored) { /* legacy/absent → no breakdown */ }
        return out;
    }

    /** Lowercase, alphanumeric-only key match (mirrors the evaluator) so casing can't drop a dimension. */
    private static String normKey(String s) {
        return s == null ? "" : s.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    /** Short section label for the per-section summary bars of a mixed report. */
    private static String sectionLabel(InterviewType t) {
        return switch (t) {
            case HR -> "HR";
            case TECHNICAL -> "Technical";
            case BEHAVIORAL -> "Behavioral";
            case PROJECT -> "Project";
            case KNOWLEDGE -> "Study";
        };
    }

    private int metricAvg(List<SessionMetric> ms, String key) {
        var a = ms.stream().filter(m -> m.getMetricKey().equals(key)).mapToInt(m -> m.getValue().intValue()).average();
        return a.isPresent() ? (int) Math.round(a.getAsDouble()) : 0;
    }

    private Integer nerve(List<SessionMetric> ms, MetricPhase phase) {
        return ms.stream()
                .filter(m -> m.getMetricKey().equals("nervousness") && m.getPhase() == phase)
                .map(m -> m.getValue().intValue()).findFirst().orElse(null);
    }

    // ── Reports list: one lightweight summary per mock ──────────────────────
    @Transactional(readOnly = true)
    public List<ReportSummary> reportList(User user) {
        List<InterviewSession> all = sessions.findByUserIdOrderByCreatedAtDesc(user.getId());
        List<UUID> ids = all.stream().map(InterviewSession::getId).toList();
        Map<UUID, List<SessionMetric>> byId = ids.isEmpty() ? Map.of()
                : metrics.findBySessionIdIn(ids).stream().collect(Collectors.groupingBy(SessionMetric::getSessionId));

        List<ReportSummary> out = new ArrayList<>();
        for (InterviewSession s : all) {
            List<SessionMetric> ms = byId.getOrDefault(s.getId(), List.of());
            out.add(new ReportSummary(s.getId(), s.getRole(), s.getMode(), s.getStatus().name(),
                    s.getOverallScore(), s.getQuestions().size(),
                    nerve(ms, MetricPhase.BEFORE), nerve(ms, MetricPhase.AFTER), topSkill(ms),
                    s.getScoringMode() == null ? null : s.getScoringMode().name(),
                    s.getInterviewType() == null ? null : s.getInterviewType().name(),
                    s.isCheckpoint(), s.getCreatedAt(), s.getOrigin()));
        }
        return out;
    }

    private static final String[] SKILL_KEYS = {"communication", "technical_depth", "clarity", "relevance"};

    private String topSkill(List<SessionMetric> ms) {
        String best = null;
        int bestVal = 0;
        for (String key : SKILL_KEYS) {
            int v = metricAvg(ms, key);
            if (v > bestVal) {
                bestVal = v;
                best = key;
            }
        }
        return best == null ? null : skillLabel(best);
    }

    private String skillLabel(String key) {
        return switch (key) {
            case "technical_depth" -> "Technical";
            case "communication" -> "Communication";
            case "clarity" -> "Clarity";
            case "relevance" -> "Relevance";
            default -> key;
        };
    }

    // ── helpers ──────────────────────────────────────────────────────────────
    private void enforceQuota(User user) {
        if ("PRO".equalsIgnoreCase(user.getPlan())) return;
        if (mocksThisMonth(user.getId()) >= freeMonthlyMocks) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,
                    "You've used all " + freeMonthlyMocks + " free mocks this month: they reset next month. 💜");
        }
    }

    private long mocksThisMonth(UUID userId) {
        Instant monthStart = YearMonth.now(ZoneOffset.UTC).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        // An Interview Tomorrow plan counts as PLAN_COST sessions; the short rounds inside it are free.
        return sessions.countChargeableSince(userId, monthStart)
                + com.preppal.plan.PlanService.PLAN_COST * plans.countByUserIdAndCreatedAtGreaterThanEqual(userId, monthStart);
    }

    private void saveMetric(UUID sessionId, String key, int value) {
        metrics.save(new SessionMetric(sessionId, key, MetricPhase.PER_QUESTION, BigDecimal.valueOf(value)));
    }

    private InterviewSession ownedSession(User user, UUID sessionId) {
        return sessions.findByIdAndUserId(sessionId, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Interview not found"));
    }

    private Question ownedQuestion(User user, UUID questionId) {
        Question q = questions.findById(questionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));
        if (!q.getSession().getUserId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your interview");
        }
        return q;
    }

    /** Compact per-question grounding fed to the session analyser. */
    private String perQuestionSummary(InterviewSession session) {
        StringBuilder sb = new StringBuilder();
        for (Question q : session.getQuestions()) {
            if (q.getScore() == null) continue;
            sb.append("Q").append(q.getOrdinal()).append(" (score ").append(q.getScore()).append("/100): ")
                    .append(q.getQuestionText()).append('\n');
            if (q.getAnswerTranscript() != null)
                sb.append("  answer: ").append(truncate(q.getAnswerTranscript(), 400)).append('\n');
            if (q.getFeedback() != null)
                sb.append("  notes: ").append(q.getFeedback()).append('\n');
        }
        return sb.toString();
    }

    private static String truncate(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }

    private SessionAnalysis parseAnalysis(String json) {
        if (json != null && !json.isBlank()) {
            try {
                return MAPPER.readValue(json, SessionAnalysis.class);
            } catch (Exception ignored) { /* legacy/absent → empty */ }
        }
        return new SessionAnalysis(null, List.of(), List.of(), List.of());
    }

    private String summaryFor(Integer overall) {
        if (overall == null) return "You started: that's the hardest part. Come back and finish a full run! 🌱";
        if (overall >= 85) return "Fantastic: you're interview-ready! 🎉";
        if (overall >= 70) return "Great work: you're getting sharp. A little more polish and you're there.";
        if (overall >= 50) return "Good progress! Keep practising and your scores will climb. 💪";
        return "Nice start: every mock makes you calmer and stronger. You've got this. 🌱";
    }
}
