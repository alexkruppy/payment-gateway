create table payment_intent
(
    id                 uuid primary key,
    merchant_id        varchar(64)  not null,
    amount_minor       bigint       not null,
    currency           varchar(3)   not null,
    status             varchar(20)  not null,
    psp_id             varchar(32),
    psp_payment_id     varchar(64),
    authorization_code varchar(32),
    failure_reason     varchar(255),
    idempotency_key    varchar(64)  not null,
    created_at         timestamptz  not null,
    version            bigint       not null default 0,
    -- Backstop for concurrent duplicate submissions under the same idempotency key.
    constraint uq_payment_intent_idempotency_key unique (idempotency_key)
);

create index idx_payment_intent_merchant_created on payment_intent (merchant_id, created_at desc);
