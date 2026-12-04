// Special capes: animated, never sold, never gifted or granted by hand. A player tag unlocks them (the admin sets tags),
// or they belong to one player. Lose the tag and the cape is gone. Textures: Rclient/cosmetics/make-special-capes.py.

export type SpecialCape = { id: string; name: string; requirement: string; tag?: string; only?: string };

export const SPECIAL_CAPES: SpecialCape[] = [
  { id: "cape_beta", name: "Beta Tester", requirement: "Beta Tester tag", tag: "beta tester" },
  { id: "cape_admin", name: "Admin", requirement: "Admin tag", tag: "admin" },
  { id: "cape_owner", name: "Owner", requirement: "Owner tag", tag: "owner" },
  // myval_peta's Minecraft uuid (like the Raccoon Tail)
  { id: "cape_myval", name: "Raccoon", requirement: "Made for myval_peta", only: "205e2ebd465045dda224e030803b7eb4" },
];

export function isSpecialCape(id: string): boolean {
  return SPECIAL_CAPES.some((c) => c.id === id);
}

/** True when this player may wear (and see in their wardrobe) the special cape `id`. */
export function mayWear(id: string, player: { uuid: string; tags: string[] }): boolean {
  const cape = SPECIAL_CAPES.find((c) => c.id === id);
  if (!cape) return false;
  if (cape.only) return cape.only === player.uuid;
  return !!cape.tag && player.tags.some((t) => String(t).toLowerCase() === cape.tag);
}
