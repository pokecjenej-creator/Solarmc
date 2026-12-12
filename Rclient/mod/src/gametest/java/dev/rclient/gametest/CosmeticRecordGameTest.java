package dev.rclient.gametest;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rclient.RClient;
import dev.rclient.cosmetic.CosmeticModels;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Not a check: a tool. Plays every hand-written store cosmetic ({@link CosmeticModels#HATS}, AURAS, BOOTS) for 10
 * seconds and writes how each cube moves to {@code Rclient/cosmetics/recorded/<id>.json}, so the launcher's wardrobe
 * preview can show them like in game (the JSON-model items it reads directly). Run it after changing one of them:
 * {@code ./gradlew :1.21.11:runClientGameTest -Prclient.gametestOnly=record}
 *
 * <p>Each track is one cube: its box in Java model pixels (y down) and, per frame, the transform from the item's
 * attach point (head pivot, model root, or a leg pivot) as translation in pixels, ZYX rotation in degrees (the order
 * ModelPart uses) and scale; null when the cube is not drawn in that frame.
 */
public class CosmeticRecordGameTest implements FabricClientGameTest {
    /** 10 frames a second for 10 seconds (ticks are the mod's time unit). */
    private static final int FRAMES = 101;
    private static final float TICKS_PER_FRAME = 2f;
    private static final int TEX = 64;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (!"record".equals(System.getProperty("rclient.gametestOnly"))) return;
        Path out = outDir();
        ctx.runOnClient(mc -> {
            try {
                Files.createDirectories(out);
                for (String id : CosmeticModels.HATS) write(out, id, "hat", record(id, "hat", -1));
                for (String id : CosmeticModels.AURAS) write(out, id, "aura", record(id, "aura", -1));
                for (String id : CosmeticModels.BOOTS) {
                    List<Track> both = new ArrayList<>(record(id, "boots", 0));
                    both.addAll(record(id, "boots", 1));
                    write(out, id, "boots", both);
                }
            } catch (Exception e) {
                throw new AssertionError("recording failed", e);
            }
        });
        RClient.LOG.info("[gametest] recorded {} cosmetics to {}",
                CosmeticModels.HATS.size() + CosmeticModels.AURAS.size() + CosmeticModels.BOOTS.size(), out);
    }

    /** Rclient/cosmetics/recorded, found from the run directory (Rclient/mod/versions/x/build/run/...). */
    private static Path outDir() {
        Path p = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("cosmetics").resolve("capes"))) p = p.getParent();
        if (p == null) throw new AssertionError("Rclient/cosmetics not found above " + System.getProperty("user.dir"));
        return p.resolve("cosmetics").resolve("recorded");
    }

    private static final class Track {
        final int leg;
        final boolean glow;
        final float[] from, size, uv;
        final float inflate;
        final float[][] keys = new float[FRAMES][];

        Track(int leg, boolean glow, ModelPart.Cube cube) {
            this.leg = leg;
            this.glow = glow;
            from = new float[]{cube.minX, cube.minY, cube.minZ};
            size = new float[]{cube.maxX - cube.minX, cube.maxY - cube.minY, cube.maxZ - cube.minZ};
            float minU = Float.MAX_VALUE, minV = Float.MAX_VALUE, minX = Float.MAX_VALUE;
            for (ModelPart.Polygon poly : cube.polygons) {
                for (ModelPart.Vertex v : poly.vertices()) {
                    minU = Math.min(minU, v.u());
                    minV = Math.min(minV, v.v());
                    minX = Math.min(minX, v.x());
                }
            }
            uv = new float[]{Math.round(minU * TEX), Math.round(minV * TEX)};
            inflate = cube.polygons.length == 0 ? 0 : Math.max(0, cube.minX - minX);
        }
    }

    /** One item over all frames. leg: -1 for hats and auras, 0/1 for one boot. */
    private static List<Track> record(String id, String slot, int leg) throws Exception {
        Map<String, Track> tracks = new LinkedHashMap<>();
        Method boots = null;
        if (leg >= 0) {
            CosmeticModels.drawItem("boots", id, new PoseStack(), (ps, part, tex, glow, argb) -> {}, 0); // builds the parts
            boots = CosmeticModels.class.getDeclaredMethod("boots", String.class, PoseStack.class,
                    CosmeticModels.Out.class, float.class, int.class);
            boots.setAccessible(true);
        }
        for (int f = 0; f < FRAMES; f++) {
            final int frame = f;
            int[] draw = {0};
            CosmeticModels.Out rec = (ps, part, tex, glow, argb) -> {
                int d = draw[0]++;
                if (!part.visible || (argb >>> 24) == 0) return;
                part.visit(ps, (pose, path, index, cube) -> {
                    String key = d + "/" + path + "/" + index;
                    Track t = tracks.computeIfAbsent(key, k -> new Track(leg, glow, cube));
                    t.keys[frame] = transform(pose.pose());
                });
            };
            float t = f * TICKS_PER_FRAME;
            PoseStack ps = new PoseStack();
            if (boots != null) boots.invoke(null, id, ps, rec, t, leg);
            else CosmeticModels.drawItem(slot, id, ps, rec, t);
        }
        for (Track t : tracks.values()) unwrap(t.keys);
        return new ArrayList<>(tracks.values());
    }

    /** Translation (pixels), ZYX Euler angles (degrees) and scale of a pose in blocks. */
    private static float[] transform(Matrix4f m) {
        Matrix3f a = new Matrix3f();
        m.get3x3(a);
        float sx = (float) Math.sqrt(a.m00 * a.m00 + a.m01 * a.m01 + a.m02 * a.m02);
        float sy = (float) Math.sqrt(a.m10 * a.m10 + a.m11 * a.m11 + a.m12 * a.m12);
        float sz = (float) Math.sqrt(a.m20 * a.m20 + a.m21 * a.m21 + a.m22 * a.m22);
        if (a.determinant() < 0) sx = -sx;
        float[] t = {m.m30() * 16, m.m31() * 16, m.m32() * 16};
        if (Math.abs(sx) < 1e-6f || sy < 1e-6f || sz < 1e-6f) return new float[]{t[0], t[1], t[2], 0, 0, 0, 0, 0, 0};
        // JOML is column-major: mCR is column C, row R. R = A / scale per column.
        float r00 = a.m00 / sx, r10 = a.m01 / sx, r20 = a.m02 / sx;
        float r21 = a.m12 / sy, r22 = a.m22 / sz;
        float r01 = a.m10 / sy, r11 = a.m11 / sy;
        // R = Rz(c) * Ry(b) * Rx(a): r20 = -sin b, r21 = cos b sin a, r22 = cos b cos a, r10 = cos b sin c, r00 = cos b cos c
        double b = Math.asin(Math.max(-1, Math.min(1, -r20)));
        double ax, cz;
        if (Math.abs(r20) < 0.9999) {
            ax = Math.atan2(r21, r22);
            cz = Math.atan2(r10, r00);
        } else { // gimbal lock: put it all in x
            ax = Math.atan2(-a.m21 / sz, r11);
            cz = 0;
        }
        return new float[]{t[0], t[1], t[2], (float) Math.toDegrees(ax), (float) Math.toDegrees(b),
                (float) Math.toDegrees(cz), sx, sy, sz};
    }

    /** Keeps each angle within 180 degrees of the previous frame, so spins interpolate forwards. */
    private static void unwrap(float[][] keys) {
        float[] last = null;
        for (float[] k : keys) {
            if (k == null) continue;
            if (last != null) {
                for (int i = 3; i < 6; i++) {
                    while (k[i] - last[i] > 180) k[i] -= 360;
                    while (k[i] - last[i] < -180) k[i] += 360;
                }
            }
            last = k;
        }
    }

    private static String num(float v) {
        String s = String.format(Locale.ROOT, "%.3f", v);
        s = s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
        return s.equals("-0") ? "0" : s;
    }

    private static String arr(float[] v) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) b.append(i == 0 ? "" : ",").append(num(v[i]));
        return b.append(']').toString();
    }

    private static void write(Path dir, String id, String slot, List<Track> tracks) throws Exception {
        StringBuilder b = new StringBuilder();
        b.append("{\"id\":\"").append(id).append("\",\"slot\":\"").append(slot)
                .append("\",\"fps\":").append(num(20f / TICKS_PER_FRAME)).append(",\"tracks\":[");
        for (int i = 0; i < tracks.size(); i++) {
            Track t = tracks.get(i);
            b.append(i == 0 ? "" : ",").append("\n{\"leg\":").append(t.leg).append(",\"glow\":").append(t.glow)
                    .append(",\"from\":").append(arr(t.from)).append(",\"size\":").append(arr(t.size))
                    .append(",\"inflate\":").append(num(t.inflate)).append(",\"uv\":").append(arr(t.uv))
                    .append(",\"keys\":[");
            for (int f = 0; f < FRAMES; f++) {
                b.append(f == 0 ? "" : ",").append(t.keys[f] == null ? "null" : arr(t.keys[f]));
            }
            b.append("]}");
        }
        b.append("\n]}\n");
        Files.writeString(dir.resolve(id + ".json"), b.toString(), StandardCharsets.UTF_8);
    }
}
