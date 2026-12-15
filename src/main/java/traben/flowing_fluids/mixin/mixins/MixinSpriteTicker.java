package traben.flowing_fluids.mixin.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.mixin.FlowingTextureFlag;
//#if MC < 1.21.11
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.injection.Coerce;
import traben.flowing_fluids.FlowingFluidsClient;
//#endif

/**
 * Slows the animation of flowing fluid textures by the flowing_texture_speed setting, by skipping some of their
 * animation ticks.
 * <p>
 * From 1.21.11 the animation is driven by SpriteContents$AnimationState instead, which is flagged as it is created,
 * see {@link MixinSpriteContents}.
 */
//#if MC >= 1.21.11
//$$ @Mixin(targets = "net.minecraft.client.renderer.texture.SpriteContents$AnimationState")
//#else
@Mixin(targets = "net.minecraft.client.renderer.texture.SpriteContents$Ticker")
//#endif
public abstract class MixinSpriteTicker implements FlowingTextureFlag {

    //#if MC >= 1.21.11
    //$$ @Unique private static final String TICK = "tick";
    //#else
    @Unique private static final String TICK = "tickAndUpload";
    //#endif

    @Unique private boolean ff$isFlowingTexture = false;
    /** Fraction of an animation tick built up, a tick runs each time it reaches 1. */
    @Unique private float ff$tickProgress = 0;

    @Override
    public void ff$setFlowingTexture(final boolean flowing) {
        ff$isFlowingTexture = flowing;
    }

    //#if MC < 1.21.11
    /** Flags the ticker of a flowing fluid texture as it is created, by the sprite's name. */
    @Inject(method = "<init>", at = @At("RETURN"))
    private void ff$detectFlowingTexture(final SpriteContents contents, @Coerce final Object animationInfo,
                                         @Coerce final Object interpolationData, final CallbackInfo ci) {
        ff$isFlowingTexture = FlowingFluidsClient.isFlowingTexture(contents.name().getPath());
    }
    //#endif

    /**
     * Runs a flowing texture's animation tick only once {@code flowingTextureSpeed} worth of game ticks has built up, e.g.
     * every other tick at 0.5, holding the current frame in between.
     */
    @Inject(method = TICK, at = @At("HEAD"), cancellable = true)
    private void ff$slowFlowingTexture(final CallbackInfo ci) {
        if (!ff$isFlowingTexture) return;

        float speed = FlowingFluids.flowingTextureSpeed();
        if (speed >= 1) return;

        ff$tickProgress += speed;
        if (ff$tickProgress < 1) {
            // hold the current frame this tick
            ci.cancel();
            return;
        }
        ff$tickProgress -= 1;
    }
}
