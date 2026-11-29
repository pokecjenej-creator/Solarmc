-- 1.3.0: friends, presence and parties (actions friend_*, friends_* and party_* in the rclient function)

-- presence: written by the mod's friends_sync every 20 s; a friend is online when presence_at is under 60 s old.
-- presence_where: menu | singleplayer | multiplayer | realms | private | hidden; presence_server only for multiplayer.
alter table rclient.players add column if not exists presence_at timestamptz;
alter table rclient.players add column if not exists presence_where text;
alter table rclient.players add column if not exists presence_server text;
alter table rclient.players add column if not exists hide_server boolean not null default false;
create index if not exists players_lower_name on rclient.players (lower(name));

create table if not exists rclient.friend_requests (
  from_uuid text not null references rclient.players (uuid) on delete cascade,
  to_uuid text not null references rclient.players (uuid) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (from_uuid, to_uuid),
  check (from_uuid <> to_uuid)
);
create index if not exists friend_requests_to on rclient.friend_requests (to_uuid);

-- one row per pair, smaller uuid first
create table if not exists rclient.friendships (
  a text not null references rclient.players (uuid) on delete cascade,
  b text not null references rclient.players (uuid) on delete cascade,
  since timestamptz not null default now(),
  primary key (a, b),
  check (a < b)
);
create index if not exists friendships_b on rclient.friendships (b);

create table if not exists rclient.parties (
  id bigserial primary key,
  leader text not null references rclient.players (uuid) on delete cascade,
  server text,
  server_at timestamptz,
  created_at timestamptz not null default now()
);

-- uuid is the primary key: a player is in at most one party
create table if not exists rclient.party_members (
  uuid text primary key references rclient.players (uuid) on delete cascade,
  party_id bigint not null references rclient.parties (id) on delete cascade,
  joined_at timestamptz not null default now()
);
create index if not exists party_members_party on rclient.party_members (party_id);

create table if not exists rclient.party_invites (
  party_id bigint not null references rclient.parties (id) on delete cascade,
  uuid text not null references rclient.players (uuid) on delete cascade,
  from_uuid text not null references rclient.players (uuid) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (party_id, uuid)
);
create index if not exists party_invites_uuid on rclient.party_invites (uuid);

alter table rclient.friend_requests enable row level security;
alter table rclient.friendships enable row level security;
alter table rclient.parties enable row level security;
alter table rclient.party_members enable row level security;
alter table rclient.party_invites enable row level security;
