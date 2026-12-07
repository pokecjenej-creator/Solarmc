create table if not exists rclient.crash_reports (
  id bigint generated always as identity primary key,
  created_at timestamptz not null default now(),
  reporter text not null,
  version text not null,
  mc_version text not null,
  summary text not null,
  mods text not null default '',
  body text not null check (length(body) <= 270000)
);
create index if not exists crash_reports_created on rclient.crash_reports (created_at);
create index if not exists crash_reports_reporter on rclient.crash_reports (reporter, created_at);
alter table rclient.crash_reports enable row level security;
