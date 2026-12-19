create extension if not exists citext;

-- Bảng đăng ký sự kiện của Spring Modulith (đảm bảo listener giữa các module không mất sự kiện).
create table event_publication (
    id                     uuid primary key,
    listener_id            text        not null,
    event_type             text        not null,
    serialized_event       text        not null,
    publication_date       timestamptz not null,
    completion_date        timestamptz,
    last_resubmission_date timestamptz,
    completion_attempts    integer     not null default 0,
    status                 text
);
create index event_publication_incomplete_idx on event_publication (completion_date, publication_date);

create table event_publication_archive (like event_publication including all);
