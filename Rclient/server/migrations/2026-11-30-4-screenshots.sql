-- Shared screenshots (actions screenshot_upload / screenshot_delete in the rclient function).
-- The game asks for a one-time upload URL (size and quota checked by the function), PUTs the PNG into the public
-- "screenshots" bucket at <id>.png (no player id in the link) and copies the bucket's public URL.
-- Limits (enforced by the edge function): 8 MB per PNG, 20 uploads per player per 24 h, 200 shared at once.
-- Deleted screenshots keep their row (deleted_at set, file removed) so deleting doesn't reset the daily limit.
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
