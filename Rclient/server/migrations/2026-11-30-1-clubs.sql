-- Solar Clubs (actions club_* in the rclient function, see clubs.ts). Player uuids are text (32 hex, no dashes),
-- like everywhere else in rclient.* (the chat feature checks membership against these tables).

create table if not exists rclient.clubs (
  id bigserial primary key,
  name text not null,
  tag text not null check (tag ~ '^[A-Z0-9]{2,5}$'),
  color text not null default '#FFC400' check (color ~ '^#[0-9A-F]{6}$'),
  owner text not null references rclient.players (uuid) on delete cascade,
  description text not null default '',
  open boolean not null default false,
  created_at timestamptz not null default now()
);
create unique index if not exists clubs_lower_name on rclient.clubs (lower(name));
create unique index if not exists clubs_lower_tag on rclient.clubs (lower(tag));

-- uuid is unique: a player is in at most one club
create table if not exists rclient.club_members (
  club_id bigint not null references rclient.clubs (id) on delete cascade,
  uuid text not null unique references rclient.players (uuid) on delete cascade,
  role text not null default 'member' check (role in ('owner', 'officer', 'member')),
  joined_at timestamptz not null default now(),
  primary key (club_id, uuid)
);

-- invites expire after 7 days (filtered on read, expired rows removed when a new invite is sent)
create table if not exists rclient.club_invites (
  club_id bigint not null references rclient.clubs (id) on delete cascade,
  uuid text not null references rclient.players (uuid) on delete cascade,
  invited_by text not null references rclient.players (uuid) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (club_id, uuid)
);
create index if not exists club_invites_uuid on rclient.club_invites (uuid);

-- rate limit: one new club per player every 10 minutes
alter table rclient.players add column if not exists club_created_at timestamptz;

alter table rclient.clubs enable row level security;
alter table rclient.club_members enable row level security;
alter table rclient.club_invites enable row level security;
