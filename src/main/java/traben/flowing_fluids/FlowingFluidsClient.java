package traben.flowing_fluids;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import traben.flowing_fluids.config.FFConfig;

/** Client only logic of the mod, kept apart so the server never loads client classes. */
public class FlowingFluidsClient {

    /** Client initialisation, called by each loader's client entry point, currently nothing needs setting up. */
    public static void start() {

    }

    /** Called on the client thread after a server's config was received and applied. */
    public static void onConfigSynced() {
        if (!checkServerBlockStatesMatch(FlowingFluids.config)) return;
        FFRiverFlowClient.onConfigSynced();
    }

    /**
     * Disconnects with an explanation when the server's block states don't match this client's, see
     * {@link FFConfig#serverBlockStatesMismatch()}.
     *
     * @return true if the server's block states match this client's
     */
    private static boolean checkServerBlockStatesMatch(FFConfig serverConfig) {
        String reason = serverConfig.serverBlockStatesMismatch();
        if (reason == null) return true;

        FlowingFluids.error("- Server block states don't match this client: " + reason.replace('\n', ' '));
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            connection.getConnection().disconnect(Component.literal("[Flowing Fluids] Block states don't match the server.\n\n" + reason));
        }
        return false;
    }

    /**
     * @param spritePath the sprite's path, e.g. "block/water_flow"
     * @return true for flowing fluid textures, vanilla's water_flow and lava_flow and the usual modded fluid names
     */
    public static boolean isFlowingTexture(String spritePath) {
        return spritePath.endsWith("_flow") || spritePath.contains("flowing");
    }
}
