package dev.rclient.mods.impl;

import dev.rclient.compat.ChatAccess;
import dev.rclient.compat.Toasts;
import dev.rclient.mods.ChatLines;
import dev.rclient.mods.SolarMods;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.world.entity.player.ChatVisiblity;

/** Click a chat message (in the open chat) to copy its text, for Solar's Chat mod. */
public final class ChatCopy {
    private ChatCopy() {}

    /** The game's chat, set when it is created (ChatComponentMixin). */
    public static ChatAccess chat;

    /** Copies the message under the mouse to the clipboard; false when there is none (or click-to-copy is off). */
    public static boolean copyAt(double mouseX, double mouseY) {
        Minecraft mc = Minecraft.getInstance();
        ChatAccess a = chat;
        if (a == null || !SolarMods.CHAT.copying()) return false;
        Options o = mc.options;
        if (o.chatVisibility().get() == ChatVisiblity.HIDDEN) return false;
        int line = ChatLines.lineAt(mouseX, mouseY, mc.getWindow().getGuiScaledHeight(), o.chatScale().get(), o.chatWidth().get(),
                o.chatLineSpacing().get(), a.rclient$scroll(), a.rclient$linesPerPage(), a.rclient$lineCount());
        if (line < 0) return false;
        String text = a.rclient$messageText(ChatLines.messageOf(line, a::rclient$endOfEntry));
        if (text == null || text.isBlank()) return false;
        mc.keyboardHandler.setClipboard(text);
        Toasts.show("Message copied", text.length() > 40 ? text.substring(0, 39) + "…" : text);
        return true;
    }
}
