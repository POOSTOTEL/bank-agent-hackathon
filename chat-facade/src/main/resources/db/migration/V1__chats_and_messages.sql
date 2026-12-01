create table chat (
    chat_id    uuid        primary key,
    client_id  bigint      not null,
    title      text        not null,
    created_at timestamptz not null,
    updated_at timestamptz not null
);

create index chat_client_updated_idx on chat (client_id, updated_at desc);

-- Orders messages that share one created_at: several of them are written within a single request.
create sequence chat_message_seq;

create table chat_message (
    message_id    uuid        not null,
    chat_id       uuid        not null references chat (chat_id),
    created_at    timestamptz not null,
    seq           bigint      not null default nextval('chat_message_seq'),
    role          text        not null,
    channel       text,
    text          text        not null,
    status        text,
    turn_id       text,
    model_profile text,
    -- Structured part of an agent message: facts, assumptions, gaps, steps, actions, error.
    details       jsonb,
    primary key (message_id, created_at)
) partition by range (created_at);

create index chat_message_chat_created_idx on chat_message (chat_id, created_at desc, seq desc);

-- Monthly partitions are created by the service right before the first insert of a month.
create function ensure_chat_message_partition(month_start date) returns void
    language plpgsql as
$$
declare
    lower_bound timestamptz := month_start::timestamp at time zone 'UTC';
    upper_bound timestamptz := (month_start + interval '1 month')::timestamp at time zone 'UTC';
begin
    if month_start <> date_trunc('month', month_start)::date then
        raise exception 'month_start must be the first day of a month, got %', month_start;
    end if;
    -- Serializes concurrent service instances creating the same partition.
    perform pg_advisory_xact_lock(hashtext('chat_message_partition'));
    execute format(
        'create table if not exists %I partition of chat_message for values from (%L) to (%L)',
        'chat_message_' || to_char(month_start, 'YYYY_MM'), lower_bound, upper_bound);
end;
$$;

-- Payment intents the facade has seen in a chat. A settled row means the dialog event of the intent
-- has been taken by one request: this is what makes "one intent - one event" hold across instances.
create table payment_intent_watch (
    intent_id     text        primary key,
    chat_id       uuid        not null references chat (chat_id),
    registered_at timestamptz not null,
    settled_at    timestamptz,
    dialog_event  text
);

create index payment_intent_watch_open_idx on payment_intent_watch (chat_id) where settled_at is null;
