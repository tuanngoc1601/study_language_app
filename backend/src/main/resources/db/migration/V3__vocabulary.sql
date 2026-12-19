-- Từ vựng: bộ từ và từ. search_text là chữ đã gập dấu để tìm kiếm; en_keys là đáp án tiếng Anh đã chuẩn hóa để phát hiện trùng.

create extension if not exists pg_trgm;

create table decks (
    id          uuid primary key,
    user_id     uuid        not null references users (id) on delete cascade,
    name        text        not null,
    description text        not null default '',
    created_at  timestamptz not null,
    updated_at  timestamptz not null
);
create unique index decks_user_name_uq on decks (user_id, lower(name));

create table entries (
    id            uuid primary key,
    user_id       uuid        not null references users (id) on delete cascade,
    deck_id       uuid        not null references decks (id) on delete cascade,
    en            text[]      not null,
    vi            text[]      not null,
    note          text        not null default '',
    correct_count integer     not null default 0,
    wrong_count   integer     not null default 0,
    en_keys       text[]      not null,
    search_text   text        not null,
    created_at    timestamptz not null,
    updated_at    timestamptz not null
);
create index entries_list_idx on entries (user_id, deck_id, created_at desc, id desc);
create index entries_en_keys_idx on entries using gin (en_keys);
create index entries_search_idx on entries using gin (search_text gin_trgm_ops);

-- Mỗi người dùng đã có nhận sẵn một bộ từ mặc định.
insert into decks (id, user_id, name, description, created_at, updated_at)
select gen_random_uuid(), u.id, 'Từ của tôi', '', now(), now()
from users u;
