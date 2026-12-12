package dev.rclient.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rclient.RClient;
import dev.rclient.oneconfig.Rconfig;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.List;

/**
 * Dev-only check (not shipped), needs OneConfig + its bundle mods in devmods/: waits for the RConfig skin, presses
 * Right Shift and checks that OneConfig opens, then screenshots the RConfig main menu, a mod's settings page and the
 * HUD editor. Also screenshots the player from behind with the test cape (-Drclient.testCape).
 */
public class RconfigGameTest implements FabricClientGameTest {
    private static final String UI = "org.polyfrost.oneconfig.api.ui.v1.OneConfigUI";

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String only = System.getProperty("rclient.gametestOnly");
        if (only == null || only.isEmpty() || only.equals("rconfig")) runChecks(ctx);
        // Fabric requires a client game test to end on the vanilla title screen: use the Solar menu's fallback
        dev.rclient.gui.solar.SolarTitleScreen.failed = true;
        ctx.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
        ctx.waitForScreen(net.minecraft.client.gui.screens.TitleScreen.class);
    }

    private void runChecks(ClientGameTestContext ctx) {
        // an earlier suite may have ended on the vanilla title screen (failed = true); bring the Solar menu back
        dev.rclient.gui.solar.SolarTitleScreen.failed = false;
        ctx.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
        ctx.waitForScreen(dev.rclient.gui.solar.SolarTitleScreen.class);
        // geometry of every cosmetic for the store icons (Rclient/cosmetics/render-icons.py)
        String dump = System.getProperty("rclient.cosmeticDump");
        if (dump != null) ctx.runOnClient(mc -> CosmeticDump.write(java.nio.file.Path.of(dump), 40f));
        ctx.waitTicks(40);
        ctx.takeScreenshot("solar-title");
        // fallback: if the Solar menu fails, the vanilla title screen is used
        dev.rclient.gui.solar.SolarTitleScreen.failed = true;
        ctx.setScreen(() -> new net.minecraft.client.gui.screens.TitleScreen());
        ctx.waitForScreen(net.minecraft.client.gui.screens.TitleScreen.class);
        ctx.waitTicks(20);
        ctx.takeScreenshot("vanilla-fallback");
        dev.rclient.gui.solar.SolarTitleScreen.failed = false;
        ctx.setScreen(() -> new net.minecraft.client.gui.screens.TitleScreen());
        ctx.waitForScreen(dev.rclient.gui.solar.SolarTitleScreen.class);
        // A resource reload shows the Solar Client loading screen.
        ctx.runOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitTicks(4);
        ctx.takeScreenshot("loading-screen");
        ctx.waitForScreen(dev.rclient.gui.solar.SolarTitleScreen.class);
        ctx.waitTicks(20);
        accountSwitch(ctx);
        menuScreens(ctx);
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.waitTicks(100);
            ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
            ctx.waitTicks(30);
            ctx.takeScreenshot("cape-back");
            cosmetics(ctx);
            badge(ctx, sp);
            inWorldMenus(ctx);
            ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));

            if (!Rconfig.present()) {
                RClient.LOG.info("[gametest] OneConfig not installed, skipping RConfig checks");
                return;
            }
            ctx.waitFor(mc -> Rconfig.active(), 20 * 60);
            RClient.LOG.info("[gametest] RConfig active={}, Mod Menu name='{}', keybind title='{}'", Rconfig.active(),
                    I18n.get("modmenu.nameTranslation.oneconfig"), I18n.get("oneconfig.preferences.keybind.title"));
            List<String> pages = ctx.computeOnClient(mc -> pageIds());
            RClient.LOG.info("[gametest] OneConfig pages: {}", String.join(", ", pages));

            // Right Shift is OneConfig's own key (SolarConfig); the test input may not reach it (OneConfig reads GLFW).
            ctx.getInput().holdKey(InputConstants.KEY_RSHIFT);
            ctx.waitTicks(3);
            ctx.getInput().releaseKey(InputConstants.KEY_RSHIFT);
            ctx.waitTicks(60);
            String screen = ctx.computeOnClient(mc -> mc.screen == null ? "none" : mc.screen.getClass().getName());
            RClient.LOG.info("[gametest] Right Shift opened: {}", screen);
            ctx.takeScreenshot("rconfig-menu-right-shift");
            ctx.setScreen(() -> null);
            ctx.waitTicks(10);

            open(ctx, null, "rconfig-menu");
            // A mod's settings page and the HUD editor, opened by clicking like a user would
            // (positions in the 854x480 test window: PolyCrosshair card, then "Edit HUD" in the sidebar).
            // Themes page (testers reported lag): measure FPS on the Mods page vs the Themes page.
            open(ctx, null, null);
            ctx.waitTicks(100);
            int fpsMods = ctx.computeOnClient(mc -> mc.getFps());
            ctx.getInput().setCursorPos(95, 197);
            ctx.waitTicks(5);
            ctx.getInput().pressMouse(0);
            ctx.waitTicks(200);
            int fpsThemes = ctx.computeOnClient(mc -> mc.getFps());
            RClient.LOG.info("[gametest] FPS mods page={} themes page={}", fpsMods, fpsThemes);
            ctx.takeScreenshot("rconfig-themes");
            ctx.setScreen(() -> null);
            ctx.waitTicks(10);

            clickInMenu(ctx, 425, 150, "rconfig-mod-settings");
            clickInMenu(ctx, 95, 375, "rconfig-hud-editor");
            // Pages with OneConfig's own option texts: nothing may say "OneConfig" (only SolarConfig).
            clickInMenu(ctx, 95, 219, "rconfig-preferences");
            clickInMenu(ctx, 95, 156, "rconfig-keybinds");
            modMenuSolarConfig(ctx);
        }
    }

    /**
     * In-game account switch on the title screen with a fake, not-expired launcher account (no Microsoft refresh; the
     * user services fall back to offline because the token is fake), then back to the original account.
     */
    private static void accountSwitch(ClientGameTestContext ctx) {
        var original = ctx.computeOnClient(mc -> new dev.rclient.solar.account.MsaRefresher.Session(
                mc.getUser().getProfileId(), mc.getUser().getName(), mc.getUser().getAccessToken(), java.time.Instant.now().plusSeconds(3600)));
        var fake = new dev.rclient.solar.account.LauncherAccounts.Account(
                java.util.UUID.fromString("5017a400-0000-4000-8000-0000000c0de5"), "SwitchTest", "fake-token", "fake-refresh",
                java.time.Instant.now().plusSeconds(3600), "microsoft", false);
        // a cancelled switch (player pressed Back) never changes the account
        var cancelled = ctx.computeOnClient(mc -> dev.rclient.solar.account.AccountSwitcher.switchTo(fake, () -> true));
        ctx.waitFor(mc -> cancelled.isDone(), 20 * 30);
        String afterCancel = ctx.computeOnClient(mc -> mc.getUser().getName());
        RClient.LOG.info("[gametest] cancelled switch: failed={} name '{}'", cancelled.isCompletedExceptionally(), afterCancel);
        if (!cancelled.isCompletedExceptionally() || !afterCancel.equals(original.username()))
            throw new AssertionError("cancelled switch changed the account to " + afterCancel);
        // checked on the client thread the moment the switch completes: the title screen must not wait on the
        // profile (render-thread join), and the old account's permissions (userPropertiesFuture) must be replaced
        var oldProperties = ctx.computeOnClient(mc -> ((dev.rclient.mixin.MinecraftAccountAccessor) mc).rclient$getUserPropertiesFuture());
        var done = ctx.computeOnClient(mc -> dev.rclient.solar.account.AccountSwitcher.switchTo(fake)
                .thenApply(v -> {
                    var acc = (dev.rclient.mixin.MinecraftAccountAccessor) mc;
                    return acc.rclient$getProfileFuture().isDone() + "/" + (acc.rclient$getUserPropertiesFuture() != oldProperties)
                            + "/" + acc.rclient$getUserPropertiesFuture().isDone();
                }));
        ctx.waitFor(mc -> done.isDone(), 20 * 30);
        String state = done.isCompletedExceptionally() ? "failed" : done.join();
        RClient.LOG.info("[gametest] account switch profileDone/propertiesReplaced/propertiesDone = {}", state);
        if (!"true/true/true".equals(state)) throw new AssertionError("account switch left stale or pending state: " + state);
        String name = ctx.computeOnClient(mc -> mc.getUser().getName());
        RClient.LOG.info("[gametest] account switch: done={} failed={} name now '{}'", done.isDone(), done.isCompletedExceptionally(), name);
        if (!"SwitchTest".equals(name)) throw new AssertionError("account switch failed, name is " + name);
        ctx.waitTicks(20);
        ctx.takeScreenshot("account-switched");
        ctx.runOnClient(mc -> dev.rclient.solar.account.AccountSwitcher.applyForTest(original));
        ctx.waitTicks(5);
    }

    private static final String DAILY_FIXTURE = """
            {"day":"2026-11-28","resetAt":"RESET","playMinutes":42,"coins":1340,
             "login":{"streak":2,"claimedToday":false,"claimable":true,"needMinutes":0,"reward":20,
                      "rewards":[10,15,20,25,30,35,50]},
             "quests":[
               {"id":"play_30","name":"Play 30 minutes","description":"","goal":30,"coins":25,"progress":30,"done":true},
               {"id":"play_90","name":"Play 90 minutes","description":"","goal":90,"coins":40,"progress":42,"done":false},
               {"id":"partner","name":"Join a partner server","description":"","goal":1,"coins":25,"progress":0,"done":false}]}""";

    /** News and Accounts opened from the Solar title screen (accounts come from the fake launcher dir). */
    private static void menuScreens(ClientGameTestContext ctx) {
        ctx.setScreen(() -> new dev.rclient.gui.solar.NewsScreen(new dev.rclient.gui.solar.SolarTitleScreen()));
        ctx.waitFor(mc -> mc.screen instanceof dev.rclient.gui.solar.NewsScreen n && n.settled(), 20 * 20);
        ctx.waitTicks(10);
        ctx.takeScreenshot("news");
        ctx.setScreen(() -> dev.rclient.gui.solar.SolarScreens.wardrobe(new dev.rclient.gui.solar.SolarTitleScreen()));
        ctx.waitFor(mc -> mc.screen instanceof dev.rclient.gui.solar.SolarSettingsScreen w && w.wardrobeSettled(), 20 * 20);
        ctx.waitTicks(10);
        ctx.takeScreenshot("wardrobe-title");
        // Rewards with a fixed reply (no network): day 3 claimable, one quest done
        System.setProperty("rclient.testDaily", DAILY_FIXTURE.replace("RESET",
                java.time.LocalDate.now(java.time.ZoneOffset.UTC).plusDays(1) + "T00:00:00.000Z"));
        ctx.setScreen(() -> new dev.rclient.gui.solar.RewardsScreen(new dev.rclient.gui.solar.SolarTitleScreen()));
        ctx.waitFor(mc -> mc.screen instanceof dev.rclient.gui.solar.RewardsScreen r && r.settled(), 20 * 20);
        ctx.waitTicks(10);
        ctx.takeScreenshot("rewards");
        ctx.setScreen(() -> new dev.rclient.gui.solar.AccountsScreen(new dev.rclient.gui.solar.SolarTitleScreen()));
        ctx.waitTicks(20);
        ctx.takeScreenshot("accounts");
        ctx.setScreen(() -> new dev.rclient.gui.solar.ChangelogScreen(new dev.rclient.gui.solar.SolarTitleScreen()));
        ctx.waitTicks(10);
        dev.rclient.RClient.LOG.info("[gametest] changelog releases: {}", dev.rclient.solar.Changelog.bundled().size());
        ctx.takeScreenshot("changelog");
        // social screens without a server: they show their empty / signed-out states
        ctx.setScreen(() -> dev.rclient.gui.solar.ClubsScreens.clubs(new dev.rclient.gui.solar.SolarTitleScreen()));
        ctx.waitTicks(40);
        ctx.takeScreenshot("clubs");
        ctx.setScreen(() -> dev.rclient.gui.solar.ChatScreens.chat(new dev.rclient.gui.solar.SolarTitleScreen()));
        ctx.waitTicks(40);
        ctx.takeScreenshot("chat");
        ctx.setScreen(() -> dev.rclient.gui.solar.SocialScreens.leaderboard(new dev.rclient.gui.solar.SolarTitleScreen()));
        ctx.waitTicks(40);
        ctx.takeScreenshot("leaderboard");
        ctx.setScreen(() -> dev.rclient.gui.solar.ScreenshotScreens.screenshots(new dev.rclient.gui.solar.SolarTitleScreen()));
        ctx.waitTicks(40);
        ctx.takeScreenshot("screenshots-gallery");
        ctx.setScreen(() -> dev.rclient.gui.solar.WaypointsScreen.waypoints(new dev.rclient.gui.solar.SolarTitleScreen()));
        ctx.waitTicks(20);
        ctx.takeScreenshot("waypoints");
        friendsScreens(ctx);
        ctx.setScreen(dev.rclient.gui.solar.SolarTitleScreen::new);
        ctx.waitTicks(10);
    }

    /** The Friends screen with a canned state (no network): each tab, opened through the title screen's button. */
    private static void friendsScreens(ClientGameTestContext ctx) {
        String body = """
                {"me":{"uuid":"me","name":"Player","hideServer":false},
                 "friends":[
                   {"uuid":"a","name":"Alex","online":true,"where":"multiplayer","server":"mc.hypixel.net"},
                   {"uuid":"b","name":"Bo","online":true,"where":"singleplayer"},
                   {"uuid":"c","name":"Cy","online":true,"where":"private"},
                   {"uuid":"d","name":"Di","online":false,"where":"offline","lastSeen":"2026-11-27T10:00:00Z"}],
                 "incoming":[{"uuid":"e","name":"Ed","at":"2026-11-28T10:00:00Z"}],
                 "outgoing":[{"uuid":"f","name":"Flo","at":"2026-11-28T10:00:00Z"}],
                 "party":{"id":1,"leader":"a","server":"mc.hypixel.net","serverAt":"2026-11-28T10:00:00Z",
                   "members":[{"uuid":"a","name":"Alex","online":true},{"uuid":"me","name":"Player","online":true}],
                   "invited":[{"uuid":"b","name":"Bo","at":"2026-11-28T10:00:00Z"}]},
                 "invites":[{"party":9,"from":"c","fromName":"Cy","at":"2026-11-28T10:00:00Z"}]}""";
        ctx.runOnClient(mc -> dev.rclient.solar.Friends.testState(dev.rclient.solar.FriendsJson.parse(body)));
        ctx.setScreen(dev.rclient.gui.solar.SolarTitleScreen::new);
        ctx.waitTicks(10);
        ctx.takeScreenshot("title-friends-button");
        // click the title screen's Friends button like a player (window pixels = GUI pixels * GUI scale)
        double[] at = ctx.computeOnClient(mc -> {
            for (var child : mc.screen.children()) {
                if (child instanceof net.minecraft.client.gui.components.AbstractWidget wd && wd.getMessage().getString().equals("Friends")) {
                    double scale = mc.getWindow().getGuiScale();
                    return new double[] {(wd.getX() + wd.getWidth() / 2.0) * scale, (wd.getY() + wd.getHeight() / 2.0) * scale};
                }
            }
            throw new AssertionError("no Friends button on the title screen");
        });
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(0);
        ctx.waitFor(mc -> mc.screen instanceof dev.rclient.gui.solar.FriendsScreen, 40);
        ctx.waitTicks(10);
        ctx.takeScreenshot("friends");
        ctx.setScreen(() -> new dev.rclient.gui.solar.FriendsScreen(new dev.rclient.gui.solar.SolarTitleScreen(),
                dev.rclient.gui.solar.FriendsScreen.TAB_REQUESTS));
        ctx.waitTicks(10);
        ctx.takeScreenshot("friends-requests");
        ctx.setScreen(() -> new dev.rclient.gui.solar.FriendsScreen(new dev.rclient.gui.solar.SolarTitleScreen(),
                dev.rclient.gui.solar.FriendsScreen.TAB_PARTY));
        ctx.waitTicks(10);
        ctx.takeScreenshot("friends-party");
        ctx.runOnClient(mc -> dev.rclient.solar.Friends.toast(mc, "Friend request", "Ed wants to be friends"));
        ctx.waitTicks(20);
        ctx.takeScreenshot("friends-toast");
    }

    /** Pause menu Wardrobe/News buttons and the Wardrobe with the live 3D preview. */
    private static void inWorldMenus(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        ctx.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
        ctx.waitTicks(20);
        ctx.takeScreenshot("pause-buttons");
        ctx.setScreen(() -> dev.rclient.gui.solar.SolarScreens.wardrobe(null));
        ctx.waitFor(mc -> mc.screen instanceof dev.rclient.gui.solar.SolarSettingsScreen w && w.wardrobeSettled(), 20 * 20);
        ctx.waitTicks(10);
        ctx.takeScreenshot("wardrobe-world");
        ctx.setScreen(() -> null);
        ctx.waitTicks(5);
        // quest toast as the daily watcher shows it
        ctx.runOnClient(mc -> dev.rclient.compat.Toasts.show("Quest complete!", "Play 30 minutes  +25 coins"));
        ctx.waitTicks(30);
        ctx.takeScreenshot("rewards-toast");
    }

    /** Cosmetics Store 3D models on your own player (dev overrides -Drclient.testHat/testAura/testBoots). */
    private static void cosmetics(ClientGameTestContext ctx) {
        String[][] sets = {
                {"halo_sun", "aura_sparks", "boots_cloud"},
                {"halo_frost", "aura_enchant", "boots_flame"},
                {"crown_flame", "aura_cherry", "boots_snow"},
                {"crown_star", "", ""},
                {"cat_ears", "aura_orbit", "boots_winged"},
                {"horns_devil", "aura_hearts", "boots_slime"},
                {"wizard_hat", "", ""},
                {"cu_crown", "cu_aura", "cu_boots"},
                {"headphones", "aura_bubbles", "boots_rocket"},
                {"bunny_ears", "aura_fireflies", "boots_skates"},
                {"top_hat", "aura_snow", "boots_lava"},
                {"propeller_cap", "aura_notes", "boots_ninja"},
                {"viking_helmet", "aura_butterflies", "boots_crystal"},
                {"flower_crown", "aura_galaxy", "boots_bunny"},
        };
        for (String[] set : sets) {
            System.setProperty("rclient.testHat", set[0]);
            System.setProperty("rclient.testAura", set[1]);
            System.setProperty("rclient.testBoots", set[2]);
            ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
            ctx.waitTicks(15);
            ctx.takeScreenshot("cosmetic-" + set[0] + "-front");
            ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
            ctx.waitTicks(15);
            ctx.takeScreenshot("cosmetic-" + set[0] + "-back");
        }
        // first person: your own hat/aura must not be in view
        ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        ctx.waitTicks(10);
        ctx.takeScreenshot("cosmetic-first-person");
        System.clearProperty("rclient.testHat");
        System.clearProperty("rclient.testAura");
        System.clearProperty("rclient.testBoots");
        // capes added in 1.0.20, through the wardrobe preview of your own cape
        ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        for (String cape : new String[]{"thunder", "forest", "royal", "checker", "honey", "anim_aurora", "anim_galaxy", "anim_waves"}) {
            ctx.runOnClient(mc -> dev.rclient.cosmetic.CapeManager.preview("cape", cape));
            ctx.waitTicks(8);
            ctx.takeScreenshot("cape-" + cape);
        }
        ctx.runOnClient(mc -> dev.rclient.cosmetic.CapeManager.clearPreview());
        newCosmetics(ctx);
        emotes(ctx);
    }

    /** Every emote in the mod plays on your own player in third person; walking stops it and restores the camera. */
    private static void emotes(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        java.util.List<String> ids = new java.util.ArrayList<>();
        try {
            com.google.gson.JsonArray all = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(
                    java.nio.file.Path.of(System.getProperty("rclient.catalog")))).getAsJsonArray();
            for (var e : all) {
                var o = e.getAsJsonObject();
                if ("emote".equals(o.get("slot").getAsString()) && dev.rclient.emote.Emotes.def(o.get("id").getAsString()) != null)
                    ids.add(o.get("id").getAsString());
            }
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        if (ids.isEmpty()) throw new AssertionError("no emotes found");
        // the emote wheel: 10 emotes (two pages), pointer on the right-hand slice
        java.util.List<dev.rclient.solar.Json.StoreItem> wheel = new java.util.ArrayList<>();
        for (String id : ids.subList(0, Math.min(10, ids.size()))) {
            String name = Character.toUpperCase(id.charAt(6)) + id.substring(7).replace('_', ' ');
            wheel.add(new dev.rclient.solar.Json.StoreItem(id, "emote", name, 0, "", true));
        }
        ctx.setScreen(() -> new dev.rclient.emote.EmoteWheelScreen(wheel));
        ctx.waitTicks(10);
        ctx.getInput().setCursorPos(854 / 2 + 150, 480 / 2);
        ctx.waitTicks(5);
        ctx.takeScreenshot("emote-wheel");
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> {
            if (mc.screen != null) throw new AssertionError("the emote wheel did not close after picking an emote");
            if (!dev.rclient.emote.Emotes.PLAYER.isPlaying(mc.player.getUUID(), System.currentTimeMillis()))
                throw new AssertionError("picking a slice in the emote wheel did not play the emote");
            dev.rclient.emote.Emotes.PLAYER.cancel(mc.player.getUUID());
        });
        ctx.waitTicks(2);
        for (String id : ids) {
            ctx.runOnClient(mc -> dev.rclient.emote.Emotes.play(id));
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> {
                if (mc.options.getCameraType() != net.minecraft.client.CameraType.THIRD_PERSON_BACK)
                    throw new AssertionError("emote did not switch to third person");
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            });
            ctx.waitTicks(1);
            ctx.takeScreenshot("emote-" + id);
            ctx.runOnClient(mc -> dev.rclient.emote.Emotes.PLAYER.cancel(mc.player.getUUID()));
            ctx.waitTicks(1);
        }
        // walking cancels and restores first person
        ctx.runOnClient(mc -> dev.rclient.emote.Emotes.play(ids.get(0)));
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> mc.options.keyUp.setDown(true));
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> {
            mc.options.keyUp.setDown(false);
            if (mc.options.getCameraType() != net.minecraft.client.CameraType.FIRST_PERSON)
                throw new AssertionError("camera not restored after walking: " + mc.options.getCameraType());
            if (dev.rclient.emote.Emotes.PLAYER.isPlaying(mc.player.getUUID(), System.currentTimeMillis()))
                throw new AssertionError("emote still playing after walking");
        });
    }

    /**
     * 1.0.22 JSON cosmetics: every hat, aura, boots, back, face and pet item of Rclient/cosmetics/catalog.json
     * (-Drclient.catalog, set by build.gradle.kts) that has a model, front and back. A cape is equipped too:
     * back items must hide it.
     */
    private static void newCosmetics(ClientGameTestContext ctx) {
        java.util.List<String[]> items = new java.util.ArrayList<>();
        String path = System.getProperty("rclient.catalog");
        try {
            com.google.gson.JsonArray all = com.google.gson.JsonParser.parseString(
                    java.nio.file.Files.readString(java.nio.file.Path.of(path))).getAsJsonArray();
            for (var e : all) {
                var o = e.getAsJsonObject();
                String id = o.get("id").getAsString(), slot = o.get("slot").getAsString();
                if (!java.util.Set.of("hat", "aura", "boots", "back", "face", "pet").contains(slot)) continue;
                if (!dev.rclient.cosmetic.data.DataModels.has(id)) throw new AssertionError("model did not load: " + id);
                items.add(new String[]{slot, id});
            }
        } catch (Exception e) {
            throw new AssertionError("catalog not readable: " + path, e);
        }
        if (items.isEmpty()) throw new AssertionError("no JSON cosmetics found");
        // 1.0.22 capes
        ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        try {
            for (var e : com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(java.nio.file.Path.of(path))).getAsJsonArray()) {
                var o = e.getAsJsonObject();
                if (!"cape".equals(o.get("slot").getAsString())) continue;
                String cape = o.get("id").getAsString();
                ctx.runOnClient(mc -> dev.rclient.cosmetic.CapeManager.preview("cape", cape));
                ctx.waitTicks(6);
                ctx.takeScreenshot("newcape-" + cape);
            }
        } catch (java.io.IOException ex) {
            throw new AssertionError(ex);
        }
        // special capes (HD, 16 frames): two frames each, to see the animation and the HD texture
        for (String cape : new String[]{"cape_beta", "cape_admin", "cape_owner", "cape_myval"}) {
            ctx.runOnClient(mc -> dev.rclient.cosmetic.CapeManager.preview("cape", cape));
            ctx.waitTicks(6);
            ctx.takeScreenshot("special-" + cape + "-a");
            ctx.waitTicks(17); // about 850 ms later: another frame
            ctx.takeScreenshot("special-" + cape + "-b");
        }
        ctx.runOnClient(mc -> dev.rclient.cosmetic.CapeManager.preview("cape", "royal"));
        for (String[] it : items) {
            String prop = "rclient.test" + Character.toUpperCase(it[0].charAt(0)) + it[0].substring(1);
            System.setProperty(prop, it[1]);
            ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
            ctx.waitTicks(12);
            ctx.takeScreenshot("new-" + it[1] + "-front");
            ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
            ctx.waitTicks(12);
            ctx.takeScreenshot("new-" + it[1] + "-back");
            System.clearProperty(prop);
        }
        ctx.runOnClient(mc -> dev.rclient.cosmetic.CapeManager.clearPreview());
    }

    /**
     * Solar badge: a client-side fake player ("SolarFriend", marked Solar via -Drclient.testSolar) in front of the camera
     * shows it on the name tag; a list-slot objective makes the tab list draw in singleplayer, where your own entry
     * (you always use Solar Client) shows it.
     */
    private static void badge(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        java.util.UUID friend = java.util.UUID.fromString("5017a400-0000-4000-8000-00000000beef");
        System.setProperty("rclient.testSolar", friend.toString());
        ctx.runOnClient(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            var rp = new net.minecraft.client.player.RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(friend, "SolarFriend"));
            var look = mc.player.getLookAngle();
            rp.setId(-4242);
            rp.setPos(mc.player.getX() + look.x * 4, mc.player.getY(), mc.player.getZ() + look.z * 4);
            rp.setYRot(mc.player.getYRot() + 180);
            rp.yHeadRot = rp.getYRot();
            rp.yBodyRot = rp.getYRot();
            mc.level.addEntity(rp);
            RClient.LOG.info("[gametest] friend display name: '{}'", rp.getDisplayName().getString());
        });
        ctx.waitTicks(20);
        ctx.takeScreenshot("badge-nametag");

        sp.getServer().runCommand("scoreboard objectives add rclienttest dummy");
        sp.getServer().runCommand("scoreboard objectives setdisplay list rclienttest");
        ctx.waitTicks(10);
        // tags from admins, in small coloured capitals after the name (dev override for your own player)
        System.setProperty("rclient.testTags", "Owner:#FFB400,Beta Tester:#3AC8FF,\u010Ce\u0161tina");
        ctx.getInput().holdKey(InputConstants.KEY_TAB);
        ctx.waitTicks(10);
        String tabName = ctx.computeOnClient(mc ->
                mc.gui.getTabList().getNameForDisplay(mc.getConnection().getPlayerInfo(mc.player.getUUID())).getString());
        RClient.LOG.info("[gametest] own tab list name: '{}'", tabName);
        ctx.takeScreenshot("badge-tablist");
        ctx.getInput().releaseKey(InputConstants.KEY_TAB);
        System.clearProperty("rclient.testTags");
        sp.getServer().runCommand("scoreboard objectives remove rclienttest");
        ctx.runOnClient(mc -> mc.level.removeEntity(-4242, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED));
        System.clearProperty("rclient.testSolar");
        ctx.waitTicks(5);
    }

    private static void clickInMenu(ClientGameTestContext ctx, double x, double y, String shot) {
        open(ctx, null, null);
        ctx.getInput().setCursorPos(x, y);
        ctx.waitTicks(5);
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(60);
        RClient.LOG.info("[gametest] after click at {},{}: {}", x, y,
                ctx.computeOnClient(mc -> mc.screen == null ? "none" : mc.screen.getClass().getName()));
        ctx.takeScreenshot(shot);
        ctx.setScreen(() -> null);
        ctx.waitTicks(10);
    }

    private static void open(ClientGameTestContext ctx, String target, String shot) {
        ctx.runOnClient(mc -> {
            try {
                Class<?> ui = Class.forName(UI);
                if (target == null) {
                    ui.getMethod("open").invoke(null);
                } else if (target.equals("hudeditor")) {
                    Object route = Class.forName("org.polyfrost.oneconfig.internal.ui.shell.HudEditorRoute").getField("INSTANCE").get(null);
                    ui.getMethod("open", Object.class).invoke(null, route);
                } else if (target.startsWith("modconfig:")) {
                    Class<?> dest = Class.forName("org.polyfrost.oneconfig.api.ui.v1.page.OneConfigDestination");
                    Class<?> tgt = Class.forName("org.polyfrost.oneconfig.api.ui.v1.page.ModConfigTarget");
                    Object t = tgt.getConstructor(String.class, String.class).newInstance(target.substring(10), null);
                    Object d = Class.forName("org.polyfrost.oneconfig.api.ui.v1.page.OneConfigDestination$ModConfig").getConstructor(tgt).newInstance(t);
                    ui.getMethod("open", dest).invoke(null, d);
                } else {
                    ui.getMethod("open", String.class).invoke(null, target);
                }
            } catch (Throwable t) {
                RClient.LOG.warn("[gametest] could not open {}: {}", target, t.toString());
            }
        });
        ctx.waitTicks(80);
        if (shot == null) return;
        ctx.takeScreenshot(shot);
        ctx.setScreen(() -> null);
        ctx.waitTicks(10);
    }

    private static List<String> pageIds() {
        List<String> ids = new ArrayList<>();
        try {
            Class<?> pages = Class.forName("org.polyfrost.oneconfig.api.ui.v1.page.OneConfigPages");
            for (Object p : (List<?>) pages.getMethod("all").invoke(null)) {
                try { ids.add(String.valueOf(p.getClass().getMethod("getId").invoke(p))); }
                catch (Throwable t) { ids.add(p.toString()); }
            }
        } catch (Throwable t) {
            ids.add("? " + t);
        }
        return ids;
    }

    /** Mod Menu (the pause menu's Mods button), searched for SolarConfig: it must show the Solar Client icon. */
    private static void modMenuSolarConfig(ClientGameTestContext ctx) {
        ctx.setScreen(() -> {
            try {
                return (net.minecraft.client.gui.screens.Screen) Class.forName("com.terraformersmc.modmenu.gui.ModsScreen")
                        .getConstructor(net.minecraft.client.gui.screens.Screen.class).newInstance((Object) null);
            } catch (ReflectiveOperationException e) {
                RClient.LOG.info("[gametest] Mod Menu not installed: {}", e.toString());
                return null;
            }
        });
        ctx.waitTicks(20);
        ctx.getInput().typeChars("SolarConfig");
        ctx.waitTicks(40);
        ctx.takeScreenshot("modmenu-solarconfig");
        ctx.setScreen(() -> null);
        ctx.waitTicks(10);
    }

}
