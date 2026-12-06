// Solar advent calendar 2026 and the Winter Holidays community event: the pure rules (no database, no Deno APIs), so
// they can be unit tested with `node --test rclient/advent.test.ts`. index.ts stores the claims and pays them.
// Days are UTC calendar days, like the daily rewards (daily.ts), so a client clock can't open a door early.

/** One door per day, 1-24 December of this year. */
export const ADVENT_YEAR = 2026;
export const ADVENT_DOORS = 24;
/** Missed doors can still be opened until the end of this day (the last day of the Winter Holidays event). */
export const ADVENT_LAST_CLAIM_DAY = "2027-01-06";
/** Today's playtime needed before doors open (the same rule as the daily login reward, so new alts can't farm coins). */
export const ADVENT_MIN_SECONDS = 300;

export type AdventItem = { id: string; slot: "cape" | "hat" | "face" | "pet"; name: string; description: string };

// Winter cosmetics (all original art: Rclient/mod/tools/gen_cosmetics.py and Rclient/cosmetics/make-winter-cape.py).
// Ids are stored per player in rclient.owned_items, so never reuse one for another item.
export const WINTER_ITEMS: Record<string, AdventItem> = {
  xmas_scarf: { id: "xmas_scarf", slot: "face", name: "Frost Scarf", description: "A knitted green scarf with snowflakes and tasselled ends." },
  xmas_beanie: { id: "xmas_beanie", slot: "hat", name: "Snowflake Beanie", description: "A red knitted beanie with a snowflake band, ear flaps and a pom-pom." },
  xmas_antlers: { id: "xmas_antlers", slot: "hat", name: "Reindeer Antlers", description: "Branching antlers with fluffy ears and two jingle bells." },
  xmas_snow_cape: { id: "xmas_snow_cape", slot: "cape", name: "Snowfall", description: "Animated: big snowflakes drifting past a glowing star." },
  xmas_snowman: { id: "xmas_snowman", slot: "pet", name: "Frosty Friend", description: "A little snowman in a top hat who waves his stick arms." },
};

/** The doors that give a cosmetic instead of coins. */
export const ADVENT_ITEM_DAYS: Record<number, string> = { 6: "xmas_scarf", 12: "xmas_beanie", 18: "xmas_antlers", 24: "xmas_snow_cape" };

export type DoorReward = { coins: number; item: AdventItem | null };

/** What door `day` holds: coins growing every week (25, 30, 35, 40), or a winter cosmetic on days 6, 12, 18 and 24. */
export function doorReward(day: number): DoorReward {
  const id = ADVENT_ITEM_DAYS[day];
  if (id) return { coins: 0, item: WINTER_ITEMS[id] };
  return { coins: 25 + 5 * Math.floor((day - 1) / 6), item: null };
}

/** How many doors have come by `today` (a UTC "YYYY-MM-DD"): 0 before 1 December, 24 from Christmas Eve on. */
export function doorsOpen(today: string): number {
  const start = `${ADVENT_YEAR}-12-01`;
  if (today < start) return 0;
  if (today.slice(0, 7) !== `${ADVENT_YEAR}-12`) return ADVENT_DOORS;
  return Math.min(ADVENT_DOORS, Number(today.slice(8, 10)));
}

/** True while doors can be opened (1 December up to and including the last catch-up day). */
export function claimWindowOpen(today: string): boolean {
  return today >= `${ADVENT_YEAR}-12-01` && today <= ADVENT_LAST_CLAIM_DAY;
}

/** Why door `day` can't be opened today, or null when it can. */
export function claimProblem(day: number, today: string, claimed: Set<number>, playSeconds: number): string | null {
  if (!Number.isInteger(day) || day < 1 || day > ADVENT_DOORS) return "That door doesn't exist.";
  if (today < `${ADVENT_YEAR}-12-01`) return "The advent calendar opens on 1 December.";
  if (!claimWindowOpen(today)) return "The advent calendar is over. See you next winter!";
  if (day > doorsOpen(today)) return `Door ${day} opens on ${day} December.`;
  if (claimed.has(day)) return `You already opened door ${day}.`;
  const need = Math.ceil(Math.max(0, ADVENT_MIN_SECONDS - playSeconds) / 60);
  if (need > 0) return `Play ${need} more minute${need === 1 ? "" : "s"} today to open doors.`;
  return null;
}

// ---------------- Winter Holidays community event ----------------
// Every minute played with Solar Client counts (from the launcher's heartbeats, not one server). It runs by date,
// so no admin has to start or stop it.
export const HOLIDAY_EVENT_ID = "holiday";
export const HOLIDAY_START = "2026-12-20";
export const HOLIDAY_END = "2027-01-06";

/** True while the Winter Holidays event counts playtime (20 Dec - 6 Jan, both days included, UTC). */
export function holidayActive(today: string): boolean {
  return today >= HOLIDAY_START && today <= HOLIDAY_END;
}

/** ISO times the event starts and ends (the end is the first moment after the last day). */
export function holidayWindow(): { startsAt: string; endsAt: string } {
  const end = new Date(`${HOLIDAY_END}T00:00:00Z`);
  end.setUTCDate(end.getUTCDate() + 1);
  return { startsAt: `${HOLIDAY_START}T00:00:00.000Z`, endsAt: end.toISOString() };
}
