package dev.rclient.mods.impl;

import dev.rclient.compat.Keys;
import dev.rclient.mods.Category;
import dev.rclient.mods.HudFormat;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.StopwatchTimer;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.util.List;

/** A stopwatch on the HUD: its key (Controls, Solar Client) starts and pauses it, Reset on its page clears it. */
public final class Stopwatch extends TextHudMod {
    public final StopwatchTimer timer = new StopwatchTimer();
    private KeyMapping key;

    public Stopwatch() {
        super("stopwatch", "Stopwatch", Category.MECHANIC, true, false);
        addAction(new Action("toggle", "Start or pause", "Start / Pause", "", () -> timer.toggle(System.currentTimeMillis())));
        addAction(new Action("reset", "Back to zero", "Reset", "", timer::reset));
    }

    @Override public String glyph() { return "SW"; }

    @Override public String description() { return "Time runs, parkour, or anything else."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP, 0, 22, 1f); }

    public void registerKeys() {
        key = Keys.register("key.rclient.stopwatch", Keys.UNBOUND);
    }

    public void tick() {
        if (key == null) return;
        while (key.consumeClick()) if (enabled()) timer.toggle(System.currentTimeMillis());
    }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        long t = preview && !timer.running() && timer.elapsed(0) == 0 ? 83_400 : timer.elapsed(System.currentTimeMillis());
        return List.of((timer.running() ? "" : "|| ") + HudFormat.stopwatch(t));
    }
}
