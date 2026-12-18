
//import gg.essential.gradle.multiversion.StripReferencesTransform.Companion.registerStripReferencesAttribute
import gg.essential.gradle.util.*
//import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    // Apply the multi-version plugin, this does all the configuration necessary for the preprocessor to
    // work. In particular it also applies `com.replaymod.preprocess`.
    // In addition it primarily also provides a `platform` extension which you can use in this build script
    // to get the version and mod loader of the current project.
    id("gg.essential.multi-version")
    // If you do not care too much about the details, you can just apply essential-gradle-toolkits' defaults for
    // Minecraft, fabric-loader, forge, mappings, etc. versions.
    // You can also overwrite some of these if need be. See the `gg.essential.defaults.loom` README section.
    // Otherwise you'll need to configure those as usual for (architectury) loom.
    id("gg.essential.defaults")

    id("me.modmuss50.mod-publish-plugin") version "2.2.0" // https://modmuss50.github.io/mod-publish-plugin/#changelog
}

//tasks.compileKotlin.setJvmDefault("all")
//tasks.withType<KotlinCompile> {
//    kotlinOptions {
//        languageVersion = "1.9"
//        apiVersion = "1.9"
//    }
//}

repositories {
    mavenCentral()
    // only Modrinth mods come from here, and only from here, so their lookups skip the other repositories
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") }
        filter { includeGroup("maven.modrinth") }
    }
    maven("https://maven.terraformersmc.com/")

    // Create dependencies
    maven("https://maven.createmod.net") // Create, Ponder, Flywheel

    // Create fabric dependencies
    maven("https://mvn.devos.one/snapshots") // Create and several dependencies
    maven("https://maven.tterrag.com/") // Flywheel
    maven("https://mvn.devos.one/releases/")
    maven("https://raw.githubusercontent.com/Fuzss/modresources/main/maven/")
    maven("https://maven.jamieswhiteshirt.com/libs-release")
    maven("https://maven.ithundxr.dev/mirror") {
        content { includeGroupByRegex("com\\.tterrag\\.registrate.*") }
    }
    // CurseForge only mods, see COMPATIBILITY TEST MODS
    exclusiveContent {
        forRepository { maven("https://www.cursemaven.com") }
        filter { includeGroup("curse.maven") }
    }
}

val mcVersion = platform.mcVersion
val modVersion = properties["mod_version"].toString()

// TerraFirmaCraft, only built for Forge 1.20.1 and NeoForge 1.21.1, see MOD DEPENDENCIES
val TFC_1_20_1_FORGE = "maven.modrinth:terrafirmacraft:h5kAR6P0" // 3.2.30
val TFC_1_21_1_NEOFORGE = "maven.modrinth:terrafirmacraft:zM6ZmilV" // 4.2.16

base.archivesName.set("flowing_fluids-$modVersion-${project.name}")

val manuallyAccessTransform = mcVersion >= 26_00_00 && platform.isForgeLike
val accessWidener = "flowing_fluids_" + when {
    mcVersion >= 26_04_00 -> 15
    mcVersion >= 26_03_00 -> 14
    mcVersion >= 26_01_00 -> 13
    mcVersion >= 1_21_09 -> 12
    mcVersion >= 1_21_06 -> 11
    mcVersion >= 1_21_05 -> 10
    mcVersion >= 1_21_04 -> 9
    mcVersion >= 1_21_02 -> 8
    mcVersion >= 1_21_00 -> 7
    mcVersion >= 1_20_06 -> 6
    mcVersion >= 1_20_04 -> 5
    mcVersion >= 1_20_02 -> 4
    mcVersion >= 1_20_01 -> 3
    else -> throw IllegalStateException("Unsupported version: $mcVersion")
} + ".accesswidener"

//val common = registerStripReferencesAttribute("common") {
//    excludes.add("net.minecraft")
//}

dependencies {
    // If you are depending on a multi-version library following the same scheme as the Essential libraries (that is
    // e.g. `elementa-1.8.9-forge`), you can `toString` `platform` directly to get the respective artifact id.
//    api("gg.essential:elementa:710")


    // universalcraft neoforge is just forge currently
//    val ucVer =
//        if(platform.isNeoForge) platform.toString().replace("neo","")
//        else platform.toString()
//
//    compileOnly("gg.essential:universalcraft-$ucVer:415"){
//        // Setting the attribute to `true` will cause the transformer to apply to this specific artifact
//        attributes { attribute(common, true) }
//    }
//    compileOnly("gg.essential:elementa:710"){
//        attributes { attribute(common, true) }
//    }
//    compileOnly("gg.essential:vigilance:306"){
//        attributes { attribute(common, true) }
//        exclude(group = "gg.essential", module = "elementa")
//    }
//
//    implementation(include("gg.essential:elementa:710")!!)
//    implementation(include("gg.essential:universalcraft-$ucVer:415")!!)
//    implementation(include("gg.essential:vigilance:306")!!)

    //region MOD DEPENDENCIES

    fun modImpl(modPrefix: String, vararg versions: Pair<Int, String?>): Boolean {
        for ((versionMC, versionMod) in versions) {
            if (platform.mcVersion >= versionMC) {
                if (versionMod != null) {
                    modImplementation("$modPrefix$versionMod") {
                        exclude("net.fabricmc.fabric-api")
                        isTransitive = true
                    }
                    return true
                }
                break
            }
        }
        return false
    }

    fun ver(fabric: String?, forge: String?, neoforge: String?): String? = when {
        platform.isFabric -> fabric
        platform.isForge -> forge
        else -> neoforge
    }

    infix fun String.setVar(enabled: Boolean) = preprocess.vars.put(this, if (enabled) 1 else 0)

    "SODIUM" setVar (
            modImpl("maven.modrinth:sodium:",
                260400 to ver("Q5eO2uNw", null,  "dlZOrj9H"),
                260300 to ver("tFcTKXDx", null,  "2R9btaY6"),
                260200 to ver("2Yom1N68", null,  "KHPycol7"),
                260100 to ver("Amr4VcZo", null,  "Fg5Mk6Y3"),
                12109 to ver("sFfidWgd", null,  "PdQpfqPZ"),
                12106 to ver("7pwil2dy", null,  "q6wdZywr"),
                12105 to ver("fVbw1C7i", null,  "dfyNHRhw"),
                12104 to ver("c3YkZvne", null,  "XgEfENfn"),
                12103 to ver("rLBgU2jc", null,  "M0CXIL7c"),
                12100 to ver("u1OEbNKx", null,  null),
                12006 to ver("OwLQelEI", null,  null),
                12004 to ver("4GyXKCLd", null,  null),
                12002 to ver("pmgeU5yX", null,  null),
                12000 to ver("ygf8cVZg", null,  null),
            ) or modImpl("maven.modrinth:embeddium:", // forge sodium port
                12002 to null,
                12000 to ver(null, "UTbfe5d1", null),
            )
        )

    // CREATE #https://wiki.createmod.net/developers/
    if (platform.isFabric && mcVersion == 12001) {
        modImplementation("com.simibubi.create:create-fabric:6.0.8.1+build.1744-mc1.20.1") {
        }
        preprocess.vars.put("CREATE", 1)
    } else if (platform.isForge && mcVersion == 12001) {
        modImplementation("com.simibubi.create:create-1.20.1:6.0.8-289:slim") { isTransitive = false }
        modImplementation("net.createmod.ponder:Ponder-Forge-1.20.1:1.0.91")
//        modImplementation("com.tterrag.registrate:Registrate:MC1.20-1.3.3")
        modImplementation("dev.engine-room.flywheel:flywheel-forge-1.20.1:1.0.5")
        preprocess.vars.put("CREATE", 1)
    } else if (platform.isNeoForge && mcVersion == 12100) {
        modImplementation("com.simibubi.create:create-1.21.1:6.0.10-280:slim") { isTransitive = false }
        implementation("net.createmod.ponder:ponder-neoforge:1.0.82+mc1.21.1")
//        modImplementation("com.tterrag.registrate:Registrate:MC1.21-1.3.0+67")
        modImplementation("dev.engine-room.flywheel:flywheel-neoforge-1.21.1:1.0.6")
        preprocess.vars.put("CREATE", 1)
    } else {
        preprocess.vars.put("CREATE", 0)
    }

    // TERRAFIRMACRAFT, compiled against for the compatibility with its fluids, see MixinTFCMixingFluid and
    // FFTerraFirmaCraft. Only on the classpath of the game tests at runtime, see COMPATIBILITY TEST MODS, as it needs
    // Patchouli to load, and changes the world too much for the regular dev runs
    // https://modrinth.com/mod/terrafirmacraft
    val terraFirmaCraft = when {
        platform.isForge && mcVersion == 1_20_01 -> TFC_1_20_1_FORGE
        platform.isNeoForge && mcVersion == 1_21_00 -> TFC_1_21_1_NEOFORGE
        else -> null
    }
    if (terraFirmaCraft != null) modCompileOnly(terraFirmaCraft) { isTransitive = false }
    preprocess.vars.put("TFC", if (terraFirmaCraft != null) 1 else 0)


    if (platform.isFabric) {
        val fab = when {
            mcVersion >= 26_04_00 -> "0.169.2+26.4"
            mcVersion >= 26_03_00 -> "0.168.0+26.3"
            mcVersion >= 26_02_00 -> "0.154.2+26.2"
            mcVersion >= 26_01_00 -> "0.143.14+26.1"
            mcVersion >= 1_21_11 -> "0.141.7+1.21.11"
            mcVersion >= 1_21_09 -> "0.133.14+1.21.9"
            mcVersion >= 1_21_06 -> "0.128.2+1.21.6"
            mcVersion >= 1_21_05 -> "0.128.2+1.21.5"
            mcVersion >= 1_21_04 -> "0.119.4+1.21.4"
            mcVersion >= 1_21_02 -> "0.114.1+1.21.3"
            mcVersion >= 1_21_00 -> "0.102.0+1.21"
            mcVersion >= 1_20_06 -> "0.100.8+1.20.6"
            mcVersion >= 1_20_04 -> "0.97.3+1.20.4"
            mcVersion >= 1_20_02 -> "0.91.6+1.20.2"
            mcVersion >= 1_20_00 -> "0.92.6+1.20.1"
            else -> null
        }
//        setOf(
//            "fabric-command-api-v2",
//            "fabric-networking-api-v1",
//            "fabric-item-api-v1",
//            "fabric-block-api-v1",
//            "fabric-block-view-api-v2", // doesnt work not sure why just gonna depend on the full api
//        ).forEach {
//            modImplementation(fabricApi.module(it, fab))
//        }

         modImplementation("net.fabricmc.fabric-api:fabric-api:$fab")

//        modImpl("maven.modrinth:modmenu:",
//            12105 to "R7uVB42W",
//            12102 to "PcJvQYqu",
//            12100 to "9FL4cmP7",
//            12006 to "mtTzRMV2",
//            12004 to "sjtVVlsA",
//            12002 to "TwfjidT5",
//            12000 to "RTFDnTKf",
//        )
    }

    //endregion

    if (platform.isNeoForge && mcVersion < 12002) { // NeoForge 20.2.84+ added it themselves
        include("io.github.llamalad7:mixinextras-neoforge:0.4.1:slim")
    }
    if (platform.isForge) {
        compileOnly(annotationProcessor("io.github.llamalad7:mixinextras-common:0.4.1")!!)
        implementation(include("io.github.llamalad7:mixinextras-forge:0.4.1")!!)
    }

    implementation("com.demonwav.mcdev:annotations:2.1.0")

}

tasks.processResources {
    // Expansions are already set up for `version` (or `file.jarVersion`) and `mcVersionStr`.
    // You do not need to set those up manually.
}

loom {
    // If you need to use a tweaker on legacy (1.12.2 and below) forge:
//    if (platform.isLegacyForge) {
//        launchConfigs.named("client") {
//            arg("--tweakClass", "gg.essential.loader.stage0.EssentialSetupTweaker")
//            // And maybe a core mod?
//            property("fml.coreMods.load", "com.example.asm.CoreMod")
//        }
//    }
//    // Mixin on forge? (for legacy forge you will still need to register a tweaker to set up mixin)


    accessWidenerPath = project.parent!!.file("src/main/resources/$accessWidener")

    if (isForge) {
        forge {
            mixinConfig("flowing_fluids.mixins.json")
            // And maybe an access transformer?
            // Though try to avoid these, cause they are not automatically translated to Fabric's access widener
            //accessTransformer(project.parent!!.file("src/main/resources/flowing_fluids.access"))
            convertAccessWideners = true

        }
    }
//    if (isNeoForge) {
//        neoForge { }
//    }
}

loom.noServerRunConfigs()

if (!platform.isFabric) {
    // Loom's launch config task uses Task.project while running on Forge and NeoForge, which the configuration cache
    // does not allow. Marked, Gradle runs the dev and game test runs that need it without the configuration cache,
    // rather than failing them. Builds still use it
    tasks.withType<net.fabricmc.loom.task.launch.GenerateDLIConfigTask>().configureEach {
        notCompatibleWithConfigurationCache("Loom's GenerateDLIConfigTask uses Task.project at execution time")
    }
}

if (platform.isUnobfuscated) {
    tasks.jar {
        if (platform.isForge) {
            // architectury loom only adds this during remapJar, which unobfuscated versions skip
            manifest.attributes("MixinConfigs" to "flowing_fluids.mixins.json")
        }
    }
} else {
    tasks.named<net.fabricmc.loom.task.RemapJarTask>("remapJar") {
        injectAccessWidener = true
        if (!platform.isFabric) atAccessWideners.add(accessWidener)
    }
}

tasks.processResources {
    // copied into locals, as the configuration cache cannot store lambdas that use this script's own values
    val version = modVersion
    val aw = accessWidener
    val excludeAw = manuallyAccessTransform
    val isFabric = platform.isFabric
    val isForge = platform.isForge
    val isNeoForge = platform.isNeoForge
    val logoKey = if (mcVersion >= 26_04_00) "iconFile" else "logoFile"
    val oldNeoForgeToml = isNeoForge && mcVersion < 12005

    inputs.property("project_version", version)
    inputs.property("access_widener", aw)
    inputs.property("exclude_access_widener", excludeAw)
    inputs.property("loader", platform.loaderStr)
    inputs.property("logo_key", logoKey)
    filesMatching("fabric.mod.json") {
        expand(mapOf(
            "version" to version,
            "access" to aw
        ))
    }
    filesMatching("META-INF/mods.toml") {
        if (isNeoForge || isFabric) {
            exclude()
        } else {
            expand(mapOf("version" to version))
        }
    }
    filesMatching("META-INF/neoforge.mods.toml") {
        if (isFabric || isForge) {
            exclude()
        } else {
            expand(mapOf(
                "version" to version,
                "logo_key" to logoKey
            ))
            if (oldNeoForgeToml) {
                // NeoForge still uses the old mods.toml name until 1.20.5
                name = "mods.toml"
            }
        }
    }
    filesMatching("flowing_fluids_*.accesswidener") {
        if (this.name != aw || excludeAw) this.exclude()
    }
}

tasks.register<Copy>("buildBulkJars") {
    dependsOn(tasks.build)

    // only this version's jar, so jars of older mod versions left in build/libs are not copied. build/libs is not
    // emptied, as that would make `build` rebuild every jar the next time
    from(
        if (platform.isUnobfuscated) tasks.jar.flatMap { it.archiveFile }
        else tasks.named<net.fabricmc.loom.task.RemapJarTask>("remapJar").flatMap { it.archiveFile }
    )
    into(rootDir.resolve("jars"))
}

private val versionRangeMap: Map<String, Array<String>> = mapOf(
    "26.1"   to arrayOf("26.1", "26.1.1", "26.1.2"),
    "1.21.9" to arrayOf("1.21.9", "1.21.10"),
    "1.21.6" to arrayOf("1.21.6", "1.21.7", "1.21.8"),
    "1.21.3" to arrayOf("1.21.3", "1.21.2"),
    "1.21"   to arrayOf("1.21", "1.21.1"),
    "1.20.1" to arrayOf("1.20.1", "1.20")
)

private val String.versionRange: Array<String>
    get() = versionRangeMap[this] ?: arrayOf(this)

private fun changelog(): String? {
    val lines = rootProject.rootDir.resolve("CHANGELOG.MD").readText(Charsets.UTF_8).lines()
    val sb = StringBuilder()
    var inside = false

    for (rawLine in lines) {
        val line = rawLine.trim()
        if (line.startsWith("[")) {
            if (line == "[$modVersion]") {
                inside = true
                continue
            } else if (inside) {
                // we've reached the next header after the section we wanted
                break
            } else {
                // if first header wasn't the requested one
                break
            }
        }
        if (inside && line.isNotBlank()) {
            sb.append(line).append("\n")
        }
    }

    if (sb.isEmpty()) return null

    return sb.toString()
}

publishMods {
//    dryRun.set(mcVersion > 26_03_00)

    var changelogStr = changelog() ?: return@publishMods

    // https://modmuss50.github.io/mod-publish-plugin/
    file.set(
        (if (platform.isUnobfuscated) tasks.jar
        else tasks.named<net.fabricmc.loom.task.RemapJarTask>("remapJar"))
            .get().archiveFile
    )
    changelog.set(changelogStr)
    type.set(STABLE)
    val ver = "$modVersion-${platform.loaderStr}-${platform.mcVersionStr}"
    version.set(ver)
    when {
        platform.isFabric -> {
            modLoaders.add("fabric")
            modLoaders.add("quilt")
        }
        platform.isForge -> {
            modLoaders.add("forge")
        }
        platform.isNeoForge -> {
            modLoaders.add("neoforge")
        }
        else -> {
            throw UnsupportedOperationException()
        }
    }

    displayName.set(ver)

    curseforge {
        projectId.set("1108809")
        projectSlug.set("flowing-fluids")
        accessToken.set(providers.environmentVariable("CURSEFORGE_TOKEN"))
        minecraftVersions.addAll(*platform.mcVersionStr.versionRange)
        //if (platform.isFabric) requires("fabric-api")
        client.set(true)
        server.set(true)
    }
    modrinth {
        projectId.set("s1I3BT95")
        accessToken.set(providers.environmentVariable("MODRINTH_TOKEN"))
        minecraftVersions.addAll(*platform.mcVersionStr.versionRange)
    }
}



//region 26.1+ NEO/FORGE ACCESS TRANSFORMER GENERATION

val generateAt by tasks.registering {
    val inputAw = rootDir.resolve("src/main/resources/$accessWidener")
    val outputDir = layout.buildDirectory.dir("generated/at")
    val outFile = outputDir.get().file("META-INF/accesstransformer.cfg").asFile
    inputs.file(inputAw)
    outputs.dir(outputDir)

    // everything the task runs is in here, as the configuration cache cannot store actions that use this script's
    // own functions or values
    doLast {
        // each access widener line, e.g. `accessible method net/minecraft/Foo bar ()V`, as an access transformer line
        val atLines = inputAw.absoluteFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("accessWidener") }
            .map { line ->
                val parts = line.split(" ")
                val prefix = when (parts[0]) {
                    "accessible" -> "public"
                    "extendable", "mutable" -> "public-f"
                    else -> error("Unknown access: ${parts[0]}")
                }
                val owner = parts[2].replace('/', '.')
                when (parts[1]) {
                    "class" -> "$prefix $owner"
                    "method" -> "$prefix $owner ${parts[3]}${parts[4]}"
                    "field" -> "$prefix $owner ${parts[3]}"
                    else -> error("Unknown type: ${parts[1]}")
                }
            }

        outFile.parentFile.mkdirs()
        outFile.writeText(atLines.joinToString("\n"))
    }
}

// Added to the processed resources rather than to the main source set's resources, as Loom fails to set up Minecraft
// if it finds an access transformer there while configuring. The jar and the dev runs get it from the processed
// resources either way
if (manuallyAccessTransform) tasks.processResources { from(generateAt) }
//endregion

//region COMPATIBILITY TEST MODS

// Other mods that are only loaded in this version's game test run (see GAME TESTS), to confirm Flowing Fluids still
// loads and works alongside them. They are not compiled against, are not part of the built jar, and are not loaded by
// the regular dev runs such as runClient.
// Entries for versions whose game tests do not run, such as Forge 1.21.5 and 1.21.6, are not used.
// Each mod maps the version projects it is tested with to the maven coordinate of its build for that version:
//   Modrinth:   "maven.modrinth:<project slug or id>:<version id>"
//   CurseForge: "curse.maven:<project slug>-<project id>:<file id>"   (https://www.cursemaven.com)
val compatibilityTestMods: List<String> = listOf<Map<String, String>>(
    // Waterlogged Redstone, replaces vanilla redstone blocks with waterloggable ones, issue #203
    // https://www.curseforge.com/minecraft/mc-mods/waterlogged-redstone
    mapOf(
        "1.20.1-forge" to "curse.maven:waterlogged-redstone-468618:5303910", // 1.14.2
    ),
    // Just Redstone Waterlog, makes vanilla redstone blocks waterloggable with mixins
    // https://modrinth.com/mod/jrw
    "maven.modrinth:jrw:".let { jrw -> mapOf(
        // 1.1.0
        "26.3-fabric" to "${jrw}MqSzqWps", "26.3-forge" to "${jrw}TWhvIPak", "26.3-neoforge" to "${jrw}IJR9oUd2",
        "26.2-fabric" to "${jrw}st0FUuvi", "26.2-forge" to "${jrw}x4GzvtMp", "26.2-neoforge" to "${jrw}AS7Ne9yI",
        "26.1-fabric" to "${jrw}63PcfggA", "26.1-forge" to "${jrw}x2JTxUIP",
        "1.21.11-fabric" to "${jrw}kiGW1w1D", "1.21.11-forge" to "${jrw}o8oHbEoE",
        "1.21.9-fabric" to "${jrw}RJHzngwc", "1.21.9-forge" to "${jrw}3vG1vuM3",
        "1.21.6-fabric" to "${jrw}9ChPUJE3", "1.21.6-forge" to "${jrw}evpYcCAg",
        "1.21.5-fabric" to "${jrw}rSEz2TkO", "1.21.5-forge" to "${jrw}93YMK19W",
        "1.21.4-fabric" to "${jrw}BvF1gxUv", "1.21.4-forge" to "${jrw}sh3KNGRS",
        "1.21.3-fabric" to "${jrw}hlwoscRp", "1.21.3-forge" to "${jrw}KdroqCur",
        "1.21-fabric" to "${jrw}Wd8iHOtH", "1.21-forge" to "${jrw}Ofd701MH",
        "1.20.1-fabric" to "${jrw}Qp6ufulL", "1.20.1-forge" to "${jrw}Ockbt2Up",
        // 1.0.2, released as Simple Waterloggable Redstone, the newest build for these NeoForge versions
        "26.1-neoforge" to "${jrw}EUqini1L",
        // not on NeoForge 1.21.9 and 1.21.11, where this build fails to load: it calls FMLLoader.isProduction() as a
        // static method, which it no longer is there
        "1.21.6-neoforge" to "${jrw}101F2kLm", "1.21.5-neoforge" to "${jrw}101F2kLm",
        "1.21.4-neoforge" to "${jrw}101F2kLm", "1.21.3-neoforge" to "${jrw}101F2kLm",
        "1.21-neoforge" to "${jrw}u03VurWe",
    ) },
    // FerriteCore, replaces the lookups block states use to find each other, which leveled waterlogging relies on to
    // skip the impossible dry states, see MixinStateHolder. Its fast map changed in 1.21.5 and again in 26.1
    // https://modrinth.com/mod/ferrite-core
    "maven.modrinth:ferrite-core:".let { fc -> mapOf(
        "26.4-fabric" to "${fc}d5ddUdiB",    // 9.0.0
        "1.21.11-fabric" to "${fc}Ii0gP3D8", // 8.2.0
        "1.21-neoforge" to "${fc}x7kQWVju",  // 7.0.3
        "1.20.1-forge" to "${fc}DG5Fn9Sz",   // 6.0.1
    ) },
    // ModernFix, builds block state caches lazily, which skips the fluid state Flowing Fluids gives partially
    // waterlogged states as their cache is built, see MixinBlockState. Only built for NeoForge 1.21.1, NeoForge 26.1.2
    // and Forge 1.20.1 now, and the 26.1 projects use 26.1
    // https://modrinth.com/mod/modernfix
    "maven.modrinth:modernfix:".let { mf -> mapOf(
        "1.21-neoforge" to "${mf}bxqTIGhS", // 5.28.0+mc1.21.1
        "1.20.1-forge" to "${mf}bN1zN6sT",  // 5.28.9+mc1.20.1
    ) },
    // TerraFirmaCraft, whose water like fluids (salt, spring and river water, brine, dyes...) override the fluid tick
    // Flowing Fluids replaces, see TerraFirmaCraftTests, issues #14, #128, #129 and #161. Compiled against too, see MOD
    // DEPENDENCIES
    mapOf(
        "1.21-neoforge" to TFC_1_21_1_NEOFORGE,
        "1.20.1-forge" to TFC_1_20_1_FORGE,
    ),
    // Patchouli, which TerraFirmaCraft needs to load
    // https://modrinth.com/mod/patchouli
    "maven.modrinth:patchouli:".let { p -> mapOf(
        "1.21-neoforge" to "${p}BIogJv2D", // 1.21.1-93-neoforge
        "1.20.1-forge" to "${p}94dtOLgZ",  // 1.20.1-85-forge
    ) },
).mapNotNull { it[project.name] }

//endregion

//region GAME TESTS

// In-world tests of the fluid simulation, run on a headless server with the mod and its mixins applied, using
// Fabric API's game test module (see fabric-gametest-api-v1) on Fabric, and the loader's game test server on Forge and
// NeoForge. Every version has a `gametest` source set, preprocessed from src/gametest like main is, so the tests run on
// every Minecraft version and loader, except Forge 1.21.5 and 1.21.6, whose game test server only starts a regular
// server. The game test APIs changed in 1.21.5, see LegacyGameTests for how older versions run them, and
// ForgeGameTests and NeoForgeGameTests for how those loaders run them.
// Nothing in `build`/`check`/`jar` depends on the source set: its sources are only preprocessed and compiled when a
// game test run asks for them, so regular builds take no longer. Run them with:
//   ./gradlew :1.21.9-fabric:runGameTest     one version
//   ./gradlew runAllGameTests --continue     every fabric and neoforge version and the forge versions that pass, one
//                                            after another, see root.gradle.kts
// A JUnit style report is written to versions/<version>/build/gametest/report.xml
// Forge runs them on its own game test server, which in 1.21.5 and 1.21.6 only starts a regular server
val hasGameTests = !platform.isForge || mcVersion < 1_21_05 || mcVersion >= 1_21_07
if (hasGameTests) {
    val main = sourceSets.main.get()
    val gametest = sourceSets.create("gametest")
    // the preprocessor points every other version at the sources it generates from the version before it
    if (rootDir.resolve("versions/mainProject").readText().trim() == project.name) {
        gametest.java.setSrcDirs(listOf(rootDir.resolve("src/gametest/java")))
        gametest.resources.setSrcDirs(listOf(rootDir.resolve("src/gametest/resources")))
    }
    // Loom puts Minecraft and the remapped mods on main's classpaths, so reuse those. The preprocessor resolves the
    // configuration of the version before it, to read the sources it converts, so that needs them too.
    gametest.compileClasspath += main.output
    gametest.runtimeClasspath += main.output
    configurations.named(gametest.compileClasspathConfigurationName) { extendsFrom(configurations.compileClasspath.get()) }
    configurations.named(gametest.runtimeClasspathConfigurationName) { extendsFrom(configurations.runtimeClasspath.get()) }
    if (!platform.isFabric) {
        // Sodium is client only, Fabric leaves it out of the server by itself but NeoForge starts its graphics
        // bootstrap on the test server too, which crashes without the client's libraries
        gametest.runtimeClasspath = gametest.runtimeClasspath.filter { !it.name.startsWith("sodium") }
    }
    if (platform.isForge && mcVersion == 1_20_01) {
        // Create's slim jar leaves out Registrate, which it needs to load, and CreatePipeTests is not ported to Forge's
        // fluid API, so the test server runs without Create
        val notOnTestServer = listOf("create-", "Ponder-", "flywheel-")
        gametest.runtimeClasspath = gametest.runtimeClasspath.filter { file -> notOnTestServer.none { file.name.startsWith(it) } }
    }
    if (platform.isForge && mcVersion >= 1_21_00) {
        // Forge loads every library as a module from 1.21, and Loom's log4j helper exports a package Forge's own
        // terminalconsoleappender does, which stops the server from starting. Forge configures log4j itself anyway
        gametest.runtimeClasspath = gametest.runtimeClasspath.filter { !it.name.startsWith("fabric-log4j-util") }
    }
    if (platform.isForge && mcVersion >= 1_21_00) {
        // Minecraft 1.21 depends on jopt-simple 6, which Gradle then picks over the 5 Forge's launcher needs, and 6
        // names its module differently, so the launcher cannot find it. Forge's own installs keep 5
        configurations.named(gametest.runtimeClasspathConfigurationName) {
            resolutionStrategy.force("net.sf.jopt-simple:jopt-simple:5.0.4")
        }
    }
    if (platform.isForge && platform.isUnobfuscated) {
        // Architectury's services translate names from the mappings Loom gives them, and Loom gives them none where
        // Minecraft is not obfuscated, so they fail, and Forge then rejects every access transformer line
        val remappingServices = listOf("architectury-naming-service", "architectury-mixin-remapper-service")
        gametest.runtimeClasspath = gametest.runtimeClasspath.filter { file -> remappingServices.none { file.name.startsWith(it) } }
    }
    if (platform.isNeoForge && mcVersion == 12100) {
        // Create's slim jar leaves out Registrate, which it registers everything with, so CreatePipeTests needs it to
        // run. Only the tests need it, so the mod's own build does not depend on Registrate's mirror
        dependencies { gametest.implementationConfigurationName("com.tterrag.registrate:Registrate:MC1.21-1.3.0+67") }
    }

    // the compatibility test mods, only on the game test run's classpath, remapped like other mods where Minecraft is
    // obfuscated
    val compatibilityTestModsConfiguration = if (platform.isUnobfuscated) {
        gametest.runtimeOnlyConfigurationName
    } else {
        loom.createRemapConfigurations(gametest)
        "modGametestRuntimeOnly"
    }
    dependencies {
        compatibilityTestMods.forEach { add(compatibilityTestModsConfiguration, it) { (this as ModuleDependency).isTransitive = false } }
    }

    // the test mod is a separate mod in the dev environment, alongside Loom's default `main` mod, the main source set.
    // Declaring the main mod again under another name would load its classes twice on Forge and NeoForge
    loom.mods {
        maybeCreate("main").sourceSet(main)
        register("flowing_fluids_gametest") { sourceSet(gametest) }
    }
    if (platform.isForge && mcVersion >= 1_21_00) {
        // From 1.21 Forge joins the folders of each mod in the dev environment into one, then reads that one's module
        // name from its own name, which is blank, so it fails to start. Forge's MDK puts the resources in with the
        // classes so each mod is a single folder, and so does this
        main.output.setResourcesDir(main.java.destinationDirectory)
        gametest.output.setResourcesDir(gametest.java.destinationDirectory)
    }

    // the test mod has the metadata of every loader, like the main mod. Forge and NeoForge read the test classes from
    // the fabric.mod.json, so that stays, see TestClasses. Fabric API has the empty test structure on Fabric.
    tasks.named<ProcessResources>(gametest.processResourcesTaskName) {
        if (!platform.isForge) exclude("META-INF/mods.toml")
        if (!platform.isNeoForge) exclude("META-INF/neoforge.mods.toml")
        if (platform.isFabric) exclude("data/flowing_fluids_gametest/structure/**")
        // Forge only loads a mod's data with one, the other loaders make their own
        if (!platform.isForge) exclude("pack.mcmeta")
        if (mcVersion < 1_21_00) {
            // structures were in a `structures` folder before 1.21
            filesMatching("data/flowing_fluids_gametest/structure/**") { path = path.replace("/structure/", "/structures/") }
            includeEmptyDirs = false
        }
    }

    if (platform.isForge && mcVersion >= 1_21_05) {
        // Forge has no way to register test instances in code, so they are written into the test mod's data, see
        // ForgeTestInstances. It reads the test classes from the test mod's fabric.mod.json, taken from the sources so
        // this does not depend on the resources it adds to
        val testInstances = layout.buildDirectory.dir("generated/gametestInstances")
        val generateTestInstances = tasks.register<JavaExec>("generateGameTestInstances") {
            description = "Writes the test instance of each game test, which Forge cannot register in code."
            classpath(gametest.output.classesDirs, main.output, rootDir.resolve("src/gametest/resources"),
                configurations.named(gametest.runtimeClasspathConfigurationName))
            mainClass.set("traben.flowing_fluids.gametest.ForgeTestInstances")
            val outputDir = testInstances.get().asFile
            // the game's logging writes a logs folder into the working directory
            workingDir = layout.buildDirectory.dir("tmp/generateGameTestInstances").get().asFile
            args(outputDir.absolutePath)
            inputs.files(gametest.output.classesDirs)
            outputs.dir(outputDir)
            doFirst { outputDir.deleteRecursively(); workingDir.mkdirs() }
        }
        tasks.named<ProcessResources>(gametest.processResourcesTaskName) { from(generateTestInstances) }
    }

    // each run starts from a fresh world, this also removes the previous report
    val deleteGameTestRunDir = tasks.register<Delete>("deleteGameTestRunDir") {
        delete(layout.buildDirectory.dir("gametest"))
    }

    // logs a line per test from the report, runs after runGameTest even when tests fail
    val gameTestReport = layout.buildDirectory.file("gametest/report.xml").get().asFile
    val printGameTestResults = tasks.register("printGameTestResults") {
        description = "Logs the result of each game test from the last run's report."
        group = "verification"
        doLast {
            // a server that fails to start can still exit with 0, so a run without results fails here
            if (!gameTestReport.exists()) {
                throw GradleException("No game test report was written, expected at: ${gameTestReport.absolutePath}")
            }
            val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(gameTestReport)
            val cases = doc.getElementsByTagName("testcase")
            val lines = (0 until cases.length).map { i ->
                val case = cases.item(i) as org.w3c.dom.Element
                // this mod's tests are shown without their namespace, others (e.g. vanilla's always_pass) keep it
                val name = case.getAttribute("name").removePrefix("flowing_fluids_gametest:")
                fun child(tag: String) = case.getElementsByTagName(tag).item(0) as org.w3c.dom.Element?
                val failure = child("failure")
                val skipped = child("skipped")
                when {
                    failure != null -> "FAIL  $name: ${failure.getAttribute("message")}"
                    skipped != null -> "SKIP  $name: ${skipped.getAttribute("message")}"
                    else -> "PASS  $name"
                }
            }.sortedBy { it.substring(6) }
            val failed = lines.count { it.startsWith("FAIL") }
            val skipped = lines.count { it.startsWith("SKIP") }
            logger.lifecycle("Game test results:")
            lines.forEach { logger.lifecycle("  $it") }
            logger.lifecycle("${lines.size - failed - skipped} passed, $failed failed" + (if (skipped > 0) ", $skipped skipped" else ""))
            logger.lifecycle("Report: ${gameTestReport.absolutePath}")
            if (lines.isEmpty()) throw GradleException("No game tests were run, see the report: ${gameTestReport.absolutePath}")
        }
    }

    // The run is added after Loom's own afterEvaluate has set up Minecraft. Loom creates a run's task as soon as the run
    // is added, and IntelliJ reads that task's JVM arguments when running it from the IDE, which needs Minecraft set up.
    // It is configured before being added, as Loom also reads the run's environment then.
    afterEvaluate {
        loom.runs.add(objects.newInstance(net.fabricmc.loom.configuration.ide.RunConfigSettings::class.java, project, "gameTest").apply {
            if (platform.isFabric) {
                server()
                property("fabric-api.gametest")
                property("fabric-api.gametest.report-file", gameTestReport.absolutePath)
            } else {
                // the loader's own game test server, which exits with the number of failed tests. Loom applies the
                // template's launch arguments and properties by the run's environment, the template's name in lower case
                environment("gametestserver")
                forgeTemplate("gameTestServer")
                if (mcVersion >= 1_21_05) {
                    programArgs("--report", gameTestReport.absolutePath, "--tests", "flowing_fluids_gametest:*")
                } else {
                    // before 1.21.5 the test mod sets up the report, and tests are filtered by their structure's namespace
                    property("flowing_fluids_gametest.report", gameTestReport.absolutePath)
                    property("${platform.loaderStr}.enabledGameTestNamespaces", "flowing_fluids_gametest")
                }
            }
            // several test servers run at once, see runAllGameTests, and without a limit each may take a quarter of the RAM
            vmArg("-Xmx3G")
            setConfigName("Game Test")
            source(gametest)
            runDir("build/gametest")
        })
        tasks.named("runGameTest") {
            dependsOn(deleteGameTestRunDir)
            if (!platform.isFabric && mcVersion < 1_21_05) {
                // before 1.21.5 Forge and NeoForge start the test server from the dedicated server's main, which wants the eula
                val eula = layout.buildDirectory.file("gametest/eula.txt").get().asFile
                doFirst { eula.parentFile.mkdirs(); eula.writeText("eula=true\n") }
                if (platform.isForge) {
                    // Forge also gives the test server the dedicated server's world, which server.properties makes a
                    // normal world with a random seed, rather than the flat world vanilla and NeoForge test in. The
                    // tests are built near the bottom of the world, so there they would be dug into the terrain, with
                    // aquifer water and lava lakes flooding in and no sky above them
                    val serverProperties = layout.buildDirectory.file("gametest/server.properties").get().asFile
                    doFirst { serverProperties.parentFile.mkdirs(); serverProperties.writeText("level-type=minecraft\\:flat\ngenerate-structures=false\n") }
                }
            }
            finalizedBy(printGameTestResults)
            description = "Runs the in-world game tests on a headless server."
            group = "verification"
        }
    }
}
//endregion
