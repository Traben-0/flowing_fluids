package traben.flowing_fluids.mixin.mixins;


import it.unimi.dsi.fastutil.Pair;
import it.unimi.dsi.fastutil.shorts.Short2BooleanMap;
import it.unimi.dsi.fastutil.shorts.Short2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.shorts.Short2IntMap;
import it.unimi.dsi.fastutil.shorts.Short2IntOpenHashMap;
import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import it.unimi.dsi.fastutil.shorts.Short2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import traben.flowing_fluids.FFFlowListenerLevel;
import traben.flowing_fluids.FFChunkCachedReader;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FFRiverFlow;
import traben.flowing_fluids.FFWaterlogging;
import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.IFFFlowListener;
import traben.flowing_fluids.config.FFConfig;

//#if CREATE
//$$ import traben.flowing_fluids.IFFFlowListener;
//#endif

import java.util.ArrayList;
import java.util.List;

import static traben.flowing_fluids.FFFluidUtils.getStateForFluidByAmount;


/**
 * The core of the mod: replaces the vanilla fluid tick of every allowed {@link FlowingFluid} with finite fluid
 * physics, where each block holds 1-8 levels of fluid that are only ever moved, never created or destroyed (except in
 * infinite water biomes and by evaporation).
 * <p>
 * Each tick a fluid block, in order:
 * <ol>
 *     <li>flows down as much as fits into the block below,</li>
 *     <li>if still full, is refilled from a full column of fluid above it through a connected search, a cheap
 *     pressure model,</li>
 *     <li>levels out with its lowest horizontal neighbour, preferring the direction with the nearest drop within the
 *     slope find distance,</li>
 *     <li>or, if too shallow to spread on flat ground, may still flow towards a nearby ledge.</li>
 * </ol>
 * Random ticks additionally let deep still water settle across flat surfaces, removing the small steps left by the
 * levelling.
 */
@Mixin(FlowingFluid.class)
public abstract class MixinFlowingFluid extends Fluid implements traben.flowing_fluids.FFFlowingFluid {




    /**
     * A key for a position near a fluid tick's source position, used in the search caches. Packs the x and z offsets from
     * the source into one byte each, so it is only unique within 128 blocks horizontally and ignores y, which holds for
     * the slope search: it stays on one y level and never reaches further than the slope find distance.
     */
    @Unique
    private static short ffCacheKey(final BlockPos sourcePos, final BlockPos spreadPos) {
        int i = spreadPos.getX() - sourcePos.getX();
        int j = spreadPos.getZ() - sourcePos.getZ();
        return (short)((i + 128 & 255) << 8 | j + 128 & 255);
    }

    /**
     * Handles flow to or from legacy waterloggable blocks, which can only ever be completely full or empty of water.
     * <p>
     * Leveled waterloggable blocks are not handled here, they hold any amount of fluid and so flow like regular fluid
     * blocks, their flow mode restrictions are applied while checking where fluid can spread to.
     *
     * @return true if the flow was handled here (including being blocked), false if it should proceed normally
     */
    @Unique
    private static boolean ff$handleWaterLoggedFlowAndReturnIfHandled(final Level level, final BlockPos posFrom, final FluidState fluidState, final int amount,
                                                                      final BlockState thisState, final BlockPos posTo, final BlockState stateTo,
                                                                      final int destFluidAmount, boolean flowingDown
    ) {
        boolean fromIsWaterloggable = FFWaterlogging.isLegacyWaterloggable(thisState);
        boolean toIsWaterloggable = FFWaterlogging.isLegacyWaterloggable(stateTo);

        //no legacy water loggables, regular fluids and leveled waterloggables both flow normally
        if (!fromIsWaterloggable && !toIsWaterloggable) return false;

        // the flow mode allowing both in and out of waterloggables would flicker endlessly with full or empty only blocks
        var flowMode = FlowingFluids.config.waterLogFlowModeV2.legacyFallback();

        //check if either to or from is water loggable and if so exit early if we cannot perform this flow due to settings
        if (fromIsWaterloggable
                && (flowingDown ? //cannot flow out
                flowMode.blocksFlowOutDown()
                : flowMode.blocksFlowOutSides())) {
            return true;
        }

        if (toIsWaterloggable && flowMode.blocksFlowIn(flowingDown)) {//cannot flow in
            return true;
        }

        //from here the flow is allowed to proceed, but legacy water loggables can only be full or empty

        int totalAmount = destFluidAmount + amount;
        if (totalAmount < 8) { //crucial this only runs after we confirm they are waterloggables, as otherwise return should be false
            return true; //do nothing
        }

        if (toIsWaterloggable) {
            int remaining = totalAmount - 8;
            // a legacy waterloggable source can't be left partially filled
            if (fromIsWaterloggable && remaining > 0) return true;
            FFFluidUtils.setFluidStateAtPosToNewAmount(level, posFrom, fluidState.getType(), remaining);
            FFFluidUtils.setFluidStateAtPosToNewAmount(level, posTo, fluidState.getType(), 8);
        } else {//from
            //don't flow out if destination cannot take all 8 levels of fluid
            if (destFluidAmount > 0) return true;
            FFFluidUtils.setFluidStateAtPosToNewAmount(level, posFrom, fluidState.getType(), 0);
            FFFluidUtils.setFluidStateAtPosToNewAmount(level, posTo, fluidState.getType(), 8);
        }
        return true;
    }

    /** Fluids handled by the mod always random tick, for the random settling in {@link #randomTick}. */
    @Override
    protected boolean isRandomlyTicking() {
        if (FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(this))
            return true;
        return super.isRandomlyTicking();
    }

    /**
     * Random settling: deep still fluid, with no fluid above it, walks up to {@code randomTickLevelingDistance} blocks in
     * a random direction (optionally zig-zagging) across the surface of the same fluid, and moves one level into the first
     * block that is at least 2 levels lower. This slowly smooths out the 1 level steps that regular levelling leaves on
     * large flat surfaces, without the cost of ticking every block.
     * <p>
     * Stops at anything that isn't a plain fluid block of this fluid with nothing above it, at deeper fluid, and at chunks
     * that aren't fully loaded, as reading those would load them on the main thread.
     */
    @Override
    protected void randomTick(
                    //#if MC > 12100
                    ServerLevel
                    //#else
                    //$$ Level
                    //#endif
                    level
            , final BlockPos pos, final FluidState state, final RandomSource random) {
        super.randomTick(level, pos, state, random);
        //random settle behaviour
        final int amount = state.getAmount();
        if (!FlowingFluids.config.enableMod
                || FlowingFluids.config.randomTickLevelingDistance <= 0
                || !FlowingFluids.config.isFluidAllowed(this)
                || amount <= getDropOff(level) // cheap checks first, before any chunk or block lookups
        ) return;

        // single chunk lookup for all start position checks, also reused as the loop's first chunk,
        // each level.getBlockState()/getFluidState() call goes through ServerChunkCache.getChunk() which is relatively costly at random tick volume
        LevelChunk chunk = level.getChunkAt(pos);
        if (chunk.getFluidTicks().count() < 16 //ignore chunks with many updating fluids
                && !FFFluidUtils.isSame(chunk.getFluidState(pos.above()).getType(), this)//don't settle if there is a fluid above
                // only settle from fluid blocks, waterlogged blocks may have walls blocking this, they settle via ticks
                && chunk.getBlockState(pos).getBlock() instanceof LiquidBlock
        ) {
            //search in a random direction up to 32 blocks for a lower fluid to level out with

            final int amountLess = amount - 1;

            final RandomSource rand = level.getRandom();
            final Direction randomDirection = Direction.Plane.HORIZONTAL.getRandomDirection(rand);

            // either move straight, or randomly zig-zag between the direction and one fixed off-step direction
            final Direction offStep = rand.nextBoolean() ? null
                    : rand.nextBoolean() ? randomDirection.getClockWise() : randomDirection.getCounterClockWise();

            final BlockPos.MutableBlockPos movingDir = pos.mutable();
            final BlockPos.MutableBlockPos movingDirAbove = pos.above().mutable();

            int chunkX = pos.getX() >> 4;
            int chunkZ = pos.getZ() >> 4;

            for (int i = 0; i < FlowingFluids.config.randomTickLevelingDistance; i++) {
                final Direction dir = offStep == null || rand.nextBoolean() ? randomDirection : offStep;
                movingDir.move(dir);
                movingDirAbove.move(dir);

                // never step into a chunk that isn't fully loaded, level.getBlockState() would synchronously
                // load/generate it on the main thread, random ticks near the edge of simulation distance hit this constantly.
                // getChunkNow() is non-blocking and only returns FULL chunks; level.hasChunk() is NOT enough.
                final int newChunkX = movingDir.getX() >> 4;
                final int newChunkZ = movingDir.getZ() >> 4;
                if (newChunkX != chunkX || newChunkZ != chunkZ) {
                    chunk = level.getChunkSource().getChunkNow(newChunkX, newChunkZ);
                    if (chunk == null) return;
                    chunkX = newChunkX;
                    chunkZ = newChunkZ;
                }

                var stateDir = chunk.getBlockState(movingDir);
                if (!(stateDir.getBlock() instanceof LiquidBlock)) return;

                var fluidStateDir = stateDir.getFluidState();
                if (!FFFluidUtils.isSame(fluidStateDir.getType(), this)) return;

                if (FFFluidUtils.isSame(chunk.getFluidState(movingDirAbove).getType(), this)) return;

                int amountDir = fluidStateDir.getAmount();
                if (amountDir > amount) return;

                if (amountDir < amountLess) {
                    FFFluidUtils.setFluidStateAtPosToNewAmount(level, movingDir, this, amountDir + 1);
                    FFFluidUtils.setFluidStateAtPosToNewAmount(level, pos, this, amountLess);
                    return;
                }
                //continue;
            }
        }
    }

    @Shadow
    protected abstract int getDropOff(final LevelReader levelReader);

    @Override
    public int ff$getDropOff(final LevelReader level) {
        return getDropOff(level);
    }

    @Shadow
    protected abstract void spreadTo(final LevelAccessor levelAccessor, final BlockPos blockPos, final BlockState blockState, final Direction direction, final FluidState fluidState);

    @Shadow
    protected abstract int getSlopeFindDistance(final LevelReader levelReader);

    /**
     * Adds the river current to still river water, this is what pushes entities.
     * Only applies when given a full level, rendering uses a render region and is handled separately.
     */
    @Inject(method = "getFlow", at = @At(value = "RETURN"), cancellable = true)
    private void ff$riverFlow(final BlockGetter blockGetter, final BlockPos pos, final FluidState fluidState, final CallbackInfoReturnable<Vec3> cir) {
        if (!(blockGetter instanceof Level level)
                || !FlowingFluids.config.enableMod
                || !FlowingFluids.config.riverFlowPushesEntities) return;

        var flow = cir.getReturnValue();
        if (flow.x != 0 || flow.z != 0) return;

        var river = FFRiverFlow.flowAt(level, pos, fluidState);
        if (river != null) cir.setReturnValue(river);
    }

    @Shadow
    public abstract int getAmount(final FluidState state);


    //#if MC >= 26.4
    //$$ protected MixinFlowingFluid(final Fluid.Properties properties) {
    //$$     super(properties);
    //$$ }
    //#endif

    /**
     * Changes how high fluids render and collide for each amount, depending on the {@code fullLiquidHeight} setting,
     * e.g. so that 8 levels fill a whole block, or every amount renders as a thin layer.
     */
    @Inject(method = "getOwnHeight", at = @At(value = "HEAD"), cancellable = true)
    private void ff$differentRenderHeight(final FluidState state, final CallbackInfoReturnable<Float> cir) {
        if (FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(state)
                && FlowingFluids.config.fullLiquidHeight != FFConfig.LiquidHeight.REGULAR) {
            cir.setReturnValue(
                    switch (FlowingFluids.config.fullLiquidHeight) {
                        case BLOCK -> state.getAmount() / 8F;
                        case SLAB -> state.getAmount() / 16F;
                        case CARPET -> 0.0625f;
                        case REGULAR_LOWER_BOUND -> (state.getAmount() - 0.9F) * (8.0F / 9.0F) / 7.0F;
                        case BLOCK_LOWER_BOUND -> (state.getAmount() - 0.9F) / 7.0F;
                        default -> state.getAmount() / 9.0F;
                    }
            );
        }
    }

    /**
     * Replaces the vanilla fluid tick with the mod's finite flow for allowed fluids, see the class description for the
     * order of the steps.
     * <p>
     * Infinite water biomes: within the configured heights of an infinite biome with sky access, water may not be
     * consumed by flowing (the source block is restored afterwards with {@code infiniteWaterBiomeNonConsumeChance}), and
     * water at sea level drains into full water below it, so the sea surface stays flat.
     * <p>
     * The flow directions are collected and passed to flow listeners, such as Create water wheels, after the tick, and a
     * flow sound plays if a deep block changed.
     * <p>
     * When the mod is disabled, or the fluid is ignored, the vanilla tick runs, except for partially waterlogged blocks,
     * which vanilla would replace with their fluid.
     * <p>
     * Infinite biomes apply to water and the fluids that behave as water, see {@link FFFluidUtils#isWaterLike}.
     */
    @Inject(method = "tick", at = @At(value = "HEAD"), cancellable = true)
    private void ff$tickMixin(
                    //#if MC > 12100
                    ServerLevel level,
                    //#else
                    //$$ Level level,
                    //#endif
                    final BlockPos blockPos,
                    //#if MC > 12100
                    BlockState thisState,
                    //#endif
                    final FluidState fluidState, final CallbackInfo ci) {
        //#if MC <= 12100
        //$$ BlockState thisState = level.getBlockState(blockPos);
        //#endif
        if (ff$tick(level, blockPos, thisState, fluidState)) ci.cancel();
    }

    /** The body of {@link #ff$tickMixin}, shared with fluids that override the tick, see {@link traben.flowing_fluids.FFFlowingFluid#ff$tick}. */
    @Override
    public boolean ff$tick(final Level level, final BlockPos blockPos, final BlockState thisState, final FluidState fluidState) {
        if (FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(fluidState)) {
            // the original tick is cancelled from here on

            if (FlowingFluids.config.dontTickAtLocation(blockPos, level)) {
                level.scheduleTick(blockPos, this, 200 + level.random.nextInt(200)); // 10 - 20 seconds delay
                return true; // do not calculate and delay the tick
            }

            if (FlowingFluids.debug_killFluidUpdatesUntilTime > 0) {
                long diff = FlowingFluids.debug_killFluidUpdatesUntilTime - System.currentTimeMillis();
                if (diff > 0) {
                    return true; // kill this update
                } else {
                    FlowingFluids.debug_killFluidUpdatesUntilTime = 0;
                }
            }

            int seaLevel = FFFluidUtils.seaLevel(level);
            boolean withinInfBiomeHeights = FFFluidUtils.isWithinInfiniteBiomeHeights(seaLevel, blockPos.getY());

            boolean isWaterAndInfiniteBiome = withinInfBiomeHeights
                    && FFFluidUtils.isWaterLike(fluidState.getType())
                    && FFFluidUtils.matchInfiniteBiomes(level.getBiome(blockPos))
                    && level.getBrightness(LightLayer.SKY, blockPos) > 0;

            boolean dontConsumeWater = isWaterAndInfiniteBiome
                    && seaLevel != blockPos.getY()
                    && level.getRandom().nextFloat() < FlowingFluids.config.infiniteWaterBiomeNonConsumeChance;

            // track the final direction we flowed towards for listeners e.g. create water wheels
            boolean haveListeners = !((FFFlowListenerLevel) level).ff$getFlowListenerPositions().isEmpty();
            List<Pair<BlockPos, Direction>> forListeners = haveListeners ? new ArrayList<>() : null;
            boolean wentDown = false;

            int initAmount = fluidState.getAmount();

            FlowingFluids.isManeuveringFluids = true;
            try {

                BlockPos posDown = blockPos.below();
                // check if we can flow down and if so how much fluid remains out of the 8 total possible
                int remainingAmount = flowing_fluids$checkAndFlowDown(level, blockPos, fluidState, thisState, posDown,
                        level.getBlockState(posDown), initAmount);

                // if there is remaining amount still, the block below is full, or we couldn't flow down so also flow to the sides
                if (remainingAmount != initAmount) {
                    if (haveListeners) forListeners.add(Pair.of(blockPos, Direction.DOWN));
                    wentDown = true;
                }

                if (remainingAmount <= 0) return true;

                // simple pressure algorithm that might skip some hassle
                // must check the remaining amount, not the initial one: if we partially flowed down this block is no longer full,
                // the pressure fill would add fluid into it, and the side flow below would then overwrite it using the stale
                // remainingAmount, deleting the fluid pulled from above
                if (remainingAmount == 8 && thisState.liquid()) { // not messing with waterloggables here
                    BlockPos abovePos = blockPos.above();
                    var above = level.getBlockState(abovePos);
                    if (above.liquid()) { // not messing with waterloggables here
                        var aboveF = above.getFluidState();
                        int aboveAmount = aboveF.getAmount();
                        if (aboveAmount > 0){
                            var flow = (FlowingFluid) aboveF.getType();
                            if (FFFluidUtils.canFluidFlowFromPosToDirectionFitOverride(flow, level, abovePos, above, Direction.DOWN, blockPos, thisState)) {
                                var remainder = FFFluidUtils.placeConnectedFluidAmountAndPlaceActionAndNotify(level, blockPos, aboveAmount,
                                        flow, 40, false, !FlowingFluids.pistonTick, haveListeners);
                                if (remainder.first() < aboveAmount) {
                                    remainder.second().run(); // also notifies listeners
                                    if (!dontConsumeWater) FFFluidUtils.setFluidStateAtPosToNewAmount(level, abovePos, flow, remainder.first());
                                }
                            }
                        }
                    }
                }

                // if there is still water left, flow to the sides only if it is above the drop-off amount
                // the drop-off amount is the vanilla value determining how much each block of flow reduces the amount
                // this ties in nicely with a sort of surface tension effect
                if (remainingAmount > getDropOff(level)) {//drop off is 1 for water, 2 for lava in the overworld
                    Direction directionFinal = ff$flowToSides(level, blockPos, fluidState, remainingAmount, thisState);//, remainingAmount);

                    if (directionFinal != null && haveListeners)  forListeners.add(Pair.of(blockPos, directionFinal));
                } else if (FlowingFluids.config.flowToEdges) {
                    // if the remaining amount is less than the drop-off amount, we can still flow to the sides but only if
                    // we find a nearby ledge to flow towards, as we want this water to settle when on flat ground
                    // use 1 as the amount as we don't spread to lower values than the drop-off, so we only want empty destination tiles
                    Direction dir = flowing_fluids$getLowestSpreadableLookingFor4BlockDrops(level, blockPos, fluidState, 1, true);

                    // dir is null if no spreadable block was found
                    if (dir != null) {
                        // much simpler logic than flowing_fluids$flowToSides() as we are only flowing our total remaining value into an empty space
                        var pos = blockPos.relative(dir);
                        flowing_fluids$setOrRemoveWaterAmountAt(level, blockPos, 0, thisState, dir);
                        flowing_fluids$spreadTo2(level, pos, level.getBlockState(pos), dir, remainingAmount);
                        if (haveListeners) forListeners.add(Pair.of(blockPos, dir));
                    }
                }

            } finally {
                try {
                    // still maneuvering here, these block changes must not trigger displacement
                    if (isWaterAndInfiniteBiome) {
                        if (seaLevel == blockPos.getY()) {
                            var amount = level.getFluidState(blockPos).getAmount();
                            if (amount > 0) {
                                if (amount <= getDropOff(level) || level.getRandom().nextFloat() < FlowingFluids.config.infiniteWaterBiomeDrainSurfaceChance) {
                                    // drain into water if there is some below
                                    var below = level.getFluidState(blockPos.below());
                                    if (below.getAmount() == 8 && FFFluidUtils.isWaterLike(below.getType())) {
                                        // in place, so blocks holding the water are never replaced
                                        FFFluidUtils.setFluidAmountInPlace(level, blockPos, this, amount - 1);
                                    }
                                }
                            }
                        } else if (dontConsumeWater) {
                            // if we are in a truly infinite biome, we need to set this back to the original state
                            // as we don't want to lose water in these biomes
                            level.setBlock(blockPos, thisState, 0);
                        }
                    }
                } finally {
                    FlowingFluids.isManeuveringFluids = false;
                    FlowingFluids.pistonTick = false;
                }

                boolean hasListeners = haveListeners && !forListeners.isEmpty();

                if (initAmount > 4 // ignore small water settling
                        && (hasListeners || level.getFluidState(blockPos).getAmount() != initAmount)) {
                    FFFluidUtils.playFlowSound(level, blockPos, this);
                }

                if (hasListeners) {
                    for (Pair<BlockPos, Direction> flow : forListeners) {
                        FFFluidUtils.notifyListeners(level, flow.left(), flow.right(), this, wentDown && flow.left().equals(blockPos));
                    }
                }
            }
            return true;
        }
        // while the mod is disabled vanilla ticking would replace a partially waterlogged block with its fluid,
        // as it sees flowing fluid that doesn't match the block, so leave partial waterlogs untouched
        return !fluidState.isSource() && FFWaterlogging.isLeveled(thisState);
    }


    /**
     * Levels out this fluid with its best horizontal neighbour, splitting the combined amount evenly between them, the odd
     * level going to the neighbour so fluid keeps moving outwards.
     *
     * @param amount the fluid amount left in this block after flowing down
     * @return the direction flowed in, or null if there was nowhere to flow
     */
    @Unique
    private Direction ff$flowToSides(final Level level, final BlockPos blockPos, final FluidState fluidState, int amount, final BlockState thisState) {

        // get a valid direction to move into or null if no spreadable block was found
        Direction dir = flowing_fluids$getLowestSpreadableLookingFor4BlockDrops(level, blockPos, fluidState, amount, false);
        if (dir == null) return null;

        var posDir = blockPos.relative(dir);

        // this amount is already confirmed to be less than {amount}
        final BlockState stateDir = level.getBlockState(posDir);
        final int destFluidAmount = stateDir.getFluidState().getAmount();

        // must force total flow of fluid because of waterloggables
        if (ff$handleWaterLoggedFlowAndReturnIfHandled(level, blockPos, fluidState, amount, thisState, posDir, stateDir, destFluidAmount, false))
            return dir;

        int fromAmount;
        int toAmount;


        // calculate the amount that would level both liquids
        final int difference = amount - destFluidAmount;
        final int averageLevel = destFluidAmount + difference / 2;

        // if the difference is odd, we need to add 1 to the 'from' amount
        boolean hasRemainder = (difference % 2 != 0);

        fromAmount = averageLevel;
        if (hasRemainder) {
            toAmount = averageLevel + 1;
        } else {
            toAmount = averageLevel;
        }

        FFFluidUtils.setFluidStateAtPosToNewAmount(level, blockPos, fluidState.getType(), fromAmount);
        FFFluidUtils.setFluidStateAtPosToNewAmount(level, posDir, fluidState.getType(), toAmount);
        return dir;
    }



    /**
     * Flows as much of this fluid as fits into the block below.
     * <p>
     * A different fluid below causes the vanilla reaction instead (e.g. lava onto water making stone), costing this
     * fluid its drop off amount. With easy piston pumps, a piston pushing up beneath the block below delays this tick
     * 10 ticks so the pushed fluid isn't immediately refilled, see {@link FlowingFluids#pistonTick}.
     *
     * @param amount this block's fluid amount
     * @return the amount left in this block, equal to {@code amount} if nothing flowed down
     */
    @Unique
    private int flowing_fluids$checkAndFlowDown(final Level level, final BlockPos blockPos, final FluidState fluidState, final BlockState thisState, final BlockPos posDown, final BlockState stateDown, int amount) {
        var downFState = stateDown.getFluidState();
        // check and then handle if we can flow down
        if (flowing_fluids$canSpreadTo(fluidState.getType(), fluidState.getAmount(), level, blockPos, thisState,
                Direction.DOWN, posDown, stateDown, downFState)) {

            // handle other liquid vanilla collisions by causing a flow
            if (!downFState.isEmpty() && !FFFluidUtils.isSame(downFState.getType(), fluidState.getType())) {
                // send like vanilla flow to perform fluid collision
                // only use 1 for the amount, as we are only checking the collision behaviour
                // example: lava flowing down onto water creates stone in this case
                // the collision uses up the flowing fluid's drop off, the least it can flow in, e.g. 2 for lava
                int remaining = amount - FFFluidUtils.reactionConsumeAmount(this, amount, level);
                flowing_fluids$setOrRemoveWaterAmountAt(level, blockPos, remaining, thisState, Direction.DOWN);
                flowing_fluids$spreadTo2(level, posDown, stateDown, Direction.DOWN, 1);
                return remaining;
            } else {
                if (FlowingFluids.config.easyPistonPump && FlowingFluids.config.enablePistonPushing) {
                    // check if an upwards piston is present one block further below, and is still moving, and delay this tick
                    var block = level.getBlockState(posDown.below());
                    if (block.is(Blocks.MOVING_PISTON) && block.getValue(DirectionalBlock.FACING) == Direction.UP) {
                        // delay this tick
                        level.scheduleTick(blockPos, this, 10);
                        FlowingFluids.pistonTick = true;
                        return amount;
                    }
                }

                // flow into lower space
                int fluidDownAmount = downFState.getAmount();

                if (ff$handleWaterLoggedFlowAndReturnIfHandled(level, blockPos, fluidState, amount, thisState, posDown, stateDown, fluidDownAmount, true))
                    return level.getFluidState(blockPos).getAmount();

                int amountDestCanAccept = Math.min(8 - fluidDownAmount, amount);
                // can fit some liquid
                if (amountDestCanAccept > 0) {
                    int destNewAmount = fluidDownAmount + amountDestCanAccept;
                    int sourceNewAmount = amount - amountDestCanAccept;
                    // set both amounts
                    flowing_fluids$setOrRemoveWaterAmountAt(level, blockPos, sourceNewAmount, thisState, Direction.DOWN);
                    flowing_fluids$spreadTo2(level, posDown, stateDown, Direction.DOWN, destNewAmount);
                    return sourceNewAmount;
                }
            }
        }
        // return the remaining amount of the source liquid
        return amount;
    }

    /** Sets this block's fluid to the given amount, or removes it all if the amount is 0 or less. */
    @Unique
    private void flowing_fluids$setOrRemoveWaterAmountAt(final Level level, final BlockPos blockPos, final int amount, final BlockState thisState, Direction direction) {
        if (amount > 0) {
            flowing_fluids$spreadTo2(level, blockPos, thisState, direction, amount);
        } else {
            FFFluidUtils.removeAllFluidAtPos(level, blockPos, this);
        }
    }

    /**
     * Vanilla computes a block's new fluid from its neighbours, which would create flowing fluid from nothing, instead
     * keep exactly the amount already there.
     */
    @Inject(method = "getNewLiquid", at = @At(value = "HEAD"), cancellable = true)
    private void flowing_fluids$validateLiquidMixin(
            //#if MC > 12100
            ServerLevel level,
            //#else
            //$$ Level level,
            //#endif
            final BlockPos blockPos, final BlockState blockState, final CallbackInfoReturnable<FluidState> cir) {
        if (FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(this)) {
            var state = level.getFluidState(blockPos);
            cir.setReturnValue(getStateForFluidByAmount(state.getType(), state.getAmount()));
        }
    }

    /**
     * Picks the horizontal direction this fluid should level out towards, or null if it shouldn't flow sideways.
     * <p>
     * The 4 neighbours are sorted by their fluid amount, lowest first, with ties in a random order, and filtered to those
     * the fluid can spread to. The deep slope search then prefers the direction with the nearest place to flow down. If
     * no neighbour is at least 2 levels lower the fluid would only move a single level back and forth, so a slope is
     * then required.
     *
     * @param amount        this block's current amount
     * @param requiresSlope only return a direction leading to a drop, used to flow shallow fluid towards ledges
     */
    @Unique
    private @Nullable Direction flowing_fluids$getLowestSpreadableLookingFor4BlockDrops(
            Level level, BlockPos blockPos, FluidState fluidState, int amount, final boolean requiresSlope) {

        // block state cache for each position, fluid states are read from the cached block state
        Short2ObjectMap<BlockState> statesAtPos = new Short2ObjectOpenHashMap<>();
        // reads the uncached states, avoiding a chunk source lookup per position
        final FFChunkCachedReader reader = new FFChunkCachedReader(level);

        // flags if we should perform checks to override the slope requirement
        boolean anyFlowableNeighbours2LevelsLowerOrMore = requiresSlope;

        // get the cardinal directions sorted by the amount of fluid in them,
        // ties are randomly sorted by initial shuffle, as the insertion sort below is stable.
        // the neighbour states are read once here into the cache, as the deep search needs them again
        final List<Direction> shuffled = FFFluidUtils.getCardinalsShuffle(level.random);
        final Direction[] sortedDirs = new Direction[4];
        final BlockPos[] sortedPos = new BlockPos[4];
        final BlockState[] sortedStates = new BlockState[4];
        final int[] sortedAmounts = new int[4];
        for (int i = 0; i < 4; i++) {
            final Direction dir = shuffled.get(i);
            final BlockPos posDir = blockPos.relative(dir);
            final BlockState stateDir = flowing_fluids$getSetPosCache(ffCacheKey(blockPos, posDir), reader, statesAtPos, posDir);
            final int amountDir = stateDir.getFluidState().getAmount();
            int j = i - 1;
            while (j >= 0 && sortedAmounts[j] > amountDir) {
                sortedDirs[j + 1] = sortedDirs[j];
                sortedPos[j + 1] = sortedPos[j];
                sortedStates[j + 1] = sortedStates[j];
                sortedAmounts[j + 1] = sortedAmounts[j];
                j--;
            }
            sortedDirs[j + 1] = dir;
            sortedPos[j + 1] = posDir;
            sortedStates[j + 1] = stateDir;
            sortedAmounts[j + 1] = amountDir;
        }

        List<Direction> directionsCanSpreadToSortedByAmount = new ArrayList<>(4);
        final int amountMinusOne = amount - 1;

        var blockState = reader.getBlockState(blockPos);
        var type = fluidState.getType();
        for (int i = 0; i < 4; i++) {
            final BlockState stateDir = sortedStates[i];
            boolean canFlow = flowing_fluids$canSpreadToOptionallySameOrEmpty(type, amount, level, blockPos,
                    blockState, sortedDirs[i], sortedPos[i], stateDir, stateDir.getFluidState(), requiresSlope);
            if (canFlow) {
                if (!anyFlowableNeighbours2LevelsLowerOrMore) {
                    anyFlowableNeighbours2LevelsLowerOrMore = sortedAmounts[i] < amountMinusOne;
                }
                directionsCanSpreadToSortedByAmount.add(sortedDirs[i]);
            }
        }

        // early escape if no valid neighbours to spread too
        if (directionsCanSpreadToSortedByAmount.isEmpty()) return null;

        // force require slope to true if no neighbours are 2 levels lower or more, ignore override if forceFluidLeveling is enabled
        boolean requiresSlopeWithOverride = requiresSlope || !anyFlowableNeighbours2LevelsLowerOrMore;

        // perform a deep search for the best direction to spread to with the nearest slope
        Direction spreadDirection = flowing_fluids$getValidDirectionFromDeepSpreadSearch(level, blockPos, fluidState, amount, requiresSlopeWithOverride, directionsCanSpreadToSortedByAmount, statesAtPos, reader);

        // if none, then choose from the initial sorted & filtered list
        if (spreadDirection == null && !requiresSlopeWithOverride) {
            return directionsCanSpreadToSortedByAmount.get(0);
        }
        return spreadDirection;
    }

    /**
     * Searches outwards from each candidate direction, in order, for the nearest place the fluid can flow down, and
     * returns the direction with the shortest distance to one.
     * <p>
     * A neighbour that is itself 2 or more levels lower, or can flow down, counts as distance 0. Directions with no drop
     * within the slope find distance are only accepted when a slope isn't required.
     *
     * @return the best direction, or null if none qualifies
     */
    @Unique
    private @Nullable Direction flowing_fluids$getValidDirectionFromDeepSpreadSearch(
            final Level level,
            final BlockPos blockPos,
            final FluidState fluidState,
            final int amount,
            final boolean requiresSlope,
            final List<Direction> directionsCanSpreadToSortedByAmount,
            final Short2ObjectMap<BlockState> statesAtPos,
            final FFChunkCachedReader reader
    ) {
        int slopeFindDistance = getSlopeFindDistance(level);
        if (slopeFindDistance < 1) return null;

        // cache for flowing down checks
        Short2BooleanMap posCanFlowDown = new Short2BooleanOpenHashMap();
        posCanFlowDown.put(ffCacheKey(blockPos, blockPos), false); // set not to flow back into source

        Short2IntMap slopeSearchCache = new Short2IntOpenHashMap();
        slopeSearchCache.defaultReturnValue(Integer.MAX_VALUE);

        final Fluid type = fluidState.getType();

        // perform a deep search for the best direction to spread to with the nearest slope
        // filter out any directions that are too far away to be considered unless we don't require a slope, in which
        // case we just sort by distance for preference of spreading
        Direction bestDirection = null;
        int minimalDistance = Integer.MAX_VALUE;

        for (Direction dir : directionsCanSpreadToSortedByAmount) {
            // we already know we can spread to this direction, so we can just check if we can flow down or
            // if we need to perform a deeper search
            var posDir = blockPos.relative(dir);
            short key = ffCacheKey(blockPos, posDir);
            final BlockState stateDir = flowing_fluids$getSetPosCache(key, reader, statesAtPos, posDir);
            int distance;
            // check if we can flow down here, if so, return the direction
            if (stateDir.getFluidState().getAmount() < (amount - 1)
                    || flowing_fluids$getSetFlowDownCache(key, level, reader, posCanFlowDown, posDir, stateDir, type, requiresSlope)) {
                distance = 0;
            } else {
                // else, perform a deep search for the nearest slope
                distance = flowing_fluids$getSlopeDistance(
                        level, reader, blockPos, 1, dir.getOpposite(),
                        type, amount + 1, posDir, statesAtPos,
                        posCanFlowDown, slopeSearchCache, requiresSlope, slopeFindDistance
                );
            }

            if (!requiresSlope || distance <= slopeFindDistance) {
                if (distance < minimalDistance) {
                    minimalDistance = distance;
                    bestDirection = dir;
                }
            }
        }
        return bestDirection;
    }

    /**
     * Recursive depth first search for the distance to the nearest place the fluid could flow down to, walking
     * horizontally from {@code newPos} without stepping back the way it came.
     * <p>
     * {@code slopeSearchCache} remembers the shortest distance each position was reached at, so a position reached again
     * by a longer or equal path is cut off, which keeps the search from exploding combinatorially in open areas.
     *
     * @param distance        the distance from the source to {@code newPos}
     * @param fromDir         the direction back towards the previous position, which is skipped
     * @param sourceAmount    the source's amount plus one, as the deep search passes it, used for the spread checks,
     *                        a position holding less than {@code sourceAmount - 2} counts as a drop
     * @return the distance to the nearest drop, or 1000 if none was found within {@code slopeFindDistance}
     */
    @Unique
    protected int flowing_fluids$getSlopeDistance(
            LevelReader level,
            FFChunkCachedReader reader,
            BlockPos sourcePosForKey,
            int distance,
            Direction fromDir,
            Fluid sourceFluid,
            int sourceAmount,
            BlockPos newPos,
            Short2ObjectMap<BlockState> statesAtPos,
            Short2BooleanMap posCanFlowDown,
            Short2IntMap slopeSearchCache,
            boolean forceSlopeDownSameOrEmpty,
            int slopeFindDistance
    ) {
        final short currentKey = ffCacheKey(sourcePosForKey, newPos);
        final int previousBestDistance = slopeSearchCache.get(currentKey); // default return value is Integer.MAX_VALUE
        if (previousBestDistance <= distance) {
            return 1000;
        }
        slopeSearchCache.put(currentKey, distance);

        int smallest = 1000;
        final int searchDistance = distance + 1;
        final int flowDownThreshold = sourceAmount - 2;

        final BlockState state = flowing_fluids$getSetPosCache(currentKey, reader, statesAtPos, newPos);

        //check all directions except the one we came from
        for (final Direction searchDir : Direction.Plane.HORIZONTAL) {
            if (searchDir != fromDir) {
                // get search context
                final BlockPos searchPos = newPos.relative(searchDir);
                final short searchKey = ffCacheKey(sourcePosForKey, searchPos);
                final BlockState searchState = flowing_fluids$getSetPosCache(searchKey, reader, statesAtPos, searchPos);
                final FluidState searchFluidState = searchState.getFluidState();

                // if we can spread to the searched direction
                if (flowing_fluids$canSpreadToOptionallySameOrEmpty(sourceFluid, sourceAmount, level, newPos,
                        state, searchDir, searchPos,
                        searchState, searchFluidState, forceSlopeDownSameOrEmpty)) {

                    // if we can flow down, return this distance as it's the smallest
                    if (searchFluidState.getAmount() < flowDownThreshold
                            || flowing_fluids$getSetFlowDownCache(searchKey, level, reader, posCanFlowDown, searchPos, searchState, sourceFluid, forceSlopeDownSameOrEmpty)) {
                        return searchDistance;
                    }
                    // if we can't flow down here, check the next distance via iteration as long as we are within the slope search distance
                    if (searchDistance < slopeFindDistance) {
                        int next = flowing_fluids$getSlopeDistance(
                                level, reader, sourcePosForKey, searchDistance,
                                searchDir.getOpposite(), sourceFluid, sourceAmount, searchPos,
                                statesAtPos, posCanFlowDown, slopeSearchCache,
                                forceSlopeDownSameOrEmpty, slopeFindDistance
                        );
                        // if the next distance is less than the current smallest, update the smallest
                        if (next < smallest) {
                            smallest = next;
                        }
                        // continue to check all directions for the smallest distance
                    }
                }
            }
        }

        return smallest;
    }

    /**
     * Get + put rather than computeIfAbsent, to avoid allocating a capturing lambda on every call in the hot search loop.
     */
    @Unique
    private static BlockState flowing_fluids$getSetPosCache(short key, FFChunkCachedReader reader, Short2ObjectMap<BlockState> statesAtPos, BlockPos pos) {
        BlockState state = statesAtPos.get(key);
        if (state == null) {
            state = reader.getBlockState(pos);
            statesAtPos.put(key, state);
        }
        return state;
    }

    /** Cached check of whether the fluid could flow down from this position, keyed like the other search caches. */
    @Unique
    private boolean flowing_fluids$getSetFlowDownCache(short key, LevelReader level, FFChunkCachedReader reader, Short2BooleanMap boolAtPos, BlockPos pos, BlockState stateAtPos, Fluid sourceFluid, boolean forceSlopeDownSameOrEmpty) {
        if (boolAtPos.containsKey(key)) return boolAtPos.get(key);
        final BlockPos posDown = pos.below();
        final BlockState stateDown = reader.getBlockState(posDown);
        final boolean canFlowDown = flowing_fluids$canSpreadToOptionallySameOrEmpty(sourceFluid, 8, level, pos, stateAtPos,
                Direction.DOWN, posDown, stateDown, stateDown.getFluidState(),
                forceSlopeDownSameOrEmpty);
        boolAtPos.put(key, canFlowDown);
        return canFlowDown;
    }


    /**
     * Sets the fluid at a position to an amount of this fluid. Leveled waterloggable blocks have their level set directly,
     * as vanilla's spreadTo would only place a full source into them.
     */
    @Unique
    protected void flowing_fluids$spreadTo2(LevelAccessor levelAccessor, BlockPos blockPos, BlockState blockState, Direction direction, int amount) {
        if (FFWaterlogging.isLeveled(blockState)) {
            // vanilla's spreadTo would try placeLiquid(), which only accepts source water into empty waterloggables
            FFFluidUtils.setFluidStateAtPosToNewAmount(levelAccessor, blockPos, this, amount);
            return;
        }
        this.spreadTo(levelAccessor, blockPos, blockState, direction, getStateForFluidByAmount(levelAccessor, blockPos, this, amount));
    }


    /**
     * As {@link #flowing_fluids$canSpreadTo}, optionally also requiring the destination to be empty or already hold this
     * fluid, so a search never counts a reaction with another fluid as somewhere to flow.
     */
    @Unique
    private boolean flowing_fluids$canSpreadToOptionallySameOrEmpty(Fluid sourceFluid, int sourceAmount, BlockGetter blockGetter,
                                                                    BlockPos blockPos, BlockState blockState, Direction direction,
                                                                    BlockPos blockPos2, BlockState blockState2, FluidState fluidState2,
                                                                    boolean enforceSameFluidOrEmpty) {
        //add extra fluid check for enforcing replacing into own fluid type, or empty, only
        if (enforceSameFluidOrEmpty && !(fluidState2.isEmpty() || FFFluidUtils.isSame(fluidState2.getType(), sourceFluid)))
            return false;

        return flowing_fluids$canSpreadTo(sourceFluid, sourceAmount, blockGetter, blockPos, blockState, direction, blockPos2, blockState2, fluidState2);
    }

    /** Whether this fluid may move from one position into the neighbouring position in the given direction. */
    @Unique
    private boolean flowing_fluids$canSpreadTo(Fluid sourceFluid, int sourceAmount, BlockGetter blockGetter,
                                               BlockPos blockPos, BlockState blockState, Direction direction,
                                               BlockPos blockPos2, BlockState blockState2, FluidState fluidState2) {
        //add extra fluid check for replacing into self
        return FFFluidUtils.canFluidFlowFromPosToDirection((FlowingFluid) sourceFluid, sourceAmount, blockGetter, blockPos, blockState, direction, blockPos2, blockState2, fluidState2);
    }
}
