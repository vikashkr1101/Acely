package com.preppal.ai;

import java.util.List;

/**
 * "Interview Tomorrow": everything one AI call works out for one upcoming interview, from the job
 * description and (when there is one) the candidate's resume.
 *
 * @param topics    what this interview will most likely cover, most likely first
 * @param matches   where the resume already answers what the job asks for
 * @param gaps      what the job asks for that the resume does not show, with an honest way to handle it
 * @param intro     a "tell me about yourself" for this job, using only what the resume says
 * @param questions the likely questions, used as-is for the plan's practice rounds
 * @param askThem   questions for the candidate to ask the interviewer
 * @param readyMade true when no AI provider was available and this was put together from ready-made questions
 */
public record InterviewBrief(List<Topic> topics, List<Match> matches, List<Gap> gaps, String intro,
                             List<Q> questions, List<String> askThem, boolean readyMade) {

    public record Topic(String name, String why) {
    }

    public record Match(String need, String evidence) {
    }

    public record Gap(String need, String advice) {
    }

    /**
     * @param kind   RESUME (about a line of the resume) · JOB (from the job description) · HR
     * @param type   which rubric marks it: TECHNICAL · PROJECT · HR · BEHAVIORAL
     * @param claim  1-based number of the resume line it is about (RESUME questions), else null
     * @param covers what a strong answer includes
     * @param claimId    filled in when the plan is saved: the id of that resume line (numbers shift if the resume changes)
     * @param claimLabel filled in when the plan is saved: that line's name, to show beside the question
     */
    public record Q(String text, String kind, String type, Integer claim, String covers, String claimId, String claimLabel) {

        public Q(String text, String kind, String type, Integer claim, String covers) {
            this(text, kind, type, claim, covers, null, null);
        }
    }
}
