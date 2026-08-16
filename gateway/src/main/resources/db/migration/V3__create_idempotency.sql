create table idempotency_record
(
    idempotency_key varchar(64) primary key,
    request_hash    varchar(64) not null,
    response_json   text,
    created_at      timestamptz not null
);
