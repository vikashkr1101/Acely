package com.preppal.plan;

import com.preppal.ai.InterviewBrief;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What the Upcoming Interview page shows for one plan. */
public record PlanDto(
        UUID id,
        String role,
        String company,
        int daysLeft,            // 0 today · 1 tomorrow · 3 in a few days · 7 next week or later
        boolean usedResume,
        boolean readyMade,       // true = the AI was busy; built from ready-made questions, no job analysis
        Instant createdAt,
        List<InterviewBrief.Topic> topics,
        List<InterviewBrief.Match> matches,
        List<InterviewBrief.Gap> gaps,
        String intro,
        List<String> askThem,
        List<Step> steps,
        List<Extra> extras,      // with more days in hand: longer practice worth doing, each a normal round
        int answered,            // questions in this plan's steps with a real score
        int waiting,             // answered, but saved without a score because the AI was unavailable
        int total,               // questions in this plan's steps
        Integer average) {       // average of those scores; null until one is scored

    /**
     * One step of the plan: a short round of the likely questions.
     *
     * @param key    stable name of the step (INTRO, RESUME, JOB, DEEP, HR): it does not change when the date does
     * @param status TODO · IN_PROGRESS · DONE
     * @param unscored true when the step is done but an answer in it is still waiting to be scored
     *                 (then {@code score} is null: a number built on a placeholder would mislead)
     */
    public record Step(String key, String title, String why, int minutes, String status,
                       UUID sessionId, Integer score, boolean unscored, List<Question> questions) {
    }

    /** @param kind RESUME · JOB · HR */
    public record Question(String text, String kind, String covers, String claimLabel, Integer score,
                           boolean waiting) {   // answered, saved, not scored yet
    }

    /** Something worth doing as well when there are days in hand. {@code href} opens it, already set up. */
    public record Extra(String title, String why, String href) {
    }

    /** A row in the list of the user's plans. */
    public record Summary(UUID id, String role, String company, int daysLeft, Instant createdAt,
                          int stepsDone, int steps) {
    }

    public record CreateRequest(String role, String company, String jd, Integer daysLeft,
                                Boolean useResume, Boolean allowStandard) {
    }

    public record WhenRequest(Integer daysLeft) {
    }
}
