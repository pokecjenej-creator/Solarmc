# Solar In-Game Menu Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Lunar-style Solar title screen in the Fabric mod with Wardrobe, News, Website and an in-game account switcher, plus Wardrobe/News buttons in the pause menu.

**Architecture:** Network/JSON/auth logic lives in plain-Java classes with no Minecraft imports (`dev.rclient.solar.*`) so it is unit-tested with JUnit on the active Stonecutter node. Screens (`dev.rclient.gui.solar.*`) are thin Minecraft `Screen`s over that logic; version differences go through Stonecutter conditions and `compat/Gfx`. The account switch replaces `Minecraft.user` and its derived services through an accessor mixin.

**Tech Stack:** Java 21/25, Fabric Loader + Fabric API, Mojang mappings, Stonecutter 0.10 (10 nodes), `java.net.http.HttpClient`, Gson (bundled with Minecraft), JUnit 5 (tests only), Fabric client game tests (`src/gametest`).

**Spec:** `docs/superpowers/specs/2026-11-26-solar-ingame-menu-design.md`

## Global Constraints

- All 10 nodes must build: `cd Rclient/mod; JAVA_HOME=jdk-25; .\gradlew.bat distAll` → `Rclient/dist/builds/rclient-<version>.jar`.
- Server endpoint `https://ovuqtzkvkpfdubvoejvx.supabase.co/functions/v1/rclient`, POST JSON `{"action": ...}`; authenticated actions send header `X-MC-Token: <current Minecraft access token>`.
- Microsoft: client id `9419b7ee-1448-4d1b-b52a-550d8f36ab56`, scope `XboxLive.SignIn XboxLive.offline_access`, token URL `https://login.microsoftonline.com/consumers/oauth2/v2.0/token`.
- Website URL: `https://solarmc.fun`. Title text: `SolarMC`.
- Launcher `auth.json` is read-only for the mod; tokens are never logged and only sent to Microsoft/Xbox/Mojang (and the Minecraft token to our own server).
- Refresh a token only if `expires` < now + 5 minutes.
- 26.x string replacements: never name your own methods `render(`, never write `GuiGraphicsExtractor`, draw text through a variable named `ctx` (`ctx.drawString(`).
- No gameplay-affecting features; never touch launcher code (`OneLauncher-src`).
- Network on background threads; apply results with `Minecraft.getInstance().execute(...)`.

## Review Focus

1. Server/network down or slow → News/Wardrobe show an error line and a Retry button, never hang or crash (tests in Tasks 1 and 7).
2. `auth.json` missing, unreadable, or with unknown fields/kinds → Accounts screen shows "No launcher accounts found", nothing crashes (Task 2 tests).
3. Refresh fails (`invalid_grant`, no Minecraft ownership, network) → stay on the current account, show the reason, never a half-switched `User` (Task 3 tests + Task 4 ordering).
4. Our title screen throws while initialising or drawing → fall back to the vanilla `TitleScreen` for the session, no crash loop (Task 5 test).
5. Switching accounts while in a world → not offered (button only on the title screen) (Task 8 check).

---

### Task 1: JUnit setup + `SolarApi` (news, cosmetics, store, equip)

**Files:**
- Modify: `Rclient/mod/build.gradle.kts` (add `testImplementation("org.junit.jupiter:junit-jupiter:5.11.3")`, `testRuntimeOnly("org.junit.platform:junit-platform-launcher")`, `tasks.test { useJUnitPlatform() }`, test sources from `rootProject.file("src/test/java")`)
- Create: `Rclient/mod/src/main/java/dev/rclient/solar/SolarApi.java`
- Create: `Rclient/mod/src/main/java/dev/rclient/solar/Json.java` (records + parsing)
- Test: `Rclient/mod/src/test/java/dev/rclient/solar/SolarApiTest.java`

**Interfaces:**
- Produces:
  - `record NewsItem(long id, String title, String body, String author, String createdAt)`
  - `record StoreItem(String id, String slot, String name, int price, String description, boolean owned)`
  - `record Cape(String id, String name, String requirement, boolean unlocked)`
  - `record Wardrobe(long coins, Map<String,String> equipped /* cape,hat,aura,boots */, List<StoreItem> items, List<Cape> solarCapes)`
  - `Json.parseNews(String body) -> List<NewsItem>` (newest first), `Json.parseWardrobe(String storeBody, String cosmeticsBody) -> Wardrobe`
  - `SolarApi.news() -> CompletableFuture<List<NewsItem>>`, `SolarApi.wardrobe(String mcToken) -> CompletableFuture<Wardrobe>`, `SolarApi.equip(String mcToken, String slot, String itemId /* "none" to unequip */) -> CompletableFuture<Wardrobe>` (cape slot: Solar cape ids use action `equip {cape}`, store items `equip_item {slot,item}`)
  - `SolarApi.Error` (RuntimeException with the server's `error` string or "Can't reach the Solar Client server.")

- [ ] **Step 1: Write failing tests** `parsesNewsNewestFirst` (two items, createdAt `2026-11-20…` and `2026-11-25…` → second first), `parsesWardrobeMergesCapes` (store JSON with `equipped.hat="halo_sun"` + cosmetics JSON with one unlocked Solar cape → `equipped.get("hat")=="halo_sun"`, `solarCapes.size()==1`), `errorBodyBecomesMessage` (`{"error":"Not enough coins"}` with status 400 → `SolarApi.Error` message `Not enough coins`), `ignoresUnknownFields`.
- [ ] **Step 2: Run** `.\gradlew.bat :1.21.4:test --tests dev.rclient.solar.SolarApiTest` — expect FAIL (classes missing).
- [ ] **Step 3: Implement** `Json` and `SolarApi` (shared `HttpClient` like `CapeManager`, 15 s timeout; a package-private `SolarApi.handle(int status, String body)` used by the error test).
- [ ] **Step 4: Run tests** — expect PASS; then `.\gradlew.bat distAll` builds.
- [ ] **Step 5: Commit** `feat(mod): Solar server API client for news and wardrobe`

### Task 2: `LauncherAccounts` (find + read launcher `auth.json`)

**Files:**
- Create: `Rclient/mod/src/main/java/dev/rclient/solar/account/LauncherAccounts.java`
- Test: `Rclient/mod/src/test/java/dev/rclient/solar/account/LauncherAccountsTest.java` (+ fixture JSON written by the test into a temp dir)

**Interfaces:**
- Produces:
  - `record Account(UUID id, String username, String accessToken, String refreshToken, Instant expires, String kind /* "microsoft" | "offline" | ... */, boolean signedOut, boolean demo)` with `boolean switchable()` (= microsoft && !signedOut && !demo) and `String notSwitchableReason()`
  - `LauncherAccounts.load(Path authJson) -> List<Account>` (sorted by username; empty list on missing/unreadable file)
  - `LauncherAccounts.locate() -> Optional<Path>`: `System.getProperty("solar.launcherDir")/auth.json` first, then `%APPDATA%\com.solara.v3\auth.json`, then any `%APPDATA%\*\auth.json` whose parent also contains `settings.json` and whose JSON has a `users` object (Linux: `$XDG_CONFIG_HOME` or `~/.config` with the same rule).

- [ ] **Step 1: Failing tests** `readsMicrosoftAccount`, `missingFileGivesEmptyList`, `garbageFileGivesEmptyList`, `signedOutAndDemoNotSwitchable` (reasons "Signed out in the launcher", "Demo account"), `offlineNotSwitchable`, `unknownFieldsIgnored`. Field names in fixture exactly as the launcher writes them: `users{uuid:{id,username,access_token,refresh_token,expires (RFC 3339),kind,signed_out,demo}}`, `default_user`.
- [ ] **Step 2: Run** `:1.21.4:test --tests *LauncherAccountsTest` — FAIL.
- [ ] **Step 3: Implement** (Gson, read-only; never log token fields).
- [ ] **Step 4: Run** — PASS.
- [ ] **Step 5: Commit** `feat(mod): read launcher accounts read-only`

### Task 3: `MsaRefresher` (Microsoft → Xbox → Minecraft token chain)

**Files:**
- Create: `Rclient/mod/src/main/java/dev/rclient/solar/account/MsaRefresher.java`
- Test: `Rclient/mod/src/test/java/dev/rclient/solar/account/MsaRefresherTest.java`

**Interfaces:**
- Consumes: `LauncherAccounts.Account`
- Produces:
  - `interface Http { Response post(String url, Map<String,String> headers, String body); Response get(String url, Map<String,String> headers); record Response(int status, String body) {} }` (default impl over `HttpClient`)
  - `record Session(UUID id, String username, String accessToken, Instant expires)`
  - `MsaRefresher(Http http)`; `Session sessionFor(Account a, Instant now)` — returns the stored token if `a.expires()` ≥ now + 5 min, else runs the chain: refresh token (form body with the Global Constraints client id/scope, `grant_type=refresh_token`) → `https://user.auth.xboxlive.com/user/authenticate` (`RpsTicket` = `d=<msa access token>`) → `https://xsts.auth.xboxlive.com/xsts/authorize` (`RelyingParty` `rp://api.minecraftservices.com/`) → `https://api.minecraftservices.com/authentication/login_with_xbox` (`identityToken` = `XBL3.0 x=<uhs>;<xsts token>`) → `GET https://api.minecraftservices.com/minecraft/profile`.
  - `MsaRefresher.AuthException(String userMessage)`: `invalid_grant` → "Sign in to this account again in the launcher"; XSTS `XErr 2148916233` → "This Microsoft account has no Xbox profile"; profile 404 → "This account doesn't own Minecraft"; IO → "Can't reach Microsoft".

- [ ] **Step 1: Failing tests** with a fake `Http` recording calls: `validTokenSkipsNetwork` (expires now+1h → 0 calls), `expiredRunsFullChain` (5 calls in order, returned session has the profile's name/uuid and `login_with_xbox` `access_token`), `nearlyExpiredRefreshes` (now+4 min → chain runs), `invalidGrantMessage`, `noMinecraftMessage`.
- [ ] **Step 2: Run** — FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** — PASS.
- [ ] **Step 5: Commit** `feat(mod): Microsoft token refresh for account switching`

### Task 4: `AccountSwitcher` (swap the running game's account)

**Files:**
- Create: `Rclient/mod/src/main/java/dev/rclient/mixin/MinecraftAccountAccessor.java` (`@Mutable @Accessor` setters for `user`, `profileKeyPairManager`, `userApiService`, `playerSocialManager`, `profileFuture`; `reportingContext` setter)
- Create: `Rclient/mod/src/main/java/dev/rclient/solar/account/AccountSwitcher.java`
- Modify: `Rclient/mod/src/main/resources/rclient.mixins.json` (add `MinecraftAccountAccessor`)

**Interfaces:**
- Consumes: `MsaRefresher.Session`, `MsaRefresher`, `LauncherAccounts.Account`
- Produces: `AccountSwitcher.switchTo(Account a) -> CompletableFuture<Void>` (refresh off-thread; then on the client thread, only if `mc.level == null`: build the new `User` and derived services, assign all fields, then `CapeManager.clear()`); `AccountSwitcher.current() -> UUID`.

Per-version facts the implementer needs:
- `new User(name, uuid, accessToken, Optional.empty(), Optional.empty(), User.Type.MSA)` up to 1.21.8; from 1.21.9 the constructor has no `Type` argument.
- `UserApiService`: `authenticationService.createUserApiService(accessToken)` (`Minecraft.authenticationService` field; add it to the accessor as a getter).
- `ProfileKeyPairManager.create(userApiService, user, mc.gameDirectory.toPath())`; `new PlayerSocialManager(mc, userApiService)`; `ReportingContext.create(ReportEnvironment.local(), userApiService)`; `profileFuture = CompletableFuture.supplyAsync(() -> mc.getMinecraftSessionService().fetchProfile(uuid, true))` (1.21.11+/26.x: session service via `mc.services()`; check the field per node).
- Build every new object first, assign fields last, so a failure leaves the old account intact (Review Focus 3).

- [ ] **Step 1:** Implement accessor + switcher with Stonecutter conditions for the points above.
- [ ] **Step 2:** `.\gradlew.bat distAll` — all 10 jars build.
- [ ] **Step 3:** Game test (1.21.11): call `AccountSwitcher.switchTo` with a fake `Account` whose token is not expired and whose name is `SwitchTest` (offline-style token; no network) and assert `mc.getUser().getName()` is `SwitchTest` and the title screen still renders (screenshot `account-switched`). Real Microsoft switching is a manual check for the user (noted in the final report).
- [ ] **Step 4: Commit** `feat(mod): switch the running game's account`

### Task 5: Solar title screen + theme widgets

**Files:**
- Create: `Rclient/mod/src/main/java/dev/rclient/gui/solar/SolarButton.java` (themed `Button` subclass: dark fill `0xCC101014`, yellow `Theme.YELLOW` border on hover, centered label)
- Create: `Rclient/mod/src/main/java/dev/rclient/gui/solar/SolarTitleScreen.java`
- Create: `Rclient/mod/src/main/java/dev/rclient/mixin/TitleScreenSwapMixin.java` (inject `Minecraft.setScreen` HEAD: if the argument is a vanilla `TitleScreen`, Shift is not held, and `SolarTitleScreen.failed` is false → `setScreen(new SolarTitleScreen())` and cancel)
- Delete: `Rclient/mod/src/main/java/dev/rclient/mixin/TitleScreenMixin.java` (its branding moves into the new screen); update `rclient.mixins.json`

**Interfaces:**
- Consumes: `Theme`, `Branding.drawHead/playerName`, `Gfx.*`
- Produces: `SolarTitleScreen` (public no-arg constructor), `static boolean failed` (set when `init`/drawing throws; then the vanilla `TitleScreen` is shown for the rest of the session), `SolarButton(int x, int y, int w, int h, Component label, Runnable onPress)`.

Layout: panorama background (vanilla `PanoramaRenderer` via the title screen's static `CUBE_MAP` where available, else a dark gradient) + dark vignette; logo `assets/rclient/icon.png` 64 px and "SolarMC" text (scaled 3×) centred at the top; centred column of `SolarButton`s 200×20, 4 px gap: Singleplayer (`SelectWorldScreen`), Multiplayer (`JoinMultiplayerScreen`), Wardrobe (Task 7 screen), News (Task 6 screen), Accounts (Task 8 screen), Website (`ConfirmLinkScreen` → `https://solarmc.fun`), Mods (only if `FabricLoader.isModLoaded("modmenu")`, opens `com.terraformersmc.modmenu.gui.ModsScreen` reflectively), Options, Quit; bottom-left card: head + username + `RClient.NAME + " " + RClient.VERSION`. Until Tasks 6–8 exist, their buttons open a placeholder screen with "Coming soon" (replaced by those tasks).

- [ ] **Step 1:** Implement the three classes (constants above).
- [ ] **Step 2:** Game test: after `waitForScreen(SolarTitleScreen.class)` take `solar-title`; assert screen class; set `SolarTitleScreen.failed = true`, `setScreen(new TitleScreen())` → vanilla title shown (`vanilla-fallback` screenshot); reset flag. Update `RconfigGameTest` (`waitForScreen(TitleScreen.class)` → our screen).
- [ ] **Step 3:** `distAll` builds; game test 1.21.11 passes.
- [ ] **Step 4: Commit** `feat(mod): Solar title screen`

### Task 6: News screen + pause menu buttons

**Files:**
- Create: `Rclient/mod/src/main/java/dev/rclient/gui/solar/NewsScreen.java`
- Create: `Rclient/mod/src/main/java/dev/rclient/mixin/PauseScreenButtonsMixin.java` (inject `PauseScreen.init` TAIL, only when the pause menu shows its buttons: add `SolarButton` "Wardrobe" and "News" 98×20 in a row under the vanilla grid)

**Interfaces:**
- Consumes: `SolarApi.news()`, `NewsItem`, `SolarButton`
- Produces: `NewsScreen(Screen parent)`

Behaviour: "Loading…" → scrollable list (title, author · date) → click opens the post (wrapped body via `font.split`) with Back; error → message + Retry (Review Focus 1).

- [ ] **Step 1:** Implement.
- [ ] **Step 2:** Game test: open `NewsScreen` from the title screen, wait up to 10 s for loaded state, screenshot `news`; in the world press Esc, screenshot `pause-buttons`.
- [ ] **Step 3:** `distAll`; game test passes.
- [ ] **Step 4: Commit** `feat(mod): in-game news and pause menu buttons`

### Task 7: Wardrobe screen + live preview

**Files:**
- Create: `Rclient/mod/src/main/java/dev/rclient/gui/solar/WardrobeScreen.java`
- Modify: `Rclient/mod/src/main/java/dev/rclient/cosmetic/CapeManager.java` (add `setSelf(String slot, String id)` updating the self cache immediately; `preview(String slot, String id)` / `clearPreview()` used instead of the per-call `System.getProperty` for the preview, keeping the `rclient.test*` properties working)

**Interfaces:**
- Consumes: `SolarApi.wardrobe/equip`, `Wardrobe`, `StoreItem`, `Cape`, `SolarButton`, `Minecraft.getUser().getAccessToken()`
- Produces: `WardrobeScreen(Screen parent)`

Behaviour: tabs Cape / Hat / Aura / Boots; grid of owned/unlocked items + "None"; locked items greyed with requirement or "<price> coins — buy in the launcher"; hovering previews (`CapeManager.preview`), clicking equips (`SolarApi.equip`, then `CapeManager.setSelf`); coins shown top right. Preview: in a world, the vanilla inventory entity renderer for `mc.player` (rotates with the mouse); on the title screen, flat skin front (`Branding.drawHead`-style blit of the skin body parts). Errors → message + Retry.

- [ ] **Step 1:** Implement.
- [ ] **Step 2:** Game test (in world): open `WardrobeScreen`, screenshot `wardrobe` (dev server data or error line both acceptable in the test world; log which).
- [ ] **Step 3:** `distAll`; game test passes.
- [ ] **Step 4: Commit** `feat(mod): in-game wardrobe`

### Task 8: Accounts screen

**Files:**
- Create: `Rclient/mod/src/main/java/dev/rclient/gui/solar/AccountsScreen.java`
- Create: `Rclient/mod/src/gametest/resources/solar-launcher-fixture/auth.json` (two fake accounts, one signed out; fake tokens)

**Interfaces:**
- Consumes: `LauncherAccounts.locate/load`, `Account`, `AccountSwitcher.switchTo/current`
- Produces: `AccountsScreen(Screen parent)`

Behaviour: list with head (skin from uuid), username, "Current" tag; non-switchable rows greyed with the reason; click → "Switching…" → success returns to the title screen (name in the card updates) or shows the `AuthException` message; empty → "No launcher accounts found". Only reachable from the title screen (Review Focus 5).

- [ ] **Step 1:** Implement.
- [ ] **Step 2:** Game test with `-Dsolar.launcherDir=<fixture dir>` (add to the gametest run config in `build.gradle.kts`): open `AccountsScreen`, screenshot `accounts`.
- [ ] **Step 3:** `distAll`; game test passes.
- [ ] **Step 4: Commit** `feat(mod): in-game account switcher`

### Task 9: Full verification and bundle

- [ ] **Step 1:** `.\gradlew.bat distAll` — 10 jars.
- [ ] **Step 2:** `:1.21.11:runClientGameTest` and `:1.21.4:runClientGameTest` pass; check screenshots (`solar-title`, `vanilla-fallback`, `news`, `pause-buttons`, `wardrobe`, `accounts`, `account-switched`, cosmetics/badge ones). `:26.3:runClientGameTest` if time allows (~20 min first start).
- [ ] **Step 3:** Copy `Rclient/dist/builds/rclient-1.21.11.jar` → `OneLauncher-src/packages/oneclient_app/rclient/rclient-1.21.11.jar` (no release).
- [ ] **Step 4:** Ask the launcher session (via the top session) to pass `-Dsolar.launcherDir=<config_dir>` to the game.
- [ ] **Step 5: Commit** `chore: bundle mod with Solar menu`; report what was verified and what needs a manual check (real Microsoft account switch).
