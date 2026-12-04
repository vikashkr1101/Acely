-- V19: Resume Defense + Study (notes) — grounded questions and scoring.
-- Strictly ADDITIVE: new tables + nullable columns. Every existing session/question stays valid.
--
-- Files are never stored — only the text we read out of them (see docs/ARCHITECTURE.md).

-- pgvector lives inside the Postgres we already run (Neon ships it) — no extra service.
create extension if not exists vector;

-- ── Resume: one per user (parsed text only) ─────────────────────────────────
create table resumes (
    user_id       uuid         primary key references users (id) on delete cascade,
    file_name     varchar(160),
    headline_role varchar(160),                 -- the role the resume targets (AI-read, used as the session role)
    content       text         not null,        -- contact details are redacted before this is stored
    updated_at    timestamptz  not null default now()
);

-- ── Resume claims: the lines an interviewer would test ──────────────────────
create table resume_claims (
    id         uuid         primary key,
    user_id    uuid         not null references users (id) on delete cascade,
    ordinal    int          not null,
    kind       varchar(20)  not null,           -- PROJECT | SKILL | EXPERIENCE | ACHIEVEMENT
    label      varchar(160) not null,
    detail     text,
    created_at timestamptz  not null default now()
);
create index idx_resume_claims_user on resume_claims (user_id, ordinal);

-- ── Study documents (notes) + their chunks ──────────────────────────────────
create table documents (
    id          uuid         primary key,
    user_id     uuid         not null references users (id) on delete cascade,
    title       varchar(160) not null,
    char_count  int          not null,
    chunk_count int          not null,
    embedded    boolean      not null default false,   -- false = embeddings unavailable → keyword search only
    created_at  timestamptz  not null default now()
);
create index idx_documents_user on documents (user_id, created_at);

create table document_chunks (
    id          uuid         primary key,
    document_id uuid         not null references documents (id) on delete cascade,
    ordinal     int          not null,
    heading     varchar(200),
    content     text         not null,
    embedding   vector(768),                            -- null until embedded
    -- keyword side of the hybrid search (also the fallback when embeddings are down)
    tsv         tsvector generated always as
                    (to_tsvector('english', coalesce(heading, '') || ' ' || content)) stored
);
create index idx_document_chunks_doc on document_chunks (document_id, ordinal);
create index idx_document_chunks_tsv on document_chunks using gin (tsv);
-- No ANN (HNSW) index on purpose: every search is filtered to ONE document (a few dozen chunks),
-- where an exact scan is both faster and exact. Add one only if cross-document search arrives.

-- ── Link sessions/questions to what they are grounded in ────────────────────
alter table interview_sessions add column origin      varchar(20);   -- null | RESUME | NOTES
alter table interview_sessions add column document_id uuid references documents (id) on delete set null;

alter table questions add column claim_id        uuid references resume_claims (id) on delete set null;
alter table questions add column source_chunk_id uuid references document_chunks (id) on delete set null;
create index idx_questions_claim on questions (claim_id);
create index idx_questions_source_chunk on questions (source_chunk_id);

-- ── Rubric for knowledge (notes) questions ──────────────────────────────────
insert into rubric (type, label, dimensions, axis_map, top_answer_guidance, band_anchors) values
(
  'KNOWLEDGE', 'Notes',
  '[{"key":"correctness","label":"Correctness","description":"Is what they said correct according to the reference material?","weight":0.40},{"key":"completeness","label":"Completeness","description":"Did they cover the key points the material makes about this?","weight":0.25},{"key":"understanding","label":"Understanding","description":"Do they explain it in their own words with the why or an example, rather than reciting?","weight":0.20},{"key":"communication","label":"Communication","description":"Is the explanation clear and well structured?","weight":0.15}]',
  '{"communication":["communication"],"technical_depth":["correctness","understanding"],"relevance":["completeness"],"clarity":["communication"]}',
  'A strong answer states the idea correctly, covers the key points the material makes about it, explains the why in the candidate''s own words (ideally with a small example), and is clearly structured.',
  'Score each dimension 0-100 against these bands: 0-40 missing, wrong or contradicts the material; 41-60 partly right but vague or missing key points; 61-75 correct but shallow or recited; 76-90 correct, covers the key points and shows real understanding; 91-100 exceptional, complete and clearly explained. Judge against what is fair for the candidate stated experience level.'
);
