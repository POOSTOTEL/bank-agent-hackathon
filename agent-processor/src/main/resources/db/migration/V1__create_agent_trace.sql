create table agent_turn (
    turn_id       text primary key,
    chat_id       text        not null,
    client_id     bigint      not null,
    kind          text        not null,
    user_text     text,
    status        text        not null,
    reply         jsonb,
    model_profile text,
    error_code    text,
    created_at    timestamptz not null,
    finished_at   timestamptz
);

create index agent_turn_chat_created_idx on agent_turn (chat_id, created_at desc);

create table agent_step (
    step_id          text primary key,
    turn_id          text        not null references agent_turn (turn_id),
    chat_id          text        not null,
    number           integer     not null,
    type             text        not null,
    tool             text,
    tool_call_id     text,
    arguments        jsonb       not null,
    summary          text,
    sources          jsonb       not null,
    status           text        not null,
    error            jsonb,
    found_references jsonb       not null,
    duration_ms      bigint      not null,
    created_at       timestamptz not null,
    unique (turn_id, number)
);

create index agent_step_chat_created_idx on agent_step (chat_id, created_at desc);

-- Monthly partitions are created by the service ahead of time; the default partition keeps a call
-- that arrives before its month has one.
create table llm_call (
    call_id           uuid        not null,
    turn_id           text        not null,
    chat_id           text        not null,
    step_number       integer     not null,
    profile           text        not null,
    model             text,
    prompt_version    text,
    request           jsonb       not null,
    response          jsonb,
    prompt_tokens     integer     not null,
    completion_tokens integer     not null,
    latency_ms        bigint      not null,
    outcome           text        not null,
    error_code        text,
    created_at        timestamptz not null,
    primary key (call_id, created_at)
) partition by range (created_at);

create table llm_call_default partition of llm_call default;

create index llm_call_turn_idx on llm_call (turn_id, step_number);

create table eval_run (
    run_id         text primary key,
    status         text        not null,
    profiles       jsonb       not null,
    scenario_count integer     not null,
    started_at     timestamptz not null,
    finished_at    timestamptz,
    failure_reason text
);

create index eval_run_started_idx on eval_run (started_at desc);

create table eval_result (
    run_id            text    not null references eval_run (run_id),
    profile           text    not null,
    model             text    not null,
    scenario_count    integer not null,
    tool_accuracy     numeric(5, 4) not null,
    argument_accuracy numeric(5, 4) not null,
    latency_p50_ms    bigint  not null,
    latency_p95_ms    bigint  not null,
    prompt_tokens     bigint  not null,
    completion_tokens bigint  not null,
    cost              numeric(18, 6),
    cost_currency     text,
    failures          integer not null,
    scenarios         jsonb   not null,
    primary key (run_id, profile)
);
