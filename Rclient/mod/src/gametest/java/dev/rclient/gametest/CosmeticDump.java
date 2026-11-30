package dev.rclient.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rclient.RClient;
import dev.rclient.cosmetic.CosmeticModels;
import net.minecraft.client.renderer.texture.OverlayTexture;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Dev-only (not shipped): writes the geometry of every Cosmetics Store model as quads (positions in blocks, model
 * space with y down, plus texture uv), posed at one moment of its animation. Rclient/cosmetics/render-icons.py turns
 * the file into the store icons. Enabled with -Drclient.cosmeticDump=&lt;file&gt; (set for the client game test).
 */
final class CosmeticDump {
    private CosmeticDump() {}

    static void write(Path file, float t) {
        JsonObject root = new JsonObject();
        root.addProperty("t", t);
        JsonArray items = new JsonArray();
        slot(items, "hat", CosmeticModels.HATS, t);
        slot(items, "aura", CosmeticModels.AURAS, t);
        slot(items, "boots", CosmeticModels.BOOTS, t);
        // 1.0.22 JSON cosmetics, every 3D item of Rclient/cosmetics/catalog.json
        String catalog = System.getProperty("rclient.catalog");
        if (catalog != null) {
            try {
                java.util.Map<String, List<String>> bySlot = new java.util.LinkedHashMap<>();
                for (var e : com.google.gson.JsonParser.parseString(Files.readString(Path.of(catalog))).getAsJsonArray()) {
                    var o = e.getAsJsonObject();
                    String id = o.get("id").getAsString();
                    if (dev.rclient.cosmetic.data.DataModels.has(id))
                        bySlot.computeIfAbsent(o.get("slot").getAsString(), k -> new ArrayList<>()).add(id);
                }
                bySlot.forEach((slot, ids) -> slot(items, slot, ids, t));
            } catch (Exception e) {
                RClient.LOG.warn("[gametest] could not read the catalogue", e);
            }
        }
        root.add("items", items);
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, root.toString());
            RClient.LOG.info("[gametest] wrote {} cosmetic models to {}", items.size(), file.toAbsolutePath());
        } catch (Exception e) {
            RClient.LOG.warn("[gametest] could not write the cosmetic dump", e);
        }
    }

    private static void slot(JsonArray items, String slot, List<String> ids, float t) {
        for (String id : ids) {
            JsonArray quads = new JsonArray();
            int[] group = {0};
            // boots: feet a little apart so the pair reads as two boots in a small icon
            CosmeticModels.drawItem(slot, id, new PoseStack(), (ps, part, tex, glow, argb) -> {
                int g = group[0]++;                                    // one group per drawn part (a petal, a star, ...)
                List<float[]> verts = new ArrayList<>();
                part.render(ps, capture(verts), 0xF000F0, OverlayTexture.NO_OVERLAY, argb);
                for (int i = 0; i + 3 < verts.size(); i += 4) {
                    JsonObject q = new JsonObject();
                    q.addProperty("tex", tex.getPath());
                    q.addProperty("glow", glow);
                    q.addProperty("argb", argb);
                    q.addProperty("group", g);
                    JsonArray v = new JsonArray();
                    for (int k = 0; k < 4; k++) for (float f : verts.get(i + k)) v.add(f);
                    q.add("v", v);
                    quads.add(q);
                }
            }, t, 3.4f);
            JsonObject item = new JsonObject();
            item.addProperty("id", id);
            item.addProperty("slot", slot);
            item.add("quads", quads);
            items.add(item);
        }
    }

    /**
     * A VertexConsumer that records x, y, z, u, v of every vertex. A dynamic proxy, so it compiles and works on every
     * Minecraft version whatever methods the interface has there.
     */
    private static VertexConsumer capture(List<float[]> out) {
        float[][] cur = {null};
        return (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[]{VertexConsumer.class},
                (proxy, m, a) -> {
                    String n = m.getName();
                    int c = a == null ? 0 : a.length;
                    if (n.equals("addVertex") && c == 11) {                 // x y z color u v overlay light nx ny nz
                        out.add(new float[]{(float) a[0], (float) a[1], (float) a[2], (float) a[4], (float) a[5]});
                        return null;
                    }
                    if (n.equals("addVertex") && c == 3 && a[0] instanceof Float) {
                        cur[0] = new float[]{(float) a[0], (float) a[1], (float) a[2], 0, 0};
                        out.add(cur[0]);
                        return proxy;
                    }
                    if (n.equals("addVertex") && c == 4 && a[0] instanceof PoseStack.Pose pose) {
                        var v = pose.pose().transformPosition((float) a[1], (float) a[2], (float) a[3], new org.joml.Vector3f());
                        cur[0] = new float[]{v.x, v.y, v.z, 0, 0};
                        out.add(cur[0]);
                        return proxy;
                    }
                    if (n.equals("addVertex") && c == 4 && a[0] instanceof org.joml.Matrix4fc mat) {
                        var v = mat.transformPosition((float) a[1], (float) a[2], (float) a[3], new org.joml.Vector3f());
                        cur[0] = new float[]{v.x, v.y, v.z, 0, 0};
                        out.add(cur[0]);
                        return proxy;
                    }
                    if (n.equals("setUv") && c == 2 && cur[0] != null) {
                        cur[0][3] = (float) a[0];
                        cur[0][4] = (float) a[1];
                        return proxy;
                    }
                    if (n.equals("hashCode")) return System.identityHashCode(proxy);
                    if (n.equals("equals")) return proxy == a[0];
                    if (n.equals("toString")) return "CosmeticDump.capture";
                    return m.getReturnType() == VertexConsumer.class ? proxy : null;
                });
    }
}
