create table if not exists rclient.screenshots (
  id text primary key check (id ~ '^[A-Za-z0-9]{12}$'),
  uuid text not null,
  path text not null,
  size bigint not null check (size > 0 and size <= 8388608),
  created_at timestamptz not null default now(),
  deleted_at timestamptz
);
create index if not exists screenshots_uuid on rclient.screenshots (uuid, created_at);
alter table rclient.screenshots enable row level security;
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('screenshots', 'screenshots', true, 8388608, array['image/png'])
on conflict (id) do nothing;
