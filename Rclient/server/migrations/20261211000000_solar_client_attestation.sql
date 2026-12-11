-- Solar Client attestation: one-time challenges prove a player is running the
-- genuine Solar Client mod, and one-time validation keys let a Minecraft server
-- confirm that proof server-to-server.
--
-- Secrets required at runtime (never commit real values):
--   SOLAR_CLIENT_SECRET  -- shared between Solar Client mod and this Deno server
--   VERIFICATION_SERVER_SECRET -- shared between this Deno server and the Minecraft server

-- One-time challenges issued to Solar Client.
create table if not exists rclient.solar_client_nonces (
  nonce text primary key,
  used boolean not null default false,
  expires_at timestamptz not null default now() + interval '5 minutes'
);
create index if not exists solar_client_nonces_expires on rclient.solar_client_nonces (expires_at);
alter table rclient.solar_client_nonces enable row level security;

-- One-time validation keys issued after Solar Client proves itself.
create table if not exists rclient.validation_keys (
  key text primary key,
  uuid text not null references rclient.players (uuid) on delete cascade,
  used boolean not null default false,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default now() + interval '10 minutes'
);
create index if not exists validation_keys_uuid on rclient.validation_keys (uuid);
create index if not exists validation_keys_expires on rclient.validation_keys (expires_at);
alter table rclient.validation_keys enable row level security;
