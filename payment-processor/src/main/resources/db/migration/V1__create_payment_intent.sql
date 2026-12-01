CREATE TABLE payment_intent (
    id                   uuid PRIMARY KEY,
    client_id            bigint         NOT NULL,
    chat_id              text           NOT NULL,
    status               text           NOT NULL,
    close_reason         text,
    amount               numeric(19, 2) NOT NULL,
    currency             text           NOT NULL,
    purpose              text           NOT NULL,
    payer_account        text           NOT NULL,
    recipient_name       text           NOT NULL,
    recipient_unp        text           NOT NULL,
    recipient_account    text           NOT NULL,
    recipient_bank_name  text           NOT NULL,
    recipient_bank_bic   text           NOT NULL,
    requisites_hash      text           NOT NULL,
    requisite_sources    jsonb          NOT NULL,
    warnings             jsonb          NOT NULL,
    document_id          bigint         NOT NULL,
    document_status      text           NOT NULL,
    bank_reference       text,
    otp_attempts_left    integer        NOT NULL,
    -- Set while a confirmation is being signed in the bank; no other transition touches the intent meanwhile.
    signature_claimed_at timestamptz,
    created_at           timestamptz    NOT NULL,
    expires_at           timestamptz    NOT NULL,
    closed_at            timestamptz
);

-- A chat has one intent awaiting confirmation: a new one supersedes the previous.
CREATE UNIQUE INDEX payment_intent_active_chat_uq
    ON payment_intent (client_id, chat_id)
    WHERE status = 'AWAITING_CONFIRMATION';

CREATE INDEX payment_intent_status_expires_idx ON payment_intent (status, expires_at);

CREATE INDEX payment_intent_client_created_idx ON payment_intent (client_id, created_at DESC);

CREATE TABLE payment_intent_event (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    intent_id    uuid        NOT NULL REFERENCES payment_intent (id),
    from_status  text,
    to_status    text        NOT NULL,
    close_reason text,
    user_id      bigint,
    occurred_at  timestamptz NOT NULL
);

CREATE INDEX payment_intent_event_intent_idx ON payment_intent_event (intent_id, id);
