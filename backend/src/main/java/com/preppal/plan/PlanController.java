package com.preppal.plan;

import com.preppal.interview.dto.InterviewDto;
import com.preppal.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** "Upcoming Interview": a prep plan for one interview. */
@RestController
@RequestMapping("/api/plans")
@RequiredArgsConstructor
public class PlanController {

    private final PlanService plans;
    private final com.preppal.common.UserLocks locks;

    @GetMapping
    public List<PlanDto.Summary> list(@AuthenticationPrincipal User user) {
        return plans.list(user);
    }

    /** One AI call writes the whole plan. Counts as two monthly sessions; the same job and resume again is free. */
    @PostMapping
    public PlanDto create(@AuthenticationPrincipal User user, @RequestBody PlanDto.CreateRequest req) {
        return locks.run(user.getId(), () -> plans.create(user, req));
    }

    @GetMapping("/{id}")
    public PlanDto get(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        return plans.get(user, id);
    }

    /** Have the AI write a plan that was made from ready-made questions while it was busy. Free. */
    @PostMapping("/{id}/rebuild")
    public PlanDto rebuild(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        return locks.run(user.getId(), () -> plans.rebuild(user, id));
    }

    /** The interview moved: re-cut the same plan for the new date (no AI call, no charge). */
    @PutMapping("/{id}/when")
    public PlanDto reschedule(@AuthenticationPrincipal User user, @PathVariable UUID id,
                              @RequestBody PlanDto.WhenRequest req) {
        return plans.reschedule(user, id, req.daysLeft());
    }

    /** Open a step's round (INTRO, RESUME, JOB, DEEP, HR): the one in progress, or a new one. */
    @PostMapping("/{id}/steps/{key}/start")
    public InterviewDto startStep(@AuthenticationPrincipal User user, @PathVariable UUID id, @PathVariable String key) {
        return plans.startStep(user, id, key);
    }
}
