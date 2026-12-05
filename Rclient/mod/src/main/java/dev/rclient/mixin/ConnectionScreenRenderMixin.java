package dev.rclient.mixin;

import dev.rclient.gui.ConnectionScreens;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;

/** Solar look for the disconnected screen and the "Saving world" style messages (these have no render of their own). */
@Mixin({DisconnectedScreen.class, GenericMessageScreen.class})
public abstract class ConnectionScreenRenderMixin extends Screen {
    protected ConnectionScreenRenderMixin(Component title) { super(title); }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        if (!ConnectionScreens.draw(this, ctx, mouseX, mouseY, delta)) super.render(ctx, mouseX, mouseY, delta);
    }
}
