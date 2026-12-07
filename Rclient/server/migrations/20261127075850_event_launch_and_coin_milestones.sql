-- Community events can be launched/stopped by admins; playtime only counts while active.
create table if not exists rclient.events (
  id text primary key,
  active boolean not null default false,
  started_at timestamptz,
  stopped_at timestamptz,
  changed_by text
);
insert into rclient.events (id, active) values ('cu', false) on conflict (id) do nothing;
alter table rclient.events enable row level security;

-- Personal playtime milestones in an event (coins), claimed once per player.
create table if not exists rclient.event_claims (
  event text not null,
  uuid text not null references rclient.players(uuid) on delete cascade,
  hours int not null,
  coins int not null,
  claimed_at timestamptz not null default now(),
  primary key (event, uuid, hours)
);
alter table rclient.event_claims enable row level security;

-- Update banner image (news post made when a release goes out to everyone).
alter table rclient.releases add column if not exists banner text;
alter table rclient.releases add column if not exists news_posted boolean not null default false;
