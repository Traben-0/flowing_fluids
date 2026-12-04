package traben.flowing_fluids;

public class FlowingFluidsClient {

    public static void start() {

    }

    /**
     * @param spritePath the sprite's path, e.g. "block/water_flow"
     * @return true for flowing fluid textures, vanilla's water_flow and lava_flow and the usual modded fluid names
     */
    public static boolean isFlowingTexture(String spritePath) {
        return spritePath.endsWith("_flow") || spritePath.contains("flowing");
    }
}
