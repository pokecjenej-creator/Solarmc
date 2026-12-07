-- Community events (Corrupted Universe): playtime on the event server, counted from in-game pings.
create table if not exists rclient.event_play (
  event text not null,
  uuid text not null references rclient.players(uuid) on delete cascade,
  seconds bigint not null default 0,
  last_ping timestamptz,
  primary key (event, uuid)
);
create index if not exists event_play_event_seconds on rclient.event_play (event, seconds desc);
alter table rclient.event_play enable row level security;
