create table if not exists rclient.tag_colors (
  tag text primary key check (tag = lower(tag) and length(tag) between 1 and 20),
  color text not null check (color ~ '^#[0-9A-F]{6}$'),
  updated_by text,
  updated_at timestamptz not null default now()
);
alter table rclient.tag_colors enable row level security;
