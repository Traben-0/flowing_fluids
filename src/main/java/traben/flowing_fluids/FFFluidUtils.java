package traben.flowing_fluids;

import com.google.common.collect.Collections2;
import it.unimi.dsi.fastutil.Pair;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Shared fluid logic of the mod: reading and writing fluid amounts (1-8 levels per block) at a position, the checks for
 * where fluid may flow, the connected fluid searches that place or collect an amount of fluid across neighbouring
 * blocks, fluid displacement by placed blocks and pistons, and the helpers that hide the differences between Minecraft
 * versions.
 * <p>
 * All amounts are in fluid levels, 8 being a full block.
 */
public class FFFluidUtils {
    /**
     * All 24 orderings of the 4 horizontal directions, a random one is picked rather than shuffling a new list, so the
     * searches spread in a random order without allocating, see {@link #getCardinalsShuffle}.
     */
    private static final List<List<Direction>> HORIZONTAL_PERMUTATIONS =
            new ArrayList<>(Collections2.permutations(Direction.Plane.HORIZONTAL.stream().toList()));

    /**
     * The sea level the mod uses for this level: the config's override for this dimension if it has one, else the
     * config's default override if set, else the level's own sea level.
     */
    public static int seaLevel(LevelReader level) {
        // Dimension override
        // skip the lookup when there are no overrides, DimensionType is a record so hashCode() hashes every field each call
        var dimensionOverrides = FlowingFluids.config.dimensionSeaLevelOverrides;
        if (!dimensionOverrides.isEmpty()) {
            int override = dimensionOverrides.getOrDefault(level.dimensionType().hashCode(), Integer.MIN_VALUE);
            if (override != Integer.MIN_VALUE) return override;
        }

        // Default override
        int def = FlowingFluids.config.defaultSeaLevelOverride;
        if (def != Integer.MIN_VALUE) return def;

        // Vanilla
        return level.getSeaLevel();
    }

    /** Parses a {@code namespace:path} resource location, hiding the constructor's removal in 1.21. */
    public static @NotNull ResourceLocation res(String fullPath){
        //#if MC >= 12100
        return ResourceLocation.parse(fullPath);
        //#else
        //$$ return new ResourceLocation(fullPath);
        //#endif
    }

    /** Creates a resource location from a namespace and path, hiding the constructor's removal in 1.21. */
    public static @NotNull ResourceLocation res(String namespace, String path){
        //#if MC >= 12100
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
        //#else
        //$$ return new ResourceLocation(namespace, path);
        //#endif
    }

    /**
     * Whether vanilla evaporates water placed in this dimension, e.g. the nether. Since 1.21.11 this is an environment
     * attribute rather than the dimension type's ultraWarm flag.
     */
    public static boolean dimensionEvaporatesWaterVanilla(LevelReader level) {
        //#if MC >= 12111
        //$$ return level.dimensionType().attributes().contains(net.minecraft.world.attribute.EnvironmentAttributes.WATER_EVAPORATES);
        //#else
        return level.dimensionType().ultraWarm();
        //#endif
    }

    /** Whether this amount of fluid at the position could flow into at least one horizontal neighbour. */
    public static boolean canFluidFlowToNeighbourFromPos(LevelAccessor accessor, BlockPos pos, FlowingFluid fluid, int amount) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (FFFluidUtils.canFluidFlowFromPosToDirection(fluid, amount, accessor, pos, direction)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The fluid state for an amount of a fluid: empty below 1, the source state at 8 or more, else the flowing state with
     * that level. Fluids that aren't a {@link FlowingFluid} get their default state with the level set, if they have one.
     */
    public static FluidState getStateForFluidByAmount(Fluid fluid, int amount) {
        if (amount < 1) {
            return Fluids.EMPTY.defaultFluidState();
        }
        if (fluid instanceof FlowingFluid flowing) {
            return amount >= 8 ? sourceStateOf(flowing) : flowingStateOf(flowing, amount);
        }
        return amount >= 8 ? fluid.defaultFluidState() : fluid.defaultFluidState().trySetValue(FlowingFluid.LEVEL, amount);
    }

    /**
     * As {@link #getStateForFluidByAmount(Fluid, int)}, for the fluid being placed at a position, which some full
     * fluids depend on: with TerraFirmaCraft, a full block of water takes on the current of the river water around it,
     * see {@link FFTerraFirmaCraft#fullStateAt}.
     */
    public static FluidState getStateForFluidByAmount(LevelReader level, BlockPos pos, Fluid fluid, int amount) {
        //#if TFC
        //$$ if (amount >= 8 && FFTerraFirmaCraft.active()) {
        //$$     FluidState state = FFTerraFirmaCraft.fullStateAt(level, pos, fluid);
        //$$     if (state != null) return state;
        //$$ }
        //#endif
        return getStateForFluidByAmount(fluid, amount);
    }

    // 26.4+ merged the separate flowing & source fluids into a single fluid with a SOURCE state property,
    // removed Fluid#isSame(), and the FALLING property, these helpers abstract over those differences

    /**
     * Whether two fluids are the same fluid, counting the source and flowing variants as one before 26.4, so fluid may
     * move between them as one.
     * <p>
     * Before 26.4 this is true if either fluid says it is the same as the other, so the order never matters. Some mods
     * answer differently each way, e.g. TerraFirmaCraft's brine says it is the same as water while water says it isn't,
     * which would otherwise let fluid level out into the other, or be replaced by it, depending on which one flows.
     * <p>
     * Fluids that both behave as water, see {@link #isWaterLike}, are also the same, as they would otherwise replace
     * each other when flowing down into one another, rather than settle together: water replaces the different fluid
     * below it, as it would replace lava, losing all of it. e.g. TerraFirmaCraft's salt water, which mixes with water.
     */
    public static boolean isSame(Fluid fluid, Fluid other) {
        //#if MC >= 26.4
        //$$ if (fluid == other) return true;
        //#else
        if (fluid == other || fluid.isSame(other) || other.isSame(fluid)) return true;
        //#endif
        return isWaterLike(fluid) && isWaterLike(other);
    }

    /**
     * Whether this is water, in source or flowing form, or a variant of it that holds the same fresh water, such as
     * TerraFirmaCraft's river water, whose source is water. Only such fluids can be held by leveled waterloggable blocks,
     * which only hold water.
     */
    public static boolean isWater(Fluid fluid) {
        return sourceOf(fluid) == Fluids.WATER;
    }

    /**
     * Whether this fluid behaves as water: water itself, any fluid in the {@code minecraft:water} tag, or a fluid that
     * both is the same as water and water is the same as, such as TerraFirmaCraft's salt and spring water from 1.21.
     * These get water's settings and world interactions, e.g. infinite biomes, rain and evaporation.
     */
    public static boolean isWaterLike(Fluid fluid) {
        if (fluid == Fluids.EMPTY) return false;
        if (isWater(fluid) || fluid.defaultFluidState().is(FluidTags.WATER)) return true;
        //#if MC >= 26.4
        //$$ return false;
        //#else
        return fluid.isSame(Fluids.WATER) && Fluids.WATER.isSame(fluid);
        //#endif
    }

    /** The full (amount 8) source state of a fluid, never falling. */
    public static FluidState sourceStateOf(FlowingFluid fluid) {
        //#if MC >= 26.4
        //$$ return fluid.getSource();
        //#else
        return fluid.getSource(false);
        //#endif
    }

    /** The flowing state of a fluid with this amount, never falling. */
    public static FluidState flowingStateOf(FlowingFluid fluid, int amount) {
        //#if MC >= 26.4
        //$$ return fluid.getFlowing(amount);
        //#else
        return fluid.getFlowing(amount, false);
        //#endif
    }

    /** @return the flowing variant of this fluid pre 26.4, or just the fluid itself after as they are the same fluid */
    public static Fluid flowingOf(Fluid fluid) {
        //#if MC >= 26.4
        //$$ return fluid;
        //#else
        return fluid instanceof FlowingFluid flowing ? flowing.getFlowing() : fluid;
        //#endif
    }

    /** Whether this is water that isn't a full source block. */
    public static boolean isFlowingWater(FluidState state) {
        //#if MC >= 26.4
        //$$ return state.getType() == Fluids.WATER && !state.isSource();
        //#else
        return state.getType() == Fluids.FLOWING_WATER;
        //#endif
    }

    /** The bucket item for a fluid, {@code Items.AIR} if it has none. 26.4 returns a registry key instead of the item. */
    public static net.minecraft.world.item.Item bucketOf(Fluid fluid) {
        //#if MC >= 26.4
        //$$ return BuiltInRegistries.ITEM.getValue(fluid.getBucket());
        //#else
        return fluid.getBucket();
        //#endif
    }

    /**
     * Vanilla checks such as canHoldFluid() and canBeReplacedWith() took a Fluid pre 26.4 and a FluidState after,
     * the source state is used for 26.4+ as these checks only ask whether the fluid can go there at all
     */
    //#if MC >= 26.4
    //$$ public static FluidState asSourceStateIn_26_4(FlowingFluid fluid) {
    //$$     return fluid.getSource();
    //$$ }
    //#else
    public static Fluid asSourceStateIn_26_4(FlowingFluid fluid) {
        return fluid;
    }
    //#endif

    public static int clamp(int value, int min, int max) {
        return Math.min(Math.max(value, min), max);
    }


    public static BlockState getBlockForFluidByAmount(Fluid fluid, int amount) {
        return getStateForFluidByAmount(fluid, amount).createLegacyBlock();
    }


    /**
     * Sets the fluid at a position to this amount, the main way the mod writes fluid into the world.
     * <ul>
     *     <li>0 or less removes the fluid, see {@link #removeAllFluidAtPos}.</li>
     *     <li>Leveled waterloggable blocks have their water level set, they only hold water.</li>
     *     <li>Legacy waterloggable blocks, which can only be full or empty, are filled at 8 and drained at any other
     *     amount. Callers must only pass 0 or 8 for these, other amounts lose the difference.</li>
     *     <li>Otherwise the block is replaced by the fluid block, dropping it as vanilla flowing fluid would.</li>
     * </ul>
     *
     * @return true if the world was changed
     */
    public static boolean setFluidStateAtPosToNewAmount(LevelAccessor levelAccessor, BlockPos pos, Fluid fluid, int newAmount) {
        if (newAmount < 1) {
            return removeAllFluidAtPos(levelAccessor, pos, fluid);
        }

        var blockState = levelAccessor.getBlockState(pos);

        // leveled waterloggable blocks hold any amount of water directly
        if (FFWaterlogging.isLeveled(blockState)) {
            if (!FFFluidUtils.isSame(fluid, Fluids.WATER)) return false;
            return FFWaterlogging.setAmount(levelAccessor, pos, blockState, newAmount);
        }

        //check if we are dealing with a legacy waterlogged block, these can only be full or empty
        if (blockState.getBlock() instanceof LiquidBlockContainer liquidBlockContainer) {
            if (newAmount == 8) {
                return liquidBlockContainer.placeLiquid(levelAccessor, pos, blockState, getStateForFluidByAmount(fluid, newAmount));
            }else if (blockState.getBlock() instanceof BucketPickup bucketPickup) {
                //always drain the water loggable block if it's not full
                bucketPickup.pickupBlock(
                        //#if MC > 12001
                        null,
                        //#endif
                        levelAccessor, pos, blockState);
                return true;
            }
            //if we cant fill or drain it check if we can just replace it with the new fluid level by itself
            if (!blockState.canBeReplaced(fluid)) {
                return false;//todo infinite source block possible???
            }
        }

        if (!blockState.isAir() && fluid instanceof FlowingFluid flowingFluid) {
            flowingFluid.beforeDestroyingBlock(levelAccessor, pos, blockState);
        }
        //else place fluid block
        return levelAccessor.setBlock(pos, getStateForFluidByAmount(levelAccessor, pos, fluid, newAmount).createLegacyBlock(), 3);
    }


    /**
     * Removes all fluid at a position: drains waterloggable blocks, keeping the block, and replaces anything else with
     * air.
     *
     * @return true if the world was changed
     */
    public static boolean removeAllFluidAtPos(LevelAccessor levelAccessor, BlockPos pos, Fluid fluid) {
        var blockState = levelAccessor.getBlockState(pos);
        if (FFWaterlogging.isLeveled(blockState)) {
            if (!FFFluidUtils.isSame(fluid, Fluids.WATER)) return false;
            return FFWaterlogging.setAmount(levelAccessor, pos, blockState, 0);
        }

        if (blockState.getBlock() instanceof LiquidBlockContainer
                && blockState.getBlock() instanceof BucketPickup bucketPickup) {
            bucketPickup.pickupBlock(
                    //#if MC > 12001
                    null,
                    //#endif
                    levelAccessor, pos, blockState);
            return true;
        }

        if (!blockState.isAir() && fluid instanceof FlowingFluid flowingFluid) {//todo needed for remove??
            flowingFluid.beforeDestroyingBlock(levelAccessor, pos, blockState);
        }

        return levelAccessor.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    /**
     * Sets the fluid amount at a position, but only if that position is a fluid block, air, or a leveled waterloggable
     * block. Unlike {@link #setFluidStateAtPosToNewAmount} this never replaces or drains any other block, making it safe
     * for passive fluid changes like evaporation and refilling, which must not destroy blocks holding the fluid.
     *
     * @return true if the amount was set.
     */
    public static boolean setFluidAmountInPlace(LevelAccessor levelAccessor, BlockPos pos, Fluid fluid, int newAmount) {
        var blockState = levelAccessor.getBlockState(pos);
        if (FFWaterlogging.isLeveled(blockState)) {
            if (!FFFluidUtils.isSame(fluid, Fluids.WATER)) return false;
            return FFWaterlogging.setAmount(levelAccessor, pos, blockState, newAmount);
        }
        if (blockState.isAir() || blockState.getBlock() instanceof LiquidBlock) {
            return levelAccessor.setBlock(pos, getStateForFluidByAmount(levelAccessor, pos, fluid, newAmount).createLegacyBlock(), 3);
        }
        return false;
    }

    /**
     * Checks if the block can hold the fluid at all, ignoring how much fluid it currently has.
     * Leveled waterloggable blocks can hold any amount of water, not just source water like vanilla allows.
     */
    public static boolean canHoldFluid(FlowingFluid fluid, BlockGetter blockGetter, BlockPos pos, BlockState state) {
        if (FFWaterlogging.isLeveled(state)) {
            return FFWaterlogging.canHold(state, blockGetter, pos, fluid);
        }
        return fluid.canHoldFluid(blockGetter, pos, state, asSourceStateIn_26_4(fluid));
    }


    /**
     * Removes up to {@code removeAmount} of the fluid from a single position, without searching connected fluid.
     *
     * @return how much of {@code removeAmount} could not be removed, all of it if the position holds another fluid
     */
    public static int removeAmountFromFluidAtPosWithRemainder(LevelAccessor levelAccessor, BlockPos pos, Fluid fluid, int removeAmount) {
        FluidState state = levelAccessor.getFluidState(pos);
        if (FFFluidUtils.isSame(state.getType(), fluid)) {
            int currentAmount = state.getAmount();
            if (currentAmount <= removeAmount) {
                removeAllFluidAtPos(levelAccessor, pos, fluid);
                return removeAmount - currentAmount;
            } else {
                setFluidStateAtPosToNewAmount(levelAccessor, pos, fluid, currentAmount - removeAmount);
                return 0;
            }
        }
        return removeAmount;
    }

    /**
     * Adds fluid at a position that already holds the same fluid, spreading what doesn't fit through the connected fluid,
     * up and down included, up to 80 blocks away.
     *
     * @return the amount that could not be placed, all of it if the position doesn't hold this fluid
     */
    public static int addAmountToFluidAtPosWithRemainderAndTrySpreadIfFull(LevelAccessor levelAccessor, BlockPos pos, FlowingFluid fluid, int addAmount) {
        var data = placeConnectedFluidAmountAndPlaceAction(levelAccessor, pos, addAmount, fluid);
        if (data.first() != addAmount) {
            data.second().run();
            return data.first();
        }
        return addAmount;
    }

    /**
     * As {@link #addAmountToFluidAtPosWithRemainderAndTrySpreadIfFull(LevelAccessor, BlockPos, FlowingFluid, int)},
     * choosing whether the overflow may spread to connected fluid above and below.
     */
    public static int addAmountToFluidAtPosWithRemainderAndTrySpreadIfFull(LevelAccessor levelAccessor, BlockPos pos, FlowingFluid fluid, int addAmount, boolean canSpreadUp, boolean canSpreadDown) {
        var data = placeConnectedFluidAmountAndPlaceAction(levelAccessor, pos, addAmount, fluid, 80, canSpreadUp, canSpreadDown);
        if (data.first() != addAmount) {
            data.second().run();
            return data.first();
        }
        return addAmount;
    }

    /**
     * Adds fluid to a single position holding the same fluid or no fluid, up to a full block, without spreading.
     *
     * @return the amount that did not fit, all of it if the position holds another fluid or couldn't be set
     */
    public static int addAmountToFluidAtPosWithRemainder(LevelAccessor levelAccessor, BlockPos pos, Fluid fluid, int addAmount) {
        FluidState state = levelAccessor.getFluidState(pos);
        if (state.isEmpty() || FFFluidUtils.isSame(state.getType(), fluid)) {
            int currentAmount = state.getAmount();
            if (currentAmount == 8) {
                return addAmount;
            }
            if (currentAmount + addAmount <= 8) {
                if (setFluidStateAtPosToNewAmount(levelAccessor, pos, fluid, currentAmount + addAmount)) {
                    return 0;
                }
            } else {
                if (setFluidStateAtPosToNewAmount(levelAccessor, pos, fluid, 8)) {
                    return currentAmount + addAmount - 8;
                }
            }
        }
        return addAmount;
    }


    /**
     * Whether this amount of fluid at a position can flow into its neighbour in the given direction, reading both block
     * states from the level, see the overload taking the states.
     */
    public static boolean canFluidFlowFromPosToDirection(FlowingFluid fluid, int amount, LevelAccessor levelAccessor, BlockPos fromPos, Direction direction) {
        var blockPos2 = fromPos.relative(direction);
        var blockState2 = levelAccessor.getBlockState(blockPos2);
        var fluidState2 = blockState2.getFluidState();
        return canFluidFlowFromPosToDirection(fluid, amount, levelAccessor, fromPos, levelAccessor.getBlockState(fromPos), direction, blockPos2, blockState2, fluidState2);
    }
    /**
     * Whether fluid can flow from one position into its neighbour, the check used by every flow in the mod. All of:
     * <ul>
     *     <li>the waterlogging flow mode allows flowing out of the source block and into the destination,</li>
     *     <li>the destination's fluid can be replaced by this fluid, or is empty, or is the same fluid with room for more
     *     (with less than {@code sourceAmount} sideways, or less than 8 downwards),</li>
     *     <li>the two blocks' collision shapes don't together seal the face between them, vanilla's wall check,</li>
     *     <li>the destination block can hold the fluid at all.</li>
     * </ul>
     */
    public static boolean canFluidFlowFromPosToDirection(FlowingFluid sourceFluid, int sourceAmount, BlockGetter blockGetter,
                                                         BlockPos blockPos, BlockState blockState, Direction direction,
                                                         BlockPos blockPos2, BlockState blockState2, FluidState fluidState2) {
        //add extra fluid check for replacing into self
        return FFWaterlogging.flowModeAllows(blockState, blockState2, direction)
                && (fluidState2.canBeReplacedWith(blockGetter, blockPos2, asSourceStateIn_26_4(sourceFluid), direction) || canFitIntoFluid(sourceFluid, fluidState2, direction, sourceAmount, blockState2))
                && sourceFluid.canPassThroughWall(direction, blockGetter, blockPos, blockState, blockPos2, blockState2)
                && canHoldFluid(sourceFluid, blockGetter, blockPos2, blockState2);
    }

    /**
     * As {@link #canFluidFlowFromPosToDirection(FlowingFluid, int, BlockGetter, BlockPos, BlockState, Direction, BlockPos, BlockState, FluidState)}
     * without the check that the destination's fluid has room, for the callers that check amounts themselves.
     */
    public static boolean canFluidFlowFromPosToDirectionFitOverride(FlowingFluid sourceFluid, BlockGetter blockGetter,
                                                         BlockPos blockPos, BlockState blockState, Direction direction,
                                                         BlockPos blockPos2, BlockState blockState2) {
        //add extra fluid check for replacing into self
        return FFWaterlogging.flowModeAllows(blockState, blockState2, direction)
                && sourceFluid.canPassThroughWall(direction, blockGetter, blockPos, blockState, blockPos2, blockState2)
                && canHoldFluid(sourceFluid, blockGetter, blockPos2, blockState2);
    }




    /**
     * Whether fluid could move from one position into its neighbour in the given direction, ignoring amounts.
     * Used by the connected fluid searches so that they respect the same walls as flowing does, e.g. the back of a
     * waterlogged stair block.
     */
    private static boolean canFluidMoveBetween(FlowingFluid fluid, BlockGetter blockGetter,
                                               BlockPos fromPos, BlockState fromState, Direction direction,
                                               BlockPos toPos, BlockState toState) {
        return FFWaterlogging.flowModeAllows(fromState, toState, direction)
                && fluid.canPassThroughWall(direction, blockGetter, fromPos, fromState, toPos, toState);
    }

    /**
     * Whether the destination's fluid has room for this fluid: it's empty, or it's the same fluid and holds less than 8
     * when flowing down, or less than {@code amount} when flowing sideways, as fluid only levels out towards lower fluid.
     */
    private static boolean canFitIntoFluid(Fluid thisFluid, FluidState fluidStateTo, Direction direction, int amount, BlockState blockStateTo) {
        if (fluidStateTo.isEmpty()){
            return true;
        }
        if (FFFluidUtils.isSame(fluidStateTo.getType(), thisFluid)) {
            if (direction == Direction.DOWN) {
                return fluidStateTo.getAmount() < 8;
            } else {
                return fluidStateTo.getAmount() < amount;
            }
        }
        return false;
    }

    /**
     * Plans placing fluid into the connected same fluid around a position, up to 80 blocks, up and down included.
     *
     * @see #placeConnectedFluidAmountAndPlaceActionAndNotify
     */
    public static Pair<Integer, Runnable> placeConnectedFluidAmountAndPlaceAction(final LevelAccessor levelAccessor, final BlockPos blockPos, final int amountToPlace, final FlowingFluid fluid) {
        return placeConnectedFluidAmountAndPlaceAction(levelAccessor, blockPos, amountToPlace, fluid, 80, true, true);
    }

    /**
     * Plans placing fluid into the connected same fluid around a position, without notifying flow listeners.
     *
     * @see #placeConnectedFluidAmountAndPlaceActionAndNotify
     */
    public static Pair<Integer, Runnable> placeConnectedFluidAmountAndPlaceAction(final LevelAccessor levelAccessor, final BlockPos blockPos, final int amountToPlace, final FlowingFluid fluid, int depth, boolean doUp, boolean doDown) {
        return placeConnectedFluidAmountAndPlaceActionAndNotify(levelAccessor, blockPos, amountToPlace, fluid, depth, doUp, doDown, false);
    }

    /**
     * Plans placing an amount of fluid at a position that already holds the same fluid, filling it first and then the
     * connected fluid and air around it, see {@link #placeConnectedFluidAmountAndPlaceActionCanIgnoreStart}.
     * <p>
     * Nothing changes until the returned action runs, so the caller can decide based on how much would fit, e.g. only
     * removing fluid from elsewhere if some of it can be placed.
     *
     * @param depth           the most positions the search may visit
     * @param doUp            whether the search may continue upwards
     * @param doDown          whether the search may continue downwards
     * @param notifyListeners whether to notify flow listeners, such as Create water wheels, of the placements
     * @return the amount that would not fit, and the action placing the rest, which is null if nothing would fit or the
     * start position doesn't hold this fluid
     */
    public static Pair<Integer, Runnable> placeConnectedFluidAmountAndPlaceActionAndNotify(final LevelAccessor levelAccessor, final BlockPos blockPos, final int amountToPlace, final FlowingFluid fluid, int depth, boolean doUp, boolean doDown, boolean notifyListeners) {
        var originalState = levelAccessor.getFluidState(blockPos);
        int originalAmount = originalState.getAmount();
        if (FFFluidUtils.isSame(originalState.getType(), fluid) && originalAmount > 0) {

            //check for quick exit
            if (originalAmount + amountToPlace <= 8) {
                return Pair.of(0,()->{
                    FFFluidUtils.setFluidStateAtPosToNewAmount(levelAccessor, blockPos, fluid, originalAmount + amountToPlace);
                    if (notifyListeners) notifyListeners(levelAccessor, blockPos, Direction.DOWN, fluid, false);
                });
            }
            return placeConnectedFluidAmountAndPlaceActionCanIgnoreStart(levelAccessor, blockPos, amountToPlace, fluid, depth, doUp, doDown, null, notifyListeners, null);
        }
        return Pair.of(amountToPlace, null);
    }

    /**
     * Breadth first search outwards from a position through the same fluid and air, planning to fill each with the
     * amount to place until it's all placed or the search grows past {@code depth} positions. Horizontal neighbours are
     * searched in a random order first, then up and down if allowed. Only plain air and the same fluid are filled,
     * waterloggable blocks are passed through but never filled here.
     *
     * @param ignore     positions never searched, e.g. the displacing block itself, and the start position too if it's
     *                   in this list
     * @param startState the state to use for the start position, instead of reading it, see the comment below
     * @return the amount that would not fit, and the action placing the rest, null if nothing would fit
     */
    public static @NotNull Pair<Integer, Runnable> placeConnectedFluidAmountAndPlaceActionCanIgnoreStart(
            LevelAccessor levelAccessor, BlockPos blockPos, int amountToPlace, FlowingFluid fluid, int depth, boolean doUp, boolean doDown, @Nullable List<BlockPos> ignore, boolean notifyListeners, @Nullable BlockState startState) {

        final var search = new ConnectedPlaceSearch(levelAccessor, fluid, depth, doUp, doDown, notifyListeners);
        final List<BlockPos> toCheck = search.toCheck;

        // the start pos must be marked seen, otherwise a neighbour can re-add it and it would be counted (and filled) twice
        // the start pos uses DOWN to match the quick exit notify behaviour
        // displacement passes the displaced fluid's state, as the block now placed there would block the wall checks,
        // e.g. no fluid can pass out through the faces of a full block, so none could be pushed sideways
        search.add(blockPos, startState != null ? startState : search.reader.getBlockState(blockPos), Direction.DOWN);
        if (ignore != null) {
            for (BlockPos ignored : ignore) search.seen.add(ignored.asLong());
        }

        search.addSurroundingPositions(0);

        List<Runnable> onSuccessPlacers = new ArrayList<>();
        int amountLeftToPlace = amountToPlace;
        int i = ignore != null && ignore.contains(blockPos) ? 1 : 0;
        for (; i < toCheck.size(); i++) {
            var pos = toCheck.get(i);

            if (toCheck.size() > depth) break;

            var blockState = search.states.get(i);
            var state = blockState.getFluidState();
            if (FFFluidUtils.isSame(fluid, state.getType())
                    || (state.isEmpty() && blockState.isAir())) { // only concerned with air blocks, we aren't going to f around with waterloggables here
                int space = 8-state.getAmount();
                if (space > 0) {

                    if (space >= amountLeftToPlace) {
                        int newAmount = state.getAmount() + amountLeftToPlace;
                        onSuccessPlacers.add(() -> FFFluidUtils.setFluidStateAtPosToNewAmount(levelAccessor, pos, fluid, newAmount));
                        amountLeftToPlace = 0;
                        i++; // include this final placement position in the notified range
                        break;
                    } else {
                        onSuccessPlacers.add(() -> FFFluidUtils.setFluidStateAtPosToNewAmount(levelAccessor, pos, fluid, 8));
                        amountLeftToPlace -= space;
                    }
                }
                // keep searching
                search.addSurroundingPositions(i);
            }
        }
        if (amountLeftToPlace == amountToPlace) {
            //failed to find enough fluid so cancel
            return Pair.of(amountToPlace, null);
        }

        final int notifyEnd = Math.min(i, toCheck.size());
        final List<Direction> dirs = search.dirs;
        return Pair.of(amountLeftToPlace, () -> {
            onSuccessPlacers.forEach(Runnable::run);
            if (dirs != null) {
                // This technically differs from the flowing fluids tick notifier as it notifies of the flow To this pos
                // rather than the flow From this pos, but for our purposes this is fine
                for (int j = 0; j < notifyEnd; j++) {
                    notifyListeners(levelAccessor, toCheck.get(j), dirs.get(j), fluid, false);
                }
            }
        });
    }

    /**
     * Breadth first search state for {@link #placeConnectedFluidAmountAndPlaceActionCanIgnoreStart}.
     * This search runs for most fluid ticks inside large bodies of fluid, so it avoids repeated block state reads:
     * each added position's state is read once and kept index-aligned with {@link #toCheck}. Nothing is placed until
     * the returned action runs, so these states stay valid for the whole search.
     */
    private static final class ConnectedPlaceSearch {
        final List<BlockPos> toCheck = new ArrayList<>(); // for O(1) ordered index access
        final List<BlockState> states = new ArrayList<>(); // index-aligned with toCheck
        final LongSet seen = new LongOpenHashSet(); // BlockPos.asLong() keys, for O(1) containment checks
        final @Nullable List<Direction> dirs; // index-aligned with toCheck, only tracked when notifying listeners

        private final LevelAccessor level;
        final FFChunkCachedReader reader;
        private final FlowingFluid fluid;
        private final int depth;
        private final boolean doUp;
        private final boolean doDown;

        ConnectedPlaceSearch(LevelAccessor level, FlowingFluid fluid, int depth, boolean doUp, boolean doDown, boolean notifyListeners) {
            this.level = level;
            this.reader = new FFChunkCachedReader(level);
            this.fluid = fluid;
            this.depth = depth;
            this.doUp = doUp;
            this.doDown = doDown;
            this.dirs = notifyListeners ? new ArrayList<>() : null;
        }

        /** Adds a position to the search, recording the direction it was reached from for listeners. */
        void add(BlockPos pos, BlockState state, Direction direction) {
            seen.add(pos.asLong());
            toCheck.add(pos);
            states.add(state);
            if (dirs != null) dirs.add(direction);
        }

        /**
         * Adds the reachable unseen neighbours of the position at this index, horizontals first in a random order, then up
         * and down if allowed, stopping as soon as the search has grown past its depth.
         */
        void addSurroundingPositions(int index) {
            final BlockPos from = toCheck.get(index);
            final BlockState fromState = states.get(index);
            for (Direction direction : getCardinalsShuffle(level.getRandom())) {
                if (!tryAdd(from, fromState, direction)) return;
            }
            // do these last just as preference
            if (doUp && !tryAdd(from, fromState, Direction.UP)) return;
            if (doDown) tryAdd(from, fromState, Direction.DOWN);
        }

        /**
         * @return false once the search has grown past its depth, the search stops before checking any further
         * positions so reading more neighbour states would be wasted.
         */
        private boolean tryAdd(BlockPos from, BlockState fromState, Direction direction) {
            BlockPos offset = from.relative(direction);
            if (seen.contains(offset.asLong())) return true;
            BlockState offsetState = reader.getBlockState(offset);
            // the fluid must be able to flow there, not pass through walls such as the back of a stair block,
            // not marked as seen when blocked, as it may still be reachable via another path
            if (canFluidMoveBetween(fluid, level, from, fromState, direction, offset, offsetState)) {
                add(offset, offsetState, direction);
            }
            return toCheck.size() <= depth;
        }
    }


    /**
     * Removes between {@code minAmountRequired} and {@code maxAmountToFind} of the fluid from a position and the same
     * fluid connected to it, e.g. filling a bucket, removing nothing if there isn't enough.
     *
     * @return the amount removed, 0 if less than the minimum was found
     */
    public static int collectConnectedFluidAmountAndRemove(final LevelAccessor levelAccessor, final BlockPos blockPos, final int minAmountRequired, final int maxAmountToFind, final FlowingFluid fluid) {
        var data = collectConnectedFluidAmountAndRemoveAction(levelAccessor,blockPos, minAmountRequired, maxAmountToFind, fluid);
        if (data.first() != 0) {
            data.second().run();
            return data.first();
        }
        return 0;
    }

    /**
     * Plans collecting fluid within 40 positions, see
     * {@link #collectConnectedFluidAmountAndRemoveAction(LevelAccessor, BlockPos, int, int, FlowingFluid, int)}.
     */
    public static Pair<Integer, Runnable> collectConnectedFluidAmountAndRemoveAction(final LevelAccessor levelAccessor, final BlockPos blockPos, final int minAmountRequired, final int maxAmountToFind, final FlowingFluid fluid) {
        return collectConnectedFluidAmountAndRemoveAction(levelAccessor, blockPos, minAmountRequired, maxAmountToFind, fluid, 40);
    }

    /**
     * Plans collecting up to {@code maxAmountToFind} of the fluid, starting at a position holding it and searching
     * breadth first through connected blocks of the same fluid, in all 6 directions in a random order, until enough is
     * found or {@code depth} positions were visited. Each block found is planned to be emptied, the last only partly if
     * it holds more than is needed.
     * <p>
     * Nothing changes until the returned action runs.
     *
     * @return the amount found and the action removing it, or 0 and null if less than {@code minAmountRequired} was found
     */
    public static Pair<Integer, Runnable> collectConnectedFluidAmountAndRemoveAction(final LevelAccessor levelAccessor, final BlockPos blockPos, final int minAmountRequired, final int maxAmountToFind, final FlowingFluid fluid, int depth) {
        var originalState = levelAccessor.getFluidState(blockPos);
        int originalAmount = originalState.getAmount();
        if (FFFluidUtils.isSame(originalState.getType(), fluid) && originalAmount > 0) {

            //check for quick exit
            if (originalAmount >= maxAmountToFind) {
                return Pair.of(maxAmountToFind,()->{FFFluidUtils.setFluidStateAtPosToNewAmount(levelAccessor, blockPos, fluid, originalAmount - maxAmountToFind);});
            }

            List<BlockPos> toCheck = new ArrayList<>(); // for O(1) ordered index access
            Set<BlockPos> seen = new HashSet<>(); // for O(1) containment checks
            toCheck.add(blockPos);
            seen.add(blockPos);

            List<Runnable> onSuccessAirSetters = new ArrayList<>();
            int foundAmount = 0;

            for (int i = 0; i < toCheck.size(); i++) {
                var pos = toCheck.get(i);

                if (toCheck.size() > depth) break;

                var blockState = levelAccessor.getBlockState(pos);
                var state = blockState.getFluidState();
                if (FFFluidUtils.isSame(fluid, state.getType())) {
                    int amount = state.getAmount();
                    if (amount > 0) {
                        foundAmount += amount;
                        if (foundAmount > maxAmountToFind) {
                            final int finalLevel = foundAmount - maxAmountToFind;
                            onSuccessAirSetters.add(() -> FFFluidUtils.setFluidStateAtPosToNewAmount(levelAccessor, pos, fluid, finalLevel));
                            foundAmount = maxAmountToFind;
                            break;
                        } else {
                            onSuccessAirSetters.add(() -> FFFluidUtils.removeAllFluidAtPos(levelAccessor, pos, fluid));
                            if (foundAmount == maxAmountToFind) break;
                            for (Direction direction : Direction.allShuffled(levelAccessor.getRandom())) {
                                BlockPos offset = pos.relative(direction);
                                if (seen.contains(offset)) continue;
                                // the collected fluid must be able to flow from there to here, not through walls such
                                // as the back of a stair block, not marked as seen when blocked, as it may still be
                                // reachable via another path
                                if (!canFluidMoveBetween(fluid, levelAccessor, offset, levelAccessor.getBlockState(offset),
                                        direction.getOpposite(), pos, blockState)) continue;
                                seen.add(offset);
                                toCheck.add(offset);
                            }
                        }
                    }
                }
            }
            if (foundAmount < minAmountRequired) {
                //failed to find enough fluid so cancel
                return Pair.of(0, null);
            }

            return Pair.of(foundAmount, ()->{onSuccessAirSetters.forEach(Runnable::run);});
        }
        return Pair.of(0, null);
    }

    /** The 4 horizontal directions in a random order, a shared immutable list, so it must not be modified. */
    public static List<Direction> getCardinalsShuffle(RandomSource random) {
        return HORIZONTAL_PERMUTATIONS.get(random.nextInt(HORIZONTAL_PERMUTATIONS.size()));
    }



    /** The source variant of a fluid before 26.4, or the fluid itself after, as source and flowing are one fluid. */
    public static Fluid sourceOf(Fluid fluid) {
        //#if MC >= 26.4
        //$$ return fluid;
        //#else
        return fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid;
        //#endif
    }

    /**
     * @return how much of a fluid a reaction with another fluid uses up, e.g. lava making stone: the fluid's drop off, the
     * least amount it flows in, or all of it when it has less than that. Never less than 1.
     */
    public static int reactionConsumeAmount(Fluid fluid, int amount, LevelReader level) {
        int dropOff = fluid instanceof FFFlowingFluid flowing ? flowing.ff$getDropOff(level) : 1;
        return Math.max(1, Math.min(amount, dropOff));
    }

    /**
     * Whether placing this block into the fluid should not displace it, e.g. ice or sponges, matching the registered
     * blocks, block tags, block ids and tag ids for this fluid.
     */
    private static boolean checkBlockIsNonDisplacer(Fluid anyFluid, BlockState state) {
        final Fluid fluid = sourceOf(anyFluid);
        if (matchesAny(FlowingFluids.nonDisplacers.get(fluid), state::is)) return true;
        if (matchesAny(FlowingFluids.nonDisplacerTags.get(fluid), state::is)) return true;

        List<String> ids = FlowingFluids.nonDisplacerIds.get(fluid);
        if (ids != null && !ids.isEmpty()) { // only build the id string when there is something to compare it to
            //#if MC > 1.20.1
            String blockId = BuiltInRegistries.BLOCK.wrapAsHolder(state.getBlock()).getRegisteredName();
            //#else
            //$$ String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            //#endif
            if (ids.contains(blockId)) return true;
        }

        return matchesAny(FlowingFluids.nonDisplacerTagIds.get(fluid),
                //#if MC >= 26.1
                //$$ tag -> state.tags().anyMatch(it -> it.location().toString().equals(tag)));
                //#else
                tag -> state.getTags().anyMatch(it -> it.location().toString().equals(tag)));
                //#endif
    }

    /** Whether any item matches the condition, false for null. A loop rather than a stream, as it runs per block change. */
    private static <T> boolean matchesAny(Iterable<T> items, Predicate<T> condition) {
        if (items == null) return false;
        for (T item : items) {
            if (condition.test(item)) return true;
        }
        return false;
    }

    /**
     * Called for every block change in a loaded chunk: when a block replaces fluid, e.g. a player placing stone into
     * water or a piston pushing a block into it, the displaced fluid is moved elsewhere rather than deleted.
     * <p>
     * The fluid goes, in order of preference: in the piston's direction for piston moves, straight up the column of the
     * same fluid above, then into the nearest connected fluid or air found by a broad search. Whatever can't be placed is
     * lost, and a bucket fill or empty sound tells the player which happened.
     * <p>
     * Nothing is displaced on the client, while the mod itself is moving fluid, when a fluid or waterlogged block is
     * placed, when a waterloggable takes the fluid in, or for blocks registered as non displacers.
     *
     * @param flags         the block update flags of the change, used to detect piston moves
     * @param originalState the block state that was replaced
     */
    public static void displaceFluids(final Level level, final BlockPos pos, final BlockState state, final int flags, final LevelChunk levelChunk, final BlockState originalState) {
        // oof, this check is a big one, but important! as displacement is costly but necessary
        // try and order in most likely to least likely to avoid unnecessary checks
        if (level.isClientSide() || !FlowingFluids.config.enableMod || FlowingFluids.isManeuveringFluids) return;

        // e.g. trapdoors opening or closing, so nearby fluid can start flowing into or out of them
        FFWaterlogging.wakeFluidAroundChangedWaterloggable(level, pos, state, originalState);

        boolean isPistonMove = FlowingFluids.config.enablePistonPushing
                && ((flags & 18) == 18 // flag 18 is set by piston destruction
                    || pos.equals(FlowingFluids.pistonDestroyingPos)); // NeoForge, which doesn't always set it
        if ((FlowingFluids.config.enableDisplacement || isPistonMove)
                && !originalState.getFluidState().isEmpty() // assert that the original state is a fluid
                && originalState.getFluidState().getType() instanceof FlowingFluid flowSource
                && FlowingFluids.config.isFluidAllowed(flowSource) // check if the fluid is not in the ignored list
                && (isPistonMove || !state.isAir()) // covers most block breaking updates
                && state.getFluidState().isEmpty() // not placing a waterlogged or fluid block
                && (flags & 64) != 64 // Piston moved flag
                && !(state.getBlock() instanceof LiquidBlockContainer && originalState.getBlock() instanceof BucketPickup)
                && !checkBlockIsNonDisplacer(flowSource, state) // check if the block is a displacer
               ) {
            // fluid block was replaced, lets try and displace the fluid
            FlowingFluids.isManeuveringFluids = true;

            // we will displace upwards first with a simpler algorithm to any height simply as a preference
            // upwards recursively until it hits air or non-fluid),
            // then we more thoroughly search through connected fluid blocks to find further away blocks to place into

            try {
                int amountRemaining = originalState.getFluidState().getAmount();

                boolean didUp = false;
                boolean piston = isPistonMove && FlowingFluids.lastPistonMoveDirection != null;
                // if piston has caused this try to displace via it's direction first
                if (piston) {
                    if (FlowingFluids.lastPistonMoveDirection == Direction.UP) {
                        amountRemaining = displaceUpFar(level, pos, levelChunk, flowSource, amountRemaining);
                        didUp = true;
                    }
                    if (amountRemaining > 0) {
                        amountRemaining = displaceDeepSearch(level, pos, originalState, flowSource, amountRemaining,
                                FlowingFluids.lastPistonMoveDirection, false);
                    }
                }

                if (FlowingFluids.config.enableDisplacement) {
                    // normal displacements, with some performance consideration to skip piston direction if we did that first
                    if (!didUp && amountRemaining > 0) {
                        amountRemaining = displaceUpFar(level, pos, levelChunk, flowSource, amountRemaining);
                    }
                    if (amountRemaining > 0) {
                        // only pass the piston direction if this is actually a piston move, otherwise a non-piston block
                        // change during a piston move would restrict the search to the single piston direction
                        amountRemaining = displaceDeepSearch(level, pos, originalState, flowSource, amountRemaining,
                                piston ? FlowingFluids.lastPistonMoveDirection : null, piston);
                    }
                }

                // play sounds
                if (FlowingFluids.config.displacementSounds.allow(piston)) {
                    boolean lava = FFFluidUtils.isSame(flowSource, Fluids.LAVA);
                    level.playSound(null, pos,
                            amountRemaining > 0
                                    ? (lava ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_FILL)
                                    : (lava ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY),
                            SoundSource.BLOCKS, 1.0F, 1.0F
                    );
                }
            } finally {
                FlowingFluids.isManeuveringFluids = false;
            }
        }
    }

    /**
     * Places displaced fluid into the connected fluid and air around the position, searching up to
     * {@code 200 * displacementDepthMultiplier} positions.
     *
     * @param pistonDirection     the direction of a piston move, or null
     * @param skipPistonDirection true to search every direction except the piston's, false to only search in the piston's
     *                            direction, when a piston direction is given
     * @return the amount that could not be placed
     */
    private static int displaceDeepSearch(Level level, BlockPos pos, BlockState originalState, FlowingFluid flowSource, int amountRemaining,
                                          @Nullable Direction pistonDirection, boolean skipPistonDirection) {
        // we have already considered the priority direct neighbors and recursively upward
        // lets now search more thoroughly as we really don't want to lose fluid

        var positionsToIgnore = new ArrayList<BlockPos>();
        positionsToIgnore.add(pos);

        if (pistonDirection != null) {
            if (skipPistonDirection) {
                positionsToIgnore.add(pos.relative(pistonDirection));
            } else {
                for (Direction direction : Direction.values()) {
                    if (direction != pistonDirection) {
                        positionsToIgnore.add(pos.relative(direction));
                    }
                }
            }
        }

        var result = placeConnectedFluidAmountAndPlaceActionCanIgnoreStart(level, pos,
                amountRemaining, flowSource, (int) (200 * FlowingFluids.config.displacementDepthMultiplier), true, true, positionsToIgnore, false, originalState);

        // finalize placement if we found anywhere to put it and break if we are done
        if (result.first() < amountRemaining) {
            result.second().run();
            amountRemaining = result.first(); //last line of method its redundant
        }
        return amountRemaining;
    }

    /**
     * Places displaced fluid straight up: fills the column of the same fluid above, then the first air block on top of it,
     * up to {@code 48 * displacementDepthMultiplier} blocks or the build height.
     *
     * @return the amount that could not be placed
     */
    private static int displaceUpFar(Level level, BlockPos pos, LevelChunk levelChunk, FlowingFluid flowSource, int amountRemaining) {
        BlockPos.MutableBlockPos posTraversing = pos.mutable();
        int height = Math.min(levelChunk
                //#if MC > 12100
                .getMaxY() // inclusive
                //#else
                //$$ .getMaxBuildHeight() - 1 // exclusive, so -1 to keep the last placement inside the world
                //#endif
            , pos.getY() + (int) (48 * FlowingFluids.config.displacementDepthMultiplier));

        while (amountRemaining > 0 && posTraversing.getY() < height) {
            posTraversing.move(Direction.UP);
            BlockState offsetState = level.getBlockState(posTraversing);
            // only travel up through the same fluid, a different fluid (e.g. lava above water) blocks the column
            if (FFFluidUtils.isSame(offsetState.getFluidState().getType(), flowSource)) {
                amountRemaining = addAmountToFluidAtPosWithRemainder(level, posTraversing, flowSource, amountRemaining);
            } else if (offsetState.isAir()) {
                // place only what remains, earlier partial fills on the way up may have already consumed some of it
                if (level.setBlock(posTraversing, getBlockForFluidByAmount(flowSource, amountRemaining), 3)) {
                    amountRemaining = 0;
                }
                break;
            } else {
                break;
            }
        }
        return amountRemaining;
    }

    /**
     * Whether a y level is within the heights where infinite biome refilling/draining applies.
     * By default, this is the sea level surface layer and everything below it.
     * With only_infinite_biomes_at_sea_level, only the top water layer (seaLevel - 1) and the layer above it (seaLevel).
     */
    public static boolean isWithinInfiniteBiomeHeights(int seaLevel, int y) {
        return FlowingFluids.config.fastBiomeRefillAtSeaLevelOnly
                ? seaLevel == y || seaLevel - 1 == y
                : seaLevel >= y && y > 0;
    }

    /** Whether water refills itself in this biome, by the registered infinite biome tags and biomes, and TerraFirmaCraft's. */
    public static boolean matchInfiniteBiomes(Holder<Biome> biome){
        if (matchesAny(FlowingFluids.infiniteBiomeTags, biome::is)) return true;
        if (FFTerraFirmaCraft.active() && FFTerraFirmaCraft.isInfiniteBiome(biome)) return true;
        // set lookup rather than iterating, Holder#is(ResourceKey) is just a key equality check
        return biome.unwrapKey().map(FlowingFluids.infiniteBiomes::contains).orElse(false);
    }


    /** Game time of the last flow sound, to play at most one every 3 seconds. */
    private static long lastFlowSoundTime = 0;

    /**
     * Plays the ambient water or lava sound at a flowing fluid, with the configured chance and at most once every 60 ticks
     * across the whole server, so large flows aren't deafening.
     */
    public static void playFlowSound(Level level, BlockPos blockPos, Fluid fluid) {
        if (FlowingFluids.config.flowSoundChance == 0f) return;
        if (level.getRandom().nextFloat() > FlowingFluids.config.flowSoundChance) return;

        long currentTime = level.getGameTime();
        if (lastFlowSoundTime + 60 > currentTime) return;

        boolean lava = FFFluidUtils.isSame(fluid, Fluids.LAVA);
        level.playSound(null, blockPos, lava ? SoundEvents.LAVA_AMBIENT : SoundEvents.WATER_AMBIENT,
                SoundSource.BLOCKS, 1.0F, 1.0F
        );

        lastFlowSoundTime = currentTime;
    }

    /**
     * Tells the flow listeners registered at a position, such as Create water wheels, that fluid flowed there. Listeners
     * whose block entity is gone are removed, and the position's entry is dropped once empty, so the per tick check of
     * whether a level has any listeners stays cheap.
     *
     * @param direction the direction of the flow
     * @param downAlso  whether this fluid also flowed down in the same tick
     */
    public static void notifyListeners(LevelAccessor level, BlockPos pos, Direction direction, Fluid fluid, boolean downAlso) {
        if (level.isClientSide() || !(level instanceof FFFlowListenerLevel flowListenerLevel)) return;

        Map<BlockPos, Set<BlockPos>> listeners = flowListenerLevel.ff$getFlowListenerPositions();
        Set<BlockPos> positions = listeners.get(pos);
        if (positions != null) {
            if (positions.isEmpty()) {
                listeners.remove(pos);
                return;
            }

            for (Iterator<BlockPos> iterator = positions.iterator(); iterator.hasNext(); ) {
                BlockPos listenerPos = iterator.next();
                if (level.getBlockEntity(listenerPos) instanceof IFFFlowListener listener) {
                    listener.ff$acceptRecentFlow(pos, direction, fluid, downAlso);
                } else {
                    iterator.remove(); // No longer a valid listener, remove it from the set
                }
            }
            // drop emptied entries immediately so the map's isEmpty() fast path can kick in
            if (positions.isEmpty()) listeners.remove(pos);
        }
    }
}
