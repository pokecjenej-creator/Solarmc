# Solar Client in-game menu (Lunar-style) — design

Date: 2026-11-26 · Area: `Rclient/mod` (Fabric mod, Stonecutter: 1.21.1, 1.21.3, 1.21.4, 1.21.5, 1.21.8, 1.21.10, 1.21.11, 26.1.2, 26.2, 26.3)

## Intent

Players should feel they are in "Solar Client", not vanilla Minecraft with a badge: the main menu is our own
branded screen like Lunar/Badlion, and the things they otherwise open the launcher for (news, wardrobe,
switching account) are reachable from inside the game.

## Goals

1. **Solar title screen** replaces Minecraft's title screen every time the game would show it:
   - "SolarMC" title with the sun logo (`assets/rclient/icon.png`) instead of the Minecraft logo; no splash text.
   - Themed button column: Singleplayer, Multiplayer, Wardrobe, News, Website, Accounts, Options, Quit (+ "Mods"
     when Mod Menu is installed). Yellow/dark theme from `util/Theme`.
   - Side card with the player head (`Branding.drawHead`), username, Solar version.
   - Background: the vanilla panorama (already version-safe) darkened, or a static Solar background.
2. **Website** button opens `https://solarmc.fun` in the browser (vanilla `ConfirmLinkScreen` / `Util.getPlatform().openUri`).
3. **News** screen: list of posts from the server's public `news` action (`{"news":[{id,title,body,author,createdAt}]}`),
   newest first, scrollable, click to read a post; plain text body. Same posts as the launcher's News section.
4. **Wardrobe** screen: change equipped cape, hat, aura and boots in game.
   - Data: server actions `cosmetics` (Solar capes: `{equipped, hours, invites, capes:[{id,name,requirement,unlocked}]}`)
     and `store` (`{coins, equipped:{cape,hat,aura,boots}, items:[{id,slot,name,price,description,owned}]}`).
   - Equip: `equip_item {slot,item}` for store items (`"none"` to unequip), `equip {cape}` for Solar capes.
   - Shows owned/unlocked items per slot; locked/unowned ones greyed with their requirement/price (buying stays in the
     launcher: non-goal below).
   - Live 3D preview of your own player (vanilla inventory entity renderer) wearing the selection, using the dev-override
     mechanism (`rclient.testHat` etc. already read per call) generalised into a local "preview" override; after a
     successful equip, `CapeManager` cache for self is updated immediately so the change shows without waiting 30 s.
   - Auth: same as the launcher — header `X-MC-Token: <Minecraft access token>` (the game's current `User` token).
5. **Accounts** screen (full in-game switch, Lunar-style):
   - Lists the launcher's accounts (read-only) from the launcher's `auth.json`
     (`{users:{uuid:{id,username,access_token,refresh_token,expires,kind,signed_out,demo}}, default_user}`).
   - Click an account → switch the running game to it: if `expires` is in the past (or < 5 min), refresh via the same
     Microsoft flow as the launcher (client id `9419b7ee-1448-4d1b-b52a-550d8f36ab56`, scope
     `XboxLive.SignIn XboxLive.offline_access`, `login.microsoftonline.com/consumers/oauth2/v2.0/token` →
     XBL user.auth → XSTS (`rp://api.minecraftservices.com/`) → `login_with_xbox` → `minecraft/profile`), then replace
     the game's `User` and everything derived from it (profile keys / chat signing, skin, `UserApiService`), the way
     account-switcher mods do. Works only on the title screen (not while in a world).
   - Offline/`signed_out`/demo accounts shown but not switchable (with a reason).

6. **Pause menu entry points** (user-approved): Wardrobe and News buttons added to the vanilla pause menu (Esc);
   the pause menu itself stays vanilla.
   - In a world the Wardrobe shows the live 3D preview of your player.
   - From the title screen there is no player/world: the Wardrobe shows a flat front view of your skin plus the item
     lists (no live 3D model there).
7. **After an in-game account switch** (user-approved): everything in the game follows the new account (Wardrobe,
   own cosmetics cache, coins shown — all calls use the new `User` token). The launcher keeps counting playtime for
   the account the game was launched with until the next launch from the launcher (changing that needs the launcher).

## Non-goals

- Buying store items in game (stays in the launcher).
- Adding/removing accounts or signing in to new Microsoft accounts in game (launcher does that).
- Writing to the launcher's `auth.json` (read-only; refreshed tokens live only in game memory).
- Replacing the pause menu, options screens, or multiplayer server list.

## Anti-goals (failure even if it "works")

- Tokens sent anywhere except Microsoft/Xbox/Mojang (and the Minecraft token to our own server, which the launcher
  already does). No logging of tokens.
- Anything gameplay-affecting or cheat-like.
- Breaking other mods: the title screen must keep working with OneConfig, Mod Menu etc.; a crash in our screen must
  fall back to the vanilla title screen, never a crash loop.
- Corrupting the launcher's accounts file.

## Constraints

- All 10 versions must build with `gradlew distAll`; GUI API differences go through Stonecutter conditions /
  `compat/Gfx` and the existing 26.x string replacements (don't name methods `render(`, draw text via a variable `ctx`).
- Network calls off the render thread (async `HttpClient`, like `CapeManager`), results applied on the client thread.
- Launcher code is owned by another session: the only launcher change needed is to pass its config dir to the game
  (`-Dsolar.launcherDir=<config_dir>`), requested from that session; until then the mod looks in the known default
  locations (`%APPDATA%\com.solara.v3`, legacy dir) for `auth.json`.

## Approaches considered

1. **Own `SolarTitleScreen` replacing vanilla** (chosen by the user): full control of layout/look; mixin on
   `Minecraft.setScreen` swaps `TitleScreen` for ours. Cost: buttons other mods inject into the vanilla title screen
   disappear → we add "Mods" ourselves when Mod Menu is present, and keep a hidden way back to vanilla (e.g. hold Shift
   while the menu opens).
2. Restyle the vanilla `TitleScreen` with mixins: keeps third-party buttons, but vanilla layout and per-version widget
   positions make it fragile across 10 versions and less Lunar-like. Rejected.
3. Account switch by relaunching through the launcher (simpler, tokens never enter the game). Rejected by the user in
   favour of the full in-game switch.

## Decided by the user

- Approach 1 (own title screen), full in-game account switch (A).
- Buttons: Singleplayer, Multiplayer, website (solarmc.fun), News (launcher news), Wardrobe/cosmetics changer, account
  switcher. Title "SolarMC" + our logo, our theme.

## Calls made by Claude (check these)

- Token refresh only when the stored access token has actually expired (or expires within 5 min), so accounts the
  launcher keeps fresh never trigger a refresh. Microsoft normally keeps older refresh tokens valid after rotation, so
  the launcher's copy should keep working; if it ever doesn't, the launcher shows that account as signed out and a
  normal sign-in fixes it.
- There is one cape slot in the Wardrobe: Solar capes (`equip`) and store capes (`equip_item` slot `cape`) share it.
- Holding Shift while the title screen opens shows the vanilla title screen (escape hatch for mod buttons / problems).

## Left to the builder

- Exact layout, animation, background choice, fonts (vanilla font; no new font dependencies).
- How the 3D preview is drawn per version, how the `User` swap is done per version (accessor/`@Mutable` field), and
  which derived services must be rebuilt on each version.
- "Finish build": the Linux AppImage is a separate task (Linux session, after a reboot) — not part of this design.
