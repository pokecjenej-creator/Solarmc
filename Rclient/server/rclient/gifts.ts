// Gifts: buy a store item for an accepted friend with your own coins (same price as "buy", max 10 gifts a UTC day).
// Paying and giving happen in one transaction, so coins can't be lost. The friend's game asks "gifts_pending" for
// gifts it hasn't shown yet, toasts "<Name> sent you <item>!" and confirms with "gifts_seen".
import { PlayerError } from "./outfits.ts";

export const GIFTS_PER_DAY = 10;
const MAX_PENDING = 20;

/** What index.ts knows about the store. */
export type GiftShop = {
  /** A store item that can be bought (event items are free, so they can't be gifted). */
  item(id: string): { id: string; name: string; price: number } | undefined;
  isEventItem(id: string): boolean;
  /** The player's coins, read inside the transaction after their row is locked. */
  coins(tx: Sql, uuid: string): Promise<number>;
  nameOf(id: string): string;
};

// deno-lint-ignore no-explicit-any
type Sql = any;

/** Checked gift request (item id and recipient uuid), or a PlayerError. */
export function giftRequest(me: string, body: any): { item: string; to: string } {
  const item = String(body?.item ?? "");
  if (!/^[a-z0-9_]{1,64}$/.test(item)) throw new PlayerError("Unknown item.");
  const to = String(body?.to_uuid ?? "").replace(/-/g, "").toLowerCase();
  if (!/^[0-9a-f]{32}$/.test(to)) throw new PlayerError("Pick a friend to send it to.");
  if (to === me) throw new PlayerError("You can't send a gift to yourself. Buy it in the launcher instead.");
  return { item, to };
}

/** UTC midnight of the day `now` is in (the gift limit resets then). */
export function dayStart(now: Date): string {
  return `${now.toISOString().slice(0, 10)}T00:00:00.000Z`;
}

export function limitMessage(sentToday: number): string | null {
  return sentToday >= GIFTS_PER_DAY ? `You can send ${GIFTS_PER_DAY} gifts a day. Try again tomorrow.` : null;
}

/** Ids from a gifts_seen request (positive integers, at most 50). */
export function seenIds(raw: unknown): number[] {
  if (!Array.isArray(raw)) return [];
  return [...new Set(raw.slice(0, 50).map(Number).filter((n) => Number.isSafeInteger(n) && n > 0))];
}

export async function giftsAction(sql: Sql, shop: GiftShop, me: string, action: string, body: any) {
  switch (action) {
    case "gift": return await gift(sql, shop, me, giftRequest(me, body));
    case "gifts_pending": return await pending(sql, shop, me);
    case "gifts_seen": {
      const ids = seenIds(body?.ids);
      if (ids.length > 0) await sql`update rclient.gifts set seen = true where to_uuid = ${me} and id = any(${ids})`;
      return await pending(sql, shop, me);
    }
    default: return null;
  }
}

async function gift(sql: Sql, shop: GiftShop, me: string, req: { item: string; to: string }) {
  const item = shop.item(req.item);
  if (!item && shop.isEventItem(req.item)) throw new PlayerError("Event items are free for everyone, so they can't be gifted.");
  if (!item) throw new PlayerError("Unknown item.");
  let friendName = "";
  let coinsLeft = 0;
  await sql.begin(async (tx: Sql) => {
    // lock both players in a fixed order: one purchase at a time for each of them (also against their own "buy")
    const locked = await tx`select uuid, name from rclient.players where uuid in (${me}, ${req.to}) order by uuid for update`;
    const friend = locked.find((r: any) => r.uuid === req.to);
    if (!friend) throw new PlayerError("Unknown player.");
    friendName = friend.name;
    const [a, b] = me < req.to ? [me, req.to] : [req.to, me];
    const [isFriend] = await tx`select 1 as ok from rclient.friendships where a = ${a} and b = ${b}`;
    if (!isFriend) throw new PlayerError(`You can only send gifts to friends. Add ${friendName} in Solar › Friends first.`);
    const [sent] = await tx`select count(*) as n from rclient.gifts where from_uuid = ${me} and created_at >= ${dayStart(new Date())}`;
    const limit = limitMessage(Number(sent.n));
    if (limit) throw new PlayerError(limit);
    const [have] = await tx`select 1 as ok from rclient.owned_items where uuid = ${req.to} and item_id = ${item.id}`;
    if (have) throw new PlayerError(`${friendName} already has ${item.name}.`);
    const coins = await shop.coins(tx, me);
    if (coins < item.price) throw new PlayerError(`Not enough Solar coins (you have ${coins}, it costs ${item.price}).`);
    await tx`insert into rclient.owned_items (uuid, item_id, price) values (${req.to}, ${item.id}, 0)`;
    await tx`update rclient.players set coins_spent = coins_spent + ${item.price} where uuid = ${me}`;
    await tx`insert into rclient.coin_log (uuid, amount, reason) values (${me}, ${-item.price}, ${`gift ${item.id} to ${req.to}`})`;
    await tx`insert into rclient.gifts (from_uuid, to_uuid, item_id, price) values (${me}, ${req.to}, ${item.id}, ${item.price})`;
    coinsLeft = coins - item.price;
  });
  return { ok: true, to: friendName, item: item.name, coins: coinsLeft };
}

async function pending(sql: Sql, shop: GiftShop, me: string) {
  const rows = await sql`
    select g.id, g.item_id, p.name as from_name from rclient.gifts g join rclient.players p on p.uuid = g.from_uuid
    where g.to_uuid = ${me} and not g.seen order by g.id limit ${MAX_PENDING}`;
  return {
    gifts: rows.map((r: any) => ({ id: Number(r.id), from: r.from_name as string, item: r.item_id as string, itemName: shop.nameOf(r.item_id) })),
  };
}
