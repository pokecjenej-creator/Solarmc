-- 1.0.22: emotes shared with Solar players on the same game server (server = sha256 of its address)
create table if not exists rclient.recent_emotes (
  id bigserial primary key,
  uuid text not null,
  emote text not null,
  server text not null check (server ~ '^[0-9a-f]{64}$'),
  started_at timestamptz not null default now()
);
create index if not exists recent_emotes_server_time on rclient.recent_emotes (server, started_at);
create index if not exists recent_emotes_uuid_time on rclient.recent_emotes (uuid, started_at);
alter table rclient.recent_emotes enable row level security;
