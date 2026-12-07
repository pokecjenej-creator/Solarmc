create table if not exists rclient.outfits (
  id bigserial primary key,
  uuid text not null references rclient.players (uuid) on delete cascade,
  name text not null check (char_length(name) between 1 and 20),
  items jsonb not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create unique index if not exists outfits_uuid_name on rclient.outfits (uuid, lower(name));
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
create index if not exists players_login_streak on rclient.players (login_streak desc) where login_streak > 0;
alter table rclient.outfits enable row level security;
alter table rclient.gifts enable row level security;
