package com.preppal.grounding;

import com.preppal.ai.Grounding;
import com.preppal.ingest.TextCleaner;
import com.preppal.interview.Question;
import com.preppal.interview.dto.SourceDto;
import com.preppal.resume.Resume;
import com.preppal.resume.ResumeClaim;
import com.preppal.resume.ResumeClaimRepository;
import com.preppal.resume.ResumeRepository;
import com.preppal.study.ChunkStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Connects a question to what it is grounded in — the passage of the user's notes it was asked from,
 * or the resume line it tests — for two readers:
 * the evaluator (so the answer is judged against that material, not the model's memory) and
 * the user (so they can see the source next to their feedback).
 */
@Service
@RequiredArgsConstructor
public class GroundingService {

    /** Resume text sent with a prompt — a resume is 1-2 pages; this only guards against something huge. */
    private static final int RESUME_PROMPT_CHARS = 9000;

    private final ResumeRepository resumes;
    private final ResumeClaimRepository claims;
    private final ChunkStore chunks;

    private static final String NOTES_INSTRUCTION =
            "It is a passage from the candidate's OWN study material and is the source of truth for this "
            + "question. Judge correctness and completeness against it. Credit a point that is right even when "
            + "it is worded differently, and never penalise correct knowledge that goes beyond the passage, but "
            + "if the answer contradicts the passage, correctness must be low. For this question the example "
            + "answer SHOULD state the actual facts from the passage (this overrides the 'shape only' rule above).";

    private static final String RESUME_INSTRUCTION =
            "It is the line from the candidate's own resume that this question is testing. Judge whether the "
            + "answer genuinely backs that line up with the specifics a person who really did it would know. If "
            + "they cannot explain what their resume claims, the ownership / depth / correctness dimensions must "
            + "be low however fluent they sound. The resume line is the claim under test, not proof of it.";

    /** A Study question on a subject with no upload: there is no passage, so say what "correct" means. */
    private static final String SUBJECT_INSTRUCTION =
            "KNOWLEDGE CHECK WITHOUT A REFERENCE: there is no reference text for this question. Wherever a "
            + "dimension mentions \"the material\", judge against accepted, standard textbook knowledge of the "
            + "subject instead. For this question the example answer SHOULD state the actual facts (this "
            + "overrides the 'shape only' rule above).";

    /** Guidance + reference for the evaluator, or null when the question needs neither. */
    public Grounding referenceFor(Question q) {
        Grounding base = sourceGrounding(q);
        if (base == null && q.getQuestionType() == com.preppal.interview.InterviewType.KNOWLEDGE) {
            base = new Grounding(SUBJECT_INSTRUCTION, null);
        }
        if (q.getMarks() == null) return base;
        String marks = marksInstruction(q.getMarks());
        return base == null ? new Grounding(marks, null)
                : new Grounding(base.instruction() + "\n" + marks, base.text());
    }

    /** Exam style: the length and depth a question's marks call for — so 2 marks isn't graded like 10. */
    static String marksInstruction(int marks) {
        String expected = marks <= 2
                ? "two or three precise sentences: a correct definition or the key point, with a brief example where it helps"
                : marks <= 5
                    ? "a short paragraph making four or five distinct, correct points, with an example"
                    : "a structured long answer covering several aspects: what it is, how it works, an example, "
                      + "and a comparison, trade-off or limitation";
        return "EXAM QUESTION worth " + marks + " marks. A full-marks answer is " + expected + ". Judge "
                + "completeness against what a " + marks + "-mark answer needs: do not demand more than that, "
                + "never reward padding, and score completeness low when an answer is too thin for " + marks
                + " marks. Write the example answer at the length a " + marks + "-mark answer should be.";
    }

    private Grounding sourceGrounding(Question q) {
        if (q.getSourceChunkId() != null) {
            return chunks.byIds(List.of(q.getSourceChunkId())).stream().findFirst()
                    .map(c -> new Grounding(NOTES_INSTRUCTION,
                            TextCleaner.defuseTags((c.heading() == null ? "" : c.heading() + "\n") + c.content())))
                    .orElse(null);
        }
        if (q.getClaimId() != null) {
            return claims.findById(q.getClaimId())
                    .map(c -> new Grounding(RESUME_INSTRUCTION, TextCleaner.defuseTags(c.line())))
                    .orElse(null);
        }
        return null;
    }

    /** question id → its source, for the questions that have one (two queries, however many questions). */
    public Map<UUID, SourceDto> sourcesFor(Collection<Question> questions) {
        List<UUID> chunkIds = questions.stream().map(Question::getSourceChunkId).filter(Objects::nonNull).distinct().toList();
        List<UUID> claimIds = questions.stream().map(Question::getClaimId).filter(Objects::nonNull).distinct().toList();
        if (chunkIds.isEmpty() && claimIds.isEmpty()) return Map.of();

        Map<UUID, ChunkStore.StoredChunk> chunkById = chunks.byIds(chunkIds).stream()
                .collect(Collectors.toMap(ChunkStore.StoredChunk::id, Function.identity()));
        Map<UUID, ResumeClaim> claimById = claimIds.isEmpty() ? Map.of()
                : claims.findAllById(claimIds).stream().collect(Collectors.toMap(ResumeClaim::getId, Function.identity()));

        Map<UUID, SourceDto> out = new HashMap<>();
        for (Question q : questions) {
            SourceDto src = null;
            if (q.getSourceChunkId() != null) {
                ChunkStore.StoredChunk c = chunkById.get(q.getSourceChunkId());
                if (c != null) src = new SourceDto("NOTES", sectionLabel(c), TextCleaner.excerpt(c.content(), 420));
            } else if (q.getClaimId() != null) {
                ResumeClaim c = claimById.get(q.getClaimId());
                if (c != null) src = new SourceDto("RESUME", c.getLabel(), c.getDetail());
            }
            if (src != null) out.put(q.getId(), src);
        }
        return out;
    }

    public SourceDto sourceFor(Question q) {
        return sourcesFor(List.of(q)).get(q.getId());
    }

    /** A user-facing name for a passage: its heading, or "Part N" when the notes had none there. */
    public static String sectionLabel(ChunkStore.StoredChunk c) {
        return c.heading() != null ? c.heading() : "Part " + c.ordinal();
    }

    /** A user's resume ready for a prompt: the delimited text + its numbered claims. */
    public record ResumePack(String headlineRole, String block, List<ResumeClaim> claims) {
        /** Claim for a 1-based number the model returned; null if it's out of range. */
        public ResumeClaim claim(Integer number) {
            return number == null || number < 1 || number > claims.size() ? null : claims.get(number - 1);
        }
    }

    public Optional<ResumePack> resumePack(UUID userId) {
        return resumes.findById(userId).map(r -> {
            // Hidden highlights are left out everywhere questions are written, so they are never asked about.
            List<ResumeClaim> cs = claims.findByUserIdOrderByOrdinalAsc(userId).stream()
                    .filter(c -> !c.isHidden()).toList();
            return new ResumePack(r.getHeadlineRole(), block(r, cs), cs);
        });
    }

    private static String block(Resume r, List<ResumeClaim> cs) {
        String text = r.getContent().length() > RESUME_PROMPT_CHARS
                ? r.getContent().substring(0, RESUME_PROMPT_CHARS) : r.getContent();
        StringBuilder sb = new StringBuilder("<resume>\n").append(TextCleaner.defuseTags(text)).append("\n</resume>");
        if (!cs.isEmpty()) {
            sb.append("\n\nCLAIMS:\n");
            for (int i = 0; i < cs.size(); i++) {
                sb.append(i + 1).append(". [").append(cs.get(i).getKind()).append("] ")
                        .append(TextCleaner.defuseTags(cs.get(i).line())).append('\n');
            }
        }
        return sb.toString().strip();
    }
}
