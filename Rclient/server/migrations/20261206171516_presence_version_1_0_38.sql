-- 1.0.38: the Minecraft version a player is on (from friends_sync), so the launcher's Join friend starts that version.
alter table rclient.players add column if not exists presence_version text;
