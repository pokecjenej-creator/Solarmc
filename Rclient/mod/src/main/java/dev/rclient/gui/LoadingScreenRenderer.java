package dev.rclient.gui;

import dev.rclient.compat.Gfx;
import dev.rclient.RClient;
import dev.rclient.util.Branding;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Custom Solar Client loading screen: black-to-yellow gradient, logo, skin and progress bar. */
public final class LoadingScreenRenderer {
    public static final ResourceLocation LOGO = Gfx.id("rclient", "textures/logo.png");
    private static final String[] TIPS = {
            "Right Shift opens SolarConfig: all your mods in one place",
            "Edit HUD Layout: drag Solar widgets anywhere on screen",
            "Equip your Solar Client cape in the launcher Wardrobe",
            "Play more to unlock new Solar Client capes",
            "Performance mods come with the Solar Client launcher"
    };
    private static float smooth;

    private LoadingScreenRenderer() {}

    public static void render(GuiGraphics ctx, float progress, float alpha, boolean textReady) {
        Minecraft mc = Minecraft.getInstance();
        int w = ctx.guiWidth(), h = ctx.guiHeight();
        smooth += (progress - smooth) * 0.15f;
        if (progress >= 1f) smooth = Math.max(smooth, 0.99f);

        Gfx.push(ctx);
        Gfx.liftZ(ctx, 1000);
        ctx.fillGradient(0, 0, w, h, Theme.withAlpha(0x0A0A0A, alpha), Theme.withAlpha(0x2A1F00, alpha));
        // glow band behind logo
        ctx.fillGradient(0, h / 2 - 70, w, h / 2, Theme.withAlpha(0x000000, 0), Theme.withAlpha(0xFFC400, alpha * 0.08f));

        int logo = Math.min(96, h / 4);
        int lx = w / 2 - logo / 2, ly = h / 2 - logo - 20;
        int tint = Theme.withAlpha(0xFFFFFF, alpha);
        Gfx.blit(ctx, LOGO, lx, ly, 0, 0, logo, logo, 512, 512, 512, 512, tint);

        int bw = Math.min(260, w - 60), bx = w / 2 - bw / 2, by = ly + logo + 40;
        ctx.fill(bx - 1, by - 1, bx + bw + 1, by + 7, Theme.withAlpha(Theme.YELLOW_DARK, alpha));
        ctx.fill(bx, by, bx + bw, by + 6, Theme.withAlpha(0x000000, alpha));
        int fillW = (int) (bw * Math.min(1f, smooth));
        ctx.fillGradient(bx, by, bx + fillW, by + 6, Theme.withAlpha(Theme.YELLOW_LIGHT, alpha), Theme.withAlpha(Theme.YELLOW, alpha));

        if (!textReady) { Gfx.pop(ctx); return; }

        var tr = mc.font;
        String title = RClient.NAME.toUpperCase();
        Gfx.push(ctx);
        Gfx.translate(ctx, w / 2f, ly + logo + 8);
        Gfx.scale(ctx, 2f);
        ctx.drawString(tr, title, -tr.width(title) / 2, 0, Theme.withAlpha(Theme.wave(0), alpha), true);
        Gfx.pop(ctx);

        String pct = (int) (Math.min(1f, smooth) * 100) + "%";
        ctx.drawString(tr, pct, w / 2 - tr.width(pct) / 2, by + 11, Theme.withAlpha(Theme.TEXT, alpha), false);

        String tip = TIPS[(int) (System.currentTimeMillis() / 3000 % TIPS.length)];
        ctx.drawString(tr, tip, w / 2 - tr.width(tip) / 2, h - 20, Theme.withAlpha(Theme.TEXT_DIM, alpha), false);

        // player card bottom-left
        int hs = 24;
        ctx.fill(8, h - hs - 16, 8 + hs + 8 + tr.width(Branding.playerName()) + 8, h - 8, Theme.withAlpha(0x000000, alpha * 0.6f));
        ctx.fill(8, h - hs - 16, 10, h - 8, Theme.withAlpha(Theme.YELLOW, alpha));
        if (alpha > 0.95f) Branding.drawHead(ctx, 14, h - hs - 12, hs);
        ctx.drawString(tr, Branding.playerName(), 14 + hs + 6, h - hs / 2 - 16, Theme.withAlpha(Theme.YELLOW, alpha), true);
        ctx.drawString(tr, "v" + RClient.VERSION, 14 + hs + 6, h - hs / 2 - 6, Theme.withAlpha(Theme.TEXT_DIM, alpha), false);
        Gfx.pop(ctx);
    }
}
