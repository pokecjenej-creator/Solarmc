package dev.rclient.mixin;

import dev.rclient.compat.ChatAccess;
import dev.rclient.compat.Gfx;
import dev.rclient.gui.Motion;
import dev.rclient.mods.SolarMods;
import dev.rclient.mods.impl.ChatCopy;
import dev.rclient.mods.impl.ChatTweaks;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Solar's Chat mod on the vanilla chat: timestamps and "(x3)" on repeated messages as each message is added, and what
 * click-to-copy needs (see {@link ChatAccess}). Only what is shown on your screen changes.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin implements ChatAccess {
    //? if >=26.1 {
    /*@Unique private static final String ADD = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V";
    *///?} else {
    @Unique private static final String ADD = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V";
    //?}

    @Shadow @Final private List<GuiMessage> allMessages;
    @Shadow @Final private List<GuiMessage.Line> trimmedMessages;
    @Shadow private int chatScrollbarPos;

    @Shadow protected abstract void refreshTrimmedMessages();

    @Shadow public abstract int getLinesPerPage();

    /** The message Solar added last (stacking replaces it only while it is still the newest). */
    @Unique private GuiMessage rclient$last;
    @Unique private String rclient$pendingRaw;
    /** Each message's text as it arrived, for click-to-copy. */
    @Unique private final Map<GuiMessage, String> rclient$raw = new WeakHashMap<>();

    @Inject(method = "<init>", at = @At("TAIL"))
    private void rclient$register(CallbackInfo ci) {
        ChatCopy.chat = this;
    }

    @ModifyVariable(method = ADD, at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Component rclient$decorate(Component message) {
        try {
            ChatTweaks c = SolarMods.CHAT;
            String raw = message.getString();
            rclient$pendingRaw = raw;
            int count = 1;
            if (c.stacking()) {
                count = c.stacker.add(raw);
                if (count > 1) {
                    if (!allMessages.isEmpty() && allMessages.get(0) == rclient$last) {
                        allMessages.remove(0);
                        refreshTrimmedMessages();
                    } else { // the repeated line is gone (chat cleared, message deleted): start a new stack
                        c.stacker.reset();
                        count = c.stacker.add(raw);
                    }
                }
            } else {
                c.stacker.reset();
            }
            return c.decorate(message, count);
        } catch (RuntimeException e) {
            return message;
        }
    }

    @Inject(method = ADD, at = @At("TAIL"))
    private void rclient$remember(CallbackInfo ci) {
        rclient$addedAt = System.currentTimeMillis();
        rclient$last = allMessages.isEmpty() ? null : allMessages.get(0);
        if (rclient$last != null && rclient$pendingRaw != null) rclient$raw.put(rclient$last, rclient$pendingRaw);
        rclient$pendingRaw = null;
    }

    /** When the newest line arrived, for the smooth chat (switch "Smooth chat"). */
    @Unique private long rclient$addedAt;
    @Unique private boolean rclient$shifted;

    //? if >=26.1 {
    /*@Inject(method = "render", at = @At("HEAD"))
    private void rclient$riseStart(GuiGraphics ctx, net.minecraft.client.gui.Font font, int tick, int mx, int my,
            ChatComponent.DisplayMode mode, boolean b, CallbackInfo ci) {
        rclient$rise(ctx);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void rclient$riseEnd(GuiGraphics ctx, net.minecraft.client.gui.Font font, int tick, int mx, int my,
            ChatComponent.DisplayMode mode, boolean b, CallbackInfo ci) {
        rclient$settle(ctx);
    }
    *///?} elif >=1.21.11 {
    /*@Inject(method = "render", at = @At("HEAD"))
    private void rclient$riseStart(GuiGraphics ctx, net.minecraft.client.gui.Font font, int tick, int mx, int my,
            boolean focused, boolean b, CallbackInfo ci) {
        rclient$rise(ctx);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void rclient$riseEnd(GuiGraphics ctx, net.minecraft.client.gui.Font font, int tick, int mx, int my,
            boolean focused, boolean b, CallbackInfo ci) {
        rclient$settle(ctx);
    }
    *///?} else {
    @Inject(method = "render", at = @At("HEAD"))
    private void rclient$riseStart(GuiGraphics ctx, int tick, int mx, int my, boolean focused, CallbackInfo ci) {
        rclient$rise(ctx);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void rclient$riseEnd(GuiGraphics ctx, int tick, int mx, int my, boolean focused, CallbackInfo ci) {
        rclient$settle(ctx);
    }
    //?}

    /** A new line rises in from one line below instead of the whole chat jumping up. */
    @Unique
    private void rclient$rise(GuiGraphics ctx) {
        rclient$shifted = false;
        if (!SolarMods.GLOBAL.smoothChat.get()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen) return; // typing: keep it still
        float lineH = 9f * mc.options.chatScale().get().floatValue();
        float dy = Motion.chatOffset(System.currentTimeMillis() - rclient$addedAt, lineH);
        if (dy <= 0f) return;
        Gfx.push(ctx);
        Gfx.translate(ctx, 0, dy);
        rclient$shifted = true;
    }

    @Unique
    private void rclient$settle(GuiGraphics ctx) {
        if (!rclient$shifted) return;
        rclient$shifted = false;
        Gfx.pop(ctx);
    }

    @Override public int rclient$scroll() { return chatScrollbarPos; }

    @Override public int rclient$lineCount() { return trimmedMessages.size(); }

    @Override public int rclient$linesPerPage() { return getLinesPerPage(); }

    @Override
    public boolean rclient$endOfEntry(int line) {
        return line >= 0 && line < trimmedMessages.size() && trimmedMessages.get(line).endOfEntry();
    }

    @Override
    public String rclient$messageText(int message) {
        if (message < 0 || message >= allMessages.size()) return null;
        GuiMessage m = allMessages.get(message);
        String raw = rclient$raw.get(m);
        return raw != null ? raw : m.content().getString();
    }
}
