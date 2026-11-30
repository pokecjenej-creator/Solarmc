package dev.rclient.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.CompletableFuture;

/** Lets the in-game account switcher (solar.account.AccountSwitcher) replace the running game's account. */
@Mixin(Minecraft.class)
public interface MinecraftAccountAccessor {
    @Mutable
    @Accessor("user")
    void rclient$setUser(User user);

    @Mutable
    @Accessor("userApiService")
    void rclient$setUserApiService(UserApiService service);

    @Mutable
    @Accessor("profileKeyPairManager")
    void rclient$setProfileKeyPairManager(ProfileKeyPairManager keys);

    @Accessor("reportingContext")
    void rclient$setReportingContext(ReportingContext context);

    @Mutable
    @Accessor("profileFuture")
    void rclient$setProfileFuture(CompletableFuture<?> future);

    @Accessor("profileFuture")
    CompletableFuture<?> rclient$getProfileFuture();

    /** Multiplayer/chat/Realms permissions and bans of the current account. */
    @Mutable
    @Accessor("userPropertiesFuture")
    void rclient$setUserPropertiesFuture(CompletableFuture<?> future);

    @Accessor("userPropertiesFuture")
    CompletableFuture<?> rclient$getUserPropertiesFuture();
}
