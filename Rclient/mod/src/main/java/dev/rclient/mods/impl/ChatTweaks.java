package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.ChatStack;
import dev.rclient.mods.ChatTime;
import dev.rclient.mods.Setting;
import dev.rclient.mods.SolarMod;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.time.LocalTime;

/**
 * Chat improvements, each with its own switch: timestamps, stacking of repeated messages ("(x3)") and click a message
 * to copy it. Only changes how chat looks on your screen (ChatComponentMixin, ChatScreenMixin); nothing is sent.
 */
public final class ChatTweaks extends SolarMod {
    public final Setting.Bool timestamps = add(new Setting.Bool("timestamps", "Timestamps", false));
    public final Setting.Choice<ChatTime> timeFormat = add(new Setting.Choice<>("timeFormat", "Time format", ChatTime.H24));
    public final Setting.Color timestampColor = add(new Setting.Color("timestampColor", "Timestamp color", 0xFFAAAAAA));
    public final Setting.Bool stack = add(new Setting.Bool("stack", "Stack repeated messages", true));
    public final Setting.Bool clickToCopy = add(new Setting.Bool("clickToCopy", "Click a message to copy it", true));

    /** Repeats of the last message (used by ChatComponentMixin). */
    public final ChatStack stacker = new ChatStack();

    public ChatTweaks() { super("chat", "Chat", Category.MECHANIC, true, true); }

    @Override public String description() { return "Timestamps, stacked repeated messages and click to copy."; }

    @Override public String glyph() { return "CH"; }

    public boolean stacking() { return enabled() && stack.get(); }

    public boolean copying() { return enabled() && clickToCopy.get(); }

    /** The message as shown: with the repeat count and the time in front, as switched on. */
    public Component decorate(Component message, int count) {
        boolean time = enabled() && timestamps.get();
        if (!time && count <= 1) return message;
        MutableComponent out = Component.empty();
        if (time) {
            out.append(Component.literal(timeFormat.get().prefix(LocalTime.now()))
                    .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(timestampColor.get() & 0xFFFFFF))));
        }
        out.append(message);
        if (count > 1) out.append(Component.literal(ChatStack.suffix(count)).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xAAAAAA))));
        return out;
    }
}
