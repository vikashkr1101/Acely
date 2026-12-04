-- "Upcoming Interview": one prep plan for one upcoming interview, written by a single AI call from the
-- job description and the user's resume. The plan's steps are short rounds built from the questions
-- saved here, so starting a step never needs another AI call.
create table interview_plans (
    id           uuid         primary key,
    user_id      uuid         not null references users (id) on delete cascade,
    role         varchar(160) not null,
    company      varchar(120),
    jd           text         not null,
    days_left    int          not null,          -- when the interview is: 0 today, 1 tomorrow, 3 in a few days, 7 next week or later
    used_resume  boolean      not null,
    ready_made   boolean      not null default false,  -- true = the AI was busy; built from ready-made questions
    brief_json   text         not null,          -- topics, matches, gaps, introduction, questions, questions to ask
    source_hash  varchar(64)  not null,          -- same role + job + resume + time => the saved plan is reused
    created_at   timestamptz  not null default now()
);
create index idx_interview_plans_user on interview_plans (user_id, created_at);

-- A round started from a plan step. origin = 'PLAN'.
alter table interview_sessions add column plan_id uuid references interview_plans (id) on delete set null;
alter table interview_sessions add column plan_step int;
create index idx_sessions_plan on interview_sessions (plan_id);
