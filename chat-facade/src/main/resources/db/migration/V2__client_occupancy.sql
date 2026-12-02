-- Which session works with a demo client right now. A row stays after its session falls idle and is
-- replaced only when another session takes the client, so an idle session can come back until then.
create table client_occupancy (
    client_id    bigint      primary key,
    session_id   uuid        not null,
    started_at   timestamptz not null,
    last_seen_at timestamptz not null
);

create index client_occupancy_last_seen_idx on client_occupancy (last_seen_at);
