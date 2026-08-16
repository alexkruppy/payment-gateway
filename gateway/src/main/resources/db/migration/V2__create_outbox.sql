create table outbox_event
(
    id           uuid primary key,
    aggregate_id uuid      not null,
    -- DOMAIN_EVENT (published to Kafka) or PSP_COMMAND (executed against a PSP).
    outbox_type  varchar(20)  not null,
    event_type   varchar(64)  not null,
    payload      jsonb        not null,
    created_at   timestamptz  not null,
    published_at timestamptz,
    attempts     int          not null default 0
);

-- Private index: only the relay's snapshot query (unpublished, oldest first) is served.
create index idx_outbox_unpublished
    on outbox_event (created_at asc, id asc)
    where published_at is null;

create index idx_outbox_aggregate on outbox_event (aggregate_id, created_at);
