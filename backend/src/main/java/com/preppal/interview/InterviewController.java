package com.preppal.interview;

import com.preppal.interview.dto.*;
import com.preppal.user.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/interviews")
@RequiredArgsConstructor
public class InterviewController {

    private final InterviewService interviews;
    private final com.preppal.common.UserLocks locks;

    @PostMapping
    public InterviewDto create(@AuthenticationPrincipal User user, @Valid @RequestBody CreateInterviewRequest req) {
        return locks.run(user.getId(), () -> interviews.create(user, req));
    }

    @GetMapping
    public List<InterviewDto> list(@AuthenticationPrincipal User user) {
        return interviews.list(user);
    }

    @GetMapping("/{id}")
    public InterviewDto get(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        return interviews.get(user, id);
    }

    @PostMapping("/{id}/answer")
    public AnswerFeedbackDto answer(@AuthenticationPrincipal User user, @PathVariable UUID id,
                                    @Valid @RequestBody AnswerRequest req) {
        return locks.run(user.getId(), () -> interviews.answer(user, req));
    }

    @PostMapping("/{id}/retry")
    public AnswerFeedbackDto retry(@AuthenticationPrincipal User user, @PathVariable UUID id,
                                   @Valid @RequestBody AnswerRequest req) {
        return interviews.retry(user, req);
    }

    public record RescoreRequest(@jakarta.validation.constraints.NotNull UUID questionId) {
    }

    /** Score an answer that was saved while no AI provider could score it. Safe to repeat. */
    @PostMapping("/{id}/rescore")
    public AnswerFeedbackDto rescore(@AuthenticationPrincipal User user, @PathVariable UUID id,
                                     @Valid @RequestBody RescoreRequest req) {
        return locks.run(user.getId(), () -> interviews.rescore(user, id, req.questionId()));
    }

    @PostMapping("/{id}/nerves")
    public void nerves(@AuthenticationPrincipal User user, @PathVariable UUID id,
                       @Valid @RequestBody NervesRequest req) {
        interviews.recordNerves(user, id, req);
    }

    /** Score ONE unanswered-but-unscored question (interview/checkpoint), so the client can page
        through scoring with progress instead of one long request. */
    @PostMapping("/{id}/score-next")
    public ScoreProgress scoreNext(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        return interviews.scoreNext(user, id);
    }

    @PostMapping("/{id}/complete")
    public InterviewDto complete(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        return interviews.complete(user, id);
    }

    /** Discard an unfinished session (leaves it out of trends; not deleted). */
    @PostMapping("/{id}/abandon")
    public InterviewDto abandon(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        return interviews.abandon(user, id);
    }

    /** Permanently delete an unfinished mock (user chose "Discard"). Completed mocks are protected. */
    @DeleteMapping("/{id}")
    public void delete(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        interviews.delete(user, id);
    }

    @GetMapping("/{id}/report")
    public ReportDto report(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        return interviews.report(user, id);
    }
}
