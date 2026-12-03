package dev.rclient.gui.solar;

import net.minecraft.client.gui.screens.Screen;

/** Factory for the Solar Chat screen (title screen icon bar, pause menu, Friends screen). */
public final class ChatScreens {
    private ChatScreens() {}

    public static Screen chat(Screen parent) {
        return new ChatScreen(parent);
    }

    /** Opens the direct messages with this friend. */
    public static Screen dm(Screen parent, String friendUuid, String friendName) {
        return new ChatScreen(parent, friendUuid, friendName);
    }
}
