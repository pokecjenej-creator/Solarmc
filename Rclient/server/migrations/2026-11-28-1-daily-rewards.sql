-- Daily login streak and daily quests (edge function actions "daily" / "daily_claim").
-- Days are UTC dates. Playtime per day comes from heartbeats; partner joins from server_ping.

-- per player per day: what counts towards today's quests
create table if not exists rclient.daily_play (
  uuid text not null,
  day date not null,
  play_seconds bigint not null default 0,
  partner_joins int not null default 0,
  primary key (uuid, day)
);

-- every payment (kind = 'login' or a quest id); the primary key makes a second payment for the same day impossible
create table if not exists rclient.daily_claims (
  uuid text not null,
  day date not null,
  kind text not null,
  coins int not null,
  claimed_at timestamptz not null default now(),
  primary key (uuid, day, kind)
);

alter table rclient.players add column if not exists login_streak int not null default 0;
alter table rclient.players add column if not exists login_last_day date;

alter table rclient.daily_play enable row level security;
alter table rclient.daily_claims enable row level security;
