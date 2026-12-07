alter table rclient.players
  add column if not exists coin_bonus integer not null default 0,
  add column if not exists coins_spent integer not null default 0,
  add column if not exists equipped_hat text not null default 'none',
  add column if not exists equipped_aura text not null default 'none',
  add column if not exists equipped_boots text not null default 'none';

create table if not exists rclient.owned_items (
  uuid text not null references rclient.players(uuid) on delete cascade,
  item_id text not null,
  bought_at timestamptz not null default now(),
  price integer not null default 0,
  primary key (uuid, item_id)
);
alter table rclient.owned_items enable row level security;

create table if not exists rclient.coin_log (
  id bigserial primary key,
  uuid text not null references rclient.players(uuid) on delete cascade,
  amount integer not null,
  reason text not null,
  created_at timestamptz not null default now()
);
alter table rclient.coin_log enable row level security;
