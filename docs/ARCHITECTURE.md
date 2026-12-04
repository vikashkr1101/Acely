# Acely — Architecture

This document describes the implementation in the repository.

## What Acely is

A **free** AI mock-interview app that makes **Indian freshers interview-ready** —
practice, honest feedback, learning, progress. Positioning: *practice until you're
interview-ready — confidence follows.* The calm, encouraging tone is a **feature**,
not the pitch.

It is **not** a resume builder, a jobs board, a video-interview platform, or a
coding IDE.

## Stack

- **Backend:** Spring Boot 4 (Java 21), PostgreSQL with pgvector and full-text search, Flyway, Spring Data JPA / Hibernate, JWT auth.
- **Frontend:** Next.js 16 (App Router), React 19, TypeScript.
- **AI:** config-driven failover chain, usage logged to `ai_usage`.

## AI providers

The chat provider abstraction tries configured providers in order. The default
chain for question generation is **Groq → Gemini → Zhipu** (`AI_FAILOVER`).
The scoring chain is **Gemini → Groq → Zhipu** (`AI_FAILOVER_SCORE`).
The configured Gemini and Zhipu model defaults are `gemini-3.1-flash-lite`
and `glm-4.5-flash`.

Groq starts with `openai/gpt-oss-120b` and tries its configured fallback models
after a 429 or 404. The default model fallbacks are `openai/gpt-oss-20b` and
`qwen/qwen3.8-27b` (`GROQ_FALLBACK_MODELS`). The provider chain also has
configurable backoff retries for 429s through `AI_RETRY_429`.

### AI busy and ready-made questions

When configured providers fail to generate questions and no fallback was supplied,
the generation call throws `AiBusyException`. The Practice, Mock, Study and
Resume Defense start flows support retrying with `allowStandard` after the user
chooses ready-made questions. The backend can then supply questions from the
round's bank or construct questions from resume claims or notes sections, depending
on the setup. Readiness Checks exclude this opt-in. Scoring and report fallbacks
are handled separately.

## Resume and Study

- **Resume** reads uploaded documents, normalizes the extracted text and redacts
  contact details before claim extraction. Resume Defense generates questions
  grounded in the resume's claims. The Resume page uses claim-linked scores to
  show coverage and suggest what to work on. Practice and Mock can also include
  resume context when the user selects it.
- **Study** supports built-in subjects and uploaded notes. Rounds can use interview
  style or an exam paper with 2-, 5- and 10-mark questions. Notes rounds can target
  a specific section, retrieve passages for a topic or choose passages from the
  notes. The selected passage supplies the source material for the question and
  its evaluation.

### Notes ingestion and retrieval

1. Extract and normalize the uploaded text. Split it into heading-aware passages
   without overlap and filter low-value chunks before saving.
2. Store passages in PostgreSQL `document_chunks`, with a full-text `tsvector`
   and, when available, a 768-dimensional pgvector embedding. Document and query
   embeddings use the configured Gemini embedding model, `gemini-embedding-001`
   by default.
3. For topic searches, scope both searches to the selected document. Rank semantic
   hits by vector distance and keyword hits by PostgreSQL full-text rank. Filter
   weak semantic matches and combine the rankings with reciprocal rank fusion.
4. Use keyword results when embeddings are unavailable. If vectors could not be
   saved at upload, a later topic search retries embedding the missing passages.

## The evaluation pipeline

An answer is scored with one evaluation request. A failed provider attempt can
trigger retries or failover as described above.

```
generate question → user answers → single evaluate call → { scores + evidence + feedback + example answer }
```

`evaluateAnswer()` returns, in one call:

- **Per-dimension scores (0–100)**, each with a **required evidence quote** from the
  candidate's own answer. No unexplained numbers, ever.
- **Feedback** — written only *after* scoring, so the warm tone can't inflate the
  numbers. Leads with a real strength, then the one highest-leverage fix.
- **An example ("reference") answer** — educational only.

### Scoring rules (frozen)

- **Four canonical axes, always:** communication, technical depth, clarity,
  relevance. Always persisted so the report bars are never empty.
- **Scores are 0–100** with anchored bands + harsh calibration ("most real answers
  land 40–70; only genuinely strong answers exceed 80"). We keep 0–100, **not** a
  1–5 scale — the anchored bands + backend-computed overall already give the
  consistency a coarse scale is meant to buy, without losing granularity.
- **The overall is computed in the backend** — a weighted roll-up from the returned
  dimension scores. We never trust the model's own arithmetic.
- **Level-aware:** a fresher is judged against fresher expectations, not senior ones.
- **Type-aware rubrics:** each interview type (HR · Technical · Behavioral · Project)
  has its own rubric (dimensions + weights + evidence + band anchors), projected onto
  the canonical 4 via an axis map. Key matching is normalised (case/punctuation) so
  the model's casing can't silently drop a dimension.
- **Raw rubric JSON is stored** on each question for debugging and for the session
  pattern detection.

### Reference-answer rule (frozen)

The example answer teaches the *shape* of a strong answer — it is **not** a rewrite
of the candidate's life. The prompt forbids inventing specifics on their behalf: no
fake project names, company names, percentages, millisecond figures, record counts,
or production experience. They fill the shape with their own real work.

## Session analysis (instruction-driven)

After a session completes, one grounded analysis call produces:

- **Coach's note** — reads like a real, relatable human coach speaking to *you*:
  names a specific strength + the real thing holding you back, grounded in your
  actual answers and scores. No generic filler ("keep practising!").
- **What went well / Focus next** — the AI's grounded strengths and focus items.
- **Patterns we noticed** — cross-question habits a human interviewer would catch
  ("answers got vaguer as questions got harder", "structure stayed strong throughout"),
  from the per-question rubric dimensions + answer length + question order. This is
  where Acely beats a single overall score.

The AI supplies the specifics **within our rules — it never decides alone.** A
deterministic fallback covers the case where AI is down. The report and the
downloaded PDF both render this same analysis (screen and PDF read the same fields).

## Retry & scoring modes

- **Practice mode:** answer → feedback → retry the same question → compare
  first-vs-improved, delta tracked. Learning happens on the retry.
- **Interview mode:** answer everything uninterrupted, then batch-score at the end
  (paced to respect free-tier rate limits). The report can retry scoring answers
  saved while AI was unavailable, or start a new mock with fresh questions.
- Retries are stored as `answer_attempt` rows (question_id, attempt_no, transcript,
  score, rubric_json, feedback) — supports multiple retries + the improvement delta.

## Progress / analytics

- **Compare like-with-like only** — Technical vs Technical, never Technical vs HR.
  The dashboard filters by interview type so the student sees per-type progress.
- Cross-mock stats are **deterministic** (trends, coverage, retry-improvement delta,
  streak, weakest/strongest axis). Readiness is an honest rule-based indicator,
  never a fake precise "pass %".

## Prompts

- Every prompt is **versioned**; the version is stored with the session/answer.
- Output shape is a **fixed JSON schema** — it never changes between providers.

## Data model

```
users ──< interview_sessions ──< questions ──< answer_attempt
        (+ interview_type, experience_level, entry_mode,          (+ question_type,
           scoring_mode, prompt_version, analysis_json)              rubric_json, retry_of)
ai_usage  (provider, operation, success, fallback, latency, error)
rubric    (one per interview type: dimensions + weights + evidence + band anchors)
documents ──< document_chunks (ordinal, heading, content, embedding, full-text index)
resumes ──< resume_claims
```

Resume and notes ingestion store parsed content in PostgreSQL. The database must
support the pgvector extension for the notes schema.
The admin usage purge deletes `ai_usage` rows older than one day.

## Guardrails (how we avoid drifting)

- One AI evaluation call per answer unless a future requirement genuinely proves
  otherwise.
- Provider order and model configuration are environment-overridable.
- Every score carries evidence from the candidate's own answer.
- Reference answers are educational, never fabricated experience.
- Additive nullable migrations; legacy sessions always render.
- Prompts versioned; raw evaluation JSON stored.
- Prefer simple, maintainable code over clever code.
