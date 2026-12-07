create schema if not exists rclient;
revoke all on schema rclient from public, anon, authenticated;

create table rclient.players (
  uuid            text primary key,
  name            text not null,
  invite_code     text not null unique,
  invited_by      text references rclient.players(uuid) on delete set null,
  invited_at      timestamptz,
  total_seconds   bigint not null default 0,
  last_heartbeat  timestamptz,
  equipped_cape   text not null default 'classic',
  created_at      timestamptz not null default now(),
  constraint not_self_invited check (invited_by is null or invited_by <> uuid)
);
create index players_invited_by_idx on rclient.players(invited_by);
alter table rclient.players enable row level security;

create view rclient.team_stats as
select p.uuid, p.name,
       p.total_seconds + coalesce(sum(c.total_seconds), 0) as team_seconds,
       count(c.uuid) as invites
from rclient.players p
left join rclient.players c on c.invited_by = p.uuid
group by p.uuid, p.name, p.total_seconds;

-- Only the SHA-256 of the release token is stored; the token stays on the release PC.
create table rclient.release_secrets (
  id int primary key default 1 check (id = 1),
  token_sha256 text not null
);
alter table rclient.release_secrets enable row level security;
insert into rclient.release_secrets (id, token_sha256)
values (1, 'e034db8a5ee0a4d50dca8cd0910e8bfaec7a833d791a83501be3e57bc01add24');

revoke all on all tables in schema rclient from public, anon, authenticated;

-- Public read-only downloads for launcher updates; uploads only via signed URLs from rclient-release.
insert into storage.buckets (id, name, public, file_size_limit)
values ('rclient-updates', 'rclient-updates', true, 52428800)
on conflict (id) do nothing;
