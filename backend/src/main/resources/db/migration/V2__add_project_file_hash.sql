alter table projects
    add column file_hash varchar(64),
    add constraint ck_projects_file_hash check (file_hash ~ '^[0-9a-f]{64}$'),
    add constraint uq_projects_user_file_hash_model unique (user_id, file_hash, model);
