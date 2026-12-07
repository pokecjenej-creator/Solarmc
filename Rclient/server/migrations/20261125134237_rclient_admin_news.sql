-- Admins (LilReaper6 is the first one), player tags and admin-given capes.
alter table rclient.players add column if not exists tags text[] not null default '{}';
alter table rclient.players add column if not exists granted_capes text[] not null default '{}';

create table if not exists rclient.admins (
  uuid text primary key,
  added_by text,
  added_at timestamptz not null default now()
);
insert into rclient.admins (uuid, added_by) values ('416c2fa92c804c34871b6046d427e6f9', 'seed')
on conflict (uuid) do nothing;

-- News posts for the Home NEWS section.
create table if not exists rclient.news (
  id bigserial primary key,
  title text not null check (char_length(title) between 1 and 120),
  body text not null check (char_length(body) between 1 and 4000),
  author text not null,
  created_at timestamptz not null default now()
);

-- Announcements: pop-up messages for every running launcher.
create table if not exists rclient.announcements (
  id bigserial primary key,
  message text not null check (char_length(message) between 1 and 1000),
  author text not null,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default now() + interval '24 hours'
);

alter table rclient.admins enable row level security;
alter table rclient.news enable row level security;
alter table rclient.announcements enable row level security;
revoke all on rclient.admins, rclient.news, rclient.announcements from public, anon, authenticated;
