package dev.rclient.gui.solar;

import net.minecraft.client.gui.screens.Screen;

/** Factory for the Solar menu screens (one place for the title screen and the pause menu buttons). */
public final class SolarScreens {
    private SolarScreens() {}

    /** The wardrobe is the Cosmetics tab of Solar Settings. */
    public static Screen wardrobe(Screen parent) {
        return new SolarSettingsScreen(parent, null).showingCosmetics();
    }

    public static Screen news(Screen parent) {
        return new NewsScreen(parent);
    }

    public static Screen accounts(Screen parent) {
        return new AccountsScreen(parent);
    }

    public static Screen rewards(Screen parent) {
        return new RewardsScreen(parent);
    }

    /** The advent calendar (1 December - 6 January, see AdventScreen). */
    public static Screen advent(Screen parent) {
        return new AdventScreen(parent);
    }

    public static Screen friends(Screen parent) {
        return new FriendsScreen(parent);
    }

    public static Screen clips(Screen parent) {
        return new ClipsScreen(parent);
    }

    public static Screen changelog(Screen parent) {
        return new ChangelogScreen(parent);
    }
}
