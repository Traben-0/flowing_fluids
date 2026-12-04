package traben.flowing_fluids.mixin.mixins;

//#if MC >= 1.21.11
//$$ import net.minecraft.client.renderer.texture.SpriteContents;
//$$ import net.minecraft.resources.Identifier;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$ import traben.flowing_fluids.FlowingFluidsClient;
//$$ import traben.flowing_fluids.mixin.FlowingTextureFlag;
//$$
//$$ /**
//$$  * Flags the animation states of flowing fluid textures, so {@link MixinSpriteTicker} can slow them down.
//$$  */
//$$ @Mixin(SpriteContents.class)
//$$ public abstract class MixinSpriteContents {
//$$
//$$     @Shadow public abstract Identifier name();
//$$
//$$     @Inject(method = "createAnimationState", at = @At("RETURN"))
//$$     private void ff$flagFlowingTexture(final CallbackInfoReturnable<SpriteContents.AnimationState> cir) {
//$$         if (cir.getReturnValue() instanceof FlowingTextureFlag flag) {
//$$             flag.ff$setFlowingTexture(FlowingFluidsClient.isFlowingTexture(name().getPath()));
//$$         }
//$$     }
//$$ }
//#else
import org.spongepowered.asm.mixin.Mixin;
import traben.flowing_fluids.mixin.CancelTarget;

// before 1.21.11 MixinSpriteTicker detects flowing textures itself
@Mixin(CancelTarget.class)
public abstract class MixinSpriteContents { }
//#endif
