create table users (
    id            uuid primary key,
    email         varchar(255) not null,
    password_hash varchar(255) not null,
    created_at    timestamptz  not null default now(),
    constraint uq_users_email unique (email)
);

create table projects (
    id              uuid primary key,
    user_id         uuid          not null references users (id) on delete cascade,
    name            varchar(100)  not null,
    song_title      varchar(100),
    status          varchar(16)   not null,
    model           varchar(16)   not null,
    duration_sec    integer,
    source_url      varchar(2048),
    source_file_key varchar(255),
    error_message   text,
    created_at      timestamptz   not null default now(),
    updated_at      timestamptz   not null default now(),
    constraint ck_projects_status check (status in ('processing', 'ready', 'error')),
    constraint ck_projects_model check (model in ('htdemucs', 'htdemucs_6s'))
);

create index ix_projects_user_id_status on projects (user_id, status);

create table tracks (
    id         uuid primary key,
    project_id uuid         not null references projects (id) on delete cascade,
    stem_type  varchar(16)  not null,
    file_key   varchar(255) not null,
    created_at timestamptz  not null default now(),
    constraint uq_tracks_project_id_stem_type unique (project_id, stem_type),
    constraint ck_tracks_stem_type check (stem_type in ('vocals', 'drums', 'bass', 'other', 'guitar', 'piano'))
);

create table fragments (
    id                uuid primary key,
    project_id        uuid             not null references projects (id) on delete cascade,
    name              varchar(50)      not null,
    loop_start        double precision not null,
    loop_end          double precision not null,
    master_volume     double precision not null default 1.0,
    tempo_ratio       double precision not null default 1.0,
    best_tempo_ratio  double precision not null default 1.0,
    practice_count    integer          not null default 1,
    stem_volumes      jsonb,
    speed_ramp_config jsonb,
    last_practiced_at timestamptz      not null default now(),
    created_at        timestamptz      not null default now(),
    constraint ck_fragments_name check (length(trim(name)) between 1 and 50),
    constraint ck_fragments_loop check (loop_start >= 0 and loop_end - loop_start >= 1)
);

create index ix_fragments_project_id_last_practiced_at on fragments (project_id, last_practiced_at desc);

create table project_states (
    project_id         uuid primary key references projects (id) on delete cascade,
    active_fragment_id uuid             references fragments (id) on delete set null,
    master_volume      double precision not null default 1.0,
    tempo_ratio        double precision not null default 1.0,
    stem_volumes       jsonb,
    loop_start         double precision,
    loop_end           double precision,
    speed_ramp_config  jsonb,
    updated_at         timestamptz      not null default now()
);
