-- Opt-in crash reports (public action crash_report, admin actions admin_crashes / admin_crash in the rclient function).
-- Only sent when the player says yes in the game. The mod removes the player's name and home folder first.
-- reporter is a SHA-256 of the player's uuid (or of the IP when not signed in), only used for the rate limit.
-- Rows older than 90 days are deleted by the function whenever a report comes in or an admin lists them.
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
