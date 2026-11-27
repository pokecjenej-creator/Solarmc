# 200 new cosmetics: wings, pets, emotes and more (design)

Date: 2026-11-27. Status: draft, waiting for approval.

## Intent

The owner wants the Solar Client Cosmetics Store to feel as full as the big clients' stores: about 200 new,
genuinely different cosmetics (not colour variants), including new kinds of items: wings, pets and emotes.
More things to buy gives players a reason to play (coins come from hours played) and makes the client look
established.

## Goals

- 200 new store items, each its own design (shape, texture, animation), released together in one version.
- New slots: **back** (wings and backpacks), **pet**, **face** (masks, glasses, bandanas), and **emotes**.
- Every item has a 3D store icon (as today) and shows in the in-game Wardrobe and in the launcher store.
- Other Solar players see your cosmetics. Emotes show to them within about 2 seconds, not after 30.
- Works on all 10 supported Minecraft versions, like today.

## Non-goals

- Colour variants padded out to make up the number.
- Paid coin packs or Stripe (separate work).
- Showing cosmetics to players who don't use Solar Client.

## Anti-goals (a failure even if it works)

- Copying another client's store: no item names, designs, art or look taken from Lunar Client or any other
  client. Categories (wings, pets, emotes) are generic; every design here is original.
- Anything that touches gameplay or gives an advantage: everything is visual only. Emotes never move the player,
  change hitboxes, or send movement to the server.
- Hurting FPS: cosmetics must stay cheap to draw (Solar is an FPS client).

## Constraints (from the code today)

- Models are hand-written Java in `Rclient/mod/.../cosmetic/CosmeticModels.java` (1215 lines for 38 items).
  200 more in that style would be roughly 6000 more lines, so new items need a data-driven model format.
- The mod asks the server for other players' cosmetics every 30 s (`CapeManager`, `REFRESH_MS`). Fine for
  equipped items, too slow for emotes.
- Server: Supabase edge function `rclient` (`STORE` array, `SLOTS = cape, hat, aura, boots`, columns
  `equipped_<slot>` in `rclient.players`). Today there are 16 players, at most 6 online at once. The launcher (`store.rs`, `rclient_net.rs`) and the mod
  (`WardrobeScreen`, `Json`) hard-code the same 4 slots.
- Render code differs per Minecraft version (Stonecutter: 1.21.1, 1.21.2-1.21.8, 1.21.9+, 26.x).
- Store icons come from the game test dump plus `Rclient/cosmetics/render-icons.py`; this works for any geometry
  the mod draws, so it covers new items without changes beyond new slots.

## Approaches considered

- **A. In batches, ~40 items per version.** Faster first results and smaller risk per release. Not chosen.
- **B. All 200 in one big version. Chosen by the owner.** One release with everything; takes longer before
  anything ships, and the whole release waits on the slowest part (emotes).

Within B, two ways to build the models:

- **Hand-written Java per item (as today).** No new system, but about 6000 lines and slow to tune. Rejected.
- **Data-driven models (chosen, builder's call).** Each item is a JSON file in the mod's assets: cubes in
  Blockbench-style pixel units, which body point it attaches to, and named animations from a small fixed set.
  A Python generator writes the JSON and textures, as `gen_cosmetic_textures.py` does today. The 38 existing
  Java models stay as they are.

## Design

### Item list (200)

| Slot | New items | Notes |
|---|---|---|
| back: wings | 25 | e.g. feathered, bat, butterfly, crystal, mechanical, flame; flap when moving/idle |
| back: backpacks | 15 | e.g. explorer pack, jetpack (unlit flame), guitar case, treasure chest |
| pet | 25 | small companions that float beside the shoulder: animals, robots, spirits, slimes |
| face | 20 | masks, glasses, visors, bandanas, monocle |
| emotes | 25 | wave, dance styles, sit, bow, clap, facepalm, cheer, salute… |
| hat | 30 | |
| aura | 20 | |
| boots | 15 | |
| cape | 25 | 8 of them animated |

The exact names and designs are left to the builder (original, Solar themed, matching today's style and prices
of 250-1300 coins; emotes 200-600).

### Model format (mod)

- `assets/rclient/cosmetics/<id>.json`: `slot`, `attach` (head, body, back, root, leftLeg/rightLeg, shoulder),
  a list of parts (cubes with origin, size, pivot, rotation, texture swatch, glow flag) and animations from a fixed
  set: `spin`, `bob`, `flap` (wings: angle range and speed, faster while the player moves), `sway`, `pulse`
  (glow brightness), `orbit` (particles around the player), `follow` (pets: lag behind the body turn).
- One loader builds `ModelPart`s from the JSON once; one renderer applies the animation each frame.
  `CosmeticLayer` gets three more slots (back, face, pet) and draws them through the same `Out` as today.
- Wings and backpacks hide the cape while worn (both use the back). Pets float about 10 px beside the right
  shoulder, bob, and turn towards where the player looks, smoothed.

### Emotes

- Owned like other items, not equipped. In game a key (default B, rebindable) opens an emote wheel of the
  emotes you own; picking one plays it for 2-6 s (some loop until you move).
- Animation: keyframes per emote (rotations of head, body, arms, legs) in `assets/rclient/emotes/<id>.json`,
  applied to the player model at render time on every Minecraft version. Purely visual: moving cancels it,
  nothing is sent to the game server.
- While your own emote plays, the camera switches to third person and back afterwards.
- Showing it to others (builder's call, after the builder check): no websocket. The mod calls a new
  authenticated `emote` action with the emote id and the game server host it is on; the function stores
  `{uuid, emote, server, startedAt}` in a small `rclient.recent_emotes` table (rows older than 10 s are ignored
  and cleaned up). While you are on a multiplayer server with at least one other Solar player in view, the mod
  polls a public `emotes` action for that server every 1.5 s and plays new emotes on players it can see.
  Others see an emote after about 1-2 s. Only the function writes the table and it takes the uuid from the
  Minecraft token, so nobody can fake another player's emote; a client only hears emotes from its own server.
- Why not Supabase Realtime: private channels would need the function to hand out Supabase JWTs, every client
  would hold a websocket open, and plans cap connections. With 16 players (6 online at peak today) polling is
  cheaper and simpler; Realtime can replace it later if the player count grows a lot.
- Single player: emotes play for yourself only; nothing is sent.

### Server, launcher, website

- `rclient` function: new slots in `SLOTS`, new `equipped_back`, `equipped_face`, `equipped_pet` columns, the
  200 items in `STORE`, `lookup` returns the new slots, new `emote` and public `emotes` actions and the
  `rclient.recent_emotes` table. Emotes are owned items with
  slot `emote` and can't be equipped.
- Launcher store: tabs for the new slots (Wings & Backpacks, Pets, Face, Emotes), 3D icons for all new items,
  the store grid handles ~250 items (search box and slot tabs).
- In-game Wardrobe: the new slots.
- Website: cosmetics section shows the new categories.

### Testing

- The client game test equips samples of every slot and an emote, and screenshots them (as today).
- `distAll` builds all 10 versions; the icon dump covers every item.

## Left to the builder

- Names, designs, textures, prices of the 200 items within the rules above.
- The emote wheel's look and the exact keyframes.
- Whether to also offer emotes in the launcher wardrobe preview.
