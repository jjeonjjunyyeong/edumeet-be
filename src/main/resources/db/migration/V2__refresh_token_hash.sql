delete from refresh_token;

alter table refresh_token
    drop index UKr4k4edos30bx9neoq81mdvwph,
    drop column token,
    add column token_hash varchar(64) not null,
    add column family_id varchar(36) not null;
