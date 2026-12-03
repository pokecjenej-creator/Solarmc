// Solar Chat (mod 1.3.0+): messages between Solar players, outside Minecraft chat, so they work on any server, in
// singleplayer and in the menus. Channels: a DM between two accepted friends ("dm:<a>:<b>", uuids sorted), the
// caller's party ("party:<id>") and club ("club:<id>"; rclient.club_members comes from the clubs migration).
// Actions: chat_channels, chat_history, chat_send, chat_read, chat_unread. friends_sync also carries chatSummary().

export class ChatError extends Error {}

export const MAX_BODY = 256;
export const PAGE = 50;
const BURST_SECONDS = 10, BURST_MAX = 5, DAY_MAX = 300;
const KEEP_DAYS = 30;
const RECENT_DMS = 5;

export type Channel = { kind: "dm"; a: string; b: string } | { kind: "party" | "club"; id: number };

/** The DM channel id of two players (order doesn't matter). */
export function dmChannel(x: string, y: string) {
  const [a, b] = x < y ? [x, y] : [y, x];
  return `dm:${a}:${b}`;
}

/** Parses a channel id; null when malformed (also a DM with itself or with unsorted uuids). */
export function parseChannel(raw: unknown): Channel | null {
  const s = String(raw ?? "");
  if (s.length > 80) return null;
  const dm = s.match(/^dm:([0-9a-f]{32}):([0-9a-f]{32})$/);
  if (dm) return dm[1] < dm[2] ? { kind: "dm", a: dm[1], b: dm[2] } : null;
  const g = s.match(/^(party|club):([1-9][0-9]{0,14})$/);
  if (g) return { kind: g[1] as "party" | "club", id: Number(g[2]) };
  return null;
}

/** Message text as stored: no control/bidi characters, no § formatting codes, trimmed, 1..256 characters. */
export function cleanBody(raw: unknown): string {
  const s = String(raw ?? "")
    .replace(/[\r\n\t]+/g, " ")
    .replace(/§./gu, "")
    .replace(/[\u0000-\u001f\u007f-\u009f​-‏‪-‮⁦-⁩﻿§]/g, "")
    .trim();
  if (!s) throw new ChatError("Type a message first.");
  if ([...s].length > MAX_BODY) throw new ChatError(`Messages can be up to ${MAX_BODY} characters.`);
  return s;
}

// deno-lint-ignore no-explicit-any
type Sql = any;

const iso = (d: unknown) => (d ? new Date(d as string).toISOString() : null);

export async function chatAction(sql: Sql, me: string, action: string, body: any) {
  switch (action) {
    case "chat_channels": return { channels: await channels(sql, me) };
    case "chat_history": return await history(sql, me, await access(sql, me, body.channel), body.before);
    case "chat_send": return await send(sql, me, body);
    case "chat_read": return await read(sql, me, body);
    case "chat_unread": return await chatSummary(sql, me);
    default: return null;
  }
}

async function partyId(sql: Sql, me: string): Promise<number | null> {
  const [r] = await sql`select party_id from rclient.party_members where uuid = ${me}`;
  return r ? Number(r.party_id) : null;
}

/** The caller's club id; null when not in one (or the clubs tables aren't there yet). */
async function clubId(sql: Sql, me: string): Promise<number | null> {
  try {
    const [r] = await sql`select club_id from rclient.club_members where uuid = ${me}`;
    return r ? Number(r.club_id) : null;
  } catch {
    return null;
  }
}

async function clubName(sql: Sql, id: number): Promise<string> {
  try {
    const [r] = await sql`select name from rclient.clubs where id = ${id}`;
    return r?.name ? String(r.name) : "Club";
  } catch {
    return "Club";
  }
}

async function friendsOf(sql: Sql, me: string): Promise<{ uuid: string; name: string }[]> {
  return await sql`select p.uuid, p.name from rclient.friendships f
    join rclient.players p on p.uuid = case when f.a = ${me} then f.b else f.a end
    where f.a = ${me} or f.b = ${me}`;
}

/** Throws unless the caller may read and write this channel; returns its id. */
async function access(sql: Sql, me: string, raw: unknown): Promise<string> {
  const ch = parseChannel(raw);
  if (!ch) throw new ChatError("Unknown chat.");
  if (ch.kind === "dm") {
    if (ch.a !== me && ch.b !== me) throw new ChatError("Unknown chat.");
    const [f] = await sql`select 1 from rclient.friendships where a = ${ch.a} and b = ${ch.b}`;
    if (!f) throw new ChatError("You can only message friends.");
    return `dm:${ch.a}:${ch.b}`;
  }
  if (ch.kind === "party") {
    if ((await partyId(sql, me)) !== ch.id) throw new ChatError("You're not in that party any more.");
  } else if ((await clubId(sql, me)) !== ch.id) {
    throw new ChatError("You're not in that club any more.");
  }
  return `${ch.kind}:${ch.id}`;
}

async function history(sql: Sql, me: string, channel: string, beforeRaw: unknown) {
  const before = Number(beforeRaw);
  const rows = Number.isSafeInteger(before) && before > 0
    ? await sql`select m.id, m.sender, p.name, m.body, m.created_at from rclient.chat_messages m
        join rclient.players p on p.uuid = m.sender
        where m.channel = ${channel} and m.id < ${before} order by m.id desc limit ${PAGE + 1}`
    : await sql`select m.id, m.sender, p.name, m.body, m.created_at from rclient.chat_messages m
        join rclient.players p on p.uuid = m.sender
        where m.channel = ${channel} order by m.id desc limit ${PAGE + 1}`;
  const more = rows.length > PAGE;
  const page = rows.slice(0, PAGE).reverse(); // oldest first
  return {
    channel,
    more,
    messages: page.map((m: any) => ({
      id: Number(m.id), sender: m.sender, name: m.name, body: m.body, at: iso(m.created_at), mine: m.sender === me,
    })),
  };
}

async function send(sql: Sql, me: string, body: any) {
  const channel = await access(sql, me, body.channel);
  const text = cleanBody(body.body);
  await sql.begin(async (tx: Sql) => {
    // one sender at a time, so two quick sends can't both slip under the limits
    await tx`select pg_advisory_xact_lock(hashtext(${"chat:" + me}))`;
    const [r] = await tx`select
        count(*) filter (where created_at > now() - make_interval(secs => ${BURST_SECONDS}))::int as burst,
        count(*)::int as day
      from rclient.chat_messages where sender = ${me} and created_at > now() - interval '1 day'`;
    if (r.day >= DAY_MAX) throw new ChatError("You've sent a lot of messages today. Try again tomorrow.");
    if (r.burst >= BURST_MAX) throw new ChatError("Slow down a little.");
    const [m] = await tx`insert into rclient.chat_messages (channel, sender, body) values (${channel}, ${me}, ${text}) returning id`;
    // your own message counts as read
    await tx`insert into rclient.chat_reads (uuid, channel, last_id) values (${me}, ${channel}, ${m.id})
      on conflict (uuid, channel) do update set last_id = greatest(rclient.chat_reads.last_id, excluded.last_id)`;
  });
  if (Math.random() < 0.02) {
    try {
      await sql`delete from rclient.chat_messages where id in (select id from rclient.chat_messages
        where created_at < now() - make_interval(days => ${KEEP_DAYS}) limit 1000)`;
    } catch (e) {
      console.error("chat cleanup failed", e);
    }
  }
  return await history(sql, me, channel, null);
}

async function read(sql: Sql, me: string, body: any) {
  const channel = await access(sql, me, body.channel);
  const last = Number(body.last_id);
  if (!Number.isSafeInteger(last) || last < 0) throw new ChatError("Bad message id.");
  // never past the newest message of the channel
  await sql`insert into rclient.chat_reads (uuid, channel, last_id)
    select ${me}, ${channel}, least(${last}, coalesce(max(id), 0)) from rclient.chat_messages where channel = ${channel}
    on conflict (uuid, channel) do update set last_id = greatest(rclient.chat_reads.last_id, excluded.last_id)`;
  return await chatSummary(sql, me);
}

async function myChannelIds(sql: Sql, me: string) {
  const friends = await friendsOf(sql, me);
  const party = await partyId(sql, me);
  const club = await clubId(sql, me);
  const ids = friends.map((f) => dmChannel(me, f.uuid));
  if (party !== null) ids.push(`party:${party}`);
  if (club !== null) ids.push(`club:${club}`);
  return { friends, party, club, ids };
}

async function channels(sql: Sql, me: string) {
  const { friends, party, club, ids } = await myChannelIds(sql, me);
  if (ids.length === 0) return [];
  const rows = await sql`
    select ch, m.id, m.sender, p.name, m.body, m.created_at,
      (select count(*)::int from rclient.chat_messages u where u.channel = ch and u.sender <> ${me}
        and u.id > coalesce((select r.last_id from rclient.chat_reads r where r.uuid = ${me} and r.channel = ch), 0)) as unread
    from unnest(${ids}::text[]) as t(ch)
    left join lateral (select id, sender, body, created_at from rclient.chat_messages
      where channel = ch order by id desc limit 1) m on true
    left join rclient.players p on p.uuid = m.sender`;
  const byId = new Map<string, any>(rows.map((r: any) => [r.ch, r]));
  const entry = (id: string, kind: string, title: string, withUuid: string | null) => {
    const r = byId.get(id);
    return {
      channel: id, kind, title, with: withUuid,
      unread: r ? Number(r.unread) : 0,
      last: r?.id ? { id: Number(r.id), sender: r.sender, name: r.name, body: r.body, at: iso(r.created_at) } : null,
    };
  };
  const out = [];
  if (party !== null) out.push(entry(`party:${party}`, "party", "Party", null));
  if (club !== null) out.push(entry(`club:${club}`, "club", await clubName(sql, club), null));
  const dms = friends.map((f) => entry(dmChannel(me, f.uuid), "dm", f.name, f.uuid)).filter((e) => e.last !== null);
  dms.sort((x, y) => y.last!.id - x.last!.id);
  return [...out, ...dms];
}

/** Total unread messages and the newest unread DMs (for the mod's toasts). Cheap enough for every friends_sync. */
export async function chatSummary(sql: Sql, me: string) {
  const { ids } = await myChannelIds(sql, me);
  if (ids.length === 0) return { unread: 0, recent: [] };
  const [t] = await sql`select count(*)::int as n from rclient.chat_messages m
    left join rclient.chat_reads r on r.uuid = ${me} and r.channel = m.channel
    where m.channel = any(${ids}) and m.sender <> ${me} and m.id > coalesce(r.last_id, 0)`;
  const dms = ids.filter((c) => c.startsWith("dm:"));
  const recent = dms.length === 0 ? [] : await sql`select m.id, m.channel, m.sender, p.name, m.body, m.created_at
    from rclient.chat_messages m join rclient.players p on p.uuid = m.sender
    left join rclient.chat_reads r on r.uuid = ${me} and r.channel = m.channel
    where m.channel = any(${dms}) and m.sender <> ${me} and m.id > coalesce(r.last_id, 0)
    order by m.id desc limit ${RECENT_DMS}`;
  return {
    unread: Number(t.n),
    recent: recent.map((m: any) => ({
      id: Number(m.id), channel: m.channel, sender: m.sender, name: m.name, body: m.body, at: iso(m.created_at),
    })),
  };
}

