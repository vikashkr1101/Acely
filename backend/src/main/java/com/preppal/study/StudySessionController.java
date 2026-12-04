package com.preppal.study;

import com.preppal.interview.dto.InterviewDto;
import com.preppal.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Study without an upload: be asked about a subject (OS, DBMS, Networks…), interview or exam style. */
@RestController
@RequestMapping("/api/study")
@RequiredArgsConstructor
public class StudySessionController {

    private final StudyService study;
    private final com.preppal.common.UserLocks locks;

    @PostMapping("/sessions")
    public InterviewDto start(@AuthenticationPrincipal User user, @RequestBody StudyDto.SubjectRequest req) {
        return locks.run(user.getId(), () -> study.startSubject(user, req));
    }
}
