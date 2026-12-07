-- Solar Clips: shared clips live in the private "clips" bucket; the share link is .../functions/v1/rclient?clip=<id>,
-- which redirects to a short-lived signed URL. Limits (enforced by the edge function): 100 MB, 20 clips per player.
create table if not exists rclient.clips (
  id text primary key check (id ~ '^[A-Za-z0-9]{10}$'),
  uuid text not null,
  path text not null,
  name text not null,
  size bigint not null check (size > 0 and size <= 104857600),
  created_at timestamptz not null default now()
);
create index if not exists clips_uuid on rclient.clips (uuid, created_at);
alter table rclient.clips enable row level security;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('clips', 'clips', false, 104857600, array['video/mp4'])
on conflict (id) do nothing;
