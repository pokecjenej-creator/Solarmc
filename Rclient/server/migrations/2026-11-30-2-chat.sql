-- Solar Chat: messages between Solar players outside Minecraft chat (actions chat_* in the rclient function, see chat.ts).
-- channel: 'dm:<uuidA>:<uuidB>' (the two uuids sorted, like rclient.friendships), 'party:<id>' or 'club:<id>'.
-- Access is checked by the function (friendship, party_members, club_members), not by foreign keys, so a channel's
-- messages simply become unreachable when the friendship, party or club ends. Messages older than 30 days are
-- deleted by the function now and then.

create table if not exists rclient.chat_messages (
  id bigserial primary key,
  channel text not null check (channel ~ '^(dm:[0-9a-f]{32}:[0-9a-f]{32}|party:[0-9]+|club:[0-9]+)$'),
  sender text not null references rclient.players (uuid) on delete cascade,
  body text not null check (char_length(body) between 1 and 256),
  created_at timestamptz not null default now()
);
create index if not exists chat_messages_channel on rclient.chat_messages (channel, id);
-- rate limits (messages per player per 10 s / per day)
create index if not exists chat_messages_sender on rclient.chat_messages (sender, created_at);
-- 30-day cleanup
create index if not exists chat_messages_created on rclient.chat_messages (created_at);

-- the newest message id a player has seen in a channel (unread counts)
create table if not exists rclient.chat_reads (
  uuid text not null references rclient.players (uuid) on delete cascade,
  channel text not null,
  last_id bigint not null default 0,
  primary key (uuid, channel)
);

alter table rclient.chat_messages enable row level security;
alter table rclient.chat_reads enable row level security;
