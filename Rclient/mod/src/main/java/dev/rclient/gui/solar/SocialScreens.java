package dev.rclient.gui.solar;

import dev.rclient.solar.Json;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/** Factory for the leaderboard and gift screens (outfits live in the Wardrobe). */
public final class SocialScreens {
    private SocialScreens() {}

    public static Screen leaderboard(Screen parent) {
        return new LeaderboardScreen(parent);
    }

    /** Gift a store item to a friend; onSent runs after a gift went through (e.g. to refresh your coins). */
    public static Screen gift(Screen parent, List<Json.StoreItem> items, long coins, String preselect, Runnable onSent) {
        return new GiftScreen(parent, items, coins, preselect, onSent);
    }
}
