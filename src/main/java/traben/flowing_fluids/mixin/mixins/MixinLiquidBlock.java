package traben.flowing_fluids.mixin.mixins;


import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
//#if MC > 12001
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
//#endif
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FlowingFluids;


@Mixin(LiquidBlock.class)
public abstract class MixinLiquidBlock extends Block implements BucketPickup {

    @Shadow
    @Final
    protected FlowingFluid fluid;

    public MixinLiquidBlock() {
        //noinspection DataFlowIssue
        super(null);
    }




    /**
     * Remembers which water lava is reacting with, for {@link #ff$consumeLevelObsidianOrCobbleCreation}.
     * <p>
     * The water can't be used up here: lowering it updates its neighbours, which would run this lava's reaction again from
     * within this one, before the lava has been replaced, using up water twice and leaving cobblestone in place of obsidian.
     */
    @ModifyExpressionValue(method = "shouldSpreadLiquid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/material/FluidState;is(Lnet/minecraft/tags/TagKey;)Z"))
    // this is a real dodgey mixin target but any other way failed to grab the locals
    private boolean ff$findReactingWater(final boolean original,
                                         @Local(ordinal = 1) BlockPos blockPos,
                                         @Share("waterPos") LocalRef<BlockPos> waterPos) {
        if (original) waterPos.set(blockPos);
        return original;
    }

    /**
     * Lava next to water becoming obsidian or cobblestone uses up the water's drop off, the least it flows in, once the
     * lava has been replaced.
     */
    @Inject(method = "shouldSpreadLiquid", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/level/block/LiquidBlock;fizz(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;)V"))
    private void ff$consumeLevelObsidianOrCobbleCreation(final Level level, final BlockPos pos, final BlockState state,
                                                         final CallbackInfoReturnable<Boolean> cir,
                                                         @Share("waterPos") LocalRef<BlockPos> waterPos) {
        BlockPos at = waterPos.get();
        if (at != null && FlowingFluids.config.enableMod && FlowingFluids.config.isFluidAllowed(this.fluid)) {
            var water = level.getFluidState(at);
            if (water.isEmpty()) return;
            int remaining = water.getAmount() - FFFluidUtils.reactionConsumeAmount(water.getType(), water.getAmount(), level);
            FFFluidUtils.setFluidStateAtPosToNewAmount(level, at, water.getType(), remaining);
        }
    }

    //#if FORGE || NEOFORGE
    //$$ @Shadow
    //$$ private boolean shouldSpreadLiquid(Level level, BlockPos pos, BlockState state) {
    //$$     throw new AssertionError();
    //$$ }
    //$$
    //$$ /**
    //$$  * Forge and NeoForge react lava with water through their FluidInteractionRegistry in place of shouldSpreadLiquid, so
    //$$  * the changes above to the reaction would not apply. With the mod enabled lava's reactions run through
    //$$  * shouldSpreadLiquid again, anything it does not react with, e.g. modded fluids, is still left to the registry.
    //$$  */
        //#if FORGE
        //$$ @WrapOperation(method = {"onPlace", "neighborChanged"}, at = @At(value = "INVOKE",
        //$$         target = "Lnet/minecraftforge/fluids/FluidInteractionRegistry;canInteract(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"))
        //#else
        //$$ @WrapOperation(method = {"onPlace", "neighborChanged"}, at = @At(value = "INVOKE",
        //$$         target = "Lnet/neoforged/neoforge/fluids/FluidInteractionRegistry;canInteract(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"))
        //#endif
    //$$ private boolean ff$reactThroughShouldSpreadLiquid(final Level level, final BlockPos pos, final Operation<Boolean> original,
    //$$                                                   @Local(argsOnly = true, ordinal = 0) final BlockState state) {
    //$$     if (FlowingFluids.config.enableMod
    //$$             && FlowingFluids.config.isFluidAllowed(this.fluid)
    //$$             && !this.shouldSpreadLiquid(level, pos, state)) {
    //$$         return true; // it reacted
    //$$     }
    //$$     return original.call(level, pos);
    //$$ }
    //#endif

    /**
     * Lava with at least {@code minLavaLevelForObsidian} levels counts as a source when reacting with water, so it becomes
     * obsidian rather than cobblestone, as finite lava is rarely a full source.
     */
    @WrapOperation(method = "shouldSpreadLiquid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/material/FluidState;isSource()Z"))
    private boolean ff$modifyObsidianCondition(final FluidState instance, final Operation<Boolean> original) {
        boolean source = original.call(instance); // so any other mixin may run
        if (!source
                && FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(this.fluid)
                && instance.getAmount() >= FlowingFluids.config.minLavaLevelForObsidian) {
            return true;
        }
        return source;
    }


    /**
     * Picking up fluid with a bucket from anything but a full source, where vanilla gives nothing, collects up to 8 levels
     * from the fluid and the fluid connected to it instead, giving a full bucket or a partial one.
     */
    @Inject(method = "pickupBlock", at = @At(value = "RETURN"), cancellable = true)
    private void ff$modifyBucket(final CallbackInfoReturnable<ItemStack> cir, @Local(argsOnly = true, ordinal = 0) LevelAccessor levelAccessor, @Local(argsOnly = true, ordinal = 0) BlockPos blockPos) {
        if (cir.getReturnValue().isEmpty()
                && FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(this.fluid)) {

            int level = FFFluidUtils.collectConnectedFluidAmountAndRemove(levelAccessor, blockPos, 1, 8, this.fluid);
            if (level > 0) {
                if (level >= 8) {
                    //success for full vanilla friendly bucket
                    cir.setReturnValue(new ItemStack(FFFluidUtils.bucketOf(this.fluid)));
                } else {
                    //add damage flag
                    var stack = new ItemStack(FFFluidUtils.bucketOf(this.fluid));
                            //#if MC > 12001
                            stack.applyComponents(DataComponentMap.builder()
                                    .set(DataComponents.DAMAGE, 8 - level)
                                    .set(DataComponents.MAX_DAMAGE, 8).build());
                            //#else
                            //$$ stack.setDamageValue(8 - level);
                            //#endif
                    cir.setReturnValue(stack);
                }
            }
        }

    }

}
