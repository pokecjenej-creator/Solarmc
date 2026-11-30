package dev.rclient.emote;

import dev.rclient.RClient;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Emotes in game: plays them on the player model ({@link #pose}), switches your camera to third person while
 * your own emote runs, and stops it when you move. Emote files are read from the mod jar
 * (assets/rclient/emotes/&lt;id&gt;.json) and cached. Purely visual: nothing is sent to the game server.
 */
public final class Emotes {
    private Emotes() {}

    private static final Map<String, Optional<EmoteDef>> DEFS = new ConcurrentHashMap<>();
    public static final EmotePlayer PLAYER = new EmotePlayer(Emotes::def);
    private static CameraType cameraBefore;
    private static final float DEG = (float) Math.PI / 180f;

    /** The emote with this id, or null if the mod has none. */
    public static EmoteDef def(String id) {
        return DEFS.computeIfAbsent(id, Emotes::load).orElse(null);
    }

    private static Optional<EmoteDef> load(String id) {
        if (!id.matches("[a-z][a-z0-9_]{1,30}")) return Optional.empty();
        try (InputStream in = Emotes.class.getResourceAsStream("/assets/rclient/emotes/" + id + ".json")) {
            if (in == null) return Optional.empty();
            return Optional.of(EmoteParser.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
        } catch (Exception e) {
            RClient.LOG.warn("Solar emote {} could not be loaded: {}", id, e.getMessage());
            return Optional.empty();
        }
    }

    /** Plays one of your own emotes (from the emote wheel). */
    public static void play(String id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || def(id) == null) return;
        UUID self = mc.player.getUUID();
        PLAYER.setSelf(self, Emotes::restoreCamera);
        if (cameraBefore == null) cameraBefore = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        PLAYER.start(self, id, System.currentTimeMillis());
        EmoteSync.send(id);
    }

    /** Your own emote ended (finished, or you moved): camera back, and others stop seeing it. */
    private static void restoreCamera() {
        EmoteSync.send("none");
        Minecraft mc = Minecraft.getInstance();
        if (cameraBefore != null) mc.options.setCameraType(cameraBefore);
        cameraBefore = null;
    }

    /** Once per client tick: your input can cancel your emote; finished emotes are dropped. */
    public static void tick(Minecraft mc) {
        if (mc.player == null) return;
        var o = mc.options;
        boolean moved = o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown();
        boolean screen = mc.screen != null && !(mc.screen instanceof EmoteWheelScreen);
        PLAYER.onLocalInput(moved, o.keyJump.isDown(), o.keyShift.isDown(), screen);
        PLAYER.tick(System.currentTimeMillis());
        EmoteSync.tick(mc);
    }

    /** Called after the vanilla pose is set up: adds the emote's bone poses for the player with this entity id. */
    public static void pose(HumanoidModel<?> model, int entityId) {
        var level = Minecraft.getInstance().level;
        Entity e = level == null ? null : level.getEntity(entityId);
        if (e instanceof Player) pose(model, e.getUUID());
    }

    public static void pose(HumanoidModel<?> model, UUID uuid) {
        long now = System.currentTimeMillis();
        if (!PLAYER.isPlaying(uuid, now)) return;
        apply(model.head, PLAYER.sample(uuid, "head", now));
        apply(model.body, PLAYER.sample(uuid, "body", now));
        apply(model.rightArm, PLAYER.sample(uuid, "rightArm", now));
        apply(model.leftArm, PLAYER.sample(uuid, "leftArm", now));
        apply(model.rightLeg, PLAYER.sample(uuid, "rightLeg", now));
        apply(model.leftLeg, PLAYER.sample(uuid, "leftLeg", now));
        //? if <1.21.2 {
        /*// the hat layer is not a child of the head before 1.21.2
        model.hat.copyFrom(model.head);
        *///?}
    }

    private static void apply(ModelPart part, Optional<EmotePlayer.BonePose> pose) {
        if (pose.isEmpty()) return;
        float[] r = pose.get().rot(), d = pose.get().offset();
        part.xRot += r[0] * DEG;
        part.yRot += r[1] * DEG;
        part.zRot += r[2] * DEG;
        part.x += d[0];
        part.y += d[1];
        part.z += d[2];
    }
}
