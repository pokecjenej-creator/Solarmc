plugins {
    id("dev.kikugie.loom-back-compat")
}

val mc = stonecutter.current.version
val unobfuscated = stonecutter.eval(mc, ">=26")
val javaVersion = if (unobfuscated) 25 else 21

version = "${property("mod.version")}+$mc"
base.archivesName = property("mod.id") as String

dependencies {
    minecraft("com.mojang:minecraft:$mc")
    loomx.applyMojangMappings()
    modImplementation("net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${property("deps.fabric_api")}")
    // SolarConfig cards: OneConfig's config API, compile-only (OneConfig ships it at runtime). See libs/oneconfig-api.
    compileOnly(fileTree(rootProject.file("libs/oneconfig-api")) { include("*.jar") })
    compileOnly("org.jetbrains.kotlin:kotlin-stdlib:2.1.0")
}

loom {
    fabricModJsonPath = rootProject.file("src/main/resources/fabric.mod.json")
    runConfigs.all { runDir = "../../run" }
}

java {
    sourceCompatibility = JavaVersion.toVersion(javaVersion)
    targetCompatibility = JavaVersion.toVersion(javaVersion)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = javaVersion
    options.encoding = "UTF-8"
}

val resourceProps = mapOf(
    "version" to project.version.toString(),
    "mc_dep" to project.property("mod.mc_dep").toString(),
    "java" to javaVersion.toString(),
)

tasks.processResources {
    val props = resourceProps
    inputs.properties(props)
    filesMatching("fabric.mod.json") { expand(props) }
    // Rclient/CHANGELOG.md, shown in game under "What's new"
    from(rootProject.file("../CHANGELOG.md")) {
        into("assets/rclient")
        rename { "changelog.md" }
    }
}

// Unit tests (plain Java, no Minecraft classes): gradlew :1.21.4:test
dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.3")
}
sourceSets.named("test") {
    java.setSrcDirs(listOf(rootProject.file("src/test/java")))
}
tasks.withType<Test>().configureEach { useJUnitPlatform() }

// Solar Client attestation secret: pass -Dsolarclient.solarSecret=<secret> when building or running.
// Never commit the real secret to the repo. If unset, attestation is disabled.

// Dev-only client game test (src/gametest, not shipped): gradlew :<node>:runClientGameTest
fabricApi {
    configureTests {
        createSourceSet = true
        modId = "rclient-gametest"
        enableGameTests = false
        enableClientGameTests = true
        eula = true
    }
}
sourceSets.named("gametest") {
    java.setSrcDirs(listOf(rootProject.file("src/gametest/java")))
    resources.setSrcDirs(listOf(rootProject.file("src/gametest/resources")))
}
loom.runs.matching { it.name.contains("GameTest", ignoreCase = true) }.configureEach {
    vmArg("-Drclient.testCape=gold")
    vmArg("-Drclient.testFeatured=Solar Test SMP|test1.invalid|Survival with weekly events;Solar Test Games|test2.invalid|Minigames and more")
    vmArg("-Dsolar.launcherDir=" + rootProject.file("src/gametest/resources/solar-launcher-fixture").absolutePath)
    vmArg("-Drclient.cosmeticDump=" + rootProject.file("build/cosmetic-dump.json").absolutePath)
    vmArg("-Drclient.catalog=" + rootProject.file("../cosmetics/catalog.json").absolutePath)
    // -Prclient.gametestOnly=clips runs only ClipsGameTest (the others return at once)
    (project.findProperty("rclient.gametestOnly") as String?)?.let { vmArg("-Drclient.gametestOnly=$it") }
    // -Prclient.testBack=tail_raccoon wears that back item in the test (e.g. a personal cosmetic not in catalog.json)
    (project.findProperty("rclient.testBack") as String?)?.let { vmArg("-Drclient.testBack=$it") }
    vmArg("-Drclient.clipsBench=" + rootProject.file("build/clips-bench.txt").absolutePath)
}
// Dev-only: extra mods to test against (e.g. OneConfig + polycompose + Kotlin from the launcher's performance
// bundle). Put the production jars AND their nested jars, flattened, in devmods/<version>/flat/ (see devmods/README.txt);
// Loom remaps them onto the dev runtime. Never shipped.
dependencies {
    val devFlat = rootProject.file("devmods/$mc/flat")
    if (devFlat.isDirectory) modLocalRuntime(fileTree(devFlat) { include("*.jar") })
}

// gradlew :<node>:dist  ->  ../dist/builds/rclient-<node>.jar
tasks.register<Copy>("dist") {
    group = "rclient"
    from(loomx.modJar.flatMap { it.archiveFile })
    into(rootProject.file("../dist/builds"))
    rename { "rclient-$mc.jar" }
}

// Pure renames between Minecraft versions (source is kept in 1.21.4 form).
stonecutter {
    replacements.string(current.parsed < "1.21.2") {
        replace(".location().getPath()", ".getLocation().getPath()")
        replace("level.getMinY()", "level.getMinBuildHeight()")
    }
    replacements.string(current.parsed >= "1.21.5") {
        replace("MobEffects.HEAL)", "MobEffects.INSTANT_HEALTH)")
    }
    replacements.string(current.parsed >= "1.21.9") {
        replace("world.isClientSide ", "world.isClientSide() ")
        replace("import net.minecraft.client.resources.PlayerSkin;", "import net.minecraft.world.entity.player.PlayerSkin;")
    }
    replacements.string(current.parsed >= "1.21.11") {
        replace("ResourceLocation", "Identifier")
        replace("import net.minecraft.Util;", "import net.minecraft.util.Util;")
    }
    replacements.string(current.parsed >= "26.1") {
        replace("GuiGraphics", "GuiGraphicsExtractor")
        replace("ctx.drawString(", "ctx.text(")
        replace("ctx.renderItem(", "ctx.item(")
        replace("ClickType", "ContainerInput")
        replace("handleInventoryMouseClick(", "handleContainerInput(")
        replace("keybinding.v1.KeyBindingHelper", "keymapping.v1.KeyMappingHelper")
        replace("KeyBindingHelper.registerKeyBinding(", "KeyMappingHelper.registerKeyMapping(")
        replace("KeyBindingHelper.getBoundKeyOf(", "KeyMappingHelper.getBoundKeyOf(")
        replace("ScreenEvents.afterRender(", "ScreenEvents.afterExtract(")
        replace("ScreenEvents.beforeRender(", "ScreenEvents.beforeExtract(")
        replace("public void render(", "public void extractRenderState(")
        replace("super.render(ctx", "super.extractRenderState(ctx")
        replace("public void renderBackground(", "public void extractBackground(")
        replace("super.renderBackground(ctx", "super.extractBackground(ctx")
        replace("renderEntityInInventoryFollowsMouse(", "extractEntityInInventoryFollowsMouse(")
        replace("@Inject(method = \"render\"", "@Inject(method = \"extractRenderState\"")
        replace("import net.minecraft.client.GuiMessage;", "import net.minecraft.client.multiplayer.chat.GuiMessage;")
    }
    replacements.string(current.parsed >= "26.2") {
        replace("mc.screen", "mc.gui.screen()")
        replace("mc.getOverlay()", "mc.gui.overlay()")
        replace("mc.setScreen(", "mc.gui.setScreen(")
        replace("minecraft.setScreen(", "minecraft.gui.setScreen(")
        replace("Items.LIME_STAINED_GLASS_PANE", "Items.STAINED_GLASS_PANE.lime()")
        replace("Items.GREEN_STAINED_GLASS_PANE", "Items.STAINED_GLASS_PANE.green()")
    }
    replacements.string(current.parsed >= "26.3") {
        replace("InputConstants.Type.KEYSYM", "InputConstants.Type.KEYBOARD")
        replace("ps.mulPose(Axis.", "ps.rotate(Axis.")
        replace("ps.mulPose(new Quaternionf()", "ps.rotate(new Quaternionf()")
        replace(".swing(InteractionHand.MAIN_HAND)", ".swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false)")
    }
    replacements.string(current.parsed >= "26.1") {
        replace("PayloadTypeRegistry.playS2C()", "PayloadTypeRegistry.clientboundPlay()")
        replace("PayloadTypeRegistry.playC2S()", "PayloadTypeRegistry.serverboundPlay()")
    }
}
