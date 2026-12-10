package traben.flowing_fluids;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import traben.flowing_fluids.config.FFConfig;
import traben.flowing_fluids.config.FFLaunchConfig;

public class FlowingFluidsClient {

    public static void start() {

    }

    /** Called on the client thread after a server's config was received and applied. */
    public static void onConfigSynced() {
        if (!checkServerBlockStatesMatch(FlowingFluids.config)) return;
        FFRiverFlowClient.onConfigSynced();
    }

    /**
     * Leveled waterlogging changes the block state registry, a client and server with different launch settings have
     * different block state ids, so blocks would show up wrong or crash the client. Disconnects with an explanation
     * when they differ.
     *
     * @return true if the server's block states match this client's
     */
    private static boolean checkServerBlockStatesMatch(FFConfig serverConfig) {
        int clientCap = FFLaunchConfig.leveledWaterloggingMaxBlockStates();
        int clientCount = FFWaterlogging.countBlocksWithLevelProperty();
        int serverCap = serverConfig.serverLeveledWaterloggingMaxBlockStates;
        int serverCount = serverConfig.serverBlocksWithWaterlogLevel;

        String reason;
        if (serverCap < 0) {
            reason = "The server is running an older version of Flowing Fluids, which can't confirm its block states match this client's.\n"
                    + "Use the same version of Flowing Fluids on the client and the server.";
        } else if (serverCap != clientCap) {
            reason = "The server's [leveledWaterloggingMaxBlockStates] launch setting is " + serverCap
                    + " but this client's is " + clientCap + ".\n"
                    + "Set the same value in config/" + FFLaunchConfig.FILE_NAME + " and restart the game.";
        } else if (serverCount != clientCount) {
            reason = "The server has " + serverCount + " blocks with leveled waterlogging but this client has " + clientCount + ".\n"
                    + "The client and the server must have the same mods that add waterloggable blocks.";
        } else {
            return true;
        }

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
