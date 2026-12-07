// Solar Clubs (clans). Every action returns the caller's club state (club_top adds the leaderboards), so the mod has
// one parser. Tables: rclient.clubs, rclient.club_members (a player is in at most one club), rclient.club_invites
// (7 days). Roles: owner > officer > member. The club tag shows after member names via the public lookup action.

export class ClubsError extends Error {}

export const MAX_MEMBERS = 50;
const MAX_PENDING_INVITES = 30;
const INVITE_DAYS = 7;
const CREATE_COOLDOWN_MINUTES = 10;
const ONLINE_SECONDS = 150; // launcher and mod report every 60 s
export const MAX_DESCRIPTION = 120;
export const DEFAULT_COLOR = "#FFC400";
// tags and names that would look like staff or the client itself
const RESERVED = ["SOLAR", "ADMIN", "STAFF", "MOD", "MODS", "OWNER", "DEV", "HELP", "MOJANG", "RCL"];

const ROLE_RANK: Record<string, number> = { member: 0, officer: 1, owner: 2 };

/** Club name: 3-24 letters, digits, spaces, _ - ' (single spaces, trimmed). */
export function cleanName(raw: unknown): string {
  const name = String(raw ?? "").trim().replace(/\s+/g, " ");
  if (name.length < 3 || name.length > 24) throw new ClubsError("Club names are 3 to 24 characters.");
  if (!/^[A-Za-z0-9 _'\-]+$/.test(name)) throw new ClubsError("Club names can use letters, numbers, spaces, _ - and '.");
  if (RESERVED.includes(name.toUpperCase().replace(/[^A-Z0-9]/g, ""))) throw new ClubsError("That name is reserved.");
  return name;
}

/** Club tag: 2-5 capital letters or digits (lower case is made upper case). */
export function cleanTag(raw: unknown): string {
  const tag = String(raw ?? "").trim().toUpperCase();
  if (!/^[A-Z0-9]{2,5}$/.test(tag)) throw new ClubsError("Tags are 2 to 5 letters or numbers.");
  if (RESERVED.includes(tag)) throw new ClubsError("That tag is reserved.");
  return tag;
}

/** "#RRGGBB" in upper case, or the default yellow when missing/invalid. */
export function cleanColor(raw: unknown): string {
  const c = String(raw ?? "").trim().toUpperCase();
  return /^#[0-9A-F]{6}$/.test(c) ? c : DEFAULT_COLOR;
}

/** Description: control characters removed, single spaces, at most 120 characters. */
export function cleanDescription(raw: unknown): string {
  // deno-lint-ignore no-control-regex
  const d = String(raw ?? "").replace(/[\u0000-\u001f\u007f§]/g, " ").replace(/\s+/g, " ").trim();
  if (d.length > MAX_DESCRIPTION) throw new ClubsError(`Descriptions are at most ${MAX_DESCRIPTION} characters.`);
  return d;
}

export function validUuid(u: unknown): string {
  const s = String(u ?? "").replace(/-/g, "").toLowerCase();
  if (!/^[0-9a-f]{32}$/.test(s)) throw new ClubsError("Unknown player.");
  return s;
}

function clubId(raw: unknown): number {
  const n = Number(raw);
  if (!Number.isSafeInteger(n) || n <= 0) throw new ClubsError("That club doesn't exist.");
  return n;
}

/** Who takes over when the owner leaves: the oldest officer, else the oldest member, else nobody (club ends). */
export function nextOwner(rest: { uuid: string; role: string; joinedAt: string | Date }[]): string | null {
  const t = (d: string | Date) => new Date(d).getTime();
  const by = (role: string) => rest.filter((m) => m.role === role).sort((a, b) => t(a.joinedAt) - t(b.joinedAt))[0];
  return (by("officer") ?? by("member"))?.uuid ?? null;
}

/** May a player with role `actor` kick one with role `target`? Owners kick anyone else, officers kick members. */
export function canKick(actor: string, target: string): boolean {
  return (ROLE_RANK[actor] ?? -1) >= 1 && (ROLE_RANK[actor] ?? -1) > (ROLE_RANK[target] ?? 9);
}

// deno-lint-ignore no-explicit-any
type Sql = any;

export async function clubsAction(sql: Sql, me: string, action: string, body: any) {
  body = body ?? {};
  switch (action) {
    case "club_state": break;
    case "club_top": return { ...(await state(sql, me)), ...(await top(sql)) };
    case "club_create": await create(sql, me, body); break;
    case "club_invite": await invite(sql, me, body.name); break;
    case "club_accept": await accept(sql, me, clubId(body.club)); break;
    case "club_decline": await sql`delete from rclient.club_invites where uuid = ${me} and club_id = ${clubId(body.club)}`; break;
    case "club_join": await join(sql, me, clubId(body.club)); break;
    case "club_leave": await leave(sql, me); break;
    case "club_kick": await kick(sql, me, validUuid(body.uuid)); break;
    case "club_promote": await setRole(sql, me, validUuid(body.uuid), "officer"); break;
    case "club_demote": await setRole(sql, me, validUuid(body.uuid), "member"); break;
    case "club_settings": await settings(sql, me, body); break;
    default: return null;
  }
  return await state(sql, me);
}

async function membership(sql: Sql, u: string) {
  const [r] = await sql`select club_id, role from rclient.club_members where uuid = ${u}`;
  return r ? { club: Number(r.club_id), role: String(r.role) } : null;
}

async function create(sql: Sql, me: string, body: any) {
  const name = cleanName(body.name);
  const tag = cleanTag(body.tag);
  if (await membership(sql, me)) throw new ClubsError("Leave your club first.");
  const [p] = await sql`select club_created_at > now() - make_interval(mins => ${CREATE_COOLDOWN_MINUTES}) as recent
    from rclient.players where uuid = ${me}`;
  if (p?.recent) throw new ClubsError("You made a club a moment ago. Try again in a few minutes.");
  const [taken] = await sql`select lower(name) = lower(${name}) as n, lower(tag) = lower(${tag}) as t from rclient.clubs
    where lower(name) = lower(${name}) or lower(tag) = lower(${tag}) limit 1`;
  if (taken?.n) throw new ClubsError("That club name is taken.");
  if (taken?.t) throw new ClubsError("That tag is taken.");
  try {
    await sql.begin(async (tx: Sql) => {
      const [c] = await tx`insert into rclient.clubs (name, tag, owner) values (${name}, ${tag}, ${me}) returning id`;
      await tx`insert into rclient.club_members (club_id, uuid, role) values (${c.id}, ${me}, 'owner')`;
      await tx`delete from rclient.club_invites where uuid = ${me}`;
      await tx`update rclient.players set club_created_at = now() where uuid = ${me}`;
    });
  } catch (e) {
    // a race with another player (unique indexes) or with yourself (unique member uuid)
    if (String((e as any)?.code) === "23505") throw new ClubsError("That name or tag was just taken, or you're already in a club.");
    throw e;
  }
}

async function invite(sql: Sql, me: string, rawName: unknown) {
  const mine = await membership(sql, me);
  if (!mine) throw new ClubsError("You're not in a club.");
  if (ROLE_RANK[mine.role] < 1) throw new ClubsError("Only the owner and officers can invite.");
  const name = String(rawName ?? "").trim();
  if (!/^[A-Za-z0-9_]{1,16}$/.test(name)) throw new ClubsError("That isn't a Minecraft name.");
  const [them] = await sql`select uuid, name from rclient.players where lower(name) = lower(${name})
    order by presence_at desc nulls last, last_heartbeat desc nulls last limit 1`;
  if (!them) throw new ClubsError(`${name} hasn't played with Solar Client yet.`);
  if (them.uuid === me) throw new ClubsError("You're already in your club.");
  const theirs = await membership(sql, them.uuid);
  if (theirs?.club === mine.club) throw new ClubsError(`${them.name} is already in your club.`);
  if (theirs) throw new ClubsError(`${them.name} is already in another club.`);
  await sql`delete from rclient.club_invites where club_id = ${mine.club}
    and created_at < now() - make_interval(days => ${INVITE_DAYS})`;
  const [n] = await sql`select
      (select count(*)::int from rclient.club_members where club_id = ${mine.club}) as members,
      (select count(*)::int from rclient.club_invites where club_id = ${mine.club}) as invites`;
  if (n.members >= MAX_MEMBERS) throw new ClubsError(`Clubs are limited to ${MAX_MEMBERS} members.`);
  if (n.invites >= MAX_PENDING_INVITES) throw new ClubsError("Your club has too many invites waiting. Try again later.");
  await sql`insert into rclient.club_invites (club_id, uuid, invited_by) values (${mine.club}, ${them.uuid}, ${me})
    on conflict (club_id, uuid) do update set created_at = now(), invited_by = excluded.invited_by`;
}

/** Adds me to the club inside a transaction that locks the club row, so two joins can't pass the member limit. */
async function addMember(sql: Sql, me: string, id: number, check: (tx: Sql, club: any) => Promise<void>) {
  if (await membership(sql, me)) throw new ClubsError("Leave your club first.");
  try {
    await sql.begin(async (tx: Sql) => {
      const [club] = await tx`select id, name, open from rclient.clubs where id = ${id} for update`;
      if (!club) throw new ClubsError("That club doesn't exist any more.");
      await check(tx, club);
      const [n] = await tx`select count(*)::int as n from rclient.club_members where club_id = ${id}`;
      if (n.n >= MAX_MEMBERS) throw new ClubsError("That club is full.");
      await tx`insert into rclient.club_members (club_id, uuid, role) values (${id}, ${me}, 'member')`;
      await tx`delete from rclient.club_invites where uuid = ${me}`;
    });
  } catch (e) {
    if (String((e as any)?.code) === "23505") throw new ClubsError("Leave your club first.");
    throw e;
  }
}

async function accept(sql: Sql, me: string, id: number) {
  await addMember(sql, me, id, async (tx) => {
    const [inv] = await tx`select 1 from rclient.club_invites where uuid = ${me} and club_id = ${id}
      and created_at > now() - make_interval(days => ${INVITE_DAYS})`;
    if (!inv) throw new ClubsError("That invite has expired.");
  });
}

async function join(sql: Sql, me: string, id: number) {
  await addMember(sql, me, id, async (tx, club) => {
    if (club.open) return;
    // a closed club can still be joined with a pending invite
    const [inv] = await tx`select 1 from rclient.club_invites where uuid = ${me} and club_id = ${id}
      and created_at > now() - make_interval(days => ${INVITE_DAYS})`;
    if (!inv) throw new ClubsError("That club is invite only.");
  });
}

async function leave(sql: Sql, me: string) {
  const mine = await membership(sql, me);
  if (!mine) return;
  await sql.begin(async (tx: Sql) => {
    await tx`select id from rclient.clubs where id = ${mine.club} for update`;
    await tx`delete from rclient.club_members where uuid = ${me}`;
    await tx`delete from rclient.club_invites where club_id = ${mine.club} and invited_by = ${me}`;
    if (mine.role !== "owner") return;
    const rest = await tx`select uuid, role, joined_at from rclient.club_members where club_id = ${mine.club}`;
    const heir = nextOwner(rest.map((r: any) => ({ uuid: r.uuid, role: r.role, joinedAt: r.joined_at })));
    if (!heir) {
      await tx`delete from rclient.clubs where id = ${mine.club}`; // cascades invites
      return;
    }
    await tx`update rclient.club_members set role = 'owner' where uuid = ${heir} and club_id = ${mine.club}`;
    await tx`update rclient.clubs set owner = ${heir} where id = ${mine.club}`;
  });
}

async function kick(sql: Sql, me: string, who: string) {
  if (who === me) return await leave(sql, me);
  const mine = await membership(sql, me);
  if (!mine) throw new ClubsError("You're not in a club.");
  const theirs = await membership(sql, who);
  if (!theirs || theirs.club !== mine.club) {
    // maybe it's a pending invite to cancel
    if (ROLE_RANK[mine.role] < 1) throw new ClubsError("Only the owner and officers can remove players.");
    await sql`delete from rclient.club_invites where club_id = ${mine.club} and uuid = ${who}`;
    return;
  }
  if (!canKick(mine.role, theirs.role)) {
    throw new ClubsError(mine.role === "member" ? "Only the owner and officers can remove players." : "Only the owner can remove officers.");
  }
  await sql`delete from rclient.club_members where uuid = ${who} and club_id = ${mine.club}`;
}

async function setRole(sql: Sql, me: string, who: string, role: "officer" | "member") {
  const mine = await membership(sql, me);
  if (!mine || mine.role !== "owner") throw new ClubsError("Only the club owner can change roles.");
  if (who === me) throw new ClubsError("You can't change your own role.");
  const theirs = await membership(sql, who);
  if (!theirs || theirs.club !== mine.club) throw new ClubsError("They're not in your club.");
  await sql`update rclient.club_members set role = ${role} where uuid = ${who} and club_id = ${mine.club}`;
}

async function settings(sql: Sql, me: string, body: any) {
  const mine = await membership(sql, me);
  if (!mine || mine.role !== "owner") throw new ClubsError("Only the club owner can change settings.");
  const [c] = await sql`select description, open, color from rclient.clubs where id = ${mine.club}`;
  const description = body.description === undefined ? c.description : cleanDescription(body.description);
  const open = body.open === undefined ? c.open : !!body.open;
  const color = body.color === undefined ? c.color : cleanColor(body.color);
  await sql`update rclient.clubs set description = ${description}, open = ${open}, color = ${color} where id = ${mine.club}`;
}

const iso = (d: unknown) => (d ? new Date(d as string).toISOString() : null);
const hours = (s: unknown) => Math.round((Number(s ?? 0) / 3600) * 10) / 10;

async function top(sql: Sql) {
  const rows = await sql`
    select c.id, c.name, c.tag, c.color, c.open, c.description, count(*)::int as members,
      coalesce(sum(p.total_seconds), 0) as seconds
    from rclient.clubs c join rclient.club_members m on m.club_id = c.id join rclient.players p on p.uuid = m.uuid
    group by c.id order by seconds desc, c.id limit 25`;
  const open = await sql`
    select c.id, c.name, c.tag, c.color, c.open, c.description, count(*)::int as members,
      coalesce(sum(p.total_seconds), 0) as seconds
    from rclient.clubs c join rclient.club_members m on m.club_id = c.id join rclient.players p on p.uuid = m.uuid
    where c.open group by c.id having count(*) < ${MAX_MEMBERS} order by seconds desc, c.id limit 25`;
  const row = (r: any) => ({
    id: Number(r.id), name: r.name, tag: r.tag, color: r.color, open: !!r.open, description: r.description,
    members: Number(r.members), hours: hours(r.seconds),
  });
  return { top: rows.map(row), openClubs: open.map(row) };
}

export async function state(sql: Sql, me: string) {
  const [self] = await sql`select uuid, name from rclient.players where uuid = ${me}`;
  const invites = await sql`
    select c.id, c.name, c.tag, c.color, i.invited_by, p.name as from_name, i.created_at
    from rclient.club_invites i join rclient.clubs c on c.id = i.club_id join rclient.players p on p.uuid = i.invited_by
    where i.uuid = ${me} and i.created_at > now() - make_interval(days => ${INVITE_DAYS}) order by i.created_at`;

  let club = null;
  const mine = await membership(sql, me);
  if (mine) {
    const [c] = await sql`select id, name, tag, color, owner, description, open, created_at from rclient.clubs where id = ${mine.club}`;
    const members = await sql`
      select p.uuid, p.name, m.role, m.joined_at, p.total_seconds,
        (p.presence_at > now() - make_interval(secs => ${ONLINE_SECONDS})) as online
      from rclient.club_members m join rclient.players p on p.uuid = m.uuid where m.club_id = ${mine.club}
      order by case m.role when 'owner' then 0 when 'officer' then 1 else 2 end, online desc nulls last, lower(p.name)`;
    const invited = ROLE_RANK[mine.role] >= 1
      ? await sql`select p.uuid, p.name, i.created_at from rclient.club_invites i join rclient.players p on p.uuid = i.uuid
          where i.club_id = ${mine.club} and i.created_at > now() - make_interval(days => ${INVITE_DAYS}) order by i.created_at`
      : [];
    club = {
      id: Number(c.id),
      name: c.name,
      tag: c.tag,
      color: c.color,
      owner: c.owner,
      description: c.description,
      open: !!c.open,
      createdAt: iso(c.created_at),
      role: mine.role,
      members: members.map((m: any) => ({
        uuid: m.uuid, name: m.name, role: m.role, online: !!m.online, joinedAt: iso(m.joined_at), hours: hours(m.total_seconds),
      })),
      invited: invited.map((i: any) => ({ uuid: i.uuid, name: i.name, at: iso(i.created_at) })),
    };
  }

  return {
    me: { uuid: self?.uuid ?? me, name: self?.name ?? "" },
    club,
    invites: invites.map((i: any) => ({
      club: Number(i.id), name: i.name, tag: i.tag, color: i.color, from: i.invited_by, fromName: i.from_name, at: iso(i.created_at),
    })),
  };
}

/** Public lookup: uuid -> {tag, color} for players in a club. Empty (never an error) before the migration has run. */
export async function clubTags(sql: Sql, uuids: string[]): Promise<Record<string, { tag: string; color: string }>> {
  if (uuids.length === 0) return {};
  try {
    const rows = await sql`select m.uuid, c.tag, c.color from rclient.club_members m join rclient.clubs c on c.id = m.club_id
      where m.uuid = any(${uuids})`;
    return Object.fromEntries(rows.map((r: any) => [r.uuid, { tag: r.tag, color: r.color }]));
  } catch (e) {
    console.error("club tags", e);
    return {};
  }
}
