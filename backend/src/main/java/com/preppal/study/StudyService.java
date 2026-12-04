package com.preppal.study;

import com.preppal.ai.AiService;
import com.preppal.ai.GeneratedQuestion;
import com.preppal.common.InvalidInputException;
import com.preppal.grounding.GroundingService;
import com.preppal.ingest.TextCleaner;
import com.preppal.interview.InterviewService;
import com.preppal.interview.InterviewType;
import com.preppal.interview.Question;
import com.preppal.interview.QuestionRepository;
import com.preppal.interview.SessionPlan;
import com.preppal.interview.dto.InterviewDto;
import com.preppal.study.ChunkStore.StoredChunk;
import com.preppal.user.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Study: upload your notes, say which portion, get asked about it out loud, and have each answer
 * scored against what your notes actually say.
 *
 * This is the RAG pipeline:
 *   ingest    → read text → split into passages → embed each passage → store (pgvector + tsvector)
 *   retrieve  → the topic the user typed is embedded and matched to passages by MEANING, fused with a
 *               keyword match (hybrid search), so "normal forms" finds the passage on "1NF, 2NF, 3NF"
 *   augment   → the retrieved passages go into the prompt that writes the questions, and each question's
 *               own passage goes into the prompt that scores the answer
 *   generate  → questions, scores, feedback and an example answer that come from the notes, not from
 *               the model's memory
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StudyService {

    static final int MAX_DOCUMENTS = 5;
    /** Below this there isn't enough to ask about. */
    static final int MIN_CHARS = 600;
    /** ≈35 pages. Also keeps one upload inside the embedding API's free per-minute token budget. */
    static final int MAX_CHARS = 100_000;
    static final int MAX_QUESTIONS = 8;

    /** How many candidates each side of the hybrid search contributes before fusion. */
    private static final int POOL = 12;
    /** Reciprocal Rank Fusion constant (the standard 60): score = Σ 1 / (K + rank). */
    private static final int RRF_K = 60;
    /**
     * Semantic matches are kept only while they stay close to the best one and under an absolute
     * ceiling — a vector search always returns its nearest neighbours, even for a topic the notes
     * never mention, so without a cut-off "quiz me on photosynthesis" would happily quiz DBMS notes.
     */
    // Calibrated on one sample (DBMS notes, 7 passages, gemini-embedding-001 at 768 dims): the passage a
    // topic is really about scored 0.23-0.31, loosely related ones 0.33-0.36, unrelated ones 0.39+, and an
    // off-topic query ("photosynthesis") scored 0.46 at best. Re-measure if the embedding model changes.
    private static final double MAX_DISTANCE = 0.38;
    private static final double MARGIN_FROM_BEST = 0.04;
    /** A topic that matches few passages can still fill a round: up to this many questions per passage. */
    private static final int QUESTIONS_PER_PASSAGE = 3;

    /** A section scored at or above this is "solid" (the same band every score colour in the app uses). */
    private static final int SOLID_FROM = 70;

    private final StudyDocumentRepository documents;
    private final ChunkStore chunks;
    private final EmbeddingClient embeddings;
    private final QuestionRepository questions;
    private final AiService ai;
    private final com.preppal.ai.StaticQuestionBank bank;
    private final InterviewService interviews;
    private final TransactionTemplate tx;

    // ── Ingest ──────────────────────────────────────────────────────────────
    public StudyDto.Detail create(User user, String title, String rawText) {
        if (documents.countByUserId(user.getId()) >= MAX_DOCUMENTS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already have " + MAX_DOCUMENTS + " sets of notes. Delete one before adding another.");
        }
        String text = TextCleaner.normalize(rawText);
        if (text.length() < MIN_CHARS) {
            throw new InvalidInputException("There's too little text there to ask questions about. If it's a scanned "
                    + "PDF, upload a text-based one or paste the text instead.");
        }
        if (text.length() > MAX_CHARS) {
            throw new InvalidInputException("That's a big one: Acely takes up to about 35 pages per upload. "
                    + "Split it and upload one chapter at a time.");
        }

        // Drop passages with nothing to ask about (contents pages, reference lists), then renumber.
        List<TextChunker.Chunk> kept = TextChunker.usefulChunks(text);
        if (kept.isEmpty()) throw new InvalidInputException("We couldn't find readable text in that: try pasting it instead.");

        // Embed BEFORE opening a transaction (no DB connection held across the API call). A failure
        // here is not fatal: the notes are stored without vectors and searched by keyword.
        List<float[]> vectors = embeddings.embedDocuments(user.getId(), kept.stream().map(StudyService::embedText).toList());

        StudyDocument doc = new StudyDocument(user.getId(), cleanTitle(title), text.length(), kept.size());
        doc.setEmbedded(vectors != null);
        tx.executeWithoutResult(status -> {
            documents.saveAndFlush(doc);
            for (int i = 0; i < kept.size(); i++) {
                chunks.insert(doc.getId(), kept.get(i), vectors == null ? null : vectors.get(i));
            }
        });
        return detail(user, doc.getId());
    }

    /** What gets embedded for a passage: its heading carries context the body often leaves implicit. */
    private static String embedText(TextChunker.Chunk c) {
        return (c.heading() == null ? "" : c.heading() + "\n") + c.content();
    }

    private static String cleanTitle(String title) {
        String t = title == null ? "" : title.replaceAll("(?i)\\.(pdf|docx|txt|md)$", "")
                .replaceAll("[_]+", " ").replaceAll("\\s+", " ").strip();
        if (t.isEmpty()) t = "My notes";
        return t.length() <= 160 ? t : t.substring(0, 160);
    }

    @Transactional
    public void delete(User user, UUID id) {
        documents.delete(owned(user, id));   // chunks cascade; past sessions keep their reports, unlinked
    }

    // ── Read: list + mastery map ────────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<StudyDto.Summary> list(User user) {
        List<StudyDocument> docs = documents.findByUserIdOrderByCreatedAtDesc(user.getId());
        if (docs.isEmpty()) return List.of();
        Map<UUID, Integer> latest = latestScoreByChunk(user.getId());
        Map<UUID, List<UUID>> ids = chunks.idsByDocument(docs.stream().map(StudyDocument::getId).toList());
        List<StudyDto.Summary> out = new ArrayList<>();
        for (StudyDocument d : docs) {
            List<UUID> mine = ids.getOrDefault(d.getId(), List.of());
            int covered = 0, solid = 0;
            for (UUID id : mine) {
                Integer s = latest.get(id);
                if (s != null) covered++;
                if (s != null && s >= 70) solid++;
            }
            out.add(new StudyDto.Summary(d.getId(), d.getTitle(), d.getCreatedAt(), mine.size(), covered, solid));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public StudyDto.Detail detail(User user, UUID id) {
        StudyDocument d = owned(user, id);
        Map<UUID, Integer> latest = latestScoreByChunk(user.getId());
        List<StudyDto.Section> map = new ArrayList<>();
        int covered = 0, solid = 0;
        for (StoredChunk c : chunks.byDocument(id)) {
            Integer s = latest.get(c.id());
            if (s != null) covered++;
            if (s != null && s >= 70) solid++;
            map.add(new StudyDto.Section(c.id(), c.ordinal(), GroundingService.sectionLabel(c),
                    TextCleaner.excerpt(c.content(), 150), statusFor(s), s));
        }
        return new StudyDto.Detail(d.getId(), d.getTitle(), d.getCreatedAt(), map.size(), covered, solid,
                d.isEmbedded(), Math.max(1, Math.min(5, map.size())), map);
    }

    /** chunk id → the latest score on it (the query returns oldest first, so the last write wins). */
    private Map<UUID, Integer> latestScoreByChunk(UUID userId) {
        Map<UUID, Integer> latest = new HashMap<>();
        for (Question q : questions.scoredNotesQuestions(userId)) latest.put(q.getSourceChunkId(), q.getScore());
        return latest;
    }

    /** The app-wide score bands (green ≥70 · amber 40–69 · red <40). */
    static String statusFor(Integer score) {
        if (score == null) return "UNTESTED";
        if (score >= 70) return "SOLID";
        if (score >= 40) return "SHAKY";
        return "WEAK";
    }

    // ── How a round is asked: interview style, or an exam paper with marks ───
    /** One question to write: where it comes from (null for a subject round) and what it is worth (null = interview style). */
    record Slot(StoredChunk chunk, Integer marks) {
    }

    /**
     * Exam style → the marks of each question on the paper, smallest first (Section A, B, C…).
     * Interview style → null.
     */
    static List<Integer> marksPlan(StudyDto.StartRequest req) {
        if (req == null || !req.exam()) return null;
        List<Integer> plan = new ArrayList<>();
        addMarks(plan, 2, req.twoMark());
        addMarks(plan, 5, req.fiveMark());
        addMarks(plan, 10, req.tenMark());
        if (plan.isEmpty()) throw new InvalidInputException("Add at least one question to your paper.");
        if (plan.size() > MAX_QUESTIONS) {
            throw new InvalidInputException("A paper can have up to " + MAX_QUESTIONS + " questions: remove a few.");
        }
        return plan;
    }

    private static void addMarks(List<Integer> plan, int marks, Integer howMany) {
        for (int i = 0; howMany != null && i < Math.min(howMany, MAX_QUESTIONS + 1); i++) plan.add(marks);
    }

    private static String cleanTopic(String topic) {
        String t = topic == null ? "" : topic.replaceAll("\\s+", " ").strip();
        return t.length() > 200 ? t.substring(0, 200) : t;
    }

    // ── Start a session on uploaded notes ───────────────────────────────────
    public InterviewDto start(User user, UUID id, StudyDto.StartRequest req) {
        StudyDocument doc = tx.execute(status -> owned(user, id));
        interviews.assertQuota(user);   // before spending AI calls

        List<StoredChunk> all = tx.execute(status -> chunks.byDocument(id));
        if (all == null || all.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "These notes have no readable sections: try uploading them again.");
        }
        List<Integer> marks = marksPlan(req);
        int wanted = marks != null ? marks.size()
                : req == null || req.count() == null ? Math.min(5, all.size()) : req.count();
        // How many DIFFERENT passages to draw on. An exam paper may ask more questions than there are
        // passages (short notes) — then a passage is used for more than one question.
        int distinct = Math.max(1, Math.min(Math.min(wanted, MAX_QUESTIONS), all.size()));
        String topic = cleanTopic(req == null ? null : req.topic());

        // "ranked": the passages to ask from, best first — most relevant to the topic, or (for a mix) richest.
        List<StoredChunk> ranked;
        UUID sectionId = req == null ? null : req.sectionId();
        StoredChunk chosen = sectionId == null ? null
                : all.stream().filter(c -> c.id().equals(sectionId)).findFirst().orElse(null);
        if (chosen != null) {
            // They tapped a section on the map: ask from exactly that one. (Searching for its heading
            // as text could land on a different passage that happens to use the same words.)
            ranked = List.of(chosen);
        } else if (topic.isEmpty()) {
            Map<UUID, Integer> latest = latestScoreByChunk(user.getId());
            String focus = req == null || req.focus() == null ? "" : req.focus().trim().toUpperCase();
            List<StoredChunk> pool;
            if (focus.equals("NEW")) {
                // Cover new ground: only sections never asked about, spread through the notes.
                List<StoredChunk> untried = all.stream().filter(c -> !latest.containsKey(c.id())).toList();
                if (untried.isEmpty()) throw new InvalidInputException("You've been asked about every section already. Try “Revise weak sections” or the recommended mix.");
                pool = smartMix(untried, Map.of(), Math.min(distinct, untried.size()));
            } else if (focus.equals("WEAK")) {
                // Revise: only sections answered below "solid" (70), weakest first.
                pool = all.stream().filter(c -> latest.containsKey(c.id()) && latest.get(c.id()) < SOLID_FROM)
                        .sorted(Comparator.comparingInt((StoredChunk c) -> latest.get(c.id())).thenComparingInt(StoredChunk::ordinal))
                        .limit(distinct).toList();
                if (pool.isEmpty()) throw new InvalidInputException("No weak sections to revise yet. Try “Cover new sections” or the recommended mix.");
            } else {
                pool = smartMix(all, latest, distinct);
            }
            ranked = pool.stream()
                    .sorted(Comparator.comparingInt((StoredChunk c) -> c.content().length()).reversed()).toList();
        } else {
            ranked = retrieve(user.getId(), doc, all, topic, distinct);
            if (ranked.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "We couldn't find “" + topic + "” in these notes. Try different words, or leave it blank for a mix.");
            }
        }
        List<StoredChunk> picked = ranked.stream().sorted(Comparator.comparingInt(StoredChunk::ordinal)).toList();   // reading order

        // One slot per question, cycling through the passages best-first, so the questions worth the
        // most land on the passages that can carry them. A paper then runs short → long; a round runs
        // in reading order.
        List<Integer> largestFirst = marks == null ? null : new ArrayList<>(marks);
        if (largestFirst != null) Collections.reverse(largestFirst);
        int questionCount = marks != null ? marks.size()
                : Math.min(Math.max(1, Math.min(wanted, MAX_QUESTIONS)), ranked.size() * QUESTIONS_PER_PASSAGE);
        List<Slot> slots = new ArrayList<>();
        for (int i = 0; i < questionCount; i++) {
            slots.add(new Slot(ranked.get(i % ranked.size()), largestFirst == null ? null : largestFirst.get(i)));
        }
        slots.sort(Comparator.comparingInt((Slot s) -> s.marks() == null ? 0 : s.marks())
                .thenComparingInt(s -> s.chunk().ordinal()));

        // Augment: the passages go into the generation prompt as numbered, delimited data, followed by
        // the plan saying which passage (and how many marks) each question is for.
        StringBuilder material = new StringBuilder();
        for (int i = 0; i < picked.size(); i++) {
            StoredChunk c = picked.get(i);
            material.append("<passage number=\"").append(i + 1).append("\">\n")
                    .append(c.heading() == null ? "" : TextCleaner.defuseTags(c.heading()) + "\n")
                    .append(TextCleaner.defuseTags(c.content()))
                    .append("\n</passage>\n\n");
        }
        material.append("QUESTION PLAN:\n");
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            material.append(i + 1).append(". passage ").append(picked.indexOf(s.chunk()) + 1)
                    .append(s.marks() == null ? "" : ": " + s.marks() + " marks").append('\n');
        }

        var level = interviews.recentLevel(user.getId());
        List<GeneratedQuestion> generated = ai.generateFromPassages(user.getId(), doc.getTitle(), level,
                material.toString().strip(), marks != null,
                req != null && req.readyMadeOk() ? () -> offlineQuestions(slots) : null);

        // One question per plan line; a line the model skipped (nothing teachable there) simply has none.
        Map<Integer, String> textBySlot = bySlot(generated, slots.size());
        // Nothing usable came back → the whole round is written offline. For an exam paper, also fill any
        // single question the model left out: the paper the user built must keep every question and mark.
        // (An interview-style round may drop a passage with nothing teachable in it.)
        boolean readyMadeOk = req != null && req.readyMadeOk();
        if (textBySlot.isEmpty() && !readyMadeOk) throw new com.preppal.ai.AiBusyException();   // nothing usable, and they did not choose ready-made
        if (textBySlot.isEmpty() || marks != null) {
            for (Map.Entry<Integer, String> e : bySlot(offlineQuestions(slots), slots.size()).entrySet()) {
                textBySlot.putIfAbsent(e.getKey(), e.getValue());
            }
        }
        List<SessionPlan.Item> items = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            String text = textBySlot.get(i + 1);
            if (text != null) {
                items.add(new SessionPlan.Item(text, InterviewType.KNOWLEDGE, null, slots.get(i).chunk().id(), slots.get(i).marks()));
            }
        }
        return interviews.createPlanned(user,
                new SessionPlan(doc.getTitle(), InterviewType.KNOWLEDGE, level, "NOTES", doc.getId(), items));
    }

    // ── Start a session on a subject, with no upload ────────────────────────
    // Freshers are asked concept questions on core subjects (OS, DBMS, Networks, OOP…) whether or not
    // they have notes to hand. There is nothing to retrieve here, so this is NOT RAG: the questions come
    // from the model's knowledge of the subject and answers are judged against standard knowledge of it.
    // Uploading notes is the grounded path; the screen says which one you're on.
    public InterviewDto startSubject(User user, StudyDto.SubjectRequest req) {
        String subject = req == null || req.subject() == null ? "" : req.subject().replaceAll("\\s+", " ").strip();
        if (subject.length() < 2) throw new InvalidInputException("Pick a subject, or type one.");
        if (subject.length() > 80) throw new InvalidInputException("Keep the subject short: like “Operating Systems”. Put the details in the topic box.");
        interviews.assertQuota(user);   // before spending AI calls

        StudyDto.StartRequest how = req.how();
        List<Integer> marks = marksPlan(how);
        int count = marks != null ? marks.size()
                : Math.max(1, Math.min(how.count() == null ? 5 : how.count(), MAX_QUESTIONS));
        String topic = cleanTopic(how.topic());

        List<Slot> slots = new ArrayList<>();
        for (int i = 0; i < count; i++) slots.add(new Slot(null, marks == null ? null : marks.get(i)));

        // What they've already been asked on this subject, so each round covers new ground.
        List<String> asked = questions.askedOnSubject(user.getId(), subject,
                org.springframework.data.domain.PageRequest.of(0, 24));

        StringBuilder request = new StringBuilder("SUBJECT: ").append(subject)
                .append("\nTOPIC: ").append(topic.isEmpty() ? "(none: cover the most commonly asked concepts of the subject)" : topic)
                .append("\n\nALREADY ASKED:\n");
        if (asked.isEmpty()) request.append("(nothing yet)\n");
        for (String a : asked) request.append("- ").append(TextCleaner.excerpt(a, 160)).append('\n');
        request.append("\nQUESTION PLAN:\n");
        for (int i = 0; i < slots.size(); i++) {
            request.append(i + 1).append(". ").append(slots.get(i).marks() == null ? "one question" : slots.get(i).marks() + " marks").append('\n');
        }

        var level = interviews.recentLevel(user.getId());
        List<GeneratedQuestion> generated = ai.generateConcept(user.getId(), level, request.toString().strip(),
                marks != null, how.readyMadeOk() ? () -> offlineSubjectQuestions(subject, topic, slots) : null);

        Map<Integer, String> textBySlot = bySlot(generated, slots.size());
        if (textBySlot.isEmpty() && !how.readyMadeOk()) throw new com.preppal.ai.AiBusyException();   // nothing usable, and they did not choose ready-made
        // Every question asked for is delivered: a single one the model left out is filled offline.
        for (Map.Entry<Integer, String> e : bySlot(offlineSubjectQuestions(subject, topic, slots), slots.size()).entrySet()) {
            textBySlot.putIfAbsent(e.getKey(), e.getValue());
        }
        List<SessionPlan.Item> items = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            String text = textBySlot.get(i + 1);
            if (text != null) items.add(new SessionPlan.Item(text, InterviewType.KNOWLEDGE, null, null, slots.get(i).marks()));
        }
        return interviews.createPlanned(user,
                new SessionPlan(subject, InterviewType.KNOWLEDGE, level, "SUBJECT", null, items));
    }

    /** plan line number → question text, keeping the first question returned for each valid line. */
    private static Map<Integer, String> bySlot(List<GeneratedQuestion> generated, int slots) {
        Map<Integer, String> out = new LinkedHashMap<>();
        for (GeneratedQuestion g : generated) {
            if (g.ref() != null && g.ref() >= 1 && g.ref() <= slots) out.putIfAbsent(g.ref(), g.text());
        }
        return out;
    }

    /** Deterministic notes questions for when every AI provider is down — a session can always start. */
    private static List<GeneratedQuestion> offlineQuestions(List<Slot> slots) {
        List<GeneratedQuestion> out = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            StoredChunk c = slots.get(i).chunk();
            Integer marks = slots.get(i).marks();
            String about = c.heading() != null
                    ? "“" + c.heading().replace(" (cont.)", "") + "”"
                    : "this part of your notes: “" + TextCleaner.excerpt(c.content(), 90) + "”";
            String text = marks == null ? "Explain, in your own words, the key ideas of " + about + "."
                    : marks <= 2 ? "Briefly state the single most important idea of " + about + "."
                    : marks <= 5 ? "Explain " + about + " with an example."
                    : "Explain " + about + " in detail, covering each of its main points.";
            out.add(new GeneratedQuestion(text, InterviewType.KNOWLEDGE, i + 1));
        }
        return out;
    }

    /** Ready-made subject questions: the standard questions of a built-in subject, on the topic if one was chosen. */
    private List<GeneratedQuestion> offlineSubjectQuestions(String subject, String topic, List<Slot> slots) {
        List<String> texts = bank.forSubject(subject, topic, slots.stream().map(Slot::marks).toList());
        List<GeneratedQuestion> out = new ArrayList<>();
        for (int i = 0; i < texts.size(); i++) out.add(new GeneratedQuestion(texts.get(i), InterviewType.KNOWLEDGE, i + 1));
        return out;
    }

    // ── Retrieve: hybrid search (vector + keyword), fused with Reciprocal Rank Fusion ──
    List<StoredChunk> retrieve(UUID userId, StudyDocument doc, List<StoredChunk> all, String topic, int k) {
        if (!doc.isEmbedded()) backfillEmbeddings(userId, doc);

        // Semantic side: nearest passages by meaning, cut off where they stop being about the topic.
        List<UUID> semantic = new ArrayList<>();
        float[] queryVector = doc.isEmbedded() ? embeddings.embedQuery(userId, topic) : null;
        if (queryVector != null) {
            List<ChunkStore.Hit> hits = tx.execute(status -> chunks.nearest(doc.getId(), queryVector, POOL));
            if (hits != null && !hits.isEmpty()) {
                double best = hits.get(0).distance();
                for (ChunkStore.Hit h : hits) {
                    if (h.distance() <= MAX_DISTANCE && h.distance() <= best + MARGIN_FROM_BEST) semantic.add(h.id());
                }
                log.debug("notes search '{}': best distance {}, kept {}/{} semantic hits; all distances {}", topic, best,
                        semantic.size(), hits.size(), hits.stream().map(h -> String.format("%.3f", h.distance())).toList());
            }
        }
        // Keyword side: exact terms (names, acronyms) that embeddings can blur — and the whole search
        // when embeddings are unavailable.
        List<UUID> lexical = tx.execute(status -> chunks.keyword(doc.getId(), topic, POOL));

        log.debug("notes search '{}': {} keyword hits", topic, lexical == null ? 0 : lexical.size());

        // When the meaning search found the topic, keyword matches only re-rank what it found: a passage
        // that merely mentions the word ("indexed" inside the Joins section) is not about the topic.
        // When it found nothing (embeddings down, or an exact name they blur), keywords carry the search.
        List<UUID> keywordSide = lexical == null ? List.of() : lexical;
        if (!semantic.isEmpty()) keywordSide = keywordSide.stream().filter(semantic::contains).toList();

        List<UUID> fused = fuse(List.of(semantic, keywordSide));
        Map<UUID, StoredChunk> byId = new HashMap<>();
        for (StoredChunk c : all) byId.put(c.id(), c);
        return fused.stream().map(byId::get).filter(java.util.Objects::nonNull).limit(k).toList();
    }

    /**
     * Reciprocal Rank Fusion: each list votes 1/(K + rank) for its items; items found by both lists
     * rise to the top. It needs only ranks, so the two searches' incomparable scores never have to be
     * put on one scale.
     */
    static List<UUID> fuse(List<List<UUID>> rankings) {
        Map<UUID, Double> score = new LinkedHashMap<>();
        for (List<UUID> ranking : rankings) {
            for (int i = 0; i < ranking.size(); i++) {
                score.merge(ranking.get(i), 1.0 / (RRF_K + i + 1), Double::sum);
            }
        }
        return score.entrySet().stream()
                .sorted(Map.Entry.<UUID, Double>comparingByValue().reversed())
                .map(Map.Entry::getKey).toList();
    }

    /** Notes saved while embeddings were down get their vectors on the next topic search. */
    private void backfillEmbeddings(UUID userId, StudyDocument doc) {
        List<StoredChunk> missing = tx.execute(status -> chunks.withoutEmbedding(doc.getId()));
        if (missing == null || missing.isEmpty()) return;
        List<float[]> vectors = embeddings.embedDocuments(userId, missing.stream()
                .map(c -> (c.heading() == null ? "" : c.heading() + "\n") + c.content()).toList());
        if (vectors == null) return;   // still unavailable — keyword search carries this one
        tx.executeWithoutResult(status -> {
            for (int i = 0; i < missing.size(); i++) chunks.setEmbedding(missing.get(i).id(), vectors.get(i));
            doc.setEmbedded(true);
            documents.save(doc);
        });
    }

    /**
     * No topic given → cover the notes: sections never asked come first, spread evenly through the
     * document; once everything has been asked, the weakest sections come back.
     */
    static List<StoredChunk> smartMix(List<StoredChunk> all, Map<UUID, Integer> latest, int count) {
        List<StoredChunk> untested = all.stream().filter(c -> !latest.containsKey(c.id())).toList();
        List<StoredChunk> picked = new ArrayList<>();
        if (untested.size() >= count) {
            // evenly spaced through the untested sections, in reading order
            for (int i = 0; i < count; i++) picked.add(untested.get((int) ((long) i * untested.size() / count)));
            return picked;
        }
        picked.addAll(untested);
        all.stream().filter(c -> latest.containsKey(c.id()))
                .sorted(Comparator.comparingInt((StoredChunk c) -> latest.get(c.id())).thenComparingInt(StoredChunk::ordinal))
                .limit(count - picked.size())
                .forEach(picked::add);
        return picked;
    }

    private StudyDocument owned(User user, UUID id) {
        return documents.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notes not found"));
    }
}
