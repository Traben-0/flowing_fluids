package traben.flowing_fluids.mixin.mixins.create;

import org.spongepowered.asm.mixin.Mixin;
//#if !CREATE

import traben.flowing_fluids.mixin.CancelTarget;

@Mixin(CancelTarget.class)
public abstract class MixinWaterWheel{
}
//#else
//$$
//$$ import net.minecraft.world.level.block.Blocks;
//$$ import net.minecraft.world.level.block.BubbleColumnBlock;
//$$ import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
//$$ import net.minecraft.core.Direction;
//$$ import net.minecraft.world.level.material.Fluid;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
//$$ import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
//$$ import com.simibubi.create.foundation.advancement.AllAdvancements;
//$$ import net.minecraft.core.BlockPos;
//$$ import traben.flowing_fluids.FFRiverFlow;
//$$ import net.minecraft.tags.BiomeTags;
//$$ import net.minecraft.world.level.block.entity.BlockEntityType;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.level.material.Fluids;
//$$ import org.spongepowered.asm.mixin.Pseudo;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$ import traben.flowing_fluids.FFFluidUtils;
//$$ import traben.flowing_fluids.FlowingFluids;
//$$ import traben.flowing_fluids.IFFFlowListener;
//$$ import traben.flowing_fluids.FFFlowListenerLevel;
//$$ import it.unimi.dsi.fastutil.Pair;
//$$
//$$ import java.util.HashSet;
//$$ import java.util.Map;
//$$ import java.util.Set;
//$$
//$$ @Pseudo
//$$ @Mixin(WaterWheelBlockEntity.class)
//$$ public abstract class MixinWaterWheel extends GeneratingKineticBlockEntity implements IFFFlowListener {
//$$
//$$
//$$     @Shadow(remap = false) protected abstract Set<BlockPos> getOffsetsToCheck();
//$$
//$$     @Shadow(remap = false) public abstract void setFlowScoreAndUpdate(final int score);
//$$
//$$     @Shadow
//$$     protected abstract Direction.Axis getAxis();
//$$
//$$     public MixinWaterWheel(final BlockEntityType<?> type, final BlockPos pos, final BlockState state) {
//$$         super(type, pos, state);
//$$     }
//$$
//$$     @Override
//$$     public void invalidate() {
//$$         unMountListeners();
//$$
//$$         super.invalidate();
//$$     }
//$$
//$$     @Unique private BlockState setupState = null;
//$$     @Unique private final Set<BlockPos> setupOffsets = new HashSet<>();
//$$
//$$     @Unique
//$$     private void mountListeners() {
//$$         // Not sure if same entity is kept for rotation changes from the wrench, so gonna just check for blockstate changes to re-assert listeners
//$$         var state = getBlockState();
//$$         if (state == setupState) return;
//$$         setupState = state;
//$$
//$$         if (!setupOffsets.isEmpty()) {
//$$             unMountListeners();
//$$         }
//$$
//$$         // assert listeners
//$$         if (level instanceof FFFlowListenerLevel listenerGetter) {
//$$             var listeners = listenerGetter.ff$getFlowListenerPositions();
//$$             for (final BlockPos blockPos : this.getOffsetsToCheck()) {
//$$                 var list = listeners.computeIfAbsent(blockPos.offset(worldPosition), k -> new HashSet<>());
//$$                 list.add(worldPosition);
//$$                 setupOffsets.add(blockPos);
//$$             }
//$$         }
//$$     }
//$$
//$$     @Unique
//$$     private void unMountListeners() {
//$$         if (level instanceof FFFlowListenerLevel listenerGetter) {
//$$             var listeners = listenerGetter.ff$getFlowListenerPositions();
//$$             for (final BlockPos blockPos : setupOffsets) {
//$$                 var pos = blockPos.offset(worldPosition);
//$$                 var list = listeners.get(pos);
//$$                 if  (list == null) continue;
//$$                 list.remove(worldPosition);
//$$                 if (list.isEmpty()) listeners.remove(pos);
//$$             }
//$$             setupOffsets.clear();
//$$         }
//$$     }
//$$
//$$     @Inject(method = "determineAndApplyFlowScore",
//$$             at = @At(value = "HEAD"),
//$$             cancellable = true, remap = false)
//$$     private void ff$modifyWaterCheck(final CallbackInfo ci) {
//$$         try {
//$$             // leave if no change or level is null
//$$             if (!FlowingFluids.config.enableMod || level == null) return;
//$$
//$$             var mode = FlowingFluids.config.create_waterWheelMode;
//$$
//$$             // flow and river modes use Create's own scoring, which takes the dot product of the flow vector at each
//$$             // offset with the wheel's tangent, so the wheel must be oriented across the current to spin.
//$$             // the flow vectors themselves come from ff$modifyGetFlowVectorAtPosition()
//$$             if (mode.needsFlow() || mode.isRiverOnly()) {
//$$                 if (mode.needsFlow()) mountListeners();
//$$                 return;
//$$             }
//$$
//$$             //from here onwards the only possibilities are
//$$             // - ALWAYS
//$$             // - REQUIRE_FULL_FLUID
//$$             // - REQUIRE_FLUID
//$$             //all of these only require simple water count checks and don't need complex flow checks
//$$
//$$
//$$             //the mixin will now always cancel the default method
//$$             ci.cancel();
//$$
//$$             //search for valid fluids
//$$             boolean lava = false;
//$$             int score = 0;
//$$
//$$             //settings for alternative checks
//$$             boolean fluidCanBeAnyHeight = !FlowingFluids.config.create_waterWheelMode.needsFullFluid();
//$$             boolean oppositeSpin = FlowingFluids.config.create_waterWheelMode.isCounterSpin();
//$$             boolean alwaysSpin = FlowingFluids.config.create_waterWheelMode.always();
//$$
//$$             for (final BlockPos blockPos : this.getOffsetsToCheck()) {
//$$                 BlockPos checkPos = blockPos.offset(this.worldPosition);
//$$                 var fState = level.getFluidState(checkPos);
//$$                 lava |= FFFluidUtils.isSame(fState.getType(), Fluids.LAVA);
//$$
//$$                 if (alwaysSpin || (!fState.isEmpty() && (fluidCanBeAnyHeight || fState.getAmount() == 8))) {
//$$                     score += oppositeSpin ? -1 : 1;
//$$                 }
//$$             }
//$$
//$$
//$$             //end setters from super method
//$$             if (score != 0 && !this.level.isClientSide()) {
//$$                 this.award(lava ? AllAdvancements.LAVA_WHEEL : AllAdvancements.WATER_WHEEL);
//$$             }
//$$
//$$             this.setFlowScoreAndUpdate(score);
//$$
//$$         }catch (final Exception ignored){}
//$$     }
//$$
//$$     @Unique
//$$     private final Map<BlockPos, Pair<Vec3, Long>> recentDirections = new Object2ObjectOpenHashMap<>();
//$$
//$$     @Override
//$$     public void ff$acceptRecentFlow(BlockPos pos, Direction direction, Fluid fluid, boolean downAlso) {
//$$         if (level == null || !getOffsetsToCheck().contains(pos.subtract(worldPosition))) return;
//$$         if (FFFluidUtils.isSame(fluid, Fluids.EMPTY)) {
//$$             recentDirections.remove(pos);
//$$             return;
//$$         }
//$$         recentDirections.put(pos, Pair.of(
//$$                         new Vec3(direction.getStepX(), direction == Direction.DOWN || downAlso ? -1 : 0, direction.getStepZ()),
//$$                         level.getGameTime())
//$$         );
//$$
//$$         if (!this.level.isClientSide()) {
//$$             this.award(FFFluidUtils.isSame(fluid, Fluids.LAVA) ? AllAdvancements.LAVA_WHEEL : AllAdvancements.WATER_WHEEL);
//$$         }
//$$     }
//$$
//$$     @Inject(method = "getFlowVectorAtPosition", at = @At("HEAD"), cancellable = true, remap = false)
//$$     private void ff$modifyGetFlowVectorAtPosition(BlockPos pos, CallbackInfoReturnable<Vec3> cir) {
//$$         if (level == null || !FlowingFluids.config.enableMod) return;
//$$         var mode = FlowingFluids.config.create_waterWheelMode;
//$$         if (!mode.needsFlow() && !mode.isRiverOnly()) return;
//$$
//$$         if (mode.needsFlow()) {
//$$             BlockState blockState = level.getBlockState(pos);
//$$             if (blockState.getBlock() == Blocks.BUBBLE_COLUMN) {
//$$                 cir.setReturnValue(new Vec3(0, blockState.getValue(BubbleColumnBlock.DRAG_DOWN) ? -1 : 1, 0));
//$$                 return;
//$$             }
//$$
//$$             // actual flowing fluid takes priority over the river current
//$$             var flow = ff$recentFlow(pos);
//$$             if (flow != null) {
//$$                 cir.setReturnValue(flow);
//$$                 return;
//$$             }
//$$         }
//$$
//$$         cir.setReturnValue(mode.isRiver() ? ff$riverFlow(pos, mode.isCounterSpin()) : Vec3.ZERO);
//$$     }
//$$
//$$     @Unique
//$$     private Vec3 ff$recentFlow(BlockPos pos) {
//$$         var dir = recentDirections.get(pos);
//$$         if (dir == null) return null;
//$$
//$$         // can linger for 5 seconds, but ignore expiry if fluids won't tick here
//$$         // (the tick location check iterates players so it is only done once the cheap expiry check passes)
//$$         if (dir.second() + FlowingFluids.config.create_waterWheelFlowMaxTickInterval < level.getGameTime()
//$$                 && !FlowingFluids.config.dontTickAtLocation(worldPosition, level)) {
//$$             recentDirections.remove(pos);
//$$             return null;
//$$         }
//$$         return dir.first();
//$$     }
//$$
//$$     @Unique
//$$     private Vec3 ff$riverFlow(BlockPos pos, boolean reverse) {
//$$         var fluidState = level.getFluidState(pos);
//$$         Vec3 river = FFRiverFlow.flowAt(level, pos, fluidState);
//$$         if (river == null) {
//$$             // no river current here, such as outside vanilla river heights, so fall back to the fluid's own flow as
//$$             // Create would, so rivers from other mods that give their water a flow still drive wheels.
//$$             // only in river biomes, so exploits in the vanilla flow don't work elsewhere
//$$             if (fluidState.isEmpty() || !level.getBiome(pos).is(BiomeTags.IS_RIVER)) return Vec3.ZERO;
//$$             river = fluidState.getFlow(level, pos);
//$$         }
//$$         // legacy _opposite river modes simply reverse the current
//$$         return reverse ? river.reverse() : river;
//$$     }
//$$ }
//#endif