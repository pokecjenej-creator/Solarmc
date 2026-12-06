// Special capes: animated, never sold, never gifted or granted by hand. A player tag unlocks them (the admin sets tags),
// or they belong to one player. Lose the tag and the cape is gone. Textures: Rclient/cosmetics/make-special-capes.py.

// tag: one player tag unlocks it; tags: any of these tags does
export type SpecialCape = { id: string; name: string; requirement: string; tag?: string; tags?: string[]; only?: string; plus?: number };

export const SPECIAL_CAPES: SpecialCape[] = [
  { id: "cape_beta", name: "Beta Tester", requirement: "Beta Tester tag", tag: "beta tester" },
  { id: "cape_admin", name: "Admin", requirement: "Admin tag", tag: "admin" },
  { id: "cape_owner", name: "Owner", requirement: "Owner tag", tag: "owner" },
  // LilReaper6 and VETRIXX building a snowman, like the launcher's home background
  { id: "cape_snowman", name: "Snowman Builders", requirement: "Owner or Admin tag", tags: ["owner", "admin"] },
  // Solar+ supporters from 300 CZK a month (solar-plus.ts), while their Solar+ is active
  { id: "cape_solar_plus", name: "Solar+", requirement: "Solar+ from 300 CZK", plus: 2 },
  // myval_peta's Minecraft uuid (like the Raccoon Tail)
  { id: "cape_myval", name: "Raccoon", requirement: "Made for myval_peta", only: "205e2ebd465045dda224e030803b7eb4" },
  // Wexro's own cape (his texture, 64x32), only for his Minecraft uuid
  { id: "cape_wexro", name: "Wexro", requirement: "Made for Wexro", only: "34a21bd5863044ce87be180fc3f2bcef" },
];

export function isSpecialCape(id: string): boolean {
  return SPECIAL_CAPES.some((c) => c.id === id);
}

/** True when this player may wear (and see in their wardrobe) the special cape `id`. */
export function mayWear(id: string, player: { uuid: string; tags: string[]; plus?: number }): boolean {
  const cape = SPECIAL_CAPES.find((c) => c.id === id);
  if (!cape) return false;
  if (cape.only) return cape.only === player.uuid;
  if (cape.plus) return (player.plus ?? 0) >= cape.plus;
  const allowed = cape.tags ?? (cape.tag ? [cape.tag] : []);
  return player.tags.some((t) => allowed.includes(String(t).toLowerCase()));
}
