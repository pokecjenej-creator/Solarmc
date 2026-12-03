package dev.rclient.gui.solar;

import dev.rclient.compat.Gfx;
import dev.rclient.mods.SolarMods;
import dev.rclient.util.Theme;
import dev.rclient.waypoint.Projection;
import dev.rclient.waypoint.Waypoint;
import dev.rclient.waypoint.WaypointStore;
import dev.rclient.waypoint.Waypoints;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Your waypoints in this world: add one where you stand, rename, recolour, show or hide, delete. */
public class WaypointsScreen extends Screen {
    private static final int TOP = 24, ROW = 22, MAX_W = 480, MAX_H = 300;

    private final Screen parent;
    private int scroll;
    private boolean more;
    /** Asked "Sure?" on this waypoint's delete button. */
    private Waypoint confirmDelete;
    private final List<Object[]> infos = new ArrayList<>(); // {text, x, y}

    /** Factory for the title screen / pause menu / Solar Mods menu. */
    public static Screen waypoints(Screen parent) {
        return new WaypointsScreen(parent);
    }

    public WaypointsScreen(Screen parent) {
        super(Component.literal("Waypoints"));
        this.parent = parent;
    }

    private int pw() { return Math.min(width - 16, MAX_W); }
    private int ph() { return Math.min(height - 16, MAX_H); }
    private int px() { return (width - pw()) / 2; }
    private int py() { return (height - ph()) / 2; }

    @Override
    protected void init() {
        infos.clear();
        int x = px(), y = py(), w = pw(), h = ph();
        addRenderableWidget(SolarButton.iconOnly(x + 4, y + 4, 16, Icon.BACK, "Back", this::onClose));
        SolarButton add = new SolarButton(x + w - 84, y + 4, 80, 16, Component.literal("+ Add here"), () -> {
            Waypoints.addHere();
            scroll = Integer.MAX_VALUE; // show the new one at the bottom
            rebuildWidgets();
        });
        add.active = Waypoints.ready() && Waypoints.list().size() < WaypointStore.MAX_WAYPOINTS;
        if (!Waypoints.ready()) add.setTooltip(Tooltip.create(Component.literal("Join a world first")));
        addRenderableWidget(add);

        int top = y + TOP + 8, bottom = y + h - 30;
        int visible = Math.max(1, (bottom - top) / ROW);
        List<Waypoint> all = Waypoints.list();
        scroll = Math.max(0, Math.min(scroll, all.size() - visible));
        more = scroll + visible < all.size();
        int nameW = Math.min(130, w / 3);
        for (int i = scroll; i < Math.min(all.size(), scroll + visible); i++) {
            Waypoint wp = all.get(i);
            int ry = top + (i - scroll) * ROW;
            addRenderableWidget(new ColorButton(x + 10, ry, wp));
            EditBox name = new EditBox(font, x + 32, ry + 1, nameW, 14, Component.literal("Waypoint name"));
            name.setMaxLength(Waypoint.MAX_NAME);
            name.setValue(wp.name());
            name.setResponder(t -> { if (!t.isBlank()) wp.setName(t); });
            addRenderableWidget(name);
            int bx = x + w - 10;
            bx -= 50;
            boolean sure = confirmDelete == wp;
            addRenderableWidget(new SolarButton(bx, ry, 50, 16, Component.literal(sure ? "Sure?" : "Delete"), () -> {
                if (confirmDelete == wp) {
                    Waypoints.remove(wp);
                    confirmDelete = null;
                } else {
                    confirmDelete = wp;
                }
                rebuildWidgets();
            }));
            bx -= 50;
            addRenderableWidget(new SolarButton(bx, ry, 46, 16, Component.literal(wp.visible() ? "Shown" : "Hidden"), () -> {
                wp.setVisible(!wp.visible());
                Waypoints.save();
                rebuildWidgets();
            }));
            infos.add(new Object[] {info(wp), x + 32 + nameW + 8, ry + 4});
        }
        addRenderableWidget(new SolarButton(x + w - 78, y + h - 22, 70, 16, Component.literal("Done"), this::onClose));
    }

    /** "12, 64, -30  Nether  152m" (distance only in the same dimension). */
    private static String info(Waypoint w) {
        Minecraft mc = Minecraft.getInstance();
        StringBuilder b = new StringBuilder().append(w.x).append(", ").append(w.y).append(", ").append(w.z);
        b.append("  ").append(dimName(w.dimension));
        if (mc.player != null && w.dimension.equals(dev.rclient.compat.CameraView.dimension())) {
            b.append("  ").append(Projection.distance(w.distanceTo(mc.player.getX(), mc.player.getY(), mc.player.getZ())));
        }
        return b.toString();
    }

    static String dimName(String id) {
        return switch (id) {
            case "minecraft:overworld" -> "Overworld";
            case "minecraft:the_nether" -> "Nether";
            case "minecraft:the_end" -> "End";
            default -> id.substring(id.indexOf(':') + 1);
        };
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int next = scroll - (int) Math.signum(scrollY);
        if (next < 0 || (scrollY < 0 && !more)) return true;
        scroll = next;
        rebuildWidgets();
        return true;
    }

    @Override
    public void onClose() {
        Waypoints.save();
        SolarMods.save();
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public void removed() {
        Waypoints.save(); // also when closed some other way (e.g. disconnected)
        super.removed();
    }

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        int x = px(), y = py(), w = pw(), h = ph();
        ctx.fill(x, y, x + w, y + h, 0xF00C0B08);
        ctx.fill(x, y, x + w, y + TOP, 0xFF14120C);
        ctx.fill(x, y + TOP, x + w, y + TOP + 1, 0x66FFC400);
        Gfx.outline(ctx, x - 1, y - 1, w + 2, h + 2, 0x55FFC400);
        ctx.drawString(font, "Waypoints", x + 26, y + 5, Theme.YELLOW, true);
        String sub = Waypoints.ready() ? Waypoints.list().size() + " in this world" : "";
        ctx.drawString(font, sub, x + 26 + font.width("Waypoints") + 8, y + 5, Theme.TEXT_DIM, false);
        ctx.fill(x, y + h - 28, x + w, y + h - 27, 0x22FFFFFF);
        int maxInfo = w - 10 - 100 - 6;
        for (Object[] l : infos) {
            int ix = (int) l[1];
            ctx.drawString(font, SolarModsScreen.fit(font, (String) l[0], x + maxInfo - ix), ix, (int) l[2], Theme.TEXT_DIM, false);
        }
        if (!Waypoints.ready()) {
            ctx.drawString(font, "Join a world to use waypoints.", x + 12, y + TOP + 12, Theme.TEXT_DIM, false);
        } else if (Waypoints.list().isEmpty()) {
            ctx.drawString(font, "No waypoints yet. Press + Add here, or the add key in game.", x + 12, y + TOP + 12, Theme.TEXT_DIM, false);
        }
        if (more) ctx.drawString(font, "▼ more", x + 12, y + h - 40, 0xFF6F6850, false);
        ctx.drawString(font, "Only shown to you. Points you saved yourself.", x + 8, y + h - 18, 0xFF6F6850, false);
    }

    /** Colour sample of a waypoint; click for the next colour. */
    private static final class ColorButton extends SolarButton {
        private final Waypoint w;

        ColorButton(int x, int y, Waypoint w) {
            super(x, y, 16, 16, Component.literal("Next color"), () -> {
                int i = 0;
                while (i < WaypointStore.COLORS.length && WaypointStore.COLORS[i] != w.color()) i++;
                w.setColor(WaypointStore.COLORS[(i + 1) % WaypointStore.COLORS.length]);
                Waypoints.save();
            });
            this.w = w;
            setTooltip(Tooltip.create(Component.literal("Click for the next color")));
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            int x = getX(), y = getY();
            ctx.fill(x, y, x + 16, y + 16, w.color());
            Gfx.outline(ctx, x, y, 16, 16, hot() ? Theme.YELLOW : 0x88FFFFFF);
        }
    }
}
