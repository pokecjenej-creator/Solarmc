// Outfits: a player saves what they wear in every slot under a name (max 10) and puts it back on with one click.
// Applying only equips what the player can still wear (owned store items, unlocked Solar capes, "none"); the rest of
// the outfit is skipped and named in the reply. Actions: outfits, outfit_save {name}, outfit_apply {id},
// outfit_delete {id}; each returns the outfit list.

/** A message meant for the player (index.ts answers it with 400 and the message). */
export class PlayerError extends Error {}

export const MAX_OUTFITS = 10;
export const OUTFIT_NAME_MAX = 20;
export const OUTFIT_SLOTS = ["cape", "hat", "aura", "boots", "back", "face", "pet"] as const;
export type OutfitSlot = (typeof OUTFIT_SLOTS)[number];
export type OutfitItems = Record<OutfitSlot, string>;

/** What index.ts knows about cosmetics. */
export type Wardrobe = {
  /** True when this player may equip id in slot right now ("none" always). */
  canWear(uuid: string, slot: OutfitSlot, id: string): Promise<boolean>;
  /** The item's display name (the id when unknown). */
  nameOf(id: string): string;
};

// deno-lint-ignore no-explicit-any
type Sql = any;

/** Trimmed outfit name, or a PlayerError. */
export function outfitName(raw: unknown): string {
  const name = String(raw ?? "").replace(/\s+/g, " ").trim();
  if (!name) throw new PlayerError("Give your outfit a name.");
  if ([...name].length > OUTFIT_NAME_MAX) throw new PlayerError(`Outfit names can be at most ${OUTFIT_NAME_MAX} characters.`);
  // deno-lint-ignore no-control-regex
  if (/[\u0000-\u001f\u007f]/.test(name)) throw new PlayerError("That name has characters that can't be used.");
  return name;
}

/** An outfit id from the request, or a PlayerError. */
export function outfitId(raw: unknown): number {
  const id = Number(raw);
  if (!Number.isSafeInteger(id) || id <= 0) throw new PlayerError("Unknown outfit.");
  return id;
}

/** Slot -> item id from a players row (equipped_cape, ...); missing or empty means "none". */
export function itemsFromPlayer(row: Record<string, unknown>): OutfitItems {
  const out = {} as OutfitItems;
  for (const s of OUTFIT_SLOTS) out[s] = cleanId(row[`equipped_${s}`]);
  return out;
}

/** Slot -> item id from a stored outfit; anything unexpected becomes "none". */
export function itemsFromJson(raw: unknown): OutfitItems {
  const o = raw && typeof raw === "object" && !Array.isArray(raw) ? raw as Record<string, unknown> : {};
  const out = {} as OutfitItems;
  for (const s of OUTFIT_SLOTS) out[s] = cleanId(o[s]);
  return out;
}

function cleanId(v: unknown): string {
  const s = typeof v === "string" ? v : "";
  return /^[a-z0-9_]{1,64}$/.test(s) ? s : "none";
}

/** Splits an outfit into what gets equipped and what is skipped (not wearable any more). */
export function planApply(items: OutfitItems, wearable: Record<OutfitSlot, boolean>) {
  const apply: Partial<OutfitItems> = {};
  const skipped: string[] = [];
  for (const s of OUTFIT_SLOTS) {
    if (items[s] === "none" || wearable[s]) apply[s] = items[s];
    else skipped.push(items[s]);
  }
  return { apply, skipped };
}

export async function outfitsAction(sql: Sql, wardrobe: Wardrobe, me: string, action: string, body: any) {
  switch (action) {
    case "outfits": return await list(sql, me);
    case "outfit_save": await save(sql, me, outfitName(body.name)); return await list(sql, me);
    case "outfit_delete": {
      await sql`delete from rclient.outfits where uuid = ${me} and id = ${outfitId(body.id)}`;
      return await list(sql, me);
    }
    case "outfit_apply": return await apply(sql, wardrobe, me, outfitId(body.id));
    default: return null;
  }
}

async function list(sql: Sql, me: string) {
  const rows = await sql`select id, name, items from rclient.outfits where uuid = ${me} order by created_at, id`;
  return {
    max: MAX_OUTFITS,
    outfits: rows.map((r: any) => ({ id: Number(r.id), name: r.name as string, items: itemsFromJson(r.items) })),
  };
}

async function save(sql: Sql, me: string, name: string) {
  await sql.begin(async (tx: Sql) => {
    const [p] = await tx`
      select equipped_cape, equipped_hat, equipped_aura, equipped_boots, equipped_back, equipped_face, equipped_pet
      from rclient.players where uuid = ${me} for update`;
    const items = itemsFromPlayer(p);
    const [same] = await tx`select id from rclient.outfits where uuid = ${me} and lower(name) = lower(${name})`;
    if (same) {
      await tx`update rclient.outfits set name = ${name}, items = ${tx.json(items)}, updated_at = now() where id = ${same.id}`;
      return;
    }
    const [c] = await tx`select count(*) as n from rclient.outfits where uuid = ${me}`;
    if (Number(c.n) >= MAX_OUTFITS) throw new PlayerError(`You can save up to ${MAX_OUTFITS} outfits. Delete one first.`);
    await tx`insert into rclient.outfits (uuid, name, items) values (${me}, ${name}, ${tx.json(items)})`;
  });
}

async function apply(sql: Sql, wardrobe: Wardrobe, me: string, id: number) {
  const [row] = await sql`select name, items from rclient.outfits where uuid = ${me} and id = ${id}`;
  if (!row) throw new PlayerError("That outfit doesn't exist any more.");
  const items = itemsFromJson(row.items);
  const wearable = {} as Record<OutfitSlot, boolean>;
  for (const s of OUTFIT_SLOTS) wearable[s] = await wardrobe.canWear(me, s, items[s]);
  const { apply, skipped } = planApply(items, wearable);
  const columns = Object.fromEntries(Object.entries(apply).map(([s, v]) => [`equipped_${s}`, v]));
  if (Object.keys(columns).length > 0) {
    await sql`update rclient.players set ${sql(columns, ...Object.keys(columns))} where uuid = ${me}`;
  }
  return { ...(await list(sql, me)), applied: apply, skipped: skipped.map((s) => wardrobe.nameOf(s)) };
}
