alter table rclient.players add column if not exists plus_tier int not null default 0;
alter table rclient.players add column if not exists plus_until timestamptz;
alter table rclient.players add column if not exists plus_code text unique;

create table if not exists rclient.kofi_payments (
  txn text primary key,
  uuid text references rclient.players (uuid),
  amount numeric not null,
  currency text not null,
  czk numeric,
  coins int not null default 0,
  tier int not null default 0,
  code text,
  from_name text,
  kind text,
  created_at timestamptz not null default now(),
  assigned_at timestamptz
);
create index if not exists kofi_payments_unassigned on rclient.kofi_payments (created_at) where uuid is null;

create table if not exists rclient.settings (
  key text primary key,
  value text not null,
  updated_by text,
  updated_at timestamptz not null default now()
);

alter table rclient.kofi_payments enable row level security;
alter table rclient.settings enable row level security;
