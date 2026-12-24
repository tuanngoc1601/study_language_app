-- Kế hoạch 05: phiên luyện tập và câu hỏi (ảnh chụp prompt / answers lúc tạo phiên).
create table practice_sessions (
    id uuid primary key,
    user_id uuid not null references users (id) on delete cascade,
    direction text not null check (direction in ('vi-en','en-vi','mix')),
    scope text not null check (scope in ('today','week','all','hard','retry')),
    deck_ids uuid[] not null,
    source_session_id uuid null references practice_sessions (id) on delete set null,
    status text not null check (status in ('in_progress','finished')),
    question_count int not null,
    answered_count int not null default 0,
    score int null check (score between 0 and 100),
    started_at timestamptz not null,
    finished_at timestamptz null
);
create index practice_sessions_user_idx on practice_sessions (user_id, started_at desc);
create index practice_sessions_open_idx on practice_sessions (started_at) where status = 'in_progress';

create table practice_questions (
    id uuid primary key,
    session_id uuid not null references practice_sessions (id) on delete cascade,
    entry_id uuid null references entries (id) on delete set null,
    position int not null,
    direction text not null check (direction in ('vi-en','en-vi')),
    prompt text[] not null,
    answers text[] not null,
    first_typed text null,
    first_grade text null check (first_grade in ('correct','near','wrong')),
    attempts int not null default 0,
    last_typed text null,
    last_grade text null check (last_grade in ('correct','near','wrong')),
    queue_order int null,
    awaiting_next boolean not null default false,
    unique (session_id, position)
);
create index practice_questions_queue_idx on practice_questions (session_id, queue_order) where queue_order is not null;
