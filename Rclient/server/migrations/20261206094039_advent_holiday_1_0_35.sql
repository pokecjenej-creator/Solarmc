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

insert into rclient.events (id, active) values ('holiday', false) on conflict (id) do nothing;
