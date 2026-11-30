package dev.rclient.gui.solar;

import net.minecraft.client.gui.screens.Screen;

/** Factory for the Solar Clubs screens (wired to the title screen icon bar and the pause menu by the lead). */
public final class ClubsScreens {
    private ClubsScreens() {}

    public static Screen clubs(Screen parent) {
        return new ClubsScreen(parent);
    }

    /** Opens straight on the "Top clubs" leaderboard. */
    public static Screen topClubs(Screen parent) {
        return new ClubsScreen(parent, ClubsScreen.TAB_TOP);
    }
}
