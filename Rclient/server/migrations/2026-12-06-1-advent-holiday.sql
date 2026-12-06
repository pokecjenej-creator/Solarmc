-- Solar Client 1.0.35: advent calendar (edge function actions "advent" / "advent_claim") and the Winter Holidays
-- community event (id 'holiday', counted from heartbeats in rclient.event_play / rclient.event_claims like the
-- Corrupted Universe event). Rules: Rclient/server/rclient/advent.ts.

-- one row per opened door; the primary key makes opening a door twice impossible
create table if not exists rclient.advent_claims (
  uuid text not null,
  year int not null,
  day int not null check (day between 1 and 24),
  coins int not null default 0,
  item_id text,
  claimed_at timestamptz not null default now(),
  primary key (uuid, year, day)
);

alter table rclient.advent_claims enable row level security;

-- the holiday event runs by date (advent.ts); the row only exists so admin tools list it like the other events
insert into rclient.events (id, active) values ('holiday', false) on conflict (id) do nothing;
