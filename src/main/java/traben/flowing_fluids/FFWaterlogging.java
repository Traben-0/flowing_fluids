package traben.flowing_fluids;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.config.FFConfig;

import java.util.Map;

/**
 * Leveled waterlogging.
 * <p>
 * Vanilla waterlogging is a single boolean, so a waterlogged block always holds a full source of water.
 * Every block that uses the vanilla {@link BlockStateProperties#WATERLOGGED} property is given an extra
 * {@link #WATERLOG_LEVEL} property at construction. Only blocks that can also be filled and drained like a vanilla
 * waterloggable ({@link LiquidBlockContainer} and {@link BucketPickup}) use it, see {@link #isLeveled(BlockState)},
 * other blocks keep it at the full level.
 * <p>
 * The vanilla boolean is kept untouched so all vanilla and modded code keeps working, the level only refines it:
 * <ul>
 *     <li>{@code waterlogged=false} - no water, the level is kept at 8 as the canonical value.</li>
 *     <li>{@code waterlogged=true, waterlog_level=8} - a full vanilla waterlogged block (the default).</li>
 *     <li>{@code waterlogged=true, waterlog_level=1-7} - a partially waterlogged block, its fluid state is flowing
 *     water of that amount.</li>
 * </ul>
 * This changes the block state registry, so the mod must be installed on both the server and the client.
 * <p>
 * Modded waterloggable blocks that declare their own waterlogged property don't receive the level, they keep the old
 * all-or-nothing waterlogging behaviour.
 */
public final class FFWaterlogging {

    public static final int FULL = 8;

    public static final IntegerProperty WATERLOG_LEVEL = IntegerProperty.create("waterlog_level", 1, FULL);

    private FFWaterlogging() {}

    //region block state setup

    /**
     * Called during block construction, after the block has declared its own properties.
     * <p>
     * This must only depend on the declared properties, never on the block's class. Forge only accepts a mod's
     * replacement of a vanilla block if both have the same block states, so mods that replace a vanilla block with a
     * waterloggable subclass also add {@code waterlogged} to the vanilla block with a mixin. Deciding from the properties
     * alone gives the vanilla block and its replacement the same level property, so their block states still match.
     * See issue #203, Waterlogged Redstone.
     */
    public static void addLevelPropertyIfWaterloggable(Map<String, Property<?>> declaredProperties, StateDefinition.Builder<Block, BlockState> builder) {
        if (declaredProperties.get(BlockStateProperties.WATERLOGGED.getName()) == BlockStateProperties.WATERLOGGED
                && !declaredProperties.containsKey(WATERLOG_LEVEL.getName())) {
            builder.add(WATERLOG_LEVEL);
        }
    }

    /** Default states must hold a full level, so that vanilla's {@code setValue(WATERLOGGED, true)} means full. */
    public static BlockState withDefaultLevel(BlockState state) {
        if (state != null && state.hasProperty(WATERLOG_LEVEL)) {
            return state.setValue(WATERLOG_LEVEL, FULL);
        }
        return state;
    }

    /** Swaps the cached fluid state of partially waterlogged block states to flowing water of that amount. */
    public static FluidState adjustCachedFluidState(BlockState state, FluidState original) {
        if (state.hasProperty(WATERLOG_LEVEL)
                && state.getValue(BlockStateProperties.WATERLOGGED)
                && original.isSource()
                && original.getType() instanceof FlowingFluid flowing) {
            int level = state.getValue(WATERLOG_LEVEL);
            if (level < FULL) {
                return FFFluidUtils.flowingStateOf(flowing, level);
            }
        }
        return original;
    }

    /**
     * Vanilla code sets {@code waterlogged=false} without knowing about the level, keep dry states at the canonical
     * full level so a later vanilla {@code setValue(WATERLOGGED, true)} creates a full waterlogged block.
     */
    public static BlockState normalize(BlockState state) {
        if (state != null
                && state.hasProperty(WATERLOG_LEVEL)
                && state.getValue(WATERLOG_LEVEL) != FULL
                && !state.getValue(BlockStateProperties.WATERLOGGED)) {
            return state.setValue(WATERLOG_LEVEL, FULL);
        }
        return state;
    }

    //endregion

    //region queries

    /**
     * @return true if this state supports leveled waterlogging.
     * Blocks with the level property that can't be filled and drained like a vanilla waterloggable don't, they keep
     * the full level, see {@link #addLevelPropertyIfWaterloggable}.
     */
    public static boolean isLeveled(BlockState state) {
        Block block = state.getBlock();
        return state.hasProperty(WATERLOG_LEVEL)
                && block instanceof LiquidBlockContainer
                && block instanceof BucketPickup;
    }

    /**
     * @return true if this state is a waterloggable block that only supports full or empty waterlogging, e.g. if
     * leveled waterlogging is disabled, or a modded block with its own waterlogging property.
     */
    public static boolean isLegacyWaterloggable(BlockState state) {
        Block block = state.getBlock();
        return block instanceof LiquidBlockContainer
                && block instanceof BucketPickup
                && !isLeveled(state);
    }

    /** @return the water amount held by a leveled waterloggable state, 0 to 8. */
    public static int getAmount(BlockState state) {
        if (!state.getValue(BlockStateProperties.WATERLOGGED)) return 0;
        return state.getValue(WATERLOG_LEVEL);
    }

    /** @return the leveled waterloggable state holding the given amount of water. */
    public static BlockState withAmount(BlockState state, int amount) {
        if (amount <= 0) {
            return state.setValue(BlockStateProperties.WATERLOGGED, false).setValue(WATERLOG_LEVEL, FULL);
        }
        return state.setValue(BlockStateProperties.WATERLOGGED, true).setValue(WATERLOG_LEVEL, Math.min(amount, FULL));
    }

    /** @return true if this leveled waterloggable state can currently hold the given fluid at all. */
    public static boolean canHold(BlockState state, BlockGetter level, BlockPos pos, Fluid fluid) {
        return FFFluidUtils.isSame(fluid, Fluids.WATER)
                && state.getBlock() instanceof LiquidBlockContainer container
                && container.canPlaceLiquid(
                        //#if MC > 12001
                        null,
                        //#endif
                        level, pos, state, FFFluidUtils.asSourceStateIn_26_4(Fluids.WATER));
    }

    /**
     * Applies the waterlogged blocks flow mode to leveled waterloggables.
     * Legacy waterloggables have their own all-or-nothing handling and are ignored here.
     *
     * @return false if the flow mode blocks fluid moving from {@code fromState} to {@code toState} in this direction.
     */
    public static boolean flowModeAllows(BlockState fromState, BlockState toState, Direction direction) {
        FFConfig.WaterLogFlowMode mode = FlowingFluids.config.waterLogFlowModeV2;
        if (mode == FFConfig.WaterLogFlowMode.IN_AND_OUT || direction == Direction.UP) return true;

        boolean fromLeveled = isLeveled(fromState);
        boolean toLeveled = isLeveled(toState);
        if (!fromLeveled && !toLeveled) return true;

        boolean down = direction == Direction.DOWN;
        if (fromLeveled && (down ? mode.blocksFlowOutDown() : mode.blocksFlowOutSides())) return false;
        return !toLeveled || !mode.blocksFlowIn(down);
    }

    //endregion

    //region world modification

    /**
     * Sets the water amount of a leveled waterloggable block, scheduling a fluid tick if it still holds water.
     * If drained, the block is broken if it can no longer survive without water, as with vanilla bucket pickup.
     *
     * @return true if the block now holds the requested amount.
     */
    public static boolean setAmount(LevelAccessor level, BlockPos pos, BlockState state, int amount) {
        BlockState newState = withAmount(state, amount);
        if (newState == state) return true;
        if (!level.setBlock(pos, newState, 3)) return false;

        if (amount > 0) {
            Fluid fluid = newState.getFluidState().getType();
            level.scheduleTick(pos, fluid, fluid.getTickDelay(level));
        } else if (!newState.canSurvive(level, pos)) {
            level.destroyBlock(pos, true);
        }
        return true;
    }

    /**
     * Wakes fluid in and around a waterloggable block whose own state changed, such as a trapdoor opening or closing.
     * <p>
     * These changes are usually only shape updates, which vanilla only uses to wake source fluids, so partial fluid
     * next to the block would never notice that it can now flow into or out of it.
     */
    public static void wakeFluidAroundChangedWaterloggable(LevelAccessor level, BlockPos pos, BlockState newState, BlockState oldState) {
        if (newState == oldState
                || newState.getBlock() != oldState.getBlock()
                || !(newState.getBlock() instanceof LiquidBlockContainer)
                || !(newState.getBlock() instanceof BucketPickup)
                || !newState.hasProperty(BlockStateProperties.WATERLOGGED)) return;

        // only the water changed, fluid flow already handles waking its neighbours for that
        if (withoutWater(newState) == withoutWater(oldState)) return;

        wakeFluidAt(level, pos);
        BlockPos.MutableBlockPos neighbour = new BlockPos.MutableBlockPos();
        for (Direction direction : Direction.values()) {
            wakeFluidAt(level, neighbour.setWithOffset(pos, direction));
        }
    }

    private static BlockState withoutWater(BlockState state) {
        return normalize(state.setValue(BlockStateProperties.WATERLOGGED, false));
    }

    private static void wakeFluidAt(LevelAccessor level, BlockPos pos) {
        FluidState fluidState = level.getFluidState(pos);
        if (fluidState.isEmpty()) return;

        Fluid fluid = fluidState.getType();
        if (FlowingFluids.config.isFluidAllowed(fluid)) {
            level.scheduleTick(pos.immutable(), fluid, fluid.getTickDelay(level));
        }
    }

    //endregion
}
