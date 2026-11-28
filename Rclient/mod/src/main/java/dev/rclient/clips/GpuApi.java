package dev.rclient.clips;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;

import java.nio.ByteBuffer;

/**
 * The few GPU calls clip capture needs, one flat version switch per call (Blaze3D changed a little in almost every
 * release and moved to "renderpearl" in 26.3). GPU objects are passed around as Object so this file compiles on
 * every version; the Blaze3D path is used on 1.21.6+, older versions read back with plain OpenGL (GlGrabber).
 * Each call mirrors what vanilla's TracyFrameCapture does in that version.
 */
final class GpuApi {
    private GpuApi() {}

    /**
     * Usage flags as vanilla's TracyFrameCapture: texture COPY_SRC|RENDER_ATTACHMENT, buffer MAP_READ|COPY_DST.
     * (HINT_CLIENT_STORAGE was measured: it made the readback 5x slower on NVIDIA.)
     */
    private static final int TEXTURE_USAGE = 10, BUFFER_USAGE = 1 | 8;

    record Mapped(ByteBuffer data, AutoCloseable view) {}

    static RenderTarget mainTarget(Minecraft mc) {
        //? if >=26.2 {
        /*return mc.gameRenderer.mainRenderTarget();
        *///?} else {
        return mc.getMainRenderTarget();
        //?}
    }

    /** OpenGL texture name of a target's colour texture (GL readback, up to 26.1). */
    static int colorTextureId(RenderTarget target) {
        //? if >=26.2 {
        /*throw new UnsupportedOperationException();
        *///?} elif >=1.21.5 {
        /*return ((com.mojang.blaze3d.opengl.GlTexture) target.getColorTexture()).glId();
        *///?} else {
        return target.getColorTextureId();
        //?}
    }

    /** Binds a framebuffer through Minecraft's GL state cache (so the cache stays right without glGet). Up to 26.1. */
    static void bindFramebuffer(int target, int framebuffer) {
        //? if >=26.2 {
        /*throw new UnsupportedOperationException();
        *///?} elif >=1.21.5 {
        /*com.mojang.blaze3d.opengl.GlStateManager._glBindFramebuffer(target, framebuffer);
        *///?} else {
        com.mojang.blaze3d.platform.GlStateManager._glBindFramebuffer(target, framebuffer);
        //?}
    }

    /** Scissor test off through Minecraft's state cache (it re-enables it itself when a pass needs it). Up to 26.1. */
    static void disableScissor() {
        //? if >=26.2 {
        /*throw new UnsupportedOperationException();
        *///?} elif >=1.21.5 {
        /*com.mojang.blaze3d.opengl.GlStateManager._disableScissorTest();
        *///?} else {
        com.mojang.blaze3d.platform.GlStateManager._disableScissorTest();
        //?}
    }

    static Object createTexture(int w, int h) {
        //? if >=26.3 {
        /*return com.mojang.blaze3d.systems.RenderSystem.getDevice().createTexture("Solar Clips", TEXTURE_USAGE, com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM, w, h, 1, 1);
        *///?} elif >=26.2 {
        /*return com.mojang.blaze3d.systems.RenderSystem.getDevice().createTexture("Solar Clips", TEXTURE_USAGE, com.mojang.blaze3d.GpuFormat.RGBA8_UNORM, w, h, 1, 1);
        *///?} elif >=1.21.6 {
        /*return com.mojang.blaze3d.systems.RenderSystem.getDevice().createTexture("Solar Clips", TEXTURE_USAGE, com.mojang.blaze3d.textures.TextureFormat.RGBA8, w, h, 1, 1);
        *///?} else {
        throw new UnsupportedOperationException();
        //?}
    }

    static Object createView(Object texture) {
        //? if >=26.3 {
        /*return com.mojang.blaze3d.systems.RenderSystem.getDevice().createTextureView((com.mojang.renderpearl.api.textures.GpuTexture) texture);
        *///?} elif >=1.21.6 {
        /*return com.mojang.blaze3d.systems.RenderSystem.getDevice().createTextureView((com.mojang.blaze3d.textures.GpuTexture) texture);
        *///?} else {
        throw new UnsupportedOperationException();
        //?}
    }

    static Object createBuffer(int bytes) {
        //? if >=1.21.11 {
        /*return com.mojang.blaze3d.systems.RenderSystem.getDevice().createBuffer(() -> "Solar Clips", BUFFER_USAGE, (long) bytes);
        *///?} elif >=1.21.6 {
        /*return com.mojang.blaze3d.systems.RenderSystem.getDevice().createBuffer(() -> "Solar Clips", BUFFER_USAGE, bytes);
        *///?} else {
        throw new UnsupportedOperationException();
        //?}
    }

    /** Scaled copy of the target's colour into our texture (vanilla's TRACY_BLIT pipeline, linear filtering). */
    static void blit(RenderTarget src, Object dstView) {
        //? if >=26.3 {
        /*var pass = com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Solar Clips",
                (com.mojang.renderpearl.api.textures.GpuTextureView) dstView, java.util.Optional.empty());
        try {
            com.mojang.blaze3d.systems.RenderSystem.bindDefaultUniforms(pass);
            pass.setPipeline(com.mojang.blaze3d.systems.RenderSystem.getCompiledPipeline(net.minecraft.client.renderer.RenderPipelines.TRACY_BLIT));
            pass.setUniform("InSampler", src.getColorTextureView(),
                    com.mojang.blaze3d.systems.RenderSystem.getSamplerCache().getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.LINEAR));
            pass.draw(3, 1, 0, 0);
        } finally {
            pass.close();
        }
        *///?} elif >=26.2 {
        /*var pass = com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Solar Clips",
                (com.mojang.blaze3d.textures.GpuTextureView) dstView, java.util.Optional.empty());
        try {
            com.mojang.blaze3d.systems.RenderSystem.bindDefaultUniforms(pass);
            pass.setPipeline(net.minecraft.client.renderer.RenderPipelines.TRACY_BLIT);
            pass.bindTexture("InSampler", src.getColorTextureView(),
                    com.mojang.blaze3d.systems.RenderSystem.getSamplerCache().getClampToEdge(com.mojang.blaze3d.textures.FilterMode.LINEAR));
            pass.draw(3, 1, 0, 0);
        } finally {
            pass.close();
        }
        *///?} elif >=1.21.11 {
        /*var pass = com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Solar Clips",
                (com.mojang.blaze3d.textures.GpuTextureView) dstView, java.util.OptionalInt.empty());
        try {
            pass.setPipeline(net.minecraft.client.renderer.RenderPipelines.TRACY_BLIT);
            pass.bindTexture("InSampler", src.getColorTextureView(),
                    com.mojang.blaze3d.systems.RenderSystem.getSamplerCache().getClampToEdge(com.mojang.blaze3d.textures.FilterMode.LINEAR));
            pass.draw(0, 3);
        } finally {
            pass.close();
        }
        *///?} elif >=1.21.10 {
        /*var pass = com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Solar Clips",
                (com.mojang.blaze3d.textures.GpuTextureView) dstView, java.util.OptionalInt.empty());
        try {
            pass.setPipeline(net.minecraft.client.renderer.RenderPipelines.TRACY_BLIT);
            pass.bindSampler("InSampler", src.getColorTextureView());
            pass.draw(0, 3);
        } finally {
            pass.close();
        }
        *///?} elif >=1.21.6 {
        /*var pass = com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Solar Clips",
                (com.mojang.blaze3d.textures.GpuTextureView) dstView, java.util.OptionalInt.empty());
        try {
            pass.setPipeline(net.minecraft.client.renderer.RenderPipelines.TRACY_BLIT);
            pass.setVertexBuffer(0, com.mojang.blaze3d.systems.RenderSystem.getQuadVertexBuffer());
            var indices = com.mojang.blaze3d.systems.RenderSystem.getSequentialBuffer(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS);
            pass.setIndexBuffer(indices.getBuffer(6), indices.type());
            pass.bindSampler("InSampler", src.getColorTextureView());
            pass.drawIndexed(0, 0, 6, 1);
        } finally {
            pass.close();
        }
        *///?} else {
        throw new UnsupportedOperationException();
        //?}
    }

    /** Queues a GPU copy of the texture into the buffer; {@code done} runs on the render thread once it finished. */
    static void copyToBuffer(Object texture, Object buffer, Runnable done) {
        //? if >=26.3 {
        /*com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(
                (com.mojang.renderpearl.api.textures.GpuTexture) texture, (com.mojang.renderpearl.api.buffers.GpuBuffer) buffer, 0, done, 0);
        *///?} elif >=1.21.6 {
        /*com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(
                (com.mojang.blaze3d.textures.GpuTexture) texture, (com.mojang.blaze3d.buffers.GpuBuffer) buffer, 0, done, 0);
        *///?} else {
        throw new UnsupportedOperationException();
        //?}
    }

    /** Maps a finished buffer for reading. The view must be closed on the render thread. */
    static Mapped map(Object buffer) {
        //? if >=26.3 {
        /*var view = ((com.mojang.renderpearl.api.buffers.GpuBuffer) buffer).map(true, false);
        return new Mapped(view.data(), view);
        *///?} elif >=26.2 {
        /*var view = ((com.mojang.blaze3d.buffers.GpuBuffer) buffer).map(true, false);
        return new Mapped(view.data(), view);
        *///?} elif >=1.21.6 {
        /*var view = com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().mapBuffer((com.mojang.blaze3d.buffers.GpuBuffer) buffer, true, false);
        return new Mapped(view.data(), view);
        *///?} else {
        throw new UnsupportedOperationException();
        //?}
    }

    static void close(Object gpuObject) {
        if (gpuObject == null) return;
        try {
            if (gpuObject instanceof AutoCloseable c) c.close();
            else gpuObject.getClass().getMethod("close").invoke(gpuObject);
        } catch (Exception ignored) {
            // already closed
        }
    }
}
