// Solar Client API (Supabase edge function "rclient"; internal name kept for compatibility).
// Auth: requests carry the player's Minecraft access token (X-MC-Token); it is resolved with
// Mojang's profile endpoint, so a player can only ever act as their own Minecraft account.
// Playtime is counted here from heartbeats (max 150 s per beat), never trusted from the client.
// Daily rewards ("daily", "daily_claim"): a login streak and daily quests, paid from counters this function keeps.
// Advent calendar ("advent", "advent_claim") and the Winter Holidays community event: rules in advent.ts.
// Friends/parties: friend_*, friends_* and party_* (see friends.ts). Clubs: club_* (see clubs.ts). Solar Chat: chat_* (see chat.ts).
// Outfits (outfit*, outfits.ts), gifts for friends (gift*, gifts.ts), leaderboards (leaderboard.ts).
// Public actions: "lookup" (which cape/tags a list of players has), "news" and "announcements_active".
// Screenshots: screenshot_upload / screenshot_delete (see screenshots.ts). Opt-in crash reports: crash_report (public)
// and admin_crashes / admin_crash (see crashes.ts).
// Admin actions (admin_*): only for accounts in rclient.admins.
import { releaseView, stableDownloads } from "./releases.ts";
import { buildOffer, offerPrice, type Pin } from "./offer.ts";
import postgres from "npm:postgres@3.4.5";
import { fileStorage } from "../shared/file-storage.ts";
import { NEW_ITEMS } from "./catalog.ts";
import {
  currentStreak, type DayStats, LOGIN_MIN_SECONDS, nextResetIso, partnerHost, QUESTS, questProgress, rewardForStreak,
  STREAK_REWARDS, streakAfterClaim, utcDay,
} from "./daily.ts";
import { friendsAction, FriendsError } from "./friends.ts";
import { clubsAction, ClubsError, clubTags } from "./clubs.ts";
import { giftsAction } from "./gifts.ts";
import { leaderboard } from "./leaderboard.ts";
import { type OutfitSlot, outfitsAction, PlayerError } from "./outfits.ts";
import { screenshotDelete, ScreenshotError, screenshotUpload } from "./screenshots.ts";
import { adminCrash, adminCrashes, clientIp, CrashError, crashReport } from "./crashes.ts";
import { ChatError, chatAction, chatSummary } from "./chat.ts";
import { isSpecialCape, mayWear, SPECIAL_CAPES } from "./special-capes.ts";
import {
  activeTier, assignPayment, badgeFor, cleanKofiUrl, getSetting, parseKofi, PLUS_TAG, PLUS_TAG_COLOR, plusCode,
  receivePayment, setSetting, unassignedPayments,
} from "./solar-plus.ts";
import {
  ADVENT_DOORS, ADVENT_ITEM_DAYS, ADVENT_LAST_CLAIM_DAY, ADVENT_MIN_SECONDS, ADVENT_YEAR, claimProblem, claimWindowOpen,
  doorReward, doorsOpen, HOLIDAY_EVENT_ID, holidayActive, holidayWindow, WINTER_ITEMS,
} from "./advent.ts";

const sql = postgres(Deno.env.get("DATABASE_URL")!, { max: 5 });
const storage = fileStorage();
const BUCKET = "rclient-updates";
const IMAGE_TYPES: Record<string, string> = { png: "image/png", jpg: "image/jpeg", jpeg: "image/jpeg", gif: "image/gif", webp: "image/webp" };
const HEARTBEAT_MAX_GAP = 150;
const REDEEM_WINDOW_DAYS = 7;
const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

// Cape ids are stable (stored per player); names are what players see.
const CAPES = [
  { id: "classic", name: "Sunset", hours: 0, invites: 0 },
  { id: "bronze", name: "Dawn", hours: 5, invites: 0 },
  { id: "silver", name: "Moonlight", hours: 25, invites: 0 },
  { id: "gold", name: "Solar Flare", hours: 50, invites: 0 },
  { id: "reaper", name: "Eclipse", hours: 100, invites: 0 },
  { id: "legend", name: "Supernova", hours: 250, invites: 0 },
  { id: "recruiter", name: "Twin Suns", hours: 0, invites: 3 },
  { id: "ambassador", name: "Sun Crown", hours: 0, invites: 15 },
];

// ---------------- cosmetics store ----------------
// Solar coins: 10 per hour played + 100 per invited player who played 1 h + admin gifts / bought packs
// (coin_bonus) - coins_spent. Earned coins are derived from playtime, so they can't be double counted.
const COINS_PER_HOUR = 10;
const COINS_PER_INVITE = 100;
// back = wings and backpacks (hide the cape), face = masks/glasses, pet = a companion, emote = owned, never equipped
const SLOTS = ["cape", "hat", "aura", "boots", "back", "face", "pet", "emote"] as const;
const EQUIP_SLOTS = ["cape", "hat", "aura", "boots", "back", "face", "pet"];
export type Slot = (typeof SLOTS)[number];
export type Item = { id: string; slot: Slot; name: string; price: number; description: string; event?: string; only?: string; plus?: number; collection?: string };
const STORE: Item[] = [
  { id: "aurora", slot: "cape", name: "Aurora", price: 500, description: "Northern lights in green and violet." },
  { id: "ember", slot: "cape", name: "Ember", price: 400, description: "Glowing coals on black." },
  { id: "ocean", slot: "cape", name: "Ocean Tide", price: 400, description: "Deep blue waves." },
  { id: "nebula", slot: "cape", name: "Nebula", price: 700, description: "A purple star cloud." },
  { id: "sakura", slot: "cape", name: "Sakura", price: 600, description: "Cherry blossoms on pink." },
  { id: "obsidian", slot: "cape", name: "Obsidian", price: 800, description: "Dark glass with a gold edge." },
  { id: "halo_sun", slot: "hat", name: "Sun Halo", price: 300, description: "A golden ring above your head." },
  { id: "halo_frost", slot: "hat", name: "Frost Halo", price: 350, description: "A ring of snowflakes." },
  { id: "crown_flame", slot: "hat", name: "Flame Crown", price: 450, description: "A crown of small flames." },
  { id: "crown_star", slot: "hat", name: "Star Crown", price: 600, description: "Sparkling stars around your head." },
  { id: "aura_sparks", slot: "aura", name: "Spark Aura", price: 500, description: "Electric sparks around you." },
  { id: "aura_enchant", slot: "aura", name: "Arcane Aura", price: 400, description: "Enchanting runes float around you." },
  { id: "aura_cherry", slot: "aura", name: "Blossom Aura", price: 600, description: "Cherry petals drift around you." },
  { id: "boots_cloud", slot: "boots", name: "Cloud Steps", price: 250, description: "Little clouds where you walk." },
  { id: "boots_flame", slot: "boots", name: "Fire Walk", price: 350, description: "A trail of flames." },
  { id: "boots_snow", slot: "boots", name: "Snow Trail", price: 300, description: "Snowflakes behind you." },
  { id: "cat_ears", slot: "hat", name: "Cat Ears", price: 250, description: "Black cat ears that twitch now and then." },
  { id: "horns_devil", slot: "hat", name: "Devil Horns", price: 400, description: "Curved red horns." },
  { id: "wizard_hat", slot: "hat", name: "Wizard Hat", price: 550, description: "A tall purple hat with glowing stars." },
  { id: "aura_orbit", slot: "aura", name: "Orbit", price: 650, description: "Three tiny planets circle around you." },
  { id: "aura_hearts", slot: "aura", name: "Heart Aura", price: 450, description: "Hearts float up around you." },
  { id: "boots_winged", slot: "boots", name: "Winged Boots", price: 500, description: "Golden boots with flapping wings." },
  { id: "boots_slime", slot: "boots", name: "Slime Boots", price: 300, description: "Wobbly green slime blocks." },
  // animated capes (the mod flips through 8 frames)
  { id: "anim_plasma", slot: "cape", name: "Plasma", price: 1000, description: "Animated: purple and cyan plasma that never stops moving." },
  { id: "anim_pulse", slot: "cape", name: "Solar Pulse", price: 1200, description: "Animated: a beating sun with turning rays." },
  { id: "anim_rain", slot: "cape", name: "Digital Rain", price: 900, description: "Animated: green code falling down your back." },
  { id: "anim_inferno", slot: "cape", name: "Inferno", price: 1100, description: "Animated: flames rising up the cape." },
  { id: "headphones", slot: "hat", name: "Headphones", price: 350, description: "Glowing headphones that pulse to the beat." },
  { id: "aura_bubbles", slot: "aura", name: "Bubbles", price: 400, description: "Bubbles float up around you and pop." },
  { id: "boots_rocket", slot: "boots", name: "Rocket Boots", price: 600, description: "Metal boots with blue rocket flames." },
  // 1.0.20: 23 more
  { id: "thunder", slot: "cape", name: "Thunderstorm", price: 600, description: "A yellow lightning bolt through storm clouds." },
  { id: "forest", slot: "cape", name: "Night Forest", price: 450, description: "Pine trees under the moon." },
  { id: "royal", slot: "cape", name: "Royal", price: 800, description: "Red velvet with a gold crown and trim." },
  { id: "checker", slot: "cape", name: "Finish Line", price: 400, description: "Black and white racing checks." },
  { id: "honey", slot: "cape", name: "Honeycomb", price: 500, description: "Golden honey cells." },
  { id: "anim_aurora", slot: "cape", name: "Aurora Flow", price: 1100, description: "Animated: northern lights waving across the night sky." },
  { id: "anim_galaxy", slot: "cape", name: "Spiral Galaxy", price: 1300, description: "Animated: a turning galaxy full of stars." },
  { id: "anim_waves", slot: "cape", name: "Ocean Waves", price: 1000, description: "Animated: waves rolling under a sunset." },
  { id: "bunny_ears", slot: "hat", name: "Bunny Ears", price: 300, description: "Fluffy ears, one of them flops over." },
  { id: "top_hat", slot: "hat", name: "Top Hat", price: 450, description: "A classy black hat with a red band." },
  { id: "propeller_cap", slot: "hat", name: "Propeller Cap", price: 500, description: "A colourful cap with a spinning propeller." },
  { id: "viking_helmet", slot: "hat", name: "Viking Helmet", price: 550, description: "An iron helmet with big curved horns." },
  { id: "flower_crown", slot: "hat", name: "Flower Crown", price: 350, description: "A ring of pink, white and lilac flowers." },
  { id: "aura_fireflies", slot: "aura", name: "Fireflies", price: 450, description: "Little lights blinking around you." },
  { id: "aura_snow", slot: "aura", name: "Snowfall", price: 400, description: "Snowflakes falling all around you." },
  { id: "aura_notes", slot: "aura", name: "Music Notes", price: 450, description: "Colourful notes float up around you." },
  { id: "aura_butterflies", slot: "aura", name: "Butterflies", price: 600, description: "Three butterflies flutter around you." },
  { id: "aura_galaxy", slot: "aura", name: "Galaxy", price: 700, description: "A spiral galaxy turns under your feet." },
  { id: "boots_skates", slot: "boots", name: "Ice Skates", price: 400, description: "White skates with silver blades." },
  { id: "boots_lava", slot: "boots", name: "Lava Walkers", price: 550, description: "Obsidian boots with glowing lava cracks." },
  { id: "boots_ninja", slot: "boots", name: "Ninja Tabi", price: 300, description: "Black split-toe boots with a red ribbon." },
  { id: "boots_crystal", slot: "boots", name: "Crystal Boots", price: 600, description: "Amethyst boots with glowing crystals." },
  { id: "boots_bunny", slot: "boots", name: "Bunny Slippers", price: 350, description: "Fluffy slippers with little ears." },
  // 1.0.22: 200 more, generated from Rclient/cosmetics/catalog.json
  ...NEW_ITEMS,
];

// ---------------- player tags (shown after the name in the in-game tab list) ----------------
// Admins set tags per player and a colour per tag (rclient.tag_colors, keyed by the lower-case tag).
const TAG_PALETTE = ["#FF5A5A", "#FF9A3A", "#FFD23A", "#7AE85A", "#3AD8A0", "#3AC8FF", "#4A8CFF", "#A06BFF", "#FF6BD8", "#E8E8E8"];
const TAG_DEFAULTS: Record<string, string> = {
  owner: "#FFB400", admin: "#FF5A5A", staff: "#FF5A5A", mod: "#4A8CFF", moderator: "#4A8CFF", partner: "#A06BFF",
  "beta tester": "#3AC8FF", tester: "#3AC8FF", vip: "#7AE85A", developer: "#3AD8A0", dev: "#3AD8A0",
  youtuber: "#FF5A5A", creator: "#FF6BD8", streamer: "#A06BFF", booster: "#FF6BD8", friend: "#7AE85A",
};

function defaultTagColor(tag: string) {
  const k = tag.toLowerCase();
  if (TAG_DEFAULTS[k]) return TAG_DEFAULTS[k];
  let h = 0;
  for (const c of k) h = (h * 31 + c.charCodeAt(0)) >>> 0;
  return TAG_PALETTE[h % TAG_PALETTE.length];
}

/** Colour of every given tag: the admin's choice, or a default. Keys are lower-case. */
async function tagColors(tags: string[]): Promise<Record<string, string>> {
  const keys = [...new Set(tags.map((t) => String(t).toLowerCase()))];
  const out: Record<string, string> = {};
  if (keys.length === 0) return out;
  for (const k of keys) out[k] = defaultTagColor(k);
  for (const r of await sql`select tag, color from rclient.tag_colors where tag = any(${keys})`) out[r.tag] = r.color;
  return out;
}

// ---------------- community events ----------------
// Server events: the mod pings "server_ping" once a minute while you play on the event server; time between pings
// (max 150 s) counts. Playtime events (server null, like Winter Holidays) count every heartbeat instead and run by
// date. Every reward unlocks for everyone, for free, when the whole community reaches its hours.
const EVENTS = [
  {
    id: "cu",
    name: "Corrupted Universe",
    server: "corruptedmc.lol" as string | null,
    goalHours: 1000,
    // your own hours on the event server: coins, paid once
    coinRewards: [
      { hours: 5, coins: 50 },
      { hours: 10, coins: 100 },
      { hours: 25, coins: 250 },
      { hours: 50, coins: 500 },
      { hours: 100, coins: 1000 },
    ],
    rewards: [
      { hours: 200, item: { id: "cu_rift", slot: "cape" as Slot, name: "Corrupted Rift", description: "A glitching purple crack through the void." } },
      { hours: 400, item: { id: "cu_boots", slot: "boots" as Slot, name: "Void Walkers", description: "Black boots with glowing purple cracks." } },
      { hours: 600, item: { id: "cu_crown", slot: "hat" as Slot, name: "Corrupted Crown", description: "Broken spikes and glitching bits." } },
      { hours: 800, item: { id: "cu_aura", slot: "aura" as Slot, name: "Void Rift", description: "Void shards that glitch around you." } },
      { hours: 1000, item: { id: "cu_core", slot: "cape" as Slot, name: "Corrupted Core", description: "The core of the Corrupted Universe." } },
    ],
  },
  {
    id: HOLIDAY_EVENT_ID,
    name: "Winter Holidays",
    server: null,
    goalHours: 500,
    // your own Solar Client hours during the event
    coinRewards: [
      { hours: 1, coins: 25 },
      { hours: 3, coins: 50 },
      { hours: 6, coins: 100 },
      { hours: 12, coins: 200 },
      { hours: 24, coins: 400 },
    ],
    rewards: [
      { hours: 500, item: { ...WINTER_ITEMS.xmas_snowman, slot: "pet" as Slot } },
    ],
  },
];
type CommunityEvent = (typeof EVENTS)[number];
const EVENT_ITEMS: Item[] = EVENTS.flatMap((e) => e.rewards.map((r) => ({ ...r.item, price: 0, event: e.id })));
// winter cosmetics behind the advent calendar doors: owned once the door is opened (rclient.owned_items, price 0)
const ADVENT_ITEMS: Item[] = Object.values(ADVENT_ITEM_DAYS).map((id) => ({ ...WINTER_ITEMS[id], price: 0, event: "advent" }));
// personal cosmetics: made for one player (Minecraft uuid without dashes), free for them, hidden for everyone else
const PERSONAL_ITEMS: Item[] = [
  { id: "tail_raccoon", slot: "back", name: "Raccoon Tail", price: 0, description: "A fluffy striped raccoon tail that swings as you move. Made for myval_peta.", only: "205e2ebd465045dda224e030803b7eb4" },
];
// Solar+ cosmetics (solar-plus.ts): worn while the player's Solar+ is tier 3 (500 Kč+) and active, hidden for others
const PLUS_ITEMS: Item[] = [
  { id: "wings_solar_plus", slot: "back", name: "Solar+ Wings", price: 0, description: "Glowing cyan sun wings. For Solar+ supporters.", plus: 3 },
  { id: "halo_solar_plus", slot: "hat", name: "Solar+ Halo", price: 0, description: "A cyan sun ring over your head. For Solar+ supporters.", plus: 3 },
];
const ALL_ITEMS: Item[] = [...STORE, ...EVENT_ITEMS, ...ADVENT_ITEMS, ...PERSONAL_ITEMS, ...PLUS_ITEMS];

/** The player's Solar+ tier that counts now (0 = none or expired). */
async function plusTierOf(uuid: string): Promise<number> {
  const [p] = await sql`select plus_tier, plus_until from rclient.players where uuid = ${uuid}`;
  return p ? activeTier(Number(p.plus_tier), p.plus_until ? new Date(p.plus_until) : null, new Date()) : 0;
}

async function plusStatus(uuid: string) {
  const [p] = await sql`select plus_tier, plus_until from rclient.players where uuid = ${uuid}`;
  const tier = activeTier(Number(p.plus_tier), p.plus_until ? new Date(p.plus_until) : null, new Date());
  return {
    code: await plusCode(sql, uuid),
    tier,
    until: tier > 0 ? p.plus_until : null,
    kofiUrl: await getSetting(sql, "kofi_url"),
    coins: (await balance(uuid)).coins,
  };
}

/** Whether an event counts hours now: playtime events by date (advent.ts), server events while an admin runs them. */
function eventRunning(ev: CommunityEvent, dbActive: boolean): boolean {
  return ev.server === null ? holidayActive(utcDay(new Date())) : dbActive;
}

let unlockCache: { ids: Set<string>; hours: Record<string, number>; active: Record<string, boolean>; until: number } | null = null;

/** Community hours per event and the event items unlocked so far (cached for a minute). */
async function eventState() {
  if (unlockCache && unlockCache.until > Date.now()) return unlockCache;
  const rows = await sql`select event, coalesce(sum(seconds), 0) as s from rclient.event_play group by event`;
  const hours: Record<string, number> = {};
  for (const r of rows) hours[r.event] = Number(r.s) / 3600;
  const ids = new Set<string>();
  for (const e of EVENTS) for (const r of e.rewards) if ((hours[e.id] ?? 0) >= r.hours) ids.add(r.item.id);
  const active: Record<string, boolean> = {};
  for (const r of await sql`select id, active from rclient.events`) active[r.id] = !!r.active;
  unlockCache = { ids, hours, active, until: Date.now() + 60_000 };
  return unlockCache;
}

async function serverPing(uuid: string, server: unknown) {
  const host = String(server ?? "").toLowerCase();
  const ev = EVENTS.find((e) => e.server === host);
  // partner servers: the mod pings once per join; it counts towards today's "join a partner server" quest
  const partner = partnerHost(host, await partnerHosts());
  let quests: string[] = [];
  if (partner) {
    const day = utcDay(new Date());
    await sql`
      insert into rclient.daily_play (uuid, day, partner_joins) values (${uuid}, ${day}, 1)
      on conflict (uuid, day) do update set partner_joins = rclient.daily_play.partner_joins + 1`;
    quests = await payQuests(uuid, day);
    if (!ev) return { ok: true, counted: false, partner: true, questsCompleted: quests };
  }
  if (!ev) throw new UserError("Not an event server.");
  const [state] = await sql`select active from rclient.events where id = ${ev.id}`;
  if (!state?.active) return { ok: true, counted: false, partner: !!partner, questsCompleted: quests };
  const [row] = await sql`
    insert into rclient.event_play (event, uuid, seconds, last_ping) values (${ev.id}, ${uuid}, 0, now())
    on conflict (event, uuid) do update set
      seconds = rclient.event_play.seconds + case
        when rclient.event_play.last_ping is not null and now() - rclient.event_play.last_ping <= make_interval(secs => ${HEARTBEAT_MAX_GAP})
        then greatest(0, extract(epoch from now() - rclient.event_play.last_ping))::bigint else 0 end,
      last_ping = now()
    returning seconds`;
  const paid = await payEventMilestones(ev, uuid, Number(row.seconds));
  return { ok: true, counted: true, coins: paid, partner: !!partner, questsCompleted: quests };
}

/** Personal milestones: coins once per milestone (the primary key makes a second claim a no-op). Returns coins paid now. */
async function payEventMilestones(ev: CommunityEvent, uuid: string, seconds: number): Promise<number> {
  let paid = 0;
  for (const m of ev.coinRewards) {
    if (seconds < m.hours * 3600) continue;
    await sql.begin(async (tx) => {
      const [claim] = await tx`
        insert into rclient.event_claims (event, uuid, hours, coins) values (${ev.id}, ${uuid}, ${m.hours}, ${m.coins})
        on conflict do nothing returning hours`;
      if (!claim) return;
      await tx`update rclient.players set coin_bonus = coin_bonus + ${m.coins} where uuid = ${uuid}`;
      await tx`insert into rclient.coin_log (uuid, amount, reason) values (${uuid}, ${m.coins}, ${`event ${ev.id} ${m.hours}h`})`;
      paid += m.coins;
    });
  }
  return paid;
}

/** Playtime events: a heartbeat's seconds also count towards every playtime event that runs today. */
async function countPlaytimeEvents(uuid: string, delta: number): Promise<number> {
  let paid = 0;
  for (const ev of EVENTS) {
    if (ev.server !== null || !eventRunning(ev, false) || delta <= 0) continue;
    const [row] = await sql`
      insert into rclient.event_play (event, uuid, seconds, last_ping) values (${ev.id}, ${uuid}, ${delta}, now())
      on conflict (event, uuid) do update set seconds = rclient.event_play.seconds + excluded.seconds, last_ping = now()
      returning seconds`;
    paid += await payEventMilestones(ev, uuid, Number(row.seconds));
  }
  return paid;
}

/** Public: the event's community progress, rewards and top players (and your own hours when signed in). */
async function eventInfo(id: unknown, uuid: string | null) {
  const ev = EVENTS.find((e) => e.id === String(id ?? "cu")) ?? EVENTS[0];
  const window = ev.server === null ? holidayWindow() : null;
  const [t] = await sql`
    select coalesce(sum(seconds), 0) as s, count(*) filter (where seconds > 0) as players,
           count(*) filter (where last_ping > now() - interval '3 minutes') as online
    from rclient.event_play where event = ${ev.id}`;
  const top = await sql`
    select p.name, e.seconds from rclient.event_play e join rclient.players p on p.uuid = e.uuid
    where e.event = ${ev.id} and e.seconds > 0 order by e.seconds desc limit 10`;
  const mine = uuid ? (await sql`select seconds from rclient.event_play where event = ${ev.id} and uuid = ${uuid}`)[0] : null;
  const claimed = uuid
    ? new Set((await sql`select hours from rclient.event_claims where event = ${ev.id} and uuid = ${uuid}`).map((r) => Number(r.hours)))
    : new Set<number>();
  const [state] = await sql`select active, started_at from rclient.events where id = ${ev.id}`;
  const total = Number(t.s) / 3600;
  return {
    id: ev.id,
    name: ev.name,
    // "" for playtime events: launchers before 1.0.35 read this as a string
    server: ev.server ?? "",
    goalHours: ev.goalHours,
    hours: Math.round(total * 10) / 10,
    players: Number(t.players),
    online: Number(t.online),
    myHours: mine ? hours(mine.seconds) : 0,
    active: eventRunning(ev, !!state?.active),
    startedAt: window ? window.startsAt : state?.started_at ?? null,
    // playtime events: every minute with Solar Client counts, between these times (null for server events)
    startsAt: window?.startsAt ?? null,
    endsAt: window?.endsAt ?? null,
    coinRewards: ev.coinRewards.map((m) => ({ ...m, claimed: claimed.has(m.hours) })),
    rewards: ev.rewards.map((r) => ({ hours: r.hours, ...r.item, unlocked: total >= r.hours })),
    top: top.map((r) => ({ name: r.name, hours: hours(r.seconds) })),
  };
}

type Profile = { uuid: string; name: string };
const profileCache = new Map<string, { p: Profile; until: number }>();

class UserError extends Error {}

// ---------------- clips ----------------
// Solar Clips shared from the game: private bucket "clips", one row per clip in rclient.clips. The game asks for a
// one-time upload URL (size and quota checked here), PUTs the mp4, and shares .../rclient?clip=<id>, which
// redirects to a 1 h signed download URL.
const CLIP_BUCKET = "clips";
const CLIP_MAX_BYTES = 100 * 1024 * 1024;
const CLIP_MAX_PER_PLAYER = 20;
const CLIP_ID_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

function clipId(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(10));
  return Array.from(bytes, (b) => CLIP_ID_ALPHABET[b % CLIP_ID_ALPHABET.length]).join("");
}

async function clipUpload(uuid: string, body: any) {
  const size = Number(body.size);
  if (!Number.isFinite(size) || size <= 0) throw new UserError("That clip is empty.");
  if (size > CLIP_MAX_BYTES) throw new UserError("Clips over 100 MB can't be shared.");
  const name = String(body.name ?? "clip.mp4").replace(/[^\w .()-]/g, "").slice(0, 80) || "clip.mp4";
  const [{ count }] = await sql`select count(*)::int as count from rclient.clips where uuid = ${uuid}`;
  if (count >= CLIP_MAX_PER_PLAYER) {
    throw new UserError(`You can share up to ${CLIP_MAX_PER_PLAYER} clips. Delete an old one in Solar › Clips first.`);
  }
  const id = clipId();
  const path = `${uuid}/${id}.mp4`;
  const { data, error } = await storage.from(CLIP_BUCKET).createSignedUploadUrl(path);
  if (error || !data) throw new Error(`clip upload url: ${error?.message}`);
  await sql`insert into rclient.clips (id, uuid, path, name, size) values (${id}, ${uuid}, ${path}, ${name}, ${size})`;
  return { id, uploadUrl: data.signedUrl, url: `${(Deno.env.get("RCLIENT_PUBLIC_URL") ?? "https://api.solarmc.fun").replace(/\/+$/, "")}/?clip=${id}` };
}

async function clipDelete(uuid: string, id: string) {
  const [row] = await sql`select path from rclient.clips where id = ${id} and uuid = ${uuid}`;
  if (!row) throw new UserError("That clip isn't shared any more.");
  await storage.from(CLIP_BUCKET).remove([row.path]);
  await sql`delete from rclient.clips where id = ${id}`;
  return { ok: true };
}

async function openClip(id: string): Promise<Response> {
  if (!/^[A-Za-z0-9]{10}$/.test(id)) return json({ error: "Clip not found." }, 404);
  const [row] = await sql`select path from rclient.clips where id = ${id}`;
  if (!row) return json({ error: "Clip not found." }, 404);
  const { data, error } = await storage.from(CLIP_BUCKET).createSignedUrl(row.path, 3600);
  if (error || !data) return json({ error: "Clip not found." }, 404);
  return new Response(null, { status: 302, headers: { Location: data.signedUrl, "Cache-Control": "no-store" } });
}

async function sha(s: string) {
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s));
  return Array.from(new Uint8Array(d)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

let solarClientKey: CryptoKey | null = null;

async function getSolarClientKey(): Promise<CryptoKey> {
  if (!solarClientKey) {
    const secret = Deno.env.get("SOLAR_CLIENT_SECRET") ?? "";
    solarClientKey = await crypto.subtle.importKey(
      "raw",
      new TextEncoder().encode(secret),
      { name: "HMAC", hash: "SHA-256" },
      false,
      ["sign", "verify"],
    );
  }
  return solarClientKey;
}

async function hmacHex(key: CryptoKey, message: string): Promise<string> {
  const sig = new Uint8Array(
    await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(message)),
  );
  return Array.from(sig).map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** Constant-time string comparison to avoid timing leaks. */
function timingSafeEquals(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function issueValidationKey(profile: Profile) {
  const key = crypto.randomUUID();
  await sql`
    insert into rclient.validation_keys (key, uuid, expires_at)
    values (${key}, ${profile.uuid}, now() + interval '10 minutes')`;
  return { key, expires_at: new Date(Date.now() + 10 * 60_000).toISOString() };
}

async function verifyValidationKey(key: string, uuid: string) {
  const [row] = await sql`
    select uuid, used, expires_at from rclient.validation_keys where key = ${key} for update`;
  if (!row) return { valid: false, reason: "unknown key" };
  if (row.used) return { valid: false, reason: "key already used" };
  if (new Date(row.expires_at) < new Date()) return { valid: false, reason: "key expired" };
  if (String(row.uuid).toLowerCase() !== String(uuid).toLowerCase())
    return { valid: false, reason: "key not for this player" };
  await sql`update rclient.validation_keys set used = true where key = ${key}`;
  return { valid: true, uuid: String(row.uuid) };
}

async function profileOf(token: string): Promise<Profile | null> {
  const key = await sha(token);
  const hit = profileCache.get(key);
  if (hit && hit.until > Date.now()) return hit.p;
  const r = await fetch("https://api.minecraftservices.com/minecraft/profile", {
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!r.ok) return null;
  const j = await r.json();
  if (!j?.id || !j?.name) return null;
  const p = { uuid: String(j.id).replace(/-/g, "").toLowerCase(), name: String(j.name) };
  profileCache.set(key, { p, until: Date.now() + 10 * 60_000 });
  return p;
}

function newCode() {
  const b = crypto.getRandomValues(new Uint8Array(6));
  return Array.from(b, (x) => CODE_ALPHABET[x % CODE_ALPHABET.length]).join("");
}

async function ensurePlayer(p: Profile) {
  for (let i = 0; i < 5; i++) {
    try {
      await sql`
        insert into rclient.players (uuid, name, invite_code) values (${p.uuid}, ${p.name}, ${newCode()})
        on conflict (uuid) do update set name = excluded.name`;
      return;
    } catch (e) {
      if (String(e).includes("invite_code")) continue;
      throw e;
    }
  }
  throw new Error("could not allocate invite code");
}

const hours = (s: number | string | bigint) => Math.round((Number(s) / 3600) * 10) / 10;

async function isAdmin(uuid: string) {
  const [r] = await sql`select 1 as ok from rclient.admins where uuid = ${uuid}`;
  return !!r;
}

async function summary(uuid: string) {
  const [me] = await sql`select uuid, name, invite_code, invited_by, total_seconds, created_at, tags from rclient.players where uuid = ${uuid}`;
  const inviter = me.invited_by
    ? (await sql`select name, total_seconds from rclient.players where uuid = ${me.invited_by}`)[0]
    : null;
  const invitees = await sql`select name, total_seconds from rclient.players where invited_by = ${uuid} order by total_seconds desc`;
  const [team] = await sql`select team_seconds, invites from rclient.team_stats where uuid = ${uuid}`;
  const [rh] = await sql`select count(*) + 1 as r from rclient.team_stats where team_seconds > ${team.team_seconds}`;
  const [ri] = await sql`select count(*) + 1 as r from rclient.team_stats where invites > ${team.invites}`;
  const canRedeem = !me.invited_by && Date.now() - new Date(me.created_at).getTime() < REDEEM_WINDOW_DAYS * 86400_000;
  return {
    me: { name: me.name, code: me.invite_code, hours: hours(me.total_seconds) },
    inviter: inviter ? { name: inviter.name, hours: hours(inviter.total_seconds) } : null,
    invitees: invitees.map((i) => ({ name: i.name, hours: hours(i.total_seconds) })),
    team: { hours: hours(team.team_seconds), invites: Number(team.invites), rankHours: Number(rh.r), rankInvites: Number(ri.r) },
    canRedeem,
    isAdmin: await isAdmin(uuid),
    tags: me.tags ?? [],
    tagColors: await tagColors(me.tags ?? []),
  };
}

async function redeem(uuid: string, rawCode: string) {
  const code = String(rawCode ?? "").trim().toUpperCase();
  if (!/^[A-Z0-9]{6}$/.test(code)) return { error: "That is not a valid invite code." };
  const [me] = await sql`select invited_by, created_at from rclient.players where uuid = ${uuid}`;
  if (me.invited_by) return { error: "You already used an invite code." };
  if (Date.now() - new Date(me.created_at).getTime() > REDEEM_WINDOW_DAYS * 86400_000)
    return { error: `Invite codes only work in your first ${REDEEM_WINDOW_DAYS} days.` };
  const [inviter] = await sql`select uuid from rclient.players where invite_code = ${code}`;
  if (!inviter) return { error: "No player has that invite code." };
  if (inviter.uuid === uuid) return { error: "You can't use your own code." };
  const [loop] = await sql`
    with recursive up(uuid, invited_by, depth) as (
      select uuid, invited_by, 0 from rclient.players where uuid = ${inviter.uuid}
      union all
      select p.uuid, p.invited_by, up.depth + 1 from rclient.players p join up on p.uuid = up.invited_by where up.depth < 1000
    ) select 1 as hit from up where uuid = ${uuid} limit 1`;
  if (loop) return { error: "That player joined through you, so you can't use their code." };
  await sql`update rclient.players set invited_by = ${inviter.uuid}, invited_at = now() where uuid = ${uuid} and invited_by is null`;
  return { ok: true };
}

async function heartbeat(uuid: string) {
  // the old row is read in the same statement so the added seconds can also go to today's daily counter
  const [r] = await sql`
    with old as (select last_heartbeat from rclient.players where uuid = ${uuid} for update),
    d as (
      select case
        when last_heartbeat is not null and now() - last_heartbeat <= make_interval(secs => ${HEARTBEAT_MAX_GAP})
        then greatest(0, extract(epoch from now() - last_heartbeat))::bigint else 0 end as delta
      from old)
    update rclient.players p set total_seconds = p.total_seconds + d.delta, last_heartbeat = now()
    from d where p.uuid = ${uuid} returning p.total_seconds, d.delta`;
  const day = utcDay(new Date());
  await sql`
    insert into rclient.daily_play (uuid, day, play_seconds) values (${uuid}, ${day}, ${Number(r.delta)})
    on conflict (uuid, day) do update set play_seconds = rclient.daily_play.play_seconds + excluded.play_seconds`;
  const paid = await payQuests(uuid, day);
  const eventCoins = await countPlaytimeEvents(uuid, Number(r.delta));
  return { hours: hours(r.total_seconds), questsCompleted: paid, eventCoins };
}

// ---------------- daily login streak and quests (rules in daily.ts) ----------------

async function dayStats(uuid: string, day: string): Promise<DayStats> {
  const [d] = await sql`select play_seconds, partner_joins from rclient.daily_play where uuid = ${uuid} and day = ${day}`;
  return { playSeconds: Number(d?.play_seconds ?? 0), partnerJoins: Number(d?.partner_joins ?? 0) };
}

/** Pays every quest of `day` that is done and not paid yet; returns the ids paid now. */
async function payQuests(uuid: string, day: string): Promise<string[]> {
  const stats = await dayStats(uuid, day);
  const paid: string[] = [];
  for (const q of QUESTS) {
    if (!questProgress(q, stats).done) continue;
    await sql.begin(async (tx) => {
      const [claim] = await tx`
        insert into rclient.daily_claims (uuid, day, kind, coins) values (${uuid}, ${day}, ${q.id}, ${q.coins})
        on conflict do nothing returning kind`;
      if (!claim) return;
      await tx`update rclient.players set coin_bonus = coin_bonus + ${q.coins} where uuid = ${uuid}`;
      await tx`insert into rclient.coin_log (uuid, amount, reason) values (${uuid}, ${q.coins}, ${`daily ${q.id}`})`;
      paid.push(q.id);
    });
  }
  return paid;
}

async function dailyState(uuid: string) {
  const now = new Date();
  const day = utcDay(now);
  const stats = await dayStats(uuid, day);
  const [p] = await sql`select login_streak, login_last_day from rclient.players where uuid = ${uuid}`;
  const lastDay = p?.login_last_day ? utcDay(new Date(p.login_last_day)) : null;
  const streak = currentStreak(Number(p?.login_streak ?? 0), lastDay, day);
  const claimedToday = lastDay === day;
  const nextStreak = streakAfterClaim(streak, lastDay, day) ?? streak;
  const needSeconds = Math.max(0, LOGIN_MIN_SECONDS - stats.playSeconds);
  return {
    day,
    resetAt: nextResetIso(now),
    playMinutes: Math.floor(stats.playSeconds / 60),
    coins: (await balance(uuid)).coins,
    login: {
      streak,
      claimedToday,
      claimable: !claimedToday && needSeconds === 0,
      needMinutes: Math.ceil(needSeconds / 60),
      // what the next claim pays (today's, or tomorrow's once today is claimed)
      reward: rewardForStreak(claimedToday ? streak + 1 : nextStreak),
      rewards: STREAK_REWARDS,
    },
    quests: QUESTS.map((q) => ({
      id: q.id, name: q.name, description: q.description, goal: q.goal, coins: q.coins, ...questProgress(q, stats),
    })),
  };
}

async function dailyClaim(uuid: string) {
  const day = utcDay(new Date());
  let claimed = 0;
  await sql.begin(async (tx) => {
    const [p] = await tx`select login_streak, login_last_day from rclient.players where uuid = ${uuid} for update`;
    const lastDay = p.login_last_day ? utcDay(new Date(p.login_last_day)) : null;
    const next = streakAfterClaim(Number(p.login_streak), lastDay, day);
    if (next === null) throw new UserError("You already claimed today's reward. Come back tomorrow!");
    const [d] = await tx`select play_seconds from rclient.daily_play where uuid = ${uuid} and day = ${day}`;
    const need = Math.ceil(Math.max(0, LOGIN_MIN_SECONDS - Number(d?.play_seconds ?? 0)) / 60);
    if (need > 0) throw new UserError(`Play ${need} more minute${need === 1 ? "" : "s"} today to unlock it.`);
    const coins = rewardForStreak(next);
    const [claim] = await tx`
      insert into rclient.daily_claims (uuid, day, kind, coins) values (${uuid}, ${day}, 'login', ${coins})
      on conflict do nothing returning kind`;
    if (!claim) throw new UserError("You already claimed today's reward. Come back tomorrow!");
    await tx`update rclient.players set login_streak = ${next}, login_last_day = ${day}, coin_bonus = coin_bonus + ${coins}
             where uuid = ${uuid}`;
    await tx`insert into rclient.coin_log (uuid, amount, reason) values (${uuid}, ${coins}, ${`daily login day ${next}`})`;
    claimed = coins;
  });
  return { ...(await dailyState(uuid)), claimed };
}

// ---------------- advent calendar (rules in advent.ts) ----------------

async function adventState(uuid: string) {
  const now = new Date();
  const day = utcDay(now);
  const claimed = new Map<number, { coins: number; item: string | null }>();
  for (const r of await sql`select day, coins, item_id from rclient.advent_claims where uuid = ${uuid} and year = ${ADVENT_YEAR}`) {
    claimed.set(Number(r.day), { coins: Number(r.coins), item: r.item_id ?? null });
  }
  const stats = await dayStats(uuid, day);
  const open = claimWindowOpen(day) ? doorsOpen(day) : 0;
  const doors = [];
  for (let d = 1; d <= ADVENT_DOORS; d++) {
    const r = doorReward(d);
    doors.push({ day: d, coins: r.coins, item: r.item, claimed: claimed.has(d), openable: d <= open && !claimed.has(d) });
  }
  return {
    year: ADVENT_YEAR,
    today: day,
    open,
    active: claimWindowOpen(day),
    lastDay: ADVENT_LAST_CLAIM_DAY,
    resetAt: nextResetIso(now),
    needMinutes: Math.ceil(Math.max(0, ADVENT_MIN_SECONDS - stats.playSeconds) / 60),
    coins: (await balance(uuid)).coins,
    doors,
  };
}

async function adventClaim(uuid: string, door: number) {
  const day = utcDay(new Date());
  const reward = doorReward(door);
  await sql.begin(async (tx) => {
    // one claim at a time per player
    await tx`select uuid from rclient.players where uuid = ${uuid} for update`;
    const claimed = new Set<number>(
      (await tx`select day from rclient.advent_claims where uuid = ${uuid} and year = ${ADVENT_YEAR}`).map((r) => Number(r.day)),
    );
    const [d] = await tx`select play_seconds from rclient.daily_play where uuid = ${uuid} and day = ${day}`;
    const problem = claimProblem(door, day, claimed, Number(d?.play_seconds ?? 0));
    if (problem) throw new UserError(problem);
    const [claim] = await tx`
      insert into rclient.advent_claims (uuid, year, day, coins, item_id)
      values (${uuid}, ${ADVENT_YEAR}, ${door}, ${reward.coins}, ${reward.item?.id ?? null})
      on conflict do nothing returning day`;
    if (!claim) throw new UserError(`You already opened door ${door}.`);
    if (reward.item) {
      const [have] = await tx`select 1 as ok from rclient.owned_items where uuid = ${uuid} and item_id = ${reward.item.id}`;
      if (!have) await tx`insert into rclient.owned_items (uuid, item_id, price) values (${uuid}, ${reward.item.id}, 0)`;
    } else {
      await tx`update rclient.players set coin_bonus = coin_bonus + ${reward.coins} where uuid = ${uuid}`;
      await tx`insert into rclient.coin_log (uuid, amount, reason) values (${uuid}, ${reward.coins}, ${`advent ${ADVENT_YEAR} door ${door}`})`;
    }
  });
  return { ...(await adventState(uuid)), claimed: { day: door, coins: reward.coins, item: reward.item } };
}

let partnerCache: { hosts: string[]; until: number } | null = null;

/** Pinned partner servers (the ones on the launcher's Home), cached for a minute. */
async function partnerHosts(): Promise<string[]> {
  if (partnerCache && partnerCache.until > Date.now()) return partnerCache.hosts;
  const rows = await sql`select value from rclient.featured where kind = 'server' and pinned`;
  partnerCache = { hosts: rows.map((r) => String(r.value)), until: Date.now() + 60_000 };
  return partnerCache.hosts;
}

async function progress(uuid: string) {
  const [p] = await sql`select total_seconds, equipped_cape, granted_capes, tags, plus_tier, plus_until from rclient.players where uuid = ${uuid}`;
  const [t] = await sql`select invites from rclient.team_stats where uuid = ${uuid}`;
  return {
    hours: Number(p.total_seconds) / 3600,
    invites: Number(t.invites),
    equipped: p.equipped_cape as string,
    granted: (p.granted_capes ?? []) as string[],
    // for the special capes (special-capes.ts): a tag, Solar+ or the player's own uuid unlocks them
    who: { uuid, tags: (p.tags ?? []) as string[], plus: activeTier(Number(p.plus_tier), p.plus_until ? new Date(p.plus_until) : null, new Date()) },
  };
}

function unlocked(c: (typeof CAPES)[number], p: { hours: number; invites: number; granted: string[] }) {
  return p.granted.includes(c.id) || (p.hours >= c.hours && p.invites >= c.invites);
}

async function cosmetics(uuid: string) {
  const p = await progress(uuid);
  return {
    equipped: p.equipped,
    hours: Math.round(p.hours * 10) / 10,
    invites: p.invites,
    capes: CAPES.map((c) => ({
      id: c.id,
      name: c.name,
      requirement: p.granted.includes(c.id)
        ? "Gift"
        : c.invites > 0 ? `${c.invites} invites` : c.hours > 0 ? `${c.hours} h played` : "Everyone",
      unlocked: unlocked(c, p),
    })).concat(
      // special capes are listed only for the players who may wear them (nobody else sees they exist)
      SPECIAL_CAPES.filter((c) => mayWear(c.id, p.who)).map((c) => ({ id: c.id, name: c.name, requirement: c.requirement, unlocked: true })),
    ),
  };
}

async function equip(uuid: string, id: string) {
  const cape = CAPES.find((c) => c.id === id);
  const storeCape = ALL_ITEMS.find((i) => i.id === id && i.slot === "cape");
  const special = isSpecialCape(id);
  if (id !== "none" && !cape && !storeCape && !special) return { error: "Unknown cape." };
  const p = await progress(uuid);
  if (special && !mayWear(id, p.who)) return { error: "Unknown cape." };
  if (cape && !unlocked(cape, p)) return { error: "You haven't unlocked that cape yet." };
  if (storeCape && !(await owns(uuid, id))) return { error: "Buy that cape in the Cosmetics Store first." };
  await sql`update rclient.players set equipped_cape = ${id} where uuid = ${uuid}`;
  return { ok: true };
}

async function lookup(raw: unknown) {
  const empty = { capes: {}, tags: {}, tagColors: {}, hats: {}, auras: {}, boots: {}, backs: {}, faces: {}, pets: {}, clubs: {}, solar: [] as string[], badges: {} };
  if (!Array.isArray(raw)) return empty;
  const uuids = [...new Set(raw.slice(0, 200).map((u) => String(u).replace(/-/g, "").toLowerCase()))]
    .filter((u) => /^[0-9a-f]{32}$/.test(u));
  if (uuids.length === 0) return empty;
  const rows = await sql`
    select uuid, equipped_cape, equipped_hat, equipped_aura, equipped_boots, equipped_back, equipped_face, equipped_pet, tags,
           plus_tier, plus_until
    from rclient.players where uuid = any(${uuids})`;
  const now = new Date();
  const plus = new Map(rows.map((r) => [r.uuid as string, activeTier(Number(r.plus_tier), r.plus_until ? new Date(r.plus_until) : null, now)]));
  // the tags shown after the name: the admin's tags, plus SOLAR+ for active tier 3
  const shownTags = new Map(rows.map((r) => [r.uuid as string,
    [...((r.tags ?? []) as string[]), ...((plus.get(r.uuid) ?? 0) >= 3 ? [PLUS_TAG] : [])]]));
  // Solar+ items show only while their wearer's Solar+ is still tier 3
  const pick = (col: string) =>
    Object.fromEntries(rows.filter((r) => r[col] && r[col] !== "none")
      .filter((r) => !PLUS_ITEMS.some((i) => i.id === r[col]) || (plus.get(r.uuid) ?? 0) >= 3)
      .map((r) => [r.uuid, r[col]]));
  const colors = await tagColors(rows.flatMap((r) => (r.tags ?? []) as string[]));
  if ([...plus.values()].some((t) => t >= 3)) colors[PLUS_TAG.toLowerCase()] = PLUS_TAG_COLOR;
  return {
    // a special cape shows only while its wearer still has the tag / Solar+ (or is its one player)
    capes: Object.fromEntries(Object.entries(pick("equipped_cape") as Record<string, string>).filter(([u, cape]) =>
      !isSpecialCape(cape) || mayWear(cape, { uuid: u, tags: (rows.find((r) => r.uuid === u)?.tags ?? []) as string[], plus: plus.get(u) ?? 0 }))),
    tags: Object.fromEntries([...shownTags].filter(([, t]) => t.length > 0)),
    // lower-case tag -> "#RRGGBB" (mods from 1.0.20 show tags in this colour after the name in the tab list)
    tagColors: colors,
    // uuid -> staff / creator / beta / plus: the colour of the Solar badge (mods from 1.0.39; missing = grey)
    badges: Object.fromEntries(rows.map((r) => [r.uuid, badgeFor((r.tags ?? []) as string[], plus.get(r.uuid) ?? 0)]).filter(([, b]) => b)),
    hats: pick("equipped_hat"),
    auras: pick("equipped_aura"),
    boots: pick("equipped_boots"),
    backs: pick("equipped_back"),
    faces: pick("equipped_face"),
    pets: pick("equipped_pet"),
    // uuid -> {tag, color} of their Solar club (newer mods show [TAG] after the name in the tab list)
    clubs: await clubTags(sql, uuids),
    // everyone among them who uses Solar Client (shown with the Solar logo in the tab list and name tags)
    solar: rows.map((r) => r.uuid),
  };
}

async function owns(uuid: string, item: string) {
  const personal = PERSONAL_ITEMS.find((i) => i.id === item);
  if (personal) return personal.only === uuid;
  const plusItem = PLUS_ITEMS.find((i) => i.id === item);
  if (plusItem) return (await plusTierOf(uuid)) >= (plusItem.plus ?? 3);
  if (EVENT_ITEMS.some((i) => i.id === item)) return (await eventState()).ids.has(item);
  const [r] = await sql`select 1 as ok from rclient.owned_items where uuid = ${uuid} and item_id = ${item}`;
  return !!r;
}

async function balance(uuid: string) {
  const [r] = await sql`
    select p.total_seconds, p.coin_bonus, p.coins_spent,
           (select count(*) from rclient.players i where i.invited_by = p.uuid and i.total_seconds >= 3600) as good_invites
    from rclient.players p where p.uuid = ${uuid}`;
  const earned = Math.floor(Number(r.total_seconds) / (3600 / COINS_PER_HOUR)) + Number(r.good_invites) * COINS_PER_INVITE;
  return { coins: earned + Number(r.coin_bonus) - Number(r.coins_spent), earned, bonus: Number(r.coin_bonus), spent: Number(r.coins_spent) };
}

// this week's offer; an admin's pick for the week (rclient.weekly_offer) wins over the automatic one
let offerTableMissing = false;
async function currentOffer() {
  const now = new Date();
  let pinned: Pin[] | null = null;
  if (!offerTableMissing) {
    try {
      const week = buildOffer(STORE, now).week;
      const [row] = await sql`select items from rclient.weekly_offer where week = ${week}`;
      pinned = (row?.items as Pin[] | undefined) ?? null;
    } catch (e) {
      // before the weekly_offer migration ran: the automatic offer still works
      offerTableMissing = true;
      console.error("weekly offer: no pinned offers (", (e as Error).message, ")");
    }
  }
  return buildOffer(STORE, now, pinned);
}

async function store(uuid: string) {
  const [p] = await sql`select equipped_cape, equipped_hat, equipped_aura, equipped_boots, equipped_back, equipped_face, equipped_pet
                        from rclient.players where uuid = ${uuid}`;
  const owned = new Set((await sql`select item_id from rclient.owned_items where uuid = ${uuid}`).map((r) => r.item_id as string));
  const b = await balance(uuid);
  const unlocked = (await eventState()).ids;
  const plusTier = await plusTierOf(uuid);
  return {
    coins: b.coins,
    offer: await currentOffer(),
    coinsPerHour: COINS_PER_HOUR,
    coinsPerInvite: COINS_PER_INVITE,
    equipped: {
      cape: p.equipped_cape, hat: p.equipped_hat, aura: p.equipped_aura, boots: p.equipped_boots,
      back: p.equipped_back ?? "none", face: p.equipped_face ?? "none", pet: p.equipped_pet ?? "none",
    },
    // event items appear once the community unlocked them, free for everyone
    items: [...STORE.map((i) => ({ ...i, owned: owned.has(i.id), buyable: true })),
      ...EVENT_ITEMS.filter((i) => unlocked.has(i.id)).map((i) => ({ ...i, owned: true })),
      // winter cosmetics from the advent calendar: listed once their door was opened
      ...ADVENT_ITEMS.filter((i) => owned.has(i.id)).map((i) => ({ ...i, owned: true })),
      ...PERSONAL_ITEMS.filter((i) => i.only === uuid).map(({ only: _only, ...i }) => ({ ...i, owned: true })),
      // Solar+ cosmetics: listed only while the player's Solar+ is tier 3
      ...PLUS_ITEMS.filter((i) => plusTier >= (i.plus ?? 3)).map(({ plus: _plus, ...i }) => ({ ...i, owned: true }))],
  };
}

async function buy(uuid: string, id: string) {
  const item = STORE.find((i) => i.id === id);
  const eventItem = item ? undefined : EVENT_ITEMS.find((i) => i.id === id);
  if (eventItem) {
    const name = EVENTS.find((e) => e.id === eventItem.event)?.name ?? "a";
    throw new UserError(`This one unlocks for free in the ${name} community event.`);
  }
  if (!item && ADVENT_ITEMS.some((i) => i.id === id)) throw new UserError("This one is behind a door of the Solar advent calendar.");
  if (!item && PERSONAL_ITEMS.some((i) => i.id === id)) throw new UserError("This one was made for one player only.");
  if (!item && PLUS_ITEMS.some((i) => i.id === id)) throw new UserError("This one comes with Solar+ (500 Kč a month).");
  if (!item) throw new UserError("Unknown item.");
  const price = offerPrice(await currentOffer(), id, item.price);
  // one purchase at a time per player: lock the player row, then check balance and ownership
  await sql.begin(async (tx) => {
    await tx`select uuid from rclient.players where uuid = ${uuid} for update`;
    const [have] = await tx`select 1 as ok from rclient.owned_items where uuid = ${uuid} and item_id = ${id}`;
    if (have) throw new UserError("You already own that.");
    const [r] = await tx`
      select p.total_seconds, p.coin_bonus, p.coins_spent,
             (select count(*) from rclient.players i where i.invited_by = p.uuid and i.total_seconds >= 3600) as good_invites
      from rclient.players p where p.uuid = ${uuid}`;
    const coins = Math.floor(Number(r.total_seconds) / (3600 / COINS_PER_HOUR)) + Number(r.good_invites) * COINS_PER_INVITE
      + Number(r.coin_bonus) - Number(r.coins_spent);
    if (coins < price) throw new UserError(`Not enough Solar coins (you have ${coins}, it costs ${price}).`);
    await tx`insert into rclient.owned_items (uuid, item_id, price) values (${uuid}, ${id}, ${price})`;
    await tx`update rclient.players set coins_spent = coins_spent + ${price} where uuid = ${uuid}`;
    await tx`insert into rclient.coin_log (uuid, amount, reason) values (${uuid}, ${-price}, ${"buy " + id})`;
  });
  return store(uuid);
}

async function equipItem(uuid: string, slot: unknown, id: unknown) {
  const s = String(slot ?? "") as Slot;
  if (s === "emote") throw new UserError("Emotes are played in game, not equipped.");
  if (!EQUIP_SLOTS.includes(s)) throw new UserError("Unknown slot.");
  const item = String(id ?? "none");
  if (s === "cape") {
    const r = await equip(uuid, item);
    if (r.error) throw new UserError(r.error);
    return store(uuid);
  }
  if (item !== "none") {
    if (!ALL_ITEMS.some((i) => i.id === item && i.slot === s)) throw new UserError("Unknown item.");
    if (!(await owns(uuid, item))) throw new UserError("Buy it in the Cosmetics Store first.");
  }
  if (s === "hat") await sql`update rclient.players set equipped_hat = ${item} where uuid = ${uuid}`;
  if (s === "aura") await sql`update rclient.players set equipped_aura = ${item} where uuid = ${uuid}`;
  if (s === "boots") await sql`update rclient.players set equipped_boots = ${item} where uuid = ${uuid}`;
  if (s === "back") await sql`update rclient.players set equipped_back = ${item} where uuid = ${uuid}`;
  if (s === "face") await sql`update rclient.players set equipped_face = ${item} where uuid = ${uuid}`;
  if (s === "pet") await sql`update rclient.players set equipped_pet = ${item} where uuid = ${uuid}`;
  return store(uuid);
}

// outfits.ts / gifts.ts: what they need to know about cosmetics and coins
const WARDROBE = {
  async canWear(uuid: string, slot: OutfitSlot, id: string) {
    if (id === "none") return true;
    const cape = slot === "cape" ? CAPES.find((c) => c.id === id) : undefined;
    if (cape) return unlocked(cape, await progress(uuid));
    if (slot === "cape" && isSpecialCape(id)) return mayWear(id, (await progress(uuid)).who);
    return ALL_ITEMS.some((i) => i.id === id && i.slot === slot) && await owns(uuid, id);
  },
  nameOf: (id: string) =>
    ALL_ITEMS.find((i) => i.id === id)?.name ?? CAPES.find((c) => c.id === id)?.name ?? SPECIAL_CAPES.find((c) => c.id === id)?.name ?? id,
};
const GIFT_SHOP = {
  item: (id: string) => STORE.find((i) => i.id === id),
  isEventItem: (id: string) => EVENT_ITEMS.some((i) => i.id === id) || ADVENT_ITEMS.some((i) => i.id === id),
  nameOf: WARDROBE.nameOf,
  async coins(tx: any, uuid: string) {
    const [r] = await tx`
      select p.total_seconds, p.coin_bonus, p.coins_spent,
             (select count(*) from rclient.players i where i.invited_by = p.uuid and i.total_seconds >= 3600) as good_invites
      from rclient.players p where p.uuid = ${uuid}`;
    return Math.floor(Number(r.total_seconds) / (3600 / COINS_PER_HOUR)) + Number(r.good_invites) * COINS_PER_INVITE
      + Number(r.coin_bonus) - Number(r.coins_spent);
  },
};

// ---------------- emotes shared with Solar players on the same game server ----------------
// The mod sends a SHA-256 of the server address (keeps the address out of requests and logs; a known address can
// still be hashed to match). Signed-in players on that server poll "emotes" every 1.5 s for the Solar players they
// can see and play what started in the last 10 s. "none" means the player stopped.
const EMOTE_MAX_AGE_S = 10;
const SERVER_HASH = /^[0-9a-f]{64}$/;

async function emote(uuid: string, body: any) {
  const id = String(body.emote ?? "");
  const server = String(body.server ?? "");
  if (!SERVER_HASH.test(server)) throw new UserError("Bad server.");
  if (id !== "none") {
    if (!STORE.some((i) => i.id === id && i.slot === "emote")) throw new UserError("Unknown emote.");
    if (!(await owns(uuid, id))) throw new UserError("Get this emote in the Cosmetics Store first.");
  }
  // at most one start every 2 s; a stop always goes through unless the last row already is a stop
  const [last] = await sql`select emote, started_at > now() - interval '2 seconds' as recent from rclient.recent_emotes
                           where uuid = ${uuid} order by started_at desc limit 1`;
  if (id === "none" ? !last || last.emote === "none" : last?.recent) return { ok: true, throttled: true };
  await sql`insert into rclient.recent_emotes (uuid, emote, server) values (${uuid}, ${id}, ${server})`;
  // keep the table tiny
  await sql`delete from rclient.recent_emotes where started_at < now() - interval '1 minute'`;
  return { ok: true };
}

async function emotes(body: any) {
  const server = String(body.server ?? "");
  const raw: unknown[] = Array.isArray(body.uuids) ? body.uuids.slice(0, 100) : [];
  const uuids = raw.map((u) => String(u).replace(/-/g, "").toLowerCase()).filter((u) => /^[0-9a-f]{32}$/.test(u));
  if (!SERVER_HASH.test(server) || uuids.length === 0) return { now: new Date().toISOString(), emotes: [] };
  const [t] = await sql`select now() as now`;
  // only the players the caller can see, so the reply can't list everyone on a server
  const rows = await sql`
    select uuid, emote, started_at from rclient.recent_emotes
    where server = ${server} and uuid = any(${uuids}) and started_at > now() - make_interval(secs => ${EMOTE_MAX_AGE_S})
    order by started_at desc limit 50`;
  return {
    now: new Date(t.now).toISOString(),
    emotes: rows.map((r) => ({ uuid: r.uuid, emote: r.emote, startedAt: new Date(r.started_at).toISOString() })),
  };
}

async function news() {
  const rows = await sql`select id, title, body, author, created_at from rclient.news order by created_at desc limit 20`;
  return { news: rows.map((r) => ({ id: Number(r.id), title: r.title, body: r.body, author: r.author, createdAt: r.created_at })) };
}

async function announcements(since: unknown) {
  const after = Number.isFinite(Number(since)) ? Number(since) : 0;
  const rows = await sql`
    select id, message, author, created_at from rclient.announcements
    where expires_at > now() and id > ${after} order by id desc limit 5`;
  return { announcements: rows.map((r) => ({ id: Number(r.id), message: r.message, author: r.author, createdAt: r.created_at })) };
}

/** Public: every announcement that hasn't expired (shown on Home, with Markdown and images). */
async function activeAnnouncements() {
  const rows = await sql`
    select id, message, author, created_at from rclient.announcements
    where expires_at > now() order by id desc limit 5`;
  return { announcements: rows.map((r) => ({ id: Number(r.id), message: r.message, author: r.author, createdAt: r.created_at })) };
}

// ---------------- partners: pinned modpacks and servers on Home ----------------

async function featured(all = false) {
  const rows = all
    ? await sql`select id, kind, title, value, description, pinned from rclient.featured order by created_at`
    : await sql`select id, kind, title, value, description, pinned from rclient.featured where pinned order by created_at`;
  return { featured: rows.map((r) => ({ id: Number(r.id), kind: r.kind, title: r.title, value: r.value, description: r.description, pinned: r.pinned })) };
}

// ---------------- staged releases ----------------
// release.ps1 uploads a build and registers it as "staged". An admin releases it to everyone, to admins,
// to players with a tag (e.g. "Beta tester") or to one player. Launchers ask "update" with their
// Minecraft token; each gets the newest release meant for them. "everyone" also refreshes latest.json
// and the stable download links, which launchers from before 1.0.13 and the website use.

function semver(v: string) {
  return String(v).split(".").map((x) => parseInt(x, 10) || 0);
}
function newer(a: string, b: string) {
  const x = semver(a), y = semver(b);
  for (let i = 0; i < Math.max(x.length, y.length); i++) {
    if ((x[i] ?? 0) !== (y[i] ?? 0)) return (x[i] ?? 0) > (y[i] ?? 0);
  }
  return false;
}

async function updateFor(params: URLSearchParams, token: string) {
  const target = (params.get("target") ?? "").toLowerCase();
  const arch = (params.get("arch") ?? "").toLowerCase();
  const current = params.get("current_version") ?? "0.0.0";
  let uuid: string | null = null;
  let admin = false;
  let tags: string[] = [];
  if (token.length >= 20) {
    const profile = await profileOf(token);
    if (profile) {
      uuid = profile.uuid;
      admin = await isAdmin(uuid);
      const [p] = await sql`select tags from rclient.players where uuid = ${uuid}`;
      tags = ((p?.tags ?? []) as string[]).map((t) => t.toLowerCase());
    }
  }
  const rows = await sql`select version, notes, pub_date, platforms, audience, audience_value from rclient.releases where status = 'released'`;
  const visible = rows.filter((r) => {
    switch (r.audience) {
      case "everyone": return true;
      case "admins": return admin;
      case "tag": return tags.includes(String(r.audience_value ?? "").toLowerCase());
      case "player": return !!uuid && uuid === r.audience_value;
      default: return false;
    }
  });
  visible.sort((a, b) => (newer(a.version, b.version) ? -1 : newer(b.version, a.version) ? 1 : 0));
  const key = `${target}-${arch}`;
  const best = visible.find((r) => r.platforms?.[key]);
  if (!best || !newer(best.version, current)) return null;
  return {
    version: best.version,
    notes: best.notes,
    pub_date: new Date(best.pub_date).toISOString().replace(/\.\d{3}Z$/, "Z"),
    platforms: { [key]: best.platforms[key] },
  };
}

async function listReleases() {
  const rows = await sql`
    select version, notes, status, audience, audience_value, released_by, created_at, released_at, platforms
    from rclient.releases order by created_at desc limit 30`;
  const names = new Map<string, string>();
  for (const r of rows) {
    if (r.audience === "player" && r.audience_value) {
      const [p] = await sql`select name from rclient.players where uuid = ${r.audience_value}`;
      if (p) names.set(r.audience_value, p.name);
    }
  }
  return {
    releases: rows.map((r) => ({
      version: r.version,
      notes: r.notes,
      status: r.status,
      audience: r.audience ?? null,
      audienceValue: r.audience === "player" ? names.get(r.audience_value) ?? r.audience_value : r.audience_value ?? null,
      releasedBy: r.released_by ?? null,
      createdAt: r.created_at,
      platforms: Object.keys(r.platforms ?? {}),
    })),
  };
}

/** News post for a release that went out to everyone (once per version), with its update banner. */
async function postReleaseNews(version: string) {
  const [r] = await sql`select notes, banner, news_posted from rclient.releases where version = ${version}`;
  if (!r || r.news_posted) return;
  const image = r.banner ? `![Solar Client ${version}](${r.banner})\n\n` : "";
  const notes = String(r.notes ?? "").trim();
  const body = `${image}${notes || "Bug fixes and improvements."}\n\nThe launcher updates itself, or press Restart when it asks.`;
  await sql`insert into rclient.news (title, body, author) values (${`Solar Client ${version} is out`}, ${body}, ${"Solar Client"})`;
  await sql`update rclient.releases set news_posted = true where version = ${version}`;
}

/** Points latest.json and the stable download names at this version (copies inside the bucket). */
async function publishToEveryone(r: { version: string; notes: string; pub_date: Date; platforms: Record<string, any> }) {
  const manifest = {
    version: r.version,
    notes: r.notes,
    pub_date: new Date(r.pub_date).toISOString().replace(/\.\d{3}Z$/, "Z"),
    platforms: r.platforms,
  };
  const up = await storage.from(BUCKET).upload("latest.json", new Blob([JSON.stringify(manifest, null, 2)], { type: "application/json" }), {
    upsert: true,
    contentType: "application/json",
    cacheControl: "0",
  });
  if (up.error) throw new Error(`latest.json upload failed: ${up.error.message}`);
  const copies: [string, string[]][] = [];
  if (r.platforms["windows-x86_64"]) copies.push([`SolarClient-${r.version}-setup.exe`, ["SolarClient-Setup.exe", "Rclient-Setup.exe"]]);
  if (r.platforms["linux-x86_64"]) copies.push([`SolarClient-${r.version}-x86_64.AppImage`, ["SolarClient-x86_64.AppImage"]]);
  for (const [from, targets] of copies) {
    for (const to of targets) {
      await storage.from(BUCKET).remove([to]);
      const c = await storage.from(BUCKET).copy(from, to);
      if (c.error) throw new Error(`copy ${from} -> ${to} failed: ${c.error.message}`);
    }
  }
  // downloads that only people use (the updater takes the AppImage / .app.tar.gz): copied when the build has them
  for (const [from, to] of stableDownloads(r.version, Object.keys(r.platforms))) {
    await storage.from(BUCKET).remove([to]);
    const c = await storage.from(BUCKET).copy(from, to);
    if (c.error) console.warn(`copy ${from} -> ${to} skipped: ${c.error.message}`);
  }
}

/** Public: the releases everyone got, newest first, for the website's Updates and Download pages. */
async function publicReleases() {
  const rows = await sql`
    select version, notes, coalesce(released_at, pub_date) as date, banner, platforms from rclient.releases
    where status = 'released' and audience = 'everyone' order by coalesce(released_at, pub_date) desc limit 40`;
  return { releases: rows.map((r) => releaseView(r as any)) };
}


// ---------------- admin ----------------

async function playerByName(name: unknown) {
  const n = String(name ?? "").trim();
  if (!/^[A-Za-z0-9_]{1,16}$/.test(n)) throw new UserError("Enter a valid Minecraft name.");
  const [p] = await sql`select uuid, name from rclient.players where lower(name) = lower(${n})`;
  if (!p) throw new UserError(`${n} hasn't used Solar Client yet.`);
  return p as { uuid: string; name: string };
}

async function adminEvents() {
  const rows = await sql`select id, active, started_at from rclient.events`;
  const st = await eventState();
  return {
    events: EVENTS.map((e) => {
      const r = rows.find((x) => x.id === e.id);
      return {
        id: e.id, name: e.name, server: e.server ?? "", active: eventRunning(e, !!r?.active), startedAt: r?.started_at ?? null,
        byDate: e.server === null,
        hours: Math.round((st.hours[e.id] ?? 0) * 10) / 10, goalHours: e.goalHours,
      };
    }),
  };
}

async function adminStats() {
  const rows = await sql`
    select p.uuid, p.name, p.total_seconds, p.equipped_cape, p.tags, p.granted_capes, p.created_at, p.last_heartbeat,
           p.coin_bonus, p.coins_spent,
           (select count(*) from rclient.players i where i.invited_by = p.uuid and i.total_seconds >= 3600) as good_invites,
           t.invites, (a.uuid is not null) as admin,
           (p.last_heartbeat is not null and p.last_heartbeat > now() - interval '3 minutes') as online
    from rclient.players p
    join rclient.team_stats t on t.uuid = p.uuid
    left join rclient.admins a on a.uuid = p.uuid
    order by p.total_seconds desc`;
  const players = rows.map((r) => ({
    name: r.name,
    hours: hours(r.total_seconds),
    invites: Number(r.invites),
    cape: r.equipped_cape,
    tags: r.tags ?? [],
    granted: r.granted_capes ?? [],
    admin: !!r.admin,
    online: !!r.online,
    joined: r.created_at,
    coins: Math.floor(Number(r.total_seconds) / (3600 / COINS_PER_HOUR)) + Number(r.good_invites) * COINS_PER_INVITE
      + Number(r.coin_bonus) - Number(r.coins_spent),
  }));
  return {
    players,
    totals: {
      players: players.length,
      online: players.filter((p) => p.online).length,
      hours: Math.round(players.reduce((s, p) => s + p.hours, 0) * 10) / 10,
    },
    capes: CAPES.map((c) => ({ id: c.id, name: c.name })),
    tagColors: await tagColors(players.flatMap((p) => p.tags as string[])),
    tagPalette: TAG_PALETTE,
  };
}

function cleanText(v: unknown, max: number, what: string) {
  const s = String(v ?? "").trim();
  if (!s) throw new UserError(`${what} can't be empty.`);
  if (s.length > max) throw new UserError(`${what} is too long (max ${max} characters).`);
  return s;
}

async function admin(action: string, body: any, me: Profile) {
  switch (action) {
    case "admin_stats":
      return adminStats();
    case "admin_news_post": {
      const title = cleanText(body.title, 120, "Title");
      const text = cleanText(body.body, 4000, "Text");
      await sql`insert into rclient.news (title, body, author) values (${title}, ${text}, ${me.name})`;
      return news();
    }
    case "admin_news_delete":
      await sql`delete from rclient.news where id = ${Number(body.id) || 0}`;
      return news();
    case "admin_announce": {
      const message = cleanText(body.message, 1000, "Announcement");
      const h = Math.min(168, Math.max(1, Number(body.hours) || 24));
      await sql`insert into rclient.announcements (message, author, expires_at)
                values (${message}, ${me.name}, now() + make_interval(hours => ${h}))`;
      // every announcement also stays in News
      await sql`insert into rclient.news (title, body, author) values (${"Announcement"}, ${message}, ${me.name})`;
      return { ok: true };
    }
    case "admin_announce_delete":
      await sql`delete from rclient.announcements where id = ${Number(body.id) || 0}`;
      return activeAnnouncements();
    case "admin_image_upload": {
      // One-time signed upload URL for an image used in news/announcements (public bucket, news/<random>.<ext>).
      const ext = String(body.ext ?? "").toLowerCase();
      const type = IMAGE_TYPES[ext];
      if (!type) throw new UserError("Images must be PNG, JPG, GIF or WEBP.");
      const path = `news/${crypto.randomUUID()}.${ext}`;
      const { data, error } = await storage.from(BUCKET).createSignedUploadUrl(path);
      if (error || !data) throw new Error(`sign failed: ${error?.message}`);
      const publicUrl = storage.from(BUCKET).getPublicUrl(path).data.publicUrl;
      return { uploadUrl: data.signedUrl, publicUrl, contentType: type };
    }
    case "admin_featured":
      return featured(true);
    case "admin_featured_add": {
      const kind = String(body.kind ?? "");
      if (kind !== "modpack" && kind !== "server") throw new UserError("Choose modpack or server.");
      const title = cleanText(body.title, 60, "Name");
      let value = cleanText(body.value, 200, kind === "server" ? "Server address" : "Modrinth link");
      if (kind === "server") {
        if (!/^[A-Za-z0-9.-]+(:\d{1,5})?$/.test(value)) throw new UserError("Enter a server address like play.example.com or play.example.com:25565.");
      } else {
        // accept a Modrinth link or the project's slug/id
        const m = value.match(/modrinth\.com\/modpack\/([A-Za-z0-9_-]+)/);
        value = m ? m[1] : value;
        if (!/^[A-Za-z0-9_-]{2,64}$/.test(value)) throw new UserError("Paste a Modrinth modpack link, e.g. https://modrinth.com/modpack/fabulously-optimized");
      }
      const description = String(body.description ?? "").trim().slice(0, 200);
      await sql`insert into rclient.featured (kind, title, value, description, added_by) values (${kind}, ${title}, ${value}, ${description}, ${me.name})`;
      return featured(true);
    }
    case "admin_featured_pin":
      await sql`update rclient.featured set pinned = ${!!body.pinned} where id = ${Number(body.id) || 0}`;
      return featured(true);
    case "admin_featured_delete":
      await sql`delete from rclient.featured where id = ${Number(body.id) || 0}`;
      return featured(true);
    case "admin_releases":
      return listReleases();
    case "admin_events":
      return adminEvents();
    case "admin_event_set": {
      const ev = EVENTS.find((e) => e.id === String(body.event ?? ""));
      if (!ev) throw new UserError("Unknown event.");
      if (ev.server === null) throw new UserError(`${ev.name} starts and ends by date on its own.`);
      const on = !!body.active;
      const [cur] = await sql`select active from rclient.events where id = ${ev.id}`;
      await sql`insert into rclient.events (id, active) values (${ev.id}, false) on conflict (id) do nothing`;
      await sql`
        update rclient.events set
          started_at = case when ${on} and not active then now() else started_at end,
          stopped_at = case when not ${on} and active then now() else stopped_at end,
          active = ${on}, changed_by = ${me.name}
        where id = ${ev.id}`;
      unlockCache = null;
      if (on && !cur?.active) {
        const text = `Play on **${ev.server}** with Solar Client. Every ${ev.rewards[0].hours} hours the community plays unlock a free cosmetic for everyone, and your own hours there earn Solar coins. Open the ${ev.name} page in the launcher to follow the progress.`;
        await sql`insert into rclient.news (title, body, author) values (${`The ${ev.name} event has started!`}, ${text}, ${me.name})`;
      }
      return adminEvents();
    }
    case "admin_release": {
      const version = String(body.version ?? "");
      const audience = String(body.audience ?? "");
      if (!["everyone", "admins", "tag", "player"].includes(audience)) throw new UserError("Choose who gets the update.");
      const [r] = await sql`select version, notes, pub_date, platforms from rclient.releases where version = ${version}`;
      if (!r) throw new UserError("Unknown version.");
      let value: string | null = null;
      if (audience === "tag") {
        value = String(body.value ?? "").trim();
        if (!value) throw new UserError("Enter the tag (e.g. Beta tester).");
      }
      if (audience === "player") value = (await playerByName(body.value)).uuid;
      if (audience === "everyone") await publishToEveryone(r as any);
      await sql`update rclient.releases set status = 'released', audience = ${audience}, audience_value = ${value},
                released_by = ${me.name}, released_at = now() where version = ${version}`;
      if (audience === "everyone") await postReleaseNews(version);
      return listReleases();
    }
    case "admin_unrelease": {
      const version = String(body.version ?? "");
      const [r] = await sql`select audience from rclient.releases where version = ${version}`;
      if (!r) throw new UserError("Unknown version.");
      if (r.audience === "everyone") throw new UserError("A release for everyone can't be taken back (launchers already installed it). Release a newer version instead.");
      await sql`update rclient.releases set status = 'staged', audience = null, audience_value = null where version = ${version}`;
      return listReleases();
    }
    case "admin_give_coins": {
      const p = await playerByName(body.name);
      const amount = Math.trunc(Number(body.amount));
      if (!Number.isFinite(amount) || amount === 0 || Math.abs(amount) > 100000) throw new UserError("Enter an amount between -100000 and 100000.");
      await sql`update rclient.players set coin_bonus = coin_bonus + ${amount} where uuid = ${p.uuid}`;
      await sql`insert into rclient.coin_log (uuid, amount, reason) values (${p.uuid}, ${amount}, ${"admin " + me.name})`;
      return adminStats();
    }
    case "admin_give_cape": {
      const p = await playerByName(body.name);
      const cape = String(body.cape ?? "");
      if (!CAPES.some((c) => c.id === cape)) throw new UserError("Unknown cape.");
      if (body.remove) {
        await sql`update rclient.players set granted_capes = array_remove(granted_capes, ${cape}) where uuid = ${p.uuid}`;
      } else {
        await sql`update rclient.players set granted_capes = array_append(array_remove(granted_capes, ${cape}), ${cape}) where uuid = ${p.uuid}`;
      }
      return adminStats();
    }
    case "admin_set_tags": {
      const p = await playerByName(body.name);
      const raw: unknown[] = Array.isArray(body.tags) ? body.tags : [];
      const tags = [...new Set(raw.map((t) => String(t).trim()).filter(Boolean))];
      if (tags.length > 5) throw new UserError("At most 5 tags per player.");
      for (const t of tags) if (t.length > 20) throw new UserError(`Tag "${t}" is too long (max 20).`);
      await sql`update rclient.players set tags = ${tags} where uuid = ${p.uuid}`;
      return adminStats();
    }
    case "admin_tag_color": {
      const tag = cleanText(body.tag, 20, "Tag").toLowerCase();
      const color = String(body.color ?? "").trim().toUpperCase();
      if (!/^#[0-9A-F]{6}$/.test(color)) throw new UserError("Pick a colour like #FF9A3A.");
      await sql`
        insert into rclient.tag_colors (tag, color, updated_by) values (${tag}, ${color}, ${me.name})
        on conflict (tag) do update set color = excluded.color, updated_by = excluded.updated_by, updated_at = now()`;
      return adminStats();
    }
    // Solar+ (solar-plus.ts): the Ko-fi page players are sent to, and payments that came without a valid code
    case "admin_plus": {
      if (body.kofiUrl !== undefined) {
        const url = cleanKofiUrl(body.kofiUrl);
        if (!url) throw new UserError("Enter your Ko-fi page, like https://ko-fi.com/yourname");
        await setSetting(sql, "kofi_url", url, me.name);
      }
      return { kofiUrl: await getSetting(sql, "kofi_url"), unassigned: await unassignedPayments(sql) };
    }
    case "admin_plus_assign": {
      const r = await assignPayment(sql, String(body.txn ?? ""), String(body.name ?? ""));
      if (r.error) throw new UserError(r.error);
      return { kofiUrl: await getSetting(sql, "kofi_url"), unassigned: await unassignedPayments(sql) };
    }
    case "admin_offer": {
      const offer = await currentOffer();
      const [row] = offerTableMissing ? [] : await sql`select 1 from rclient.weekly_offer where week = ${offer.week}`;
      return { offer, pinned: !!row, items: STORE.map((i) => ({ id: i.id, name: i.name, slot: i.slot, price: i.price })) };
    }
    case "admin_offer_set": {
      // this week's items [{id, off}]; an empty list goes back to the automatic offer
      if (offerTableMissing) throw new UserError("The weekly_offer table is missing on the server (run the migration).");
      const week = buildOffer(STORE, new Date()).week;
      const raw = Array.isArray(body.items) ? body.items : [];
      const pins: Pin[] = raw.slice(0, 8)
        .map((p: any) => ({ id: String(p?.id ?? ""), off: Number(p?.off) }))
        .filter((p: Pin) => STORE.some((i) => i.id === p.id) && Number.isFinite(p.off));
      if (pins.length) {
        await sql`insert into rclient.weekly_offer (week, items, set_by) values (${week}, ${sql.json(pins)}, ${me.uuid})
                  on conflict (week) do update set items = excluded.items, set_by = excluded.set_by, updated_at = now()`;
      } else {
        await sql`delete from rclient.weekly_offer where week = ${week}`;
      }
      return admin("admin_offer", {}, me);
    }
    case "admin_crashes":
      return adminCrashes(sql);
    case "admin_crash":
      return adminCrash(sql, body.id);
    case "admin_set_admin": {
      const p = await playerByName(body.name);
      if (body.admin) {
        await sql`insert into rclient.admins (uuid, added_by) values (${p.uuid}, ${me.name}) on conflict (uuid) do nothing`;
      } else {
        const [c] = await sql`select count(*)::int as n from rclient.admins`;
        if (c.n <= 1) throw new UserError("You can't remove the last admin.");
        await sql`delete from rclient.admins where uuid = ${p.uuid}`;
      }
      return adminStats();
    }
    default:
      throw new UserError("unknown admin action");
  }
}

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

Deno.serve(async (req) => {
  // launcher update check (cargo-packager-updater does a GET; 204 = no update for you)
  if (req.method === "GET") {
    const url = new URL(req.url);
    const clip = url.searchParams.get("clip");
    if (clip !== null) return await openClip(clip);

    // ---- Solar Client: get a one-time challenge nonce ----
    if (url.pathname === "/verification/challenge") {
      const nonce = crypto.randomUUID();
      await sql`
        insert into rclient.solar_client_nonces (nonce, expires_at)
        values (${nonce}, now() + interval '5 minutes')`;
      return json({ nonce, expires_at: new Date(Date.now() + 5 * 60_000).toISOString() });
    }

    // ---- Solar Client: prove identity, receive a validation key ----
    if (url.pathname === "/verification/client") {
      const token = req.headers.get("X-MC-Token") ?? "";
      const profile = token.length >= 20 ? await profileOf(token) : null;
      if (!profile) {
        return json({ error: "Sign in with a Minecraft account first." }, 401);
      }
      await ensurePlayer(profile);

      const nonce = req.headers.get("X-Solar-Nonce") ?? "";
      const signature = req.headers.get("X-Solar-Signature") ?? "";
      if (!nonce || !signature) {
        return json({ error: "Solar Client proof required." }, 401);
      }

      const [row] = await sql`
        select used, expires_at from rclient.solar_client_nonces where nonce = ${nonce} for update`;
      if (!row) return json({ error: "Unknown or expired challenge." }, 401);
      if (row.used) return json({ error: "Challenge already used." }, 401);
      if (new Date(row.expires_at) < new Date()) return json({ error: "Challenge expired." }, 401);

      const key = await getSolarClientKey();
      const expected = await hmacHex(key, `${nonce}:${profile.uuid}`);
      if (!timingSafeEquals(expected, signature)) {
        return json({ error: "Invalid Solar Client proof." }, 401);
      }

      await sql`update rclient.solar_client_nonces set used = true where nonce = ${nonce}`;
      return json(await issueValidationKey(profile));
    }

    // ---- Minecraft server: verify a validation key ----
    if (url.pathname === "/verification/server") {
      const secret = req.headers.get("X-Server-Secret") ?? "";
      if (secret !== (Deno.env.get("VERIFICATION_SERVER_SECRET") ?? "")) {
        return json({ error: "Unauthorized server." }, 401);
      }
      const key = url.searchParams.get("key") ?? "";
      const uuid = url.searchParams.get("uuid") ?? "";
      if (!key || !uuid) return json({ error: "key and uuid required." }, 400);
      return json(await verifyValidationKey(key, uuid));
    }

    if (url.searchParams.get("action") === "releases") {
      // the website reads it from another origin, so it may be read by any page
      return new Response(JSON.stringify(await publicReleases()), {
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*", "Cache-Control": "public, max-age=120" },
      });
    }
    if (url.searchParams.get("action") !== "update") return json({ error: "unknown action" }, 400);
    try {
      const update = await updateFor(url.searchParams, req.headers.get("X-MC-Token") ?? "");
      return update ? json(update) : new Response(null, { status: 204 });
    } catch (e) {
      console.error(e);
      return new Response(null, { status: 204 });
    }
  }
  if (req.method !== "POST") return json({ error: "POST only" }, 405);
  // Ko-fi webhook (Ko-fi → Settings → API → Webhook URL = this function's URL + "?kofi=1"): a Solar+ payment
  if (new URL(req.url).searchParams.get("kofi") === "1") {
    const payment = parseKofi(await req.text(), Deno.env.get("KOFI_VERIFICATION_TOKEN") ?? "");
    if (!payment) return json({ error: "Not from Ko-fi." }, 401);
    try {
      const result = await receivePayment(sql, payment);
      console.log(`kofi ${payment.txn}: ${result}`);
      return json({ ok: true });
    } catch (e) {
      console.error(e);
      return json({ error: "failed" }, 500); // Ko-fi retries; the transaction id keeps it counted once
    }
  }
  let body: any = {};
  try { body = await req.json(); } catch { /* empty body */ }
  try {
    if (body.action === "lookup") return json(await lookup(body.uuids));
    if (body.action === "news") return json(await news());
    if (body.action === "announcements_active") return json(await activeAnnouncements());
    if (body.action === "featured") return json(await featured());
    if (body.action === "event") {
      // public; with a valid token it also returns your own hours
      const t = req.headers.get("X-MC-Token") ?? "";
      const me = t.length >= 20 ? await profileOf(t) : null;
      return json(await eventInfo(body.event, me?.uuid ?? null));
    }
    if (body.action === "crash_report") {
      // public (a crash can happen before sign-in); with a valid token the rate limit is per player
      const t = req.headers.get("X-MC-Token") ?? "";
      const me = t.length >= 20 ? await profileOf(t) : null;
      return json(await crashReport(sql, me?.uuid ?? null, clientIp(req.headers), body));
    }

    const token = req.headers.get("X-MC-Token") ?? "";
    if (token.length < 20) return json({ error: "Sign in with a Minecraft account first." }, 401);
    const profile = await profileOf(token);
    if (!profile) return json({ error: "Your Minecraft login expired. Sign in again in the launcher." }, 401);
    await ensurePlayer(profile);

    const action = String(body.action ?? "");
    if (action.startsWith("admin_")) {
      if (!(await isAdmin(profile.uuid))) return json({ error: "Admins only." }, 403);
      return json(await admin(action, body, profile));
    }
    if (action.startsWith("friend") || action.startsWith("party_")) {
      const state = await friendsAction(sql, profile.uuid, action, body);
      // the sync also carries the Solar Chat unread count (never fails the sync)
      if (state && action === "friends_sync") (state as any).chat = await chatSummary(sql, profile.uuid).catch(() => null);
      if (state) return json(state);
    }
    if (action.startsWith("club_")) {
      const state = await clubsAction(sql, profile.uuid, action, body);
      if (state) return json(state);
    }
    if (action.startsWith("outfit")) {
      const r = await outfitsAction(sql, WARDROBE, profile.uuid, action, body);
      if (r) return json(r);
    }
    if (action.startsWith("gift")) {
      const r = await giftsAction(sql, GIFT_SHOP, profile.uuid, action, body);
      if (r) return json(r);
    }
    if (action.startsWith("chat_")) {
      const r = await chatAction(sql, profile.uuid, action, body);
      if (r) return json(r);
    }
    switch (action) {
      case "me": return json(await summary(profile.uuid));
      case "leaderboard": return json(await leaderboard(sql, profile.uuid));
      case "announcements": return json(await announcements(body.since));
      case "redeem": {
        const r = await redeem(profile.uuid, body.code);
        return r.error ? json(r, 400) : json(await summary(profile.uuid));
      }
      case "heartbeat": return json(await heartbeat(profile.uuid));
      case "server_ping": return json(await serverPing(profile.uuid, body.server));
      case "daily": return json(await dailyState(profile.uuid));
      case "daily_claim": return json(await dailyClaim(profile.uuid));
      case "advent": return json(await adventState(profile.uuid));
      case "advent_claim": return json(await adventClaim(profile.uuid, Number(body.day)));
      case "emote": return json(await emote(profile.uuid, body));
      case "emotes": return json(await emotes(body));
      case "cosmetics": return json(await cosmetics(profile.uuid));
      case "store": return json(await store(profile.uuid));
      case "plus_status": return json(await plusStatus(profile.uuid));
      case "buy": return json(await buy(profile.uuid, String(body.item ?? "")));
      case "equip_item": return json(await equipItem(profile.uuid, body.slot, body.item));
      case "clip_upload": return json(await clipUpload(profile.uuid, body));
      case "clip_delete": return json(await clipDelete(profile.uuid, String(body.id ?? "")));
      case "screenshot_upload": return json(await screenshotUpload(sql, storage, profile.uuid, body));
      case "screenshot_delete": return json(await screenshotDelete(sql, storage, profile.uuid, body.id));
      case "equip": {
        const r = await equip(profile.uuid, String(body.cape ?? ""));
        return r.error ? json(r, 400) : json(await cosmetics(profile.uuid));
      }
      default: return json({ error: "unknown action" }, 400);
    }
  } catch (e) {
    if (e instanceof UserError || e instanceof FriendsError || e instanceof ClubsError || e instanceof PlayerError || e instanceof ScreenshotError || e instanceof CrashError || e instanceof ChatError) return json({ error: e.message }, 400);
    console.error(e);
    return json({ error: "Server error, try again later." }, 500);
  }
});
