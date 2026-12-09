-- The store's weekly offer: an admin's pick for one week (Monday, UTC). Weeks without a row get the automatic offer.
create table if not exists rclient.weekly_offer (
  week date primary key,
  -- [{"id": "wings_phoenix", "off": 30}, ...]
  items jsonb not null,
  set_by text,
  updated_at timestamptz not null default now()
);

alter table rclient.weekly_offer enable row level security;
