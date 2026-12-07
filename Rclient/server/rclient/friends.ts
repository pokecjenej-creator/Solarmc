// Friends, presence and parties (mod 1.3.0+). Every action returns the caller's full friends state, so the mod has
// one parser. Presence comes from the mod's friends_sync (every 20 s); a player is online for 60 s after a sync.
// Server addresses: the mod never sends private/LAN addresses or anything while "Hide my server" is on; this file
// checks again and only ever shows a friend's address to their friends and party.

export class FriendsError extends Error {}

const ONLINE_SECONDS = 150; // launcher and mod report every 60 s
const MAX_FRIENDS = 200;
const MAX_OUTGOING = 50;
const MAX_PARTY = 8;
const INVITE_MINUTES = 10;
const WHERE = ["menu", "singleplayer", "multiplayer", "realms", "private", "hidden"];

const pair = (x: string, y: string) => (x < y ? [x, y] : [y, x]);
const validUuid = (u: unknown) => {
  const s = String(u ?? "").replace(/-/g, "").toLowerCase();
  if (!/^[0-9a-f]{32}$/.test(s)) throw new FriendsError("Unknown player.");
  return s;
};

/** Lower-case host[:port] if it's a public address, else null (private, LAN, malformed). */
export function publicServer(raw: unknown): string | null {
  let s = String(raw ?? "").trim().toLowerCase();
  if (!s || s.length > 255 || !/^[a-z0-9.:\-\[\]]+$/.test(s)) return null;
  let host = s, port = "";
  const m = s.match(/^\[([0-9a-f:]+)\](?::(\d+))?$/);
  if (m) { host = m[1]; port = m[2] ?? ""; }
  else if ((s.match(/:/g) ?? []).length === 1) { [host, port] = s.split(":"); }
  host = host.replace(/\.+$/, "");
  if (!host) return null;
  if (port === "25565") port = "";
  if (port && !/^\d{1,5}$/.test(port)) return null;
  if (isPrivate(host)) return null;
  const shown = host.includes(":") ? `[${host}]` : host;
  return port ? `${shown}:${port}` : shown;
}

/** The Minecraft version the mod reports (1.8.9, 1.21.11, 26.2 ...), or null for anything else. */
export function presenceVersion(raw: unknown): string | null {
  const s = String(raw ?? "").trim();
  return /^[0-9]+(\.[0-9]+){1,3}$/.test(s) && s.length <= 16 ? s : null;
}

/** A friend's version, shown like their server: only while they are online on a public server (Join friend). */
// deno-lint-ignore no-explicit-any
export function friendVersion(f: any): string | null {
  return f.online && f.presence_where === "multiplayer" ? presenceVersion(f.presence_version) : null;
}

function isPrivate(host: string) {
  if (host === "localhost" || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".lan")) return true;
  if (!host.includes(".") && !host.includes(":")) return true; // bare names only resolve on the local network
  const v4 = host.match(/^(\d+)\.(\d+)\.(\d+)\.(\d+)$/);
  if (v4) {
    const [a, b] = [Number(v4[1]), Number(v4[2])];
    return a === 0 || a === 10 || a === 127 || (a === 169 && b === 254) || (a === 172 && b >= 16 && b <= 31) ||
      (a === 192 && b === 168) || (a === 100 && b >= 64 && b <= 127);
  }
  if (host.includes(":")) return host === "::1" || host === "::" || /^fe[89ab]/.test(host) || /^f[cd]/.test(host);
  return false;
}

// deno-lint-ignore no-explicit-any
type Sql = any;

export async function friendsAction(sql: Sql, me: string, action: string, body: any) {
  switch (action) {
    case "friends_sync": await sync(sql, me, body); break;
    case "friends_state": break;
    case "friend_add": await add(sql, me, body.name); break;
    case "friend_accept": await accept(sql, me, validUuid(body.uuid)); break;
    case "friend_remove": await remove(sql, me, validUuid(body.uuid)); break;
    case "friends_privacy":
      await sql`update rclient.players set hide_server = ${!!body.hide},
        presence_server = case when ${!!body.hide} then null else presence_server end,
        presence_where = case when ${!!body.hide} and presence_where = 'multiplayer' then 'hidden' else presence_where end
        where uuid = ${me}`;
      break;
    case "party_invite": await partyInvite(sql, me, validUuid(body.uuid)); break;
    case "party_accept": await partyAccept(sql, me, Number(body.party)); break;
    case "party_decline": await sql`delete from rclient.party_invites where uuid = ${me} and party_id = ${Number(body.party) || 0}`; break;
    case "party_leave": await partyLeave(sql, me); break;
    case "party_kick": await partyKick(sql, me, validUuid(body.uuid)); break;
    default: return null;
  }
  return await state(sql, me);
}

async function sync(sql: Sql, me: string, body: any) {
  let where = WHERE.includes(String(body.where)) ? String(body.where) : "menu";
  const [p] = await sql`select hide_server from rclient.players where uuid = ${me}`;
  let server: string | null = null;
  if (where === "multiplayer") {
    server = publicServer(body.server);
    if (p?.hide_server) { where = "hidden"; server = null; }
    else if (!server) where = "private";
  }
  const version = presenceVersion(body.version);
  await sql`update rclient.players set presence_at = now(), presence_where = ${where}, presence_server = ${server},
    presence_version = ${version}
    where uuid = ${me}`;
  // party leader on a new public server: members get a follow prompt (server_at changes)
  if (server) {
    await sql`update rclient.parties set server = ${server}, server_at = now()
      where leader = ${me} and server is distinct from ${server}`;
  }
}

async function friendCount(sql: Sql, u: string) {
  const [r] = await sql`select count(*)::int as n from rclient.friendships where a = ${u} or b = ${u}`;
  return r.n as number;
}

async function add(sql: Sql, me: string, rawName: unknown) {
  const name = String(rawName ?? "").trim();
  if (!/^[A-Za-z0-9_]{1,16}$/.test(name)) throw new FriendsError("That isn't a Minecraft name.");
  const [them] = await sql`select uuid, name from rclient.players where lower(name) = lower(${name})
    order by presence_at desc nulls last, last_heartbeat desc nulls last limit 1`;
  if (!them) throw new FriendsError(`${name} hasn't played with Solar Client yet.`);
  if (them.uuid === me) throw new FriendsError("You can't add yourself.");
  const [a, b] = pair(me, them.uuid);
  const [already] = await sql`select 1 from rclient.friendships where a = ${a} and b = ${b}`;
  if (already) throw new FriendsError(`You're already friends with ${them.name}.`);
  const [theirs] = await sql`select 1 from rclient.friend_requests where from_uuid = ${them.uuid} and to_uuid = ${me}`;
  if (theirs) return await accept(sql, me, them.uuid);
  const [mine] = await sql`select 1 from rclient.friend_requests where from_uuid = ${me} and to_uuid = ${them.uuid}`;
  if (mine) throw new FriendsError(`You already sent ${them.name} a request.`);
  const [out] = await sql`select count(*)::int as n from rclient.friend_requests where from_uuid = ${me}`;
  if (out.n >= MAX_OUTGOING) throw new FriendsError("You have too many requests waiting. Cancel some first.");
  if (await friendCount(sql, me) >= MAX_FRIENDS) throw new FriendsError(`You can have up to ${MAX_FRIENDS} friends.`);
  await sql`insert into rclient.friend_requests (from_uuid, to_uuid) values (${me}, ${them.uuid}) on conflict do nothing`;
}

async function accept(sql: Sql, me: string, from: string) {
  const [req] = await sql`select 1 from rclient.friend_requests where from_uuid = ${from} and to_uuid = ${me}`;
  if (!req) throw new FriendsError("That request is gone.");
  if (await friendCount(sql, me) >= MAX_FRIENDS || await friendCount(sql, from) >= MAX_FRIENDS) {
    throw new FriendsError(`Friend lists are limited to ${MAX_FRIENDS}.`);
  }
  const [a, b] = pair(me, from);
  await sql.begin(async (tx: Sql) => {
    await tx`insert into rclient.friendships (a, b) values (${a}, ${b}) on conflict do nothing`;
    await tx`delete from rclient.friend_requests where (from_uuid = ${from} and to_uuid = ${me}) or (from_uuid = ${me} and to_uuid = ${from})`;
  });
}

async function remove(sql: Sql, me: string, other: string) {
  const [a, b] = pair(me, other);
  await sql.begin(async (tx: Sql) => {
    await tx`delete from rclient.friendships where a = ${a} and b = ${b}`;
    await tx`delete from rclient.friend_requests where (from_uuid = ${other} and to_uuid = ${me}) or (from_uuid = ${me} and to_uuid = ${other})`;
    // pending party invites between the two go too
    await tx`delete from rclient.party_invites where (uuid = ${other} and from_uuid = ${me}) or (uuid = ${me} and from_uuid = ${other})`;
  });
}

async function partyOf(sql: Sql, u: string) {
  const [r] = await sql`select p.id, p.leader from rclient.party_members m join rclient.parties p on p.id = m.party_id where m.uuid = ${u}`;
  return r as { id: number; leader: string } | undefined;
}

async function partyInvite(sql: Sql, me: string, friend: string) {
  const [a, b] = pair(me, friend);
  const [f] = await sql`select 1 from rclient.friendships where a = ${a} and b = ${b}`;
  if (!f) throw new FriendsError("You can only invite friends.");
  let party = await partyOf(sql, me);
  if (party && party.leader !== me) throw new FriendsError("Only the party leader can invite.");
  if (!party) {
    party = await sql.begin(async (tx: Sql) => {
      const [p] = await tx`insert into rclient.parties (leader) values (${me}) returning id, leader`;
      await tx`insert into rclient.party_members (uuid, party_id) values (${me}, ${p.id})`;
      return p;
    });
  }
  const id = party!.id;
  const [inParty] = await sql`select 1 from rclient.party_members where uuid = ${friend} and party_id = ${id}`;
  if (inParty) throw new FriendsError("They're already in your party.");
  const [n] = await sql`select count(*)::int as n from rclient.party_members where party_id = ${id}`;
  if (n.n >= MAX_PARTY) throw new FriendsError(`Parties are limited to ${MAX_PARTY} players.`);
  await sql`insert into rclient.party_invites (party_id, uuid, from_uuid) values (${id}, ${friend}, ${me})
    on conflict (party_id, uuid) do update set created_at = now(), from_uuid = excluded.from_uuid`;
}

async function partyAccept(sql: Sql, me: string, id: number) {
  const [inv] = await sql`select 1 from rclient.party_invites where uuid = ${me} and party_id = ${id || 0}
    and created_at > now() - make_interval(mins => ${INVITE_MINUTES})`;
  if (!inv) throw new FriendsError("That invite has expired.");
  const old = await partyOf(sql, me);
  if (old && old.id !== id) await partyLeave(sql, me);
  await sql.begin(async (tx: Sql) => {
    const [n] = await tx`select count(*)::int as n from rclient.party_members where party_id = ${id}`;
    if (n.n >= MAX_PARTY) throw new FriendsError("That party is full.");
    if (n.n === 0) throw new FriendsError("That party has ended.");
    await tx`insert into rclient.party_members (uuid, party_id) values (${me}, ${id}) on conflict (uuid) do nothing`;
    await tx`delete from rclient.party_invites where uuid = ${me} and party_id = ${id}`;
  });
}

async function partyLeave(sql: Sql, me: string) {
  const party = await partyOf(sql, me);
  if (!party) return;
  await sql.begin(async (tx: Sql) => {
    await tx`delete from rclient.party_members where uuid = ${me}`;
    const rest = await tx`select uuid from rclient.party_members where party_id = ${party.id} order by joined_at limit 1`;
    if (rest.length === 0) {
      await tx`delete from rclient.parties where id = ${party.id}`; // cascades the invites
    } else if (party.leader === me) {
      // the longest-standing member leads; the new leader's server isn't known yet
      await tx`update rclient.parties set leader = ${rest[0].uuid}, server = null, server_at = null where id = ${party.id}`;
      await tx`delete from rclient.party_invites where party_id = ${party.id} and from_uuid = ${me}`;
    }
  });
}

async function partyKick(sql: Sql, me: string, who: string) {
  const party = await partyOf(sql, me);
  if (!party || party.leader !== me) throw new FriendsError("Only the party leader can remove players.");
  if (who === me) return await partyLeave(sql, me);
  await sql`delete from rclient.party_members where uuid = ${who} and party_id = ${party.id}`;
  await sql`delete from rclient.party_invites where uuid = ${who} and party_id = ${party.id}`;
}

const iso = (d: unknown) => (d ? new Date(d as string).toISOString() : null);

export async function state(sql: Sql, me: string) {
  const [self] = await sql`select uuid, name, hide_server from rclient.players where uuid = ${me}`;
  const friends = await sql`
    select p.uuid, p.name, p.presence_at, p.presence_where, p.presence_server, p.presence_version,
      (p.presence_at > now() - make_interval(secs => ${ONLINE_SECONDS})) as online
    from rclient.friendships f join rclient.players p on p.uuid = case when f.a = ${me} then f.b else f.a end
    where f.a = ${me} or f.b = ${me}
    order by online desc, lower(p.name)`;
  const incoming = await sql`select p.uuid, p.name, r.created_at from rclient.friend_requests r
    join rclient.players p on p.uuid = r.from_uuid where r.to_uuid = ${me} order by r.created_at`;
  const outgoing = await sql`select p.uuid, p.name, r.created_at from rclient.friend_requests r
    join rclient.players p on p.uuid = r.to_uuid where r.from_uuid = ${me} order by r.created_at`;
  const invites = await sql`select i.party_id, i.from_uuid, p.name, i.created_at from rclient.party_invites i
    join rclient.players p on p.uuid = i.from_uuid
    where i.uuid = ${me} and i.created_at > now() - make_interval(mins => ${INVITE_MINUTES}) order by i.created_at`;

  let party = null;
  const mine = await partyOf(sql, me);
  if (mine) {
    const [p] = await sql`select pa.id, pa.leader, pa.server, pa.server_at, l.hide_server
      from rclient.parties pa join rclient.players l on l.uuid = pa.leader where pa.id = ${mine.id}`;
    const members = await sql`select p.uuid, p.name, (p.presence_at > now() - make_interval(secs => ${ONLINE_SECONDS})) as online
      from rclient.party_members m join rclient.players p on p.uuid = m.uuid where m.party_id = ${mine.id} order by m.joined_at`;
    const invited = await sql`select p.uuid, p.name, i.created_at from rclient.party_invites i join rclient.players p on p.uuid = i.uuid
      where i.party_id = ${mine.id} and i.created_at > now() - make_interval(mins => ${INVITE_MINUTES})`;
    const hidden = !!p.hide_server;
    party = {
      id: Number(p.id),
      leader: p.leader,
      server: hidden ? null : p.server,
      serverAt: hidden ? null : iso(p.server_at),
      members: members.map((m: any) => ({ uuid: m.uuid, name: m.name, online: !!m.online })),
      invited: invited.map((i: any) => ({ uuid: i.uuid, name: i.name, at: iso(i.created_at) })),
    };
  }

  return {
    me: { uuid: self.uuid, name: self.name, hideServer: !!self.hide_server },
    friends: friends.map((f: any) => ({
      uuid: f.uuid,
      name: f.name,
      online: !!f.online,
      where: f.online ? (f.presence_where ?? "menu") : "offline",
      server: f.online && f.presence_where === "multiplayer" ? f.presence_server : null,
      version: friendVersion(f),
      lastSeen: iso(f.presence_at),
    })),
    incoming: incoming.map((r: any) => ({ uuid: r.uuid, name: r.name, at: iso(r.created_at) })),
    outgoing: outgoing.map((r: any) => ({ uuid: r.uuid, name: r.name, at: iso(r.created_at) })),
    party,
    invites: invites.map((i: any) => ({ party: Number(i.party_id), from: i.from_uuid, fromName: i.name, at: iso(i.created_at) })),
  };
}
