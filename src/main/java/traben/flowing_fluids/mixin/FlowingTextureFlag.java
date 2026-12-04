package traben.flowing_fluids.mixin;

/**
 * Added to sprite animation tickers, marks the ones that animate a flowing fluid texture.
 */
public interface FlowingTextureFlag {
    void ff$setFlowingTexture(boolean flowing);
}
