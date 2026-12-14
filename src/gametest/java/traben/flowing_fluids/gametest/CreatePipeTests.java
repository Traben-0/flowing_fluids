package traben.flowing_fluids.gametest;

//#if CREATE && FABRIC || CREATE && NEOFORGE
//$$ import com.simibubi.create.AllBlocks;
//$$ import com.simibubi.create.content.fluids.OpenEndedPipe;
//$$ import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
//$$ import com.simibubi.create.content.fluids.pump.PumpBlock;
//$$ import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;
//$$ import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
//$$ import com.simibubi.create.content.kinetics.simpleRelays.CogWheelBlock;
//$$ import net.createmod.catnip.math.BlockFace;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.level.block.Blocks;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.fabricmc.fabric.api.gametest.v1.GameTest;
//$$ import net.minecraft.core.Direction;
//$$ import net.minecraft.gametest.framework.GameTestHelper;
//$$ import net.minecraft.world.level.material.Fluids;
    //#if FABRIC
    //$$ import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
    //$$ import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
    //$$ import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
    //$$ import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
    //#else
    //$$ import net.neoforged.neoforge.fluids.FluidStack;
    //$$ import net.neoforged.neoforge.fluids.capability.IFluidHandler;
    //#endif
//#endif

/**
 * The open ends of Create pipes, see MixinPipe. They move finite fluid a full block's worth (8 levels) at a time, drawing
 * it from, or spreading it into, the fluid connected to the pipe's end.
 * <p>
 * Create is only present on some versions, fabric 1.20.1 and neoforge 1.21.1, so these tests only exist there. Forge
 * 1.20.1 has it too, but its fluid API is not ported here. They use the pipe end's fluid handler directly, as a pump
 * would through the pipe network, the pipe end being in the wall of a basin facing into it. Create's fabric fluid amounts are in droplets, a bucket being 81000, on neoforge they are in
 * millibuckets, a bucket being 1000.
 */
public class CreatePipeTests extends FFGameTest {

    //#if CREATE && FABRIC || CREATE && NEOFORGE
    //#if FABRIC
    //$$ static final long BUCKET = FluidConstants.BUCKET;
    //$$
    //$$ /** @return the fluid handler of a pipe end in the wall at 0,1,2, facing into a basin built with {@link #basin} */
    //$$ static Storage<FluidVariant> pipeEnd(GameTestHelper helper) {
    //$$     OpenEndedPipe pipe = new OpenEndedPipe(new BlockFace(abs(helper, 0, 1, 2), Direction.EAST));
    //$$     pipe.manageSource(helper.getLevel());
    //$$     return pipe.provideHandler();
    //$$ }
    //$$
    //$$ /** @return the amount of water pulled from the pipe end, the world only changes if {@code commit} */
    //$$ static long pull(Storage<FluidVariant> pipeEnd, boolean commit) {
    //$$     try (Transaction transaction = Transaction.openOuter()) {
    //$$         long pulled = pipeEnd.extract(FluidVariant.of(Fluids.WATER), BUCKET, transaction);
    //$$         if (commit) transaction.commit();
    //$$         return pulled;
    //$$     }
    //$$ }
    //$$
    //$$ /** @return the amount of water pushed into the pipe end */
    //$$ static long insert(Storage<FluidVariant> pipeEnd, long amount) {
    //$$     try (Transaction transaction = Transaction.openOuter()) {
    //$$         long pushed = pipeEnd.insert(FluidVariant.of(Fluids.WATER), amount, transaction);
    //$$         transaction.commit();
    //$$         return pushed;
    //$$     }
    //$$ }
    //#else
    //$$ static final long BUCKET = 1000;
    //$$
    //$$ /** @return the fluid handler of a pipe end in the wall at 0,1,2, facing into a basin built with {@link #basin} */
    //$$ static IFluidHandler pipeEnd(GameTestHelper helper) {
    //$$     OpenEndedPipe pipe = new OpenEndedPipe(new BlockFace(abs(helper, 0, 1, 2), Direction.EAST));
    //$$     pipe.manageSource(helper.getLevel(), null); // only keeps the level
    //$$     return pipe.provideHandler().getCapability();
    //$$ }
    //$$
    //$$ /** @return the amount of water pulled from the pipe end, the world only changes if {@code commit} */
    //$$ static long pull(IFluidHandler pipeEnd, boolean commit) {
    //$$     return pipeEnd.drain(new FluidStack(Fluids.WATER, (int) BUCKET),
    //$$             commit ? IFluidHandler.FluidAction.EXECUTE : IFluidHandler.FluidAction.SIMULATE).getAmount();
    //$$ }
    //$$
    //$$ /** @return the amount of water pushed into the pipe end */
    //$$ static long insert(IFluidHandler pipeEnd, long amount) {
    //$$     return pipeEnd.fill(new FluidStack(Fluids.WATER, (int) amount), IFluidHandler.FluidAction.EXECUTE);
    //$$ }
    //#endif
    //$$
    //$$ /**
    //$$  * Pushes a bucket of water into the pipe end, which places it in the world once it holds a bucket, as a pump would
    //$$  * over a few ticks: Create's pipe end takes only a little at first when it is empty, see OpenEndedPipe#insert.
    //$$  * @return the amount of water pushed
    //$$  */
    //$$ static long push(GameTestHelper helper) {
    //$$     var pipeEnd = pipeEnd(helper);
    //$$     long pushed = 0;
    //$$     for (int i = 0; i < 4 && pushed < BUCKET; i++) {
    //$$         pushed += insert(pipeEnd, BUCKET - pushed);
    //$$     }
    //$$     return pushed;
    //$$ }
    //$$
    //$$ @GameTest(maxTicks = 200)
    //$$ public void pullsFromWaterThatLevelledOutBelowAFullBlock(GameTestHelper helper) {
    //$$     // no block holds a full 8 levels, Create alone would pull nothing
    //$$     basin(helper, 3, 3, 2);
    //$$     fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 4);
    //$$     var pipeEnd = pipeEnd(helper);
    //$$
    //$$     assertEquals(helper, BUCKET, pull(pipeEnd, true), "first pull");
    //$$     assertEquals(helper, 36 - 8, totalFluid(helper, Fluids.WATER), "water left after the first pull");
    //$$
    //$$     // keeps pulling once the water around the pipe end levels out again, without a full block in front of it
    //$$     helper.runAfterDelay(60, () -> {
    //$$         assertEquals(helper, BUCKET, pull(pipeEnd, true), "second pull, after the water levelled out");
    //$$         assertEquals(helper, 36 - 16, totalFluid(helper, Fluids.WATER), "water left after the second pull");
    //$$         helper.succeed();
    //$$     });
    //$$ }
    //$$
    //$$ @GameTest(maxTicks = 100)
    //$$ public void simulatedPullLeavesTheWaterAlone(GameTestHelper helper) {
    //$$     basin(helper, 3, 3, 2);
    //$$     fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 4);
    //$$     var pipeEnd = pipeEnd(helper);
    //$$
    //$$     // pipes check whether they can pull by pulling in a transaction that is then aborted
    //$$     assertEquals(helper, BUCKET, pull(pipeEnd, false), "simulated pull");
    //$$     assertConservedEveryTick(helper, Fluids.WATER, 36);
    //$$     helper.runAfterDelay(40, helper::succeed);
    //$$ }
    //$$
    //$$ @GameTest
    //$$ public void pullsNothingWithoutAFullBlockOfWaterConnected(GameTestHelper helper) {
    //$$     basin(helper, 3, 3, 2);
    //$$     setFluid(helper, 1, 1, 2, Fluids.WATER, 3);
    //$$     setFluid(helper, 2, 1, 2, Fluids.WATER, 3);
    //$$
    //$$     assertEquals(helper, 0L, pull(pipeEnd(helper), true), "pulled");
    //$$     assertEquals(helper, 6, totalFluid(helper, Fluids.WATER), "water left");
    //$$     helper.succeed();
    //$$ }
    //$$
    //$$ @GameTest(maxTicks = 100)
    //$$ public void outputAddsToTheWaterAlreadyThere(GameTestHelper helper) {
    //$$     // Create alone would replace the water in front of the pipe with a full block, deleting the 5 levels there
    //$$     basin(helper, 3, 3, 2);
    //$$     fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 5);
    //$$
    //$$     assertEquals(helper, BUCKET, push(helper), "pushed");
    //$$     assertConservedEveryTick(helper, Fluids.WATER, 45 + 8);
    //$$     helper.runAfterDelay(40, helper::succeed);
    //$$ }
    //$$
    //$$ @GameTest(maxTicks = 100)
    //$$ public void outputIntoAnEmptyBasin(GameTestHelper helper) {
    //$$     basin(helper, 3, 3, 2);
    //$$
    //$$     assertEquals(helper, BUCKET, push(helper), "pushed");
    //$$     assertConservedEveryTick(helper, Fluids.WATER, 8);
    //$$     helper.runAfterDelay(40, helper::succeed);
    //$$ }
    //$$
    //$$ //region pumped, with real blocks
    //$$
    //$$ /**
    //$$  * Builds a pump moving water from a source pool, the inside of x 1-2 z 2-4, to a target channel, the inside of x 6
    //$$  * z 1-6, both open topped, 2 deep, with {@code amount} of water in each block of the source pool's bottom layer.
    //$$  * <p>
    //$$  * Along z 3, at y 1: a pipe at x 3 with its open end in the source pool, the pump at x 4 facing east, so pulling
    //$$  * from the west and pushing to the east, and a pipe at x 5 with its open end in the target channel. The pump is a
    //$$  * cogwheel, turned by the cogwheel above it, which is turned by a creative motor at full speed to its west.
    //$$  * <p>
    //$$  * The pipes are encased in copper casing. Bare pipes and pumps are waterloggable, so water would also seep through
    //$$  * them between the pools, outside Create's pipe network. Encased pipes are full blocks that can't hold water,
    //$$  * which keeps the water out of the pump too.
    //$$  */
    //$$ static void pumpedPools(GameTestHelper helper, int amount) {
    //$$     fill(helper, 0, 0, 0, 7, 2, 7, Blocks.STONE.defaultBlockState());
    //$$     fill(helper, 1, 1, 2, 2, 2, 4, Blocks.AIR.defaultBlockState());
    //$$     fill(helper, 6, 1, 1, 6, 2, 6, Blocks.AIR.defaultBlockState());
    //$$     fillFluid(helper, 1, 1, 2, 2, 1, 4, Fluids.WATER, amount);
    //$$
    //$$     BlockState pipe = AllBlocks.ENCASED_FLUID_PIPE.getDefaultState()
    //$$             .setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(Direction.WEST), true)
    //$$             .setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(Direction.EAST), true);
    //$$     helper.setBlock(3, 1, 3, pipe);
    //$$     helper.setBlock(5, 1, 3, pipe);
    //$$     helper.setBlock(4, 1, 3, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(PumpBlock.FACING, Direction.EAST));
    //$$     helper.setBlock(4, 2, 3, AllBlocks.COGWHEEL.getDefaultState().setValue(CogWheelBlock.AXIS, Direction.Axis.X));
    //$$     helper.setBlock(3, 2, 3, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(CreativeMotorBlock.FACING, Direction.EAST));
    //$$
    //$$     if (!(helper.getBlockEntity(new BlockPos(3, 2, 3)) instanceof CreativeMotorBlockEntity motor)) {
    //$$         throw failure(helper, "missing the creative motor's block entity");
    //$$     }
    //$$     motor.generatedSpeed.setValue(CreativeMotorBlockEntity.MAX_SPEED);
    //$$ }
    //$$
    //$$ static int sourceWater(GameTestHelper helper) {
    //$$     return Site.of(helper).totalFluid(1, 1, 2, 2, 2, 4, Fluids.WATER);
    //$$ }
    //$$
    //$$ static int targetWater(GameTestHelper helper) {
    //$$     return Site.of(helper).totalFluid(6, 1, 1, 6, 2, 6, Fluids.WATER);
    //$$ }
    //$$
    //$$ /** @return the most water held by any one block in the relative box, inclusive */
    //$$ static int mostWaterIn(GameTestHelper helper, int x0, int y0, int z0, int x1, int y1, int z1) {
    //$$     int most = 0;
    //$$     for (int x = x0; x <= x1; x++) {
    //$$         for (int y = y0; y <= y1; y++) {
    //$$             for (int z = z0; z <= z1; z++) {
    //$$                 most = Math.max(most, amountAt(helper, x, y, z, Fluids.WATER));
    //$$             }
    //$$         }
    //$$     }
    //$$     return most;
    //$$ }
    //$$
    //$$ @GameTest(maxTicks = 600)
    //$$ public void pumpMovesWaterFromALevelledOutPool(GameTestHelper helper) {
    //$$     // 30 levels, no block ever full, Create alone would pump nothing
    //$$     pumpedPools(helper, 5);
    //$$
    //$$     // whole buckets only, so 3 buckets, leaving 6 levels behind
    //$$     helper.succeedWhen(() -> {
    //$$         assertEquals(helper, 24, targetWater(helper), "water pumped into the target channel");
    //$$         assertEquals(helper, 6, sourceWater(helper), "water left in the source pool");
    //$$     });
    //$$ }
    //$$
    //$$ @GameTest(maxTicks = 400)
    //$$ public void waterAroundThePipeEndsFlowsAfterPumping(GameTestHelper helper) {
    //$$     // 12 levels, enough for a single bucket, which takes all 4 blocks of the pool nearest the pipe end
    //$$     pumpedPools(helper, 2);
    //$$
    //$$     helper.succeedWhen(() -> {
    //$$         assertEquals(helper, 8, targetWater(helper), "water pumped into the target channel");
    //$$         assertEquals(helper, 4, sourceWater(helper), "water left in the source pool");
    //$$         // the 2 blocks left holding 2 levels must have been woken up by the air left next to them, and spread into it
    //$$         assertEquals(helper, 1, mostWaterIn(helper, 1, 1, 2, 2, 2, 4), "most water in a block of the source pool");
    //$$         // the full block placed in front of the pipe must have spread along the channel
    //$$         assertTrue(helper, mostWaterIn(helper, 6, 1, 1, 6, 2, 6) <= 2, "the water placed in the target channel should have spread out");
    //$$     });
    //$$ }
    //$$
    //$$ //endregion
    //#endif
}
