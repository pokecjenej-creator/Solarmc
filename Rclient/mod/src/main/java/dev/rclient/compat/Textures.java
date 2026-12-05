package dev.rclient.compat;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Textures made at runtime (screenshot thumbnails). Decode/scale with {@link #loadScaled} on any thread, then
 * {@link #register} on the client thread; {@link #release} frees the GPU memory again.
 */
public final class Textures {
    private Textures() {}

    private static final AtomicInteger NEXT = new AtomicInteger();

    /** A decoded image ready to upload (PNG bytes scaled to fit maxW x maxH) with its size. */
    public record Scaled(byte[] png, int width, int height) {}

    /** Reads an image file and scales it down to fit maxW x maxH. Safe off the client thread. */
    public static Scaled loadScaled(Path file, int maxW, int maxH) throws IOException {
        BufferedImage src = ImageIO.read(file.toFile());
        if (src == null) throw new IOException("not an image");
        double s = Math.min(1.0, Math.min((double) maxW / src.getWidth(), (double) maxH / src.getHeight()));
        int w = Math.max(1, (int) Math.round(src.getWidth() * s)), h = Math.max(1, (int) Math.round(src.getHeight() * s));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(out, "png", bytes);
        return new Scaled(bytes.toByteArray(), w, h);
    }

    /** Uploads the image as a new texture. Client thread only. */
    public static ResourceLocation register(Scaled img) throws IOException {
        return upload(img.png(), "shot");
    }

    /** Uploads an image drawn in code (e.g. the emote wheel) as a new texture. Client thread only. */
    public static ResourceLocation register(BufferedImage img, String name) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bytes);
        return upload(bytes.toByteArray(), name);
    }

    private static ResourceLocation upload(byte[] png, String name) throws IOException {
        NativeImage ni = NativeImage.read(png);
        int n = NEXT.incrementAndGet();
        ResourceLocation id = Gfx.id("rclient", "dynamic/" + name + "_" + n);
        //? if >=1.21.5 {
        /*DynamicTexture tex = new DynamicTexture(() -> "Solar " + name + " " + n, ni);
        *///?} else {
        DynamicTexture tex = new DynamicTexture(ni);
        //?}
        Minecraft.getInstance().getTextureManager().register(id, tex);
        return id;
    }

    /** Frees a texture made by {@link #register}. Client thread only. */
    public static void release(ResourceLocation id) {
        if (id != null) Minecraft.getInstance().getTextureManager().release(id);
    }
}
