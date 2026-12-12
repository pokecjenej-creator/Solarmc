// The store's weekly offer: a few store items at a discount from Monday 00:00 UTC to the next Monday.
// Picked automatically from the week (the same for everyone), unless an admin pinned the week's items.

export type OfferItem = { id: string; price: number; was: number; off: number };
export type Offer = { week: string; endsAt: string; items: OfferItem[] };
export type Pin = { id: string; off: number };

const PICKS = 4;
const DAY = 86_400_000;

/** Monday 00:00 UTC of the week `now` is in. */
export function weekStart(now: Date): Date {
  const day = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate()));
  const sinceMonday = (day.getUTCDay() + 6) % 7;
  return new Date(day.getTime() - sinceMonday * DAY);
}

// FNV-1a: a stable number per (week, item), so the shuffle needs no state
function hash(s: string): number {
  let h = 0x811c9dc5;
  for (let i = 0; i < s.length; i++) {
    h ^= s.charCodeAt(i);
    h = Math.imul(h, 0x01000193) >>> 0;
  }
  return h;
}

const discounted = (price: number, off: number) => Math.round((price * (100 - off)) / 1000) * 10;

/** The offer for the week `now` is in; `pinned` (an admin's pick for that week) replaces the automatic one when it has items. */
export function buildOffer(store: { id: string; price: number }[], now: Date, pinned?: Pin[] | null): Offer {
  const start = weekStart(now);
  const week = start.toISOString().slice(0, 10);
  const byId = new Map(store.map((s) => [s.id, s.price]));
  const pins = (pinned ?? []).filter((p) => byId.has(p.id));
  const chosen: Pin[] = pins.length
    ? pins.map((p) => ({ id: p.id, off: Math.min(90, Math.max(5, Math.round(p.off))) }))
    : [...store]
      .sort((a, b) => hash(week + a.id) - hash(week + b.id))
      .slice(0, PICKS)
      // 20, 25, 30, 35 or 40 % off
      .map((s) => ({ id: s.id, off: 20 + (hash(s.id + week) % 5) * 5 }));
  return {
    week,
    endsAt: new Date(start.getTime() + 7 * DAY).toISOString(),
    items: chosen.map((c) => {
      const was = byId.get(c.id)!;
      return { id: c.id, was, off: c.off, price: discounted(was, c.off) };
    }),
  };
}

/** What `id` costs this week: the offer price when it's on offer, else its normal price. */
export function offerPrice(offer: Offer, id: string, base: number): number {
  return offer.items.find((i) => i.id === id)?.price ?? base;
}
