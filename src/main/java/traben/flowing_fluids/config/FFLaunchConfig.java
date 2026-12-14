package traben.flowing_fluids.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

//#if FABRIC
import net.fabricmc.loader.api.FabricLoader;
//#elseif FORGE
//$$ import net.minecraftforge.fml.loading.FMLPaths;
//#else
//$$ import net.neoforged.fml.loading.FMLPaths;
//#endif

/**
 * Settings that are only read once, when the game launches, because they change the block state registry.
 * <p>
 * Stored apart from {@link FFConfig} in {@code config/flowing_fluids_launch.json}: these are read while vanilla blocks
 * are being constructed, long before the mod initialises, and they can't be changed by commands or synced from a
 * server, a change only applies after a restart. The client and server must use the same values, the client checks
 * this when it joins a server.
 * <p>
 * This class must not load {@link traben.flowing_fluids.FlowingFluids} or any other class of the mod that touches
 * Minecraft, it is first used from inside block construction.
 */
public final class FFLaunchConfig {

    public static final String FILE_NAME = "flowing_fluids_launch.json";

    public static final int DEFAULT_LEVELED_WATERLOGGING_MAX_BLOCK_STATES = 128;

    private static final Logger LOG = LoggerFactory.getLogger("flowing_fluids");

    private static volatile FFLaunchConfig instance;

    // written to the file to explain the setting, Gson keeps field order
    @SuppressWarnings("unused")
    private String _comment = "Only read when the game launches, restart to apply changes. The client and the server must use the same values."
            + " leveledWaterloggingMaxBlockStates: blocks with more block states than this (counted before Flowing Fluids adds its 8 water levels)"
            + " keep vanilla full-or-empty waterlogging, each leveled block has 4.5 times the block states, which costs memory in large modpacks."
            + " 0 disables leveled waterlogging for every block. Default " + DEFAULT_LEVELED_WATERLOGGING_MAX_BLOCK_STATES + ".";

    public int leveledWaterloggingMaxBlockStates = DEFAULT_LEVELED_WATERLOGGING_MAX_BLOCK_STATES;

    private FFLaunchConfig() {}

    public static FFLaunchConfig get() {
        FFLaunchConfig local = instance;
        if (local == null) {
            synchronized (FFLaunchConfig.class) {
                local = instance;
                if (local == null) {
                    local = load();
                    instance = local;
                }
            }
        }
        return local;
    }

    /** @return the state cap for leveled waterlogging, 0 when it is disabled for every block. */
    public static int leveledWaterloggingMaxBlockStates() {
        return get().leveledWaterloggingMaxBlockStates;
    }

    private static FFLaunchConfig load() {
        Path file = configDirectory().resolve(FILE_NAME);
        FFLaunchConfig config = null;
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                config = new GsonBuilder().setLenient().create().fromJson(reader, FFLaunchConfig.class);
                if (config == null) LOG.error("[Flowing Fluids] Launch config file [{}] is empty, using default settings.", FILE_NAME);
            } catch (Exception e) {
                LOG.error("[Flowing Fluids] Launch config file [{}] could not be read, using default settings: {}", FILE_NAME, e.toString());
            }
        }
        if (config == null) {
            config = new FFLaunchConfig();
        }
        config.validate();
        save(file, config);
        LOG.info("[Flowing Fluids] Launch config: leveled waterlogging {}.",
                config.leveledWaterloggingMaxBlockStates == 0
                        ? "disabled"
                        : "applies to waterloggable blocks with up to " + config.leveledWaterloggingMaxBlockStates + " block states");
        return config;
    }

    private void validate() {
        if (leveledWaterloggingMaxBlockStates < 0) leveledWaterloggingMaxBlockStates = 0;
    }

    private static void save(Path file, FFLaunchConfig config) {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                writer.write(gson.toJson(config));
            }
        } catch (Exception e) {
            LOG.error("[Flowing Fluids] Launch config file [{}] could not be saved: {}", FILE_NAME, e.toString());
        }
    }

    private static Path configDirectory() {
        //#if FABRIC
        return FabricLoader.getInstance().getConfigDir();
        //#else
        //$$ return FMLPaths.GAMEDIR.get().resolve(FMLPaths.CONFIGDIR.get());
        //#endif
    }
}
