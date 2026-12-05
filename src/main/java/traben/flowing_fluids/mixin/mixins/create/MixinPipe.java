package traben.flowing_fluids.mixin.mixins.create;

import org.spongepowered.asm.mixin.Mixin;

//#if !CREATE
import traben.flowing_fluids.mixin.CancelTarget;

@Mixin(CancelTarget.class)
public abstract class MixinPipe{
}
//#else
//$$
//$$ import com.simibubi.create.content.fluids.OpenEndedPipe;
//$$ import com.simibubi.create.foundation.advancement.AdvancementBehaviour;
//$$ import com.simibubi.create.foundation.advancement.AllAdvancements;
//$$ import com.simibubi.create.infrastructure.config.AllConfigs;
//$$ import it.unimi.dsi.fastutil.Pair;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.level.block.LiquidBlock;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.level.block.state.properties.BlockStateProperties;
//$$ import net.minecraft.world.level.material.FlowingFluid;
//$$ import net.minecraft.world.level.material.Fluid;
//$$ import net.minecraft.world.level.material.FluidState;
//$$ import net.minecraft.world.level.material.Fluids;
//$$ import org.jetbrains.annotations.Nullable;
//$$ import org.spongepowered.asm.mixin.Pseudo;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$ import traben.flowing_fluids.FFFluidUtils;
//$$ import traben.flowing_fluids.FFWaterlogging;
//$$ import traben.flowing_fluids.FlowingFluids;
//#if FABRIC
//$$ import io.github.fabricators_of_create.porting_lib.fluids.FluidStack;
//$$ import io.github.fabricators_of_create.porting_lib.transfer.callbacks.TransactionCallback;
//$$ import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
//$$ import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
//#elseif FORGE
//$$ import net.minecraftforge.fluids.FluidStack;
//#else
//$$ import net.neoforged.neoforge.fluids.FluidStack;
//#endif
//$$
//$$ /**
//$$  * Makes the open ends of Create pipes move finite Flowing Fluids fluid, always a full block's worth (8 levels) at a time,
//$$  * so 1 bucket of Create fluid is always 8 levels of fluid in the world.
//$$  * <p>
//$$  * Create only pulls from full source blocks and places full source blocks over whatever partial fluid is there. With
//$$  * finite fluid, the block in front of a pipe is rarely full again once drained: the fluid around it levels out below
//$$  * 8, so the pipe stops pulling for good. And placing over partial fluid deletes the fluid that was there.
//$$  * <p>
//$$  * Instead, pulling gathers 8 levels from the fluid connected to the block in front of the pipe, and placing spreads 8
//$$  * levels into the fluid and space connected to it. Anything else, e.g. cauldrons, other fluids and the infinite pipes
//$$  * setting, is left to Create.
//$$  */
//$$ @Pseudo
//$$ @Mixin(OpenEndedPipe.class)
//$$ public abstract class MixinPipe {
//$$
//$$     @Shadow(remap = false)
//$$     private Level world;
//$$
//$$     @Shadow(remap = false)
//$$     private BlockPos pos;
//$$
//$$     @Shadow(remap = false)
//$$     private BlockPos outputPos;
//$$
//$$     /**
//$$      * @return null to leave the pull to Create, otherwise the fluid being pulled, with the action removing a full block
//$$      * of it from the world, or a null action if there is not a full block of it connected to the pipe's end
//$$      */
//$$     @Unique
//$$     private @Nullable Pair<FlowingFluid, Runnable> ff$pullAction() {
//$$         if (world == null || !world.isLoaded(outputPos)) return null;
//$$         if (!FlowingFluids.config.enableMod || FlowingFluids.config.create_infinitePipes) return null;
//$$
//$$         BlockState state = world.getBlockState(outputPos);
//$$         FluidState fluidState = state.getFluidState();
//$$         if (fluidState.isEmpty()
//$$                 || !(fluidState.getType() instanceof FlowingFluid flowing)
//$$                 || !FlowingFluids.config.isFluidAllowed(fluidState)) return null;
//$$         // fluid blocks and waterlogged blocks, Create handles the rest e.g. cauldrons
//$$         if (!(state.getBlock() instanceof LiquidBlock)
//$$                 && !state.hasProperty(BlockStateProperties.WATERLOGGED)
//$$                 && !FFWaterlogging.isLeveled(state)) return null;
//$$
//$$         var collected = FFFluidUtils.collectConnectedFluidAmountAndRemoveAction(world, outputPos, 8, 8, flowing);
//$$         return Pair.of(flowing, collected.first() == 8 ? collected.second() : null);
//$$     }
//$$
//$$     /**
//$$      * @return null to leave the placement to Create, otherwise the remaining amount and the action placing a full block
//$$      * of the fluid into the world, it fits only if the remaining amount is 0
//$$      */
//$$     @Unique
//$$     private @Nullable Pair<Integer, Runnable> ff$placeAction(Fluid fluid) {
//$$         if (world == null || !world.isLoaded(outputPos)) return null;
//$$         if (!FlowingFluids.config.enableMod || FlowingFluids.config.create_infinitePipes) return null;
//$$         if (!(fluid instanceof FlowingFluid flowing) || !FlowingFluids.config.isFluidAllowed(fluid)) return null;
//$$         // Create voids the fluid in these cases
//$$         if (!AllConfigs.server().fluids.pipesPlaceFluidSourceBlocks.get()) return null;
//$$         if (FFFluidUtils.isSame(fluid, Fluids.WATER) && FFFluidUtils.dimensionEvaporatesWaterVanilla(world)) return null;
//$$
//$$         // only into air or the same fluid, Create handles the rest e.g. reactions with other fluids and waterlogging
//$$         BlockState state = world.getBlockState(outputPos);
//$$         if (!state.isAir() && !(state.getBlock() instanceof LiquidBlock && FFFluidUtils.isSame(state.getFluidState().getType(), fluid))) {
//$$             return null;
//$$         }
//$$
//$$         return FFFluidUtils.placeConnectedFluidAmountAndPlaceActionCanIgnoreStart(world, outputPos, 8, flowing,
//$$                 80, true, true, null, false, null);
//$$     }
//$$
//$$     @Unique
//$$     private void ff$awardPull(Fluid fluid) {
//$$         if (FFFluidUtils.isSame(fluid, Fluids.WATER))
//$$             AdvancementBehaviour.tryAward(world, pos, AllAdvancements.WATER_SUPPLY);
//$$     }
//$$
    //#if FABRIC
    //$$ @Inject(method = "removeFluidFromSpace", at = @At("HEAD"), cancellable = true, remap = false)
    //$$ private void ff$pullFiniteFluid(final TransactionContext ctx, final CallbackInfoReturnable<FluidStack> cir) {
    //$$     var pull = ff$pullAction();
    //$$     if (pull == null) return;
    //$$     Runnable removal = pull.right();
    //$$     if (removal == null) {
    //$$         cir.setReturnValue(FluidStack.EMPTY);
    //$$         return;
    //$$     }
    //$$     // simulating aborts the transaction, so only change the world once it succeeds
    //$$     TransactionCallback.onSuccess(ctx, () -> {
    //$$         removal.run();
    //$$         ff$awardPull(pull.left());
    //$$     });
    //$$     cir.setReturnValue(new FluidStack(FFFluidUtils.sourceOf(pull.left()), FluidConstants.BUCKET));
    //$$ }
    //$$
    //$$ @Inject(method = "provideFluidToSpace", at = @At("HEAD"), cancellable = true, remap = false)
    //$$ private void ff$placeFiniteFluid(final FluidStack fluid, final TransactionContext ctx, final CallbackInfoReturnable<Boolean> cir) {
    //$$     if (fluid.isEmpty()) return;
    //$$     var place = ff$placeAction(fluid.getFluid());
    //$$     if (place == null) return;
    //$$     if (place.left() != 0) {
    //$$         cir.setReturnValue(false);
    //$$         return;
    //$$     }
    //$$     Runnable placement = place.right();
    //$$     TransactionCallback.onSuccess(ctx, placement);
    //$$     cir.setReturnValue(true);
    //$$ }
    //#else
    //$$ @Inject(method = "removeFluidFromSpace", at = @At("HEAD"), cancellable = true, remap = false)
    //$$ private void ff$pullFiniteFluid(final boolean simulate, final CallbackInfoReturnable<FluidStack> cir) {
    //$$     var pull = ff$pullAction();
    //$$     if (pull == null) return;
    //$$     Runnable removal = pull.right();
    //$$     if (removal == null) {
    //$$         cir.setReturnValue(FluidStack.EMPTY);
    //$$         return;
    //$$     }
    //$$     if (!simulate) {
    //$$         removal.run();
    //$$         ff$awardPull(pull.left());
    //$$     }
    //$$     cir.setReturnValue(new FluidStack(FFFluidUtils.sourceOf(pull.left()), 1000));
    //$$ }
    //$$
    //$$ @Inject(method = "provideFluidToSpace", at = @At("HEAD"), cancellable = true, remap = false)
    //$$ private void ff$placeFiniteFluid(final FluidStack fluid, final boolean simulate, final CallbackInfoReturnable<Boolean> cir) {
    //$$     if (fluid.isEmpty()) return;
    //$$     var place = ff$placeAction(fluid.getFluid());
    //$$     if (place == null) return;
    //$$     if (place.left() != 0) {
    //$$         cir.setReturnValue(false);
    //$$         return;
    //$$     }
    //$$     if (!simulate) place.right().run();
    //$$     cir.setReturnValue(true);
    //$$ }
    //#endif
//$$ }
//#endif
