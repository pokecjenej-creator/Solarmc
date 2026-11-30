package dev.rclient.gui.solar;

import dev.rclient.solar.account.AccountSwitcher;
import dev.rclient.solar.account.LauncherAccounts;
import dev.rclient.solar.account.MsaRefresher;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;

/**
 * Accounts saved in the Solar launcher; click one to switch the running game to it (title screen only). The launcher
 * file is only read; new accounts are added in the launcher.
 */
public class AccountsScreen extends Screen {
    private static final int LIST_W = 300, ROW_H = 24;

    private final Screen parent;
    private List<LauncherAccounts.Account> accounts = new ArrayList<>();
    private String status;
    private boolean busy;
    /** Set when the player leaves during a switch: the late result is then dropped, nothing is applied. */
    private java.util.concurrent.atomic.AtomicBoolean cancel = new java.util.concurrent.atomic.AtomicBoolean();

    public AccountsScreen(Screen parent) {
        super(Component.literal("Accounts"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        accounts = LauncherAccounts.locate().map(LauncherAccounts::load).orElseGet(ArrayList::new);
        int x = (width - LIST_W) / 2, y = 44;
        Minecraft mc = Minecraft.getInstance();
        var current = AccountSwitcher.current();
        for (LauncherAccounts.Account a : accounts) {
            if (y + ROW_H > height - 50) break;
            boolean isCurrent = a.id().equals(current);
            String reason = a.notSwitchableReason();
            String label = a.username() + (isCurrent ? "  (current)" : reason != null ? "  - " + reason : "");
            SolarButton b = new SolarButton(x, y, LIST_W, ROW_H - 4, Icon.ACCOUNTS, Component.literal(label), () -> switchTo(a));
            b.active = !busy && !isCurrent && reason == null && mc.level == null;
            addRenderableWidget(b);
            y += ROW_H;
        }
        addRenderableWidget(new SolarButton(x, height - 28, 98, 20, Icon.BACK, Component.literal("Back"), this::onClose));
    }

    private void switchTo(LauncherAccounts.Account a) {
        busy = true;
        status = "Switching to " + a.username() + "…";
        rebuildWidgets();
        var myCancel = new java.util.concurrent.atomic.AtomicBoolean();
        cancel = myCancel;
        AccountSwitcher.switchTo(a, myCancel::get).whenComplete((ok, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (myCancel.get()) return; // the player left; this screen is gone
                busy = false;
                if (err == null) {
                    mc.setScreen(parent);
                    return;
                }
                Throwable c = err instanceof CompletionException && err.getCause() != null ? err.getCause() : err;
                status = c instanceof MsaRefresher.AuthException ? c.getMessage() : "Couldn't switch account";
                rebuildWidgets();
            });
        });
    }

    @Override
    public void onClose() {
        cancel.set(true); // Back/Esc also cancels a switch still in progress
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = (width - LIST_W) / 2;
        SolarUi.header(ctx, font, x, LIST_W, Icon.ACCOUNTS, "Accounts");
        if (accounts.isEmpty()) {
            ctx.drawString(font, "No launcher accounts found.", x, 44, Theme.TEXT_DIM, false);
            ctx.drawString(font, "Add accounts in the Solar launcher.", x, 56, Theme.TEXT_DIM, false);
        }
        Minecraft mc = Minecraft.getInstance();
        String line = status != null ? status : mc.level != null ? "Leave the world to switch accounts." : null;
        if (line != null) ctx.drawString(font, line, x, height - 44, Theme.TEXT, false);
    }
}
