create table if not exists rclient.featured (
  id bigserial primary key,
  kind text not null check (kind in ('modpack', 'server')),
  title text not null,
  value text not null,
  description text not null default '',
  pinned boolean not null default true,
  added_by text,
  created_at timestamptz not null default now()
);
alter table rclient.featured enable row level security;
