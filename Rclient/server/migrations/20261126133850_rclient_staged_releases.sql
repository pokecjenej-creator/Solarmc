create table if not exists rclient.releases (
  version text primary key,
  notes text not null default '',
  pub_date timestamptz not null default now(),
  platforms jsonb not null default '{}'::jsonb,
  status text not null default 'staged' check (status in ('staged', 'released')),
  audience text check (audience in ('everyone', 'admins', 'tag', 'player')),
  audience_value text,
  released_by text,
  created_at timestamptz not null default now(),
  released_at timestamptz
);
alter table rclient.releases enable row level security;
