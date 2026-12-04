package com.preppal.study;

import com.preppal.common.InvalidInputException;
import com.preppal.ingest.TextExtractor;
import com.preppal.interview.dto.InterviewDto;
import com.preppal.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class StudyController {

    private final StudyService study;
    private final com.preppal.common.UserLocks locks;
    private final TextExtractor extractor;

    @GetMapping
    public List<StudyDto.Summary> list(@AuthenticationPrincipal User user) {
        return study.list(user);
    }

    /** Upload notes (PDF / DOCX / TXT) or paste text. The file itself is discarded once its text is read. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public StudyDto.Detail upload(@AuthenticationPrincipal User user,
                                  @RequestPart(value = "file", required = false) MultipartFile file,
                                  @RequestParam(value = "text", required = false) String text,
                                  @RequestParam(value = "title", required = false) String title) {
        boolean hasFile = file != null && !file.isEmpty();
        if (!hasFile && (text == null || text.isBlank())) {
            throw new InvalidInputException("Choose a file or paste your notes.");
        }
        String name = title != null && !title.isBlank() ? title : (hasFile ? file.getOriginalFilename() : null);
        return study.create(user, name, hasFile ? extractor.extract(file) : text);
    }

    @GetMapping("/{id}")
    public StudyDto.Detail get(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        return study.detail(user, id);
    }

    @DeleteMapping("/{id}")
    public void delete(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        study.delete(user, id);
    }

    /** Start a question session on these notes — on one portion (topic) or a smart mix. */
    @PostMapping("/{id}/sessions")
    public InterviewDto start(@AuthenticationPrincipal User user, @PathVariable UUID id,
                              @RequestBody(required = false) StudyDto.StartRequest req) {
        return locks.run(user.getId(), () -> study.start(user, id, req));
    }
}
