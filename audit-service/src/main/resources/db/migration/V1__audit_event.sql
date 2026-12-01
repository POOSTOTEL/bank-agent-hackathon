-- Objects are created in the schema of the connecting role (audit): its search_path is "audit, public".

CREATE TABLE audit_event (
    event_id    text        NOT NULL,
    occurred_at timestamptz NOT NULL,
    service     text        NOT NULL,
    type        text        NOT NULL,
    client_id   bigint,
    user_id     bigint,
    chat_id     text,
    turn_id     text,
    trace_id    text,
    payload     jsonb       NOT NULL,
    -- A unique index of a partitioned table has to contain the partition key. A redelivered event carries
    -- the same occurred_at, so the pair is enough to reject it.
    PRIMARY KEY (occurred_at, event_id)
) PARTITION BY RANGE (occurred_at);

CREATE INDEX audit_event_event_id_idx ON audit_event (event_id);
CREATE INDEX audit_event_client_idx ON audit_event (client_id, occurred_at);
CREATE INDEX audit_event_chat_idx ON audit_event (chat_id, occurred_at);
CREATE INDEX audit_event_type_idx ON audit_event (type, occurred_at);
CREATE INDEX audit_event_turn_idx ON audit_event (turn_id);
CREATE INDEX audit_event_trace_idx ON audit_event (trace_id);

CREATE FUNCTION reject_audit_event_change() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'audit_event is append-only: % is not allowed', TG_OP;
END
$$;

-- The row trigger is inherited by every partition, existing and future.
CREATE TRIGGER audit_event_append_only
    BEFORE UPDATE OR DELETE ON audit_event
    FOR EACH ROW EXECUTE FUNCTION reject_audit_event_change();

-- A statement trigger is not inherited: partitions get their own when they are created.
CREATE TRIGGER audit_event_no_truncate
    BEFORE TRUNCATE ON audit_event
    FOR EACH STATEMENT EXECUTE FUNCTION reject_audit_event_change();
