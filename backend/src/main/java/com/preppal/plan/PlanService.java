package com.preppal.plan;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.preppal.ai.AiService;
import com.preppal.ai.InterviewBrief;
import com.preppal.ai.StaticQuestionBank;
import com.preppal.common.InvalidInputException;
import com.preppal.grounding.GroundingService;
import com.preppal.ingest.TextCleaner;
import com.preppal.interview.InterviewService;
import com.preppal.interview.InterviewSession;
import com.preppal.interview.InterviewSessionRepository;
import com.preppal.interview.InterviewType;
import com.preppal.interview.Question;
import com.preppal.interview.QuestionRepository;
import com.preppal.interview.SessionPlan;
import com.preppal.interview.SessionStatus;
import com.preppal.interview.dto.InterviewDto;
import com.preppal.resume.ResumeClaim;
import com.preppal.resume.ResumeClaimRepository;
import com.preppal.resume.ResumeRepository;
import com.preppal.user.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * "Upcoming Interview": the user gives the job description and when the interview is; one AI call
 * reads it with their resume and produces the brief (what will be asked, where they fit, the likely
 * questions, an introduction). The plan's steps are short rounds built from the questions saved in
 * that brief, so starting a step costs no AI call. Only scoring the answers does.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlanService {

    /** A plan has about twice the scored answers of a normal round, so it counts as two monthly sessions. Its steps are free. */
    public static final int PLAN_COST = 2;

    private static final int MIN_JD_CHARS = 80;
    private static final int MAX_JD_CHARS = 8_000;
    /** What the model is sent of the job description (the rest is rarely about the work). */
    private static final int JD_PROMPT_CHARS = 6_000;
    private static final int MINUTES_PER_QUESTION = 3;
    // Saved briefs are read back long after they were written. A field added to the brief later must
    // not make an old plan unreadable, so unknown fields are ignored and missing lists become empty.
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final InterviewPlanRepository plans;
    private final InterviewSessionRepository sessions;
    private final QuestionRepository questions;
    private final ResumeRepository resumes;
    private final ResumeClaimRepository claims;
    private final GroundingService grounding;
    private final InterviewService interviews;
    private final AiService ai;
    private final StaticQuestionBank bank;
    private final org.springframework.transaction.support.TransactionTemplate tx;

    // ── Create ──────────────────────────────────────────────────────────────
    public PlanDto create(User user, PlanDto.CreateRequest req) {
        String role = clean(req == null ? null : req.role());
        String company = clean(req == null ? null : req.company());
        String jd = req == null || req.jd() == null ? "" : TextCleaner.normalize(req.jd()).strip();
        if (role.length() < 2) throw new InvalidInputException("Enter the role you're interviewing for, like “Java Backend Developer”.");
        if (role.length() > 160) throw new InvalidInputException("Keep the role short, like “Java Backend Developer”.");
        if (company.length() > 120) throw new InvalidInputException("Keep the company name short.");
        if (jd.length() < MIN_JD_CHARS) throw new InvalidInputException("Paste a little more of the job description. A few lines on what the job involves is enough.");
        if (jd.length() > MAX_JD_CHARS) throw new InvalidInputException("That's longer than a job description. Paste just the role's description.");
        int daysLeft = when(req.daysLeft());

        boolean wantResume = req.useResume() == null || req.useResume();
        GroundingService.ResumePack pack = wantResume ? grounding.resumePack(user.getId()).orElse(null) : null;

        // The same job, resume and date asked for again: hand back the saved plan. No AI call, no charge.
        String hash = hash(role, company, jd, daysLeft, pack == null ? "none"
                : resumes.findById(user.getId()).map(r -> String.valueOf(r.getUpdatedAt())).orElse("none") + pack.claims().size());
        var saved = plans.findFirstByUserIdAndSourceHashOrderByCreatedAtDesc(user.getId(), hash);
        if (saved.isPresent() && !saved.get().isReadyMade()) {
            // Same job and resume. If they gave a different date this time, the plan moves to it.
            return tx.execute(st -> {   // reads its rounds: needs a transaction
                InterviewPlan p = saved.get();
                if (p.getDaysLeft() != daysLeft) {
                    p.setDaysLeft(daysLeft);
                    plans.save(p);
                }
                return dto(p);
            });
        }
        if (saved.isPresent()) {
            // A ready-made plan stands in for a real one the AI couldn't write. Asking again means
            // "try the AI again": upgrade that plan (already paid for). If the AI is still busy and they
            // chose ready-made questions again, they keep the plan they have.
            try {
                return rebuild(user, saved.get().getId());
            } catch (com.preppal.ai.AiBusyException e) {
                if (req.allowStandard() != null && req.allowStandard()) return tx.execute(st -> dto(saved.get()));
                throw e;
            }
        }

        interviews.assertQuota(user, PLAN_COST);   // before spending the AI call

        String jdForPrompt = TextCleaner.defuseTags(jd.length() > JD_PROMPT_CHARS ? jd.substring(0, JD_PROMPT_CHARS) : jd);
        boolean readyMadeOk = req.allowStandard() != null && req.allowStandard();
        InterviewBrief briefFromAi = ai.planInterview(user.getId(), role, company, jdForPrompt,
                pack == null ? null : pack.block(), pack == null ? null : history(user.getId(), pack),
                readyMadeOk ? () -> readyMadeBrief(role, pack) : null);
        InterviewBrief brief = briefFromAi;

        brief = withFitQuestions(brief, role, company);
        if (pack == null && !brief.readyMade()) {
            // With no resume the model knows nothing about this person, yet it tends to write experience
            // into the introduction as if it were fact. Use a fill-in template built from the job instead.
            brief = new InterviewBrief(brief.topics(), brief.matches(), brief.gaps(),
                    introTemplate(role, company, brief.topics()), brief.questions(), brief.askThem(), false);
        }

        InterviewPlan plan = new InterviewPlan();
        plan.setUserId(user.getId());
        plan.setRole(role);
        plan.setCompany(company.isEmpty() ? null : company);
        plan.setJd(jd);
        plan.setDaysLeft(daysLeft);
        plan.setUsedResume(pack != null);
        plan.setReadyMade(brief.readyMade());
        plan.setBriefJson(write(linkToResume(brief, pack)));
        plan.setSourceHash(hash);
        plans.save(plan);
        return tx.execute(st -> dto(plan));
    }

    /**
     * "Build it again": have the AI write a plan that was made from ready-made questions. Free (the plan
     * was already paid for) and done in place. Rounds answered on the old questions stay in Reports but
     * are no longer shown as this plan's steps, because the questions are different now.
     */
    public PlanDto rebuild(User user, UUID planId) {
        InterviewPlan plan = owned(user, planId);
        if (!plan.isReadyMade()) return tx.execute(st -> dto(owned(user, planId)));   // already the real thing

        GroundingService.ResumePack pack = plan.isUsedResume() ? grounding.resumePack(user.getId()).orElse(null) : null;
        String jd = plan.getJd();
        String jdForPrompt = TextCleaner.defuseTags(jd.length() > JD_PROMPT_CHARS ? jd.substring(0, JD_PROMPT_CHARS) : jd);
        String company = plan.getCompany() == null ? "" : plan.getCompany();
        InterviewBrief written = ai.planInterview(user.getId(), plan.getRole(), company, jdForPrompt,
                pack == null ? null : pack.block(), pack == null ? null : history(user.getId(), pack), null);   // AI or nothing
        InterviewBrief brief = withFitQuestions(written, plan.getRole(), company);
        if (pack == null) {
            brief = new InterviewBrief(brief.topics(), brief.matches(), brief.gaps(),
                    introTemplate(plan.getRole(), company, brief.topics()), brief.questions(), brief.askThem(), false);
        }
        final String json = write(linkToResume(brief, pack));
        return tx.execute(st -> {
            InterviewPlan fresh = owned(user, planId);
            fresh.setBriefJson(json);
            fresh.setReadyMade(false);
            fresh.setUsedResume(pack != null);
            plans.save(fresh);
            // Detach the rounds answered on the ready-made questions from the steps. They keep plan_id,
            // so they still cost nothing, but no step number, so they are not read as the new questions.
            for (InterviewSession s : sessions.findByPlanIdOrderByCreatedAtAsc(planId)) {
                if (s.getPlanStep() != null) {
                    s.setPlanStep(null);
                    sessions.save(s);
                }
            }
            return dto(fresh);
        });
    }

    /** The interview moved: the same brief, re-cut into steps for the new date. No AI call, no charge. */
    @Transactional
    public PlanDto reschedule(User user, UUID planId, Integer daysLeft) {
        InterviewPlan plan = owned(user, planId);
        plan.setDaysLeft(when(daysLeft));
        plans.save(plan);
        return dto(plan);
    }

    @Transactional(readOnly = true)
    public PlanDto get(User user, UUID planId) {
        return dto(owned(user, planId));
    }

    @Transactional(readOnly = true)
    public List<PlanDto.Summary> list(User user) {
        return plans.findByUserIdOrderByCreatedAtDesc(user.getId()).stream().limit(20).map(p -> {
            PlanDto d = dto(p);
            return new PlanDto.Summary(p.getId(), p.getRole(), p.getCompany(), p.getDaysLeft(), p.getCreatedAt(),
                    (int) d.steps().stream().filter(s -> s.status().equals("DONE")).count(), d.steps().size());
        }).toList();
    }

    // ── Start a step ────────────────────────────────────────────────────────
    /** Opens the step's round: the one already in progress, or a new one from the saved questions (no AI call, no charge). */
    public InterviewDto startStep(User user, UUID planId, String key) {
        InterviewPlan plan = owned(user, planId);
        StepDef step = stepDefs(plan, read(plan)).stream().filter(s -> s.key().equalsIgnoreCase(key)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "That step isn't part of this plan."));

        InterviewSession running = latestByStep(plan.getId()).get(step.number());
        if (running != null && running.getStatus() == SessionStatus.IN_PROGRESS) {
            return interviews.get(user, running.getId());
        }
        List<SessionPlan.Item> items = new ArrayList<>();
        for (InterviewBrief.Q q : step.questions()) {
            // Link to the resume line only if it still exists (the resume may have been replaced since).
            UUID claimId = null;
            if (q.claimId() != null) {
                try {
                    UUID id = UUID.fromString(q.claimId());
                    if (claims.existsById(id)) claimId = id;
                } catch (IllegalArgumentException ignored) { /* not an id: leave unlinked */ }
            }
            items.add(new SessionPlan.Item(q.text(), InterviewType.valueOf(q.type()), claimId, null));
        }
        return interviews.createPlanStep(user,
                new SessionPlan(plan.getRole(), null, interviews.recentLevel(user.getId()), "PLAN", null, items),
                plan.getId(), step.number());
    }

    // ── The plan, as shown ──────────────────────────────────────────────────
    /** @param number what is stored on the round ({@code plan_step}); fixed per key so a date change never re-labels old rounds */
    private record StepDef(String key, int number, String title, String why, List<InterviewBrief.Q> questions) {
    }

    /** The steps for this plan's date. The same brief gives a short plan for today and a full one for later. */
    private static List<StepDef> stepDefs(InterviewPlan plan, InterviewBrief brief) {
        List<InterviewBrief.Q> resume = brief.questions().stream().filter(q -> q.kind().equals("RESUME")).toList();
        List<InterviewBrief.Q> job = brief.questions().stream().filter(q -> q.kind().equals("JOB")).toList();
        List<InterviewBrief.Q> hr = brief.questions().stream().filter(q -> q.kind().equals("HR")).toList();
        int days = plan.getDaysLeft();
        int first = days == 0 ? 2 : 3;   // today: the two most likely of each; otherwise three

        List<StepDef> out = new ArrayList<>();
        out.add(new StepDef("INTRO", 0, "Your introduction",
                "It is the most common opener, and it sets the tone for everything after.",
                List.of(new InterviewBrief.Q("Tell me about yourself, and why you are a fit for this " + plan.getRole() + " role.",
                        "HR", "HR", null,
                        "Present, past, future in about a minute: what you do now, the one or two things from your background that matter for this job, and why this role is next."))));
        if (!resume.isEmpty()) {
            out.add(new StepDef("RESUME", 1, "Your resume, for this job",
                    "These are the lines of your resume this job is most likely to be asked about.",
                    resume.subList(0, Math.min(first, resume.size()))));
        }
        if (!job.isEmpty()) {
            out.add(new StepDef("JOB", 2, "What this job asks for",
                    "Straight from the job description: the technologies and duties they named.",
                    job.subList(0, Math.min(first, job.size()))));
        }
        if (days >= 3) {
            List<InterviewBrief.Q> rest = new ArrayList<>();
            if (resume.size() > first) rest.addAll(resume.subList(first, resume.size()));
            if (job.size() > first) rest.addAll(job.subList(first, job.size()));
            if (!rest.isEmpty()) {
                out.add(new StepDef("DEEP", 3, "Go deeper",
                        "The next most likely questions, now that the first ones are covered.", rest));
            }
        }
        if (days >= 1 && !hr.isEmpty()) {
            out.add(new StepDef("HR", 4, "HR and fit", "Why this role, and why you. Asked in almost every process.", hr));
        }
        return out;
    }

    private static List<PlanDto.Extra> extras(InterviewPlan plan) {
        List<PlanDto.Extra> out = new ArrayList<>();
        if (plan.getDaysLeft() >= 1) {
            out.add(new PlanDto.Extra("A full mock interview",
                    "One complete run with no feedback in between, the way the real one goes.", "/mock/interview"));
        }
        if (plan.getDaysLeft() >= 3) {
            out.add(new PlanDto.Extra("Revise a core subject",
                    "Pick the subject this job leans on most and do a Study round on it.", "/study"));
            out.add(new PlanDto.Extra("A Readiness Check",
                    "A fixed, one-attempt check across every section, to see where you stand.", "/mock/checkpoint"));
        }
        return out;
    }

    private PlanDto dto(InterviewPlan plan) {
        InterviewBrief brief = read(plan);
        Map<Integer, InterviewSession> latest = latestByStep(plan.getId());
        List<PlanDto.Step> steps = new ArrayList<>();
        int answered = 0, waiting = 0, total = 0, sum = 0;
        for (StepDef def : stepDefs(plan, brief)) {
            InterviewSession s = latest.get(def.number());
            // The round's own questions, in order, without any follow-ups: the i-th is the step's i-th.
            List<Question> asked = s == null ? List.of()
                    : s.getQuestions().stream().filter(q -> q.getFollowUpOf() == null).toList();
            List<PlanDto.Question> qs = new ArrayList<>();
            for (int i = 0; i < def.questions().size(); i++) {
                InterviewBrief.Q q = def.questions().get(i);
                Question a = i < asked.size() ? asked.get(i) : null;
                Integer score = a != null && a.isEvaluated() ? a.getScore() : null;
                // Answered and saved, but no provider could score it: not "unanswered", and not a score either.
                boolean unscoredAnswer = a != null && a.getScore() != null && !a.isEvaluated();
                total++;
                if (score != null) { answered++; sum += score; }
                if (unscoredAnswer) waiting++;
                qs.add(new PlanDto.Question(q.text(), q.kind(), q.covers(), q.claimLabel(), score, unscoredAnswer));
            }
            String status = s == null ? "TODO" : s.getStatus() == SessionStatus.IN_PROGRESS ? "IN_PROGRESS" : "DONE";
            boolean unscored = s != null && s.isHasEstimated();
            steps.add(new PlanDto.Step(def.key(), def.title(), def.why(), def.questions().size() * MINUTES_PER_QUESTION,
                    status, s == null ? null : s.getId(), s == null || unscored ? null : s.getOverallScore(), unscored, qs));
        }
        return new PlanDto(plan.getId(), plan.getRole(), plan.getCompany(), plan.getDaysLeft(), plan.isUsedResume(),
                plan.isReadyMade(), plan.getCreatedAt(), brief.topics(), brief.matches(), brief.gaps(), brief.intro(),
                brief.askThem(), steps, extras(plan), answered, waiting, total,
                answered == 0 ? null : Math.round((float) sum / answered));
    }

    /** step number → the most recent round started for it that wasn't abandoned. */
    private Map<Integer, InterviewSession> latestByStep(UUID planId) {
        Map<Integer, InterviewSession> latest = new HashMap<>();
        for (InterviewSession s : sessions.findByPlanIdOrderByCreatedAtAsc(planId)) {
            if (s.getPlanStep() != null && s.getStatus() != SessionStatus.ABANDONED) latest.put(s.getPlanStep(), s);
        }
        return latest;
    }

    // ── Building blocks ─────────────────────────────────────────────────────
    /** What the candidate has struggled with or not been asked yet, by claim number, for the prompt. */
    private String history(UUID userId, GroundingService.ResumePack pack) {
        Map<UUID, Integer> latest = new HashMap<>();
        for (Question q : questions.scoredClaimQuestions(userId)) latest.put(q.getClaimId(), q.getScore());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pack.claims().size(); i++) {
            Integer score = latest.get(pack.claims().get(i).getId());
            if (score == null) sb.append("claim ").append(i + 1).append(": not asked yet\n");
            else if (score < 70) sb.append("claim ").append(i + 1).append(": answered weakly (").append(score).append("/100)\n");
        }
        return sb.toString().strip();
    }

    /**
     * "Why this role?" and "why you?" are asked in almost every process, so the plan always has them,
     * even when the model spent all its questions on the resume and the job.
     */
    private static InterviewBrief withFitQuestions(InterviewBrief brief, String role, String company) {
        long hr = brief.questions().stream().filter(q -> q.kind().equals("HR")).count();
        if (hr >= 2 && !brief.askThem().isEmpty()) return brief;
        String where = company == null || company.isBlank() ? "" : " at " + company;
        List<InterviewBrief.Q> qs = new ArrayList<>(brief.questions());
        if (hr == 0) {
            qs.add(new InterviewBrief.Q("Why do you want this " + role + " role" + where + "?", "HR", "HR", null,
                    "Something specific from the job description that fits what you have done, and what you want to learn there. Not a general line about a good company."));
        }
        if (hr < 2) {
            qs.add(new InterviewBrief.Q("Why should we hire you for this role?", "HR", "HR", null,
                    "Two or three things the job asks for, each matched to something you have actually done, with its result."));
        }
        return new InterviewBrief(brief.topics(), brief.matches(), brief.gaps(), brief.intro(), qs,
                brief.askThem().isEmpty() ? ASK_THEM : brief.askThem(), brief.readyMade());
    }

    /** Good questions for any first job, used when the model gave none for this one. */
    private static final List<String> ASK_THEM = List.of(
            "What does a typical first three months look like for someone in this role?",
            "What skills would help me contribute the fastest here?",
            "How does the team review work and help new joiners learn?");

    /** Replace each RESUME question's claim number with that line's id and name (numbers shift when a resume changes). */
    private static InterviewBrief linkToResume(InterviewBrief brief, GroundingService.ResumePack pack) {
        List<InterviewBrief.Q> out = new ArrayList<>();
        for (InterviewBrief.Q q : brief.questions()) {
            ResumeClaim c = pack == null ? null : pack.claim(q.claim());
            out.add(new InterviewBrief.Q(q.text(), q.kind(), q.type(), q.claim(), q.covers(),
                    c == null ? null : c.getId().toString(), c == null ? null : c.getLabel()));
        }
        return new InterviewBrief(brief.topics(), brief.matches(), brief.gaps(), brief.intro(), out, brief.askThem(), brief.readyMade());
    }

    /**
     * Without AI (every provider busy, and the user chose to carry on): no reading of the job, but still
     * a usable set of rounds: questions on their own resume lines, common technical ones and HR ones.
     */
    private InterviewBrief readyMadeBrief(String role, GroundingService.ResumePack pack) {
        List<InterviewBrief.Q> qs = new ArrayList<>();
        int fromResume = 0;
        if (pack != null) {
            for (int i = 0; i < pack.claims().size() && fromResume < 4; i++, fromResume++) {
                ResumeClaim c = pack.claims().get(i);
                qs.add(new InterviewBrief.Q(
                        StaticQuestionBank.forResumeLine(new StaticQuestionBank.ResumeLine(c.getLabel(), c.isSkill())).get(0),
                        "RESUME", c.isSkill() ? "TECHNICAL" : "PROJECT", i + 1, ""));
            }
        }
        bank.standard(false, InterviewType.TECHNICAL, 8 - fromResume, List.of())
                .forEach(g -> qs.add(new InterviewBrief.Q(g.text(), "JOB", "TECHNICAL", null, "")));
        bank.standard(false, InterviewType.HR, 3, List.of()).stream().skip(1)
                .forEach(g -> qs.add(new InterviewBrief.Q(g.text(), "HR", "HR", null, "")));
        return new InterviewBrief(List.of(), List.of(), List.of(), introTemplate(role, null, List.of()), qs, ASK_THEM, true);
    }

    /** An introduction to fill in, for when there is no resume to write one from. Nothing in it is stated as fact. */
    private static String introTemplate(String role, String company, List<InterviewBrief.Topic> topics) {
        String focus = topics.size() >= 2
                ? topics.get(0).name() + " or " + topics.get(1).name()
                : "the main skill this job asks for";
        return "I'm [your name], a [your course or current role] from [your college or company]. "
                + "The work I'm proudest of is [one project or internship], where I [what you personally built], "
                + "which [one result, with a number if you have one]. "
                + "It gave me hands-on experience with [the part closest to " + focus + "]. "
                + "I also [one more thing that fits this job, such as a second project, a contest or a course]. "
                + "I'm looking for a " + role + " role" + (company == null || company.isBlank() ? "" : " at " + company)
                + " because [what about this job you want to do or learn], and that is why I applied.";
    }

    private InterviewPlan owned(User user, UUID id) {
        return plans.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "That plan no longer exists."));
    }

    /** 0 today · 1 tomorrow · 3 in a few days · 7 next week or later. Anything else is treated as tomorrow. */
    private static int when(Integer daysLeft) {
        int d = daysLeft == null ? 1 : daysLeft;
        return d <= 0 ? 0 : d == 1 ? 1 : d < 7 ? 3 : 7;
    }

    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").strip();
    }

    private static String hash(String role, String company, String jd, int daysLeft, String resumeVersion) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            // The date is not part of it: a new date re-cuts the same brief, it doesn't need a new one.
            return HexFormat.of().formatHex(md.digest(
                    (role.toLowerCase() + "\n" + company.toLowerCase() + "\n" + jd + "\n" + resumeVersion).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String write(InterviewBrief brief) {
        try {
            return MAPPER.writeValueAsString(brief);
        } catch (Exception e) {
            throw new IllegalStateException("Couldn't save the plan", e);
        }
    }

    private static InterviewBrief read(InterviewPlan plan) {
        try {
            InterviewBrief b = MAPPER.readValue(plan.getBriefJson(), InterviewBrief.class);
            return new InterviewBrief(
                    b.topics() == null ? List.of() : b.topics(), b.matches() == null ? List.of() : b.matches(),
                    b.gaps() == null ? List.of() : b.gaps(), b.intro() == null ? "" : b.intro(),
                    b.questions() == null ? List.of() : b.questions(), b.askThem() == null ? List.of() : b.askThem(),
                    b.readyMade());
        } catch (Exception e) {
            throw new IllegalStateException("Couldn't read plan " + plan.getId(), e);
        }
    }
}
