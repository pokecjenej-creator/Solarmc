-- Outfits (outfits, outfit_save, outfit_apply, outfit_delete) and gifts (gift, gifts_pending, gifts_seen).
-- The login streak leaderboard reads players.login_streak / login_last_day from 2026-11-28-1-daily-rewards.sql.

-- a saved set of equipped cosmetics; items = {"cape": "aurora", "hat": "none", ...} (max 10 per player, checked in outfits.ts)
create table if not exists rclient.outfits (
  id bigserial primary key,
  uuid text not null references rclient.players (uuid) on delete cascade,
  name text not null check (char_length(name) between 1 and 20),
  items jsonb not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
-- saving under a name you already use replaces that outfit
create unique index if not exists outfits_uuid_name on rclient.outfits (uuid, lower(name));

-- a store item bought for a friend; seen = the recipient's game showed the "X sent you Y" toast
create table if not exists rclient.gifts (
  id bigserial primary key,
  from_uuid text not null references rclient.players (uuid) on delete cascade,
  to_uuid text not null references rclient.players (uuid) on delete cascade,
  item_id text not null,
  price int not null,
  seen boolean not null default false,
  created_at timestamptz not null default now(),
  check (from_uuid <> to_uuid)
);
create index if not exists gifts_from_day on rclient.gifts (from_uuid, created_at);
create index if not exists gifts_unseen on rclient.gifts (to_uuid) where not seen;

-- streak leaderboard
create index if not exists players_login_streak on rclient.players (login_streak desc) where login_streak > 0;

alter table rclient.outfits enable row level security;
alter table rclient.gifts enable row level security;
