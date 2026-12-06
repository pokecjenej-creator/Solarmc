package dev.rclient.cosmetic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BadgeColorsTest {
    @Test
    void everyRoleHasItsColour() {
        assertEquals(0xB03CE0, BadgeColors.rgb("staff"));
        assertEquals(0xE83CE0, BadgeColors.rgb("creator"));
        assertEquals(0xFF3A1A, BadgeColors.rgb("beta"));
        assertEquals(0x00E5FF, BadgeColors.rgb("plus"));
    }

    @Test
    void noRoleOrAnUnknownOneIsGrey() {
        assertEquals(BadgeColors.GREY, BadgeColors.rgb(null));
        assertEquals(BadgeColors.GREY, BadgeColors.rgb(""));
        assertEquals(BadgeColors.GREY, BadgeColors.rgb("legend"));
        assertEquals(0x9A9A9A, BadgeColors.GREY);
    }

    @Test
    void rolesAreReadInAnyCase() {
        assertEquals(0xB03CE0, BadgeColors.rgb(" STAFF "));
    }
}
