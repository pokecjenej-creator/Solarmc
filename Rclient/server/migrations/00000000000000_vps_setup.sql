-- Run once as the postgres superuser before the numbered migrations (they came from Supabase):
-- the roles and the storage.buckets table they mention. Files live on disk (shared/file-storage.ts),
-- storage.buckets only records which buckets exist.
do $$ begin
  if not exists (select 1 from pg_roles where rolname = 'anon') then create role anon nologin; end if;
  if not exists (select 1 from pg_roles where rolname = 'authenticated') then create role authenticated nologin; end if;
  if not exists (select 1 from pg_roles where rolname = 'service_role') then create role service_role nologin; end if;
end $$;
\c solar
create schema if not exists storage authorization solar;
create table if not exists storage.buckets (id text primary key, name text, public boolean, file_size_limit bigint, allowed_mime_types text[]);
alter table storage.buckets owner to solar;
