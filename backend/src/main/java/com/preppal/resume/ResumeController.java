package com.preppal.resume;

import com.preppal.common.InvalidInputException;
import com.preppal.ingest.TextExtractor;
import com.preppal.interview.dto.InterviewDto;
import com.preppal.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/resume")
@RequiredArgsConstructor
public class ResumeController {

    private final ResumeService resume;
    private final com.preppal.common.UserLocks locks;
    private final TextExtractor extractor;

    @GetMapping
    public ResumeDto get(@AuthenticationPrincipal User user) {
        return resume.get(user);
    }

    /** Upload a resume file (PDF / DOCX / TXT) or paste its text. Replaces any existing one. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResumeDto upload(@AuthenticationPrincipal User user,
                            @RequestPart(value = "file", required = false) MultipartFile file,
                            @RequestParam(value = "text", required = false) String text) {
        boolean hasFile = file != null && !file.isEmpty();
        if (!hasFile && (text == null || text.isBlank())) {
            throw new InvalidInputException("Choose a file or paste your resume text.");
        }
        return hasFile
                ? resume.save(user, file.getOriginalFilename(), extractor.extract(file), false)
                : resume.save(user, "Pasted resume", text, true);
    }

    /** Re-read the stored resume into claims (when it was saved while AI was unavailable). */
    @PostMapping("/remap")
    public ResumeDto remap(@AuthenticationPrincipal User user) {
        return resume.remap(user);
    }

    @DeleteMapping
    public void delete(@AuthenticationPrincipal User user) {
        resume.delete(user);
    }

    public record HiddenRequest(boolean hidden) {
    }

    /** Hide a highlight so it is never asked about, or show it again. */
    @PutMapping("/claims/{claimId}/hidden")
    public ResumeDto setHidden(@AuthenticationPrincipal User user, @PathVariable UUID claimId,
                               @RequestBody HiddenRequest req) {
        return resume.setHidden(user, claimId, req.hidden());
    }

    public record DefendRequest(UUID claimId, Integer count, Boolean allowStandard) {
    }

    /** Start a Resume Defense session: one claim drilled in depth, or a round across the claims that need it most. */
    @PostMapping("/defend")
    public InterviewDto defend(@AuthenticationPrincipal User user, @RequestBody(required = false) DefendRequest req) {
        return locks.run(user.getId(), () -> resume.defend(user, req == null ? null : req.claimId(),
                req == null ? null : req.count(), req != null && Boolean.TRUE.equals(req.allowStandard())));
    }
}
