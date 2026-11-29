// Daily login streak and daily quests: the pure rules (no database, no Deno APIs), so they can be unit tested with
// `node --test rclient/daily.test.ts`. index.ts stores the counters and pays the coins.
// A day is a UTC calendar day; everyone resets at 00:00 UTC, so a client clock can't move it.

/** Today's playtime (from launcher heartbeats) needed before the login reward can be claimed. */
export const LOGIN_MIN_SECONDS = 300;
/** Coins for streak day 1, 2, ... 7; every day after the 7th pays the last value. */
export const STREAK_REWARDS = [10, 15, 20, 25, 30, 35, 50];

export type DayStats = { playSeconds: number; partnerJoins: number };
export type Quest = {
  id: string;
  name: string;
  description: string;
  /** play: minutes played today; partner: joins of a partner server today */
  source: "play" | "partner";
  goal: number;
  coins: number;
};

// The same set every day for everyone. Ids are stored in rclient.daily_claims, so never reuse one for another quest.
// Later: a "friend" quest (play with a Solar friend) once friends exist.
export const QUESTS: Quest[] = [
  { id: "play_30", name: "Play 30 minutes", description: "Play Solar Client for 30 minutes today.", source: "play", goal: 30, coins: 25 },
  { id: "play_90", name: "Play 90 minutes", description: "Play Solar Client for 90 minutes today.", source: "play", goal: 90, coins: 40 },
  { id: "partner", name: "Join a partner server", description: "Join one of the partner servers on the launcher's Home.", source: "partner", goal: 1, coins: 25 },
];

export function utcDay(d: Date): string {
  return d.toISOString().slice(0, 10);
}

export function addDays(day: string, n: number): string {
  const d = new Date(`${day}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + n);
  return utcDay(d);
}

export function nextResetIso(now: Date): string {
  return `${addDays(utcDay(now), 1)}T00:00:00.000Z`;
}

export function rewardForStreak(n: number): number {
  const i = Math.min(Math.max(n, 1), STREAK_REWARDS.length) - 1;
  return STREAK_REWARDS[i];
}

/** The streak the player still has today: 0 once a whole day was missed. */
export function currentStreak(streak: number, lastDay: string | null, today: string): number {
  if (!lastDay) return 0;
  return lastDay === today || lastDay === addDays(today, -1) ? streak : 0;
}

/** The streak after claiming today, or null when today was already claimed. */
export function streakAfterClaim(streak: number, lastDay: string | null, today: string): number | null {
  if (lastDay === today) return null;
  return lastDay === addDays(today, -1) ? streak + 1 : 1;
}

export function questProgress(q: Quest, s: DayStats): { progress: number; done: boolean } {
  const raw = q.source === "play" ? Math.floor(s.playSeconds / 60) : s.partnerJoins;
  const progress = Math.min(q.goal, Math.max(0, raw));
  return { progress, done: progress >= q.goal };
}

/** Ids of quests that are done with `after` but weren't with `before`. */
export function newlyCompleted(before: DayStats, after: DayStats): string[] {
  return QUESTS.filter((q) => !questProgress(q, before).done && questProgress(q, after).done).map((q) => q.id);
}

/** Lower-case host without port or trailing dots. */
export function normalizeHost(address: string): string {
  let host = String(address ?? "").trim().toLowerCase();
  const colon = host.lastIndexOf(":");
  if (colon > 0 && host.indexOf(":") === colon) host = host.slice(0, colon);
  while (host.endsWith(".")) host = host.slice(0, -1);
  return host;
}

/** The partner this address belongs to (the host itself or a subdomain of it), or null. */
export function partnerHost(address: string, partners: string[]): string | null {
  const host = normalizeHost(address);
  if (!host) return null;
  for (const p of partners) {
    const partner = normalizeHost(p);
    if (partner && (host === partner || host.endsWith("." + partner))) return partner;
  }
  return null;
}
