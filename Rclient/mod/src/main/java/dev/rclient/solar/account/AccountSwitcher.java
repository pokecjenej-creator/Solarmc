package dev.rclient.solar.account;

import com.mojang.authlib.minecraft.UserApiService;
import dev.rclient.RClient;
import dev.rclient.cosmetic.CapeManager;
import dev.rclient.mixin.MinecraftAccountAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Switches the running game to another launcher account (title screen only). The login is renewed only if it has
 * expired; every new object is built before anything is assigned, so a failure leaves the current account untouched.
 * The friends/social list is not rebuilt (it only affects the social interactions screen until the next restart).
 */
public final class AccountSwitcher {
    private AccountSwitcher() {}

    private static final MsaRefresher REFRESHER = new MsaRefresher();

    /** Prepared account; built off the client thread, applied on it. */
    private record Prepared(User user, UserApiService api, ProfileKeyPairManager keys, ReportingContext reporting,
                            Object profile, UserApiService.UserProperties properties) {}

    public static UUID current() {
        return Minecraft.getInstance().getUser().getProfileId();
    }

    /** Completes on the client thread when switched; fails with MsaRefresher.AuthException (message for the player). */
    public static CompletableFuture<Void> switchTo(LauncherAccounts.Account account) {
        return switchTo(account, () -> false);
    }

    /**
     * Like {@link #switchTo(LauncherAccounts.Account)}, but nothing is applied once cancelled returns true (the player
     * left the Accounts screen); the future then fails with CancellationException.
     */
    public static CompletableFuture<Void> switchTo(LauncherAccounts.Account account, java.util.function.BooleanSupplier cancelled) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) return CompletableFuture.failedFuture(new MsaRefresher.AuthException("Leave the world first"));

        // Offline accounts don't need Microsoft auth - create directly
        if (!"microsoft".equals(account.kind())) {
            return CompletableFuture.supplyAsync(() -> prepareOffline(account))
                    .thenCompose(p -> {
                        CompletableFuture<Void> done = new CompletableFuture<>();
                        mc.execute(() -> {
                            if (cancelled.getAsBoolean()) {
                                done.completeExceptionally(new java.util.concurrent.CancellationException("switch cancelled"));
                                return;
                            }
                            try {
                                apply(p);
                                done.complete(null);
                            } catch (Throwable t) {
                                done.completeExceptionally(t);
                            }
                        });
                        return done;
                    });
        }

        return CompletableFuture.supplyAsync(() -> prepare(REFRESHER.sessionFor(account, Instant.now())))
                .thenCompose(p -> {
                    CompletableFuture<Void> done = new CompletableFuture<>();
                    mc.execute(() -> {
                        if (cancelled.getAsBoolean()) {
                            done.completeExceptionally(new java.util.concurrent.CancellationException("switch cancelled"));
                            return;
                        }
                        try {
                            apply(p);
                            done.complete(null);
                        } catch (Throwable t) {
                            done.completeExceptionally(t);
                        }
                    });
                    return done;
                });
    }

    /** Builds the new account's User and services (may use the network: off the client thread). */
    static Prepared prepare(MsaRefresher.Session s) {
        Minecraft mc = Minecraft.getInstance();
        //? if >=1.21.9 {
        /*User user = new User(s.username(), s.id(), s.accessToken(), Optional.empty(), Optional.empty());
        *///?} else {
        User user = new User(s.username(), s.id(), s.accessToken(), Optional.empty(), Optional.empty(), User.Type.MSA);
        //?}
        UserApiService api;
        try {
            //? if >=26.3 {
            /*api = com.mojang.authlib.services.MinecraftServicesDiscoveryService.create(mc.getProxy()).createUserApiService(s.accessToken());
            *///?} else {
            api = new com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService(mc.getProxy()).createUserApiService(s.accessToken());
            //?}
        } catch (Exception e) {
            // same fallback as vanilla when the services can't be reached: no chat signing / reporting
            RClient.LOG.warn("Solar account switch: user services unavailable ({}), continuing offline", e.getClass().getSimpleName());
            api = UserApiService.OFFLINE;
        }
        ProfileKeyPairManager keys = ProfileKeyPairManager.create(api, user, mc.gameDirectory.toPath());
        ReportingContext reporting = ReportingContext.create(ReportEnvironment.local(), api);
        return new Prepared(user, api, keys, reporting, fetchProfile(s.id()), fetchProperties(api));
    }

    /** Builds an offline User for an offline launcher account (no network). */
    static Prepared prepareOffline(LauncherAccounts.Account account) {
        Minecraft mc = Minecraft.getInstance();
        // Offline accounts use the vanilla offline UUID algorithm: MD5("OfflinePlayer:" + username)
        UUID offlineId = UUID.nameUUIDFromBytes(("OfflinePlayer:" + account.username()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        //? if >=1.21.9 {
        /*User user = new User(account.username(), offlineId, "", Optional.empty(), Optional.empty());
        *///?} else {
        User user = new User(account.username(), offlineId, "", Optional.empty(), Optional.empty(), User.Type.LEGACY);
        //?}
        UserApiService api = UserApiService.OFFLINE;
        ProfileKeyPairManager keys = ProfileKeyPairManager.create(api, user, mc.gameDirectory.toPath());
        ReportingContext reporting = ReportingContext.create(ReportEnvironment.local(), api);
        return new Prepared(user, api, keys, reporting, null, UserApiService.OFFLINE_PROPERTIES);
    }

    /** The account's skin/profile, fetched here so the title screen never waits for it (null if unavailable). */
    private static Object fetchProfile(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        try {
            //? if >=1.21.9 {
            /*return mc.services().sessionService().fetchProfile(id, true);
            *///?} else {
            return mc.getMinecraftSessionService().fetchProfile(id, true);
            //?}
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Multiplayer/chat/Realms permissions and bans of the new account; offline defaults like vanilla on failure. */
    private static UserApiService.UserProperties fetchProperties(UserApiService api) {
        try {
            return api.fetchProperties();
        } catch (Exception e) {
            return UserApiService.OFFLINE_PROPERTIES;
        }
    }

    /** Swaps everything in one go on the client thread. */
    static void apply(Prepared p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) throw new MsaRefresher.AuthException("Leave the world first");
        MinecraftAccountAccessor acc = (MinecraftAccountAccessor) mc;
        acc.rclient$setUser(p.user());
        acc.rclient$setUserApiService(p.api());
        acc.rclient$setProfileKeyPairManager(p.keys());
        acc.rclient$setReportingContext(p.reporting());
        acc.rclient$setProfileFuture(CompletableFuture.completedFuture(p.profile()));
        acc.rclient$setUserPropertiesFuture(CompletableFuture.completedFuture(p.properties()));
        CapeManager.clear();
        RClient.LOG.info("Solar account switch: now playing as {}", p.user().getName());
    }

    /** Dev/test only: switch to a session without any network (used by the game test). */
    public static void applyForTest(MsaRefresher.Session s) {
        Minecraft mc = Minecraft.getInstance();
        //? if >=1.21.9 {
        /*User user = new User(s.username(), s.id(), s.accessToken(), Optional.empty(), Optional.empty());
        *///?} else {
        User user = new User(s.username(), s.id(), s.accessToken(), Optional.empty(), Optional.empty(), User.Type.MSA);
        //?}
        apply(new Prepared(user, UserApiService.OFFLINE, ProfileKeyPairManager.create(UserApiService.OFFLINE, user,
                mc.gameDirectory.toPath()), ReportingContext.create(ReportEnvironment.local(), UserApiService.OFFLINE),
                null, UserApiService.OFFLINE_PROPERTIES));
    }
}
