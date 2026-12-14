package traben.flowing_fluids.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import traben.flowing_fluids.config.FFConfig;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FFStateSharingStats;
import traben.flowing_fluids.FFWaterlogging;
import traben.flowing_fluids.config.FFLaunchConfig;
import traben.flowing_fluids.mixin.mixins.StateDefinitionBuilderAccessor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Leveled waterlogging, where waterloggable blocks hold 1-8 water like a fluid block, see {@link FFWaterlogging}.
 */
public class WaterloggingTests extends FFGameTest {

    @GameTest
    public void waterloggableBlocksGetTheLevelProperty(GameTestHelper helper) {
        BlockState slab = Blocks.OAK_SLAB.defaultBlockState();
        assertTrue(helper, FFWaterlogging.isLeveled(slab), "slabs should support leveled waterlogging");
        assertTrue(helper, !FFWaterlogging.isLegacyWaterloggable(slab), "slabs should not be legacy waterloggable");
        assertTrue(helper, !FFWaterlogging.isLeveled(Blocks.STONE.defaultBlockState()), "stone is not waterloggable");
        helper.succeed();
    }

    /**
     * The level property must be decided from the declared properties alone, never from the block's class.
     * Mods like Waterlogged Redstone (issue #203) mixin {@code waterlogged} into a vanilla block that can't be filled or
     * drained, then replace it in the registry with a waterloggable subclass, and Forge requires both to have the same
     * block states.
     */
    @GameTest
    public void levelPropertyIgnoresTheBlockClass(GameTestHelper helper) {
        for (Block owner : new Block[]{Blocks.STONE, Blocks.OAK_SLAB}) {
            StateDefinition.Builder<Block, BlockState> builder = new StateDefinition.Builder<>(owner);
            builder.add(BlockStateProperties.WATERLOGGED);
            Map<String, Property<?>> declared = ((StateDefinitionBuilderAccessor) builder).ff$getProperties();

            FFWaterlogging.addLevelPropertyIfWaterloggable(declared, builder);

            assertTrue(helper, declared.get(FFWaterlogging.WATERLOG_LEVEL.getName()) == FFWaterlogging.WATERLOG_LEVEL,
                    "a block declaring waterlogged should get the level property, owner: " + owner);
        }
        helper.succeed();
    }

    /**
     * Checks every registered block using the vanilla waterlogged property, including those of any compatibility test
     * mods on the game test classpath (see COMPATIBILITY TEST MODS in build.gradle.kts): leveled blocks must hold each
     * amount, other blocks must stay at the full level and still hold water when waterlogged.
     */
    @GameTest
    public void everyWaterloggableBlockHoldsWater(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState state = block.defaultBlockState();
            if (!state.hasProperty(BlockStateProperties.WATERLOGGED)) continue;
            String id = String.valueOf(BuiltInRegistries.BLOCK.getKey(block));

            if (FFWaterlogging.isLeveled(state)) {
                for (int amount = 1; amount <= FFWaterlogging.FULL; amount++) {
                    int held = FFWaterlogging.withAmount(state, amount).getFluidState().getAmount();
                    if (held != amount) problems.add(id + " holds " + held + " water when set to " + amount);
                }
                continue;
            }
            if (state.hasProperty(FFWaterlogging.WATERLOG_LEVEL) && state.getValue(FFWaterlogging.WATERLOG_LEVEL) != FFWaterlogging.FULL) {
                problems.add(id + " is not leveled but its default state is not at the full level");
            }
            if (FFWaterlogging.isLegacyWaterloggable(state)
                    && state.setValue(BlockStateProperties.WATERLOGGED, true).getFluidState().isEmpty()) {
                problems.add(id + " holds no water when waterlogged");
            }
        }
        assertTrue(helper, problems.isEmpty(), String.join(", ", problems));
        helper.succeed();
    }

    /**
     * Every state of every leveled block holds the water its level says, read straight from the state as the first thing
     * done with most of them. ModernFix builds block state caches lazily, and reads fluid states without building them,
     * see MixinBlockState.
     */
    @GameTest
    public void everyLeveledStateHoldsItsLevel(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!FFWaterlogging.isLeveled(block.defaultBlockState())) continue;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                int expected = FFWaterlogging.getAmount(state);
                int held = state.getFluidState().getAmount();
                if (held != expected) {
                    problems.add(state + " holds " + held + " water rather than " + expected);
                    break;
                }
            }
        }
        assertTrue(helper, problems.isEmpty(), problems.size() + " blocks: " + String.join(", ", problems.subList(0, Math.min(5, problems.size()))));
        helper.succeed();
    }

    /**
     * Blocks using the vanilla waterlogged property get the level property only when they have no more block states than
     * the launch config cap, it multiplies their
     * state count by 8, see {@link FFLaunchConfig}. Checks every registered block, including compatibility test mods.
     */
    @GameTest
    public void levelPropertyFollowsTheStateCap(GameTestHelper helper) {
        int cap = FFLaunchConfig.leveledWaterloggingMaxBlockStates();
        List<String> problems = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState state = block.defaultBlockState();
            // blocks declaring their own waterlogged property never get the level, see addLevelPropertyIfWaterloggable
            if (block.getStateDefinition().getProperty(BlockStateProperties.WATERLOGGED.getName()) != BlockStateProperties.WATERLOGGED) continue;

            // this includes blocks that other mods make waterloggable, e.g. Just Redstone Waterlog's levers and buttons,
            // they must get the level too, see MixinStateDefinitionBuilder
            boolean hasLevel = state.hasProperty(FFWaterlogging.WATERLOG_LEVEL);
            long statesWithoutLevel = statesWithoutLevel(block.getStateDefinition());
            if (hasLevel != (statesWithoutLevel <= cap)) {
                problems.add(BuiltInRegistries.BLOCK.getKey(block) + " has " + statesWithoutLevel + " states and "
                        + (hasLevel ? "has" : "lacks") + " the level property, cap " + cap);
            }
        }
        assertTrue(helper, problems.isEmpty(), String.join(", ", problems));
        helper.succeed();
    }

    /** @return the number of states the definition would have without the level property. */
    private static long statesWithoutLevel(StateDefinition<Block, BlockState> definition) {
        long states = 1;
        for (Property<?> property : definition.getProperties()) {
            if (property != FFWaterlogging.WATERLOG_LEVEL) states *= property.getPossibleValues().size();
        }
        return states;
    }

    /**
     * Dry states below the full level would mean nothing, so leveled blocks don't have them: half the states without the
     * level are dry and stay at the full level, the other half get all 8 levels, see {@link FFWaterlogging#isPossible}.
     * Checks every registered block, including compatibility test mods.
     */
    @GameTest
    public void leveledBlocksOnlyHaveDryStatesAtTheFullLevel(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            StateDefinition<Block, BlockState> definition = block.getStateDefinition();
            if (definition.getProperty(FFWaterlogging.WATERLOG_LEVEL.getName()) != FFWaterlogging.WATERLOG_LEVEL) continue;
            String id = String.valueOf(BuiltInRegistries.BLOCK.getKey(block));

            long expected = statesWithoutLevel(definition) / 2 * (FFWaterlogging.FULL + 1);
            if (definition.getPossibleStates().size() != expected) {
                problems.add(id + " has " + definition.getPossibleStates().size() + " states rather than " + expected);
            }
            for (BlockState state : definition.getPossibleStates()) {
                if (!state.getValue(BlockStateProperties.WATERLOGGED) && state.getValue(FFWaterlogging.WATERLOG_LEVEL) != FFWaterlogging.FULL) {
                    problems.add(id + " has the dry state " + state);
                    break;
                }
            }
        }
        assertTrue(helper, problems.isEmpty(), String.join(", ", problems));
        helper.succeed();
    }

    @GameTest
    public void drainingAPartialStateGivesTheDryState(GameTestHelper helper) {
        BlockState dry = Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, false);
        BlockState partial = FFWaterlogging.withAmount(dry, 3);

        // as vanilla drains a waterloggable, without knowing about the level
        assertTrue(helper, partial.setValue(BlockStateProperties.WATERLOGGED, false) == dry, "draining a partial slab");
        assertTrue(helper, partial.trySetValue(BlockStateProperties.WATERLOGGED, false) == dry, "draining a partial slab with trySetValue");
        // a dry state only exists at the full level, setting a lower one fills it to that level
        assertTrue(helper, dry.setValue(FFWaterlogging.WATERLOG_LEVEL, 3) == partial, "setting the level of a dry slab");
        assertTrue(helper, dry.setValue(FFWaterlogging.WATERLOG_LEVEL, FFWaterlogging.FULL) == dry, "setting the full level of a dry slab");
        // vanilla waterlogging still means full
        assertEquals(helper, FFWaterlogging.FULL, dry.setValue(BlockStateProperties.WATERLOGGED, true).getFluidState().getAmount(), "water in a vanilla waterlogged slab");
        helper.succeed();
    }

    /**
     * Codecs set properties in name order, the level before waterlogged, other code in any order, both must land on the
     * state they set, from any state, see {@link FFWaterlogging#possibleStateFor}.
     */
    @GameTest
    public void settingWaterlogValuesInEitherOrderGivesThatState(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        for (BlockState start : Blocks.OAK_STAIRS.getStateDefinition().getPossibleStates()) {
            for (int amount = 0; amount <= FFWaterlogging.FULL; amount++) {
                boolean waterlogged = amount > 0;
                int level = waterlogged ? amount : FFWaterlogging.FULL;
                BlockState expected = findState(start, waterlogged, level);
                if (expected == null) {
                    problems.add("no state for " + start + " with waterlogged=" + waterlogged + " level=" + level);
                    continue;
                }
                BlockState[] results = {
                        start.setValue(FFWaterlogging.WATERLOG_LEVEL, level).setValue(BlockStateProperties.WATERLOGGED, waterlogged),
                        start.setValue(BlockStateProperties.WATERLOGGED, waterlogged).setValue(FFWaterlogging.WATERLOG_LEVEL, level),
                        start.trySetValue(FFWaterlogging.WATERLOG_LEVEL, level).trySetValue(BlockStateProperties.WATERLOGGED, waterlogged),
                        start.trySetValue(BlockStateProperties.WATERLOGGED, waterlogged).trySetValue(FFWaterlogging.WATERLOG_LEVEL, level),
                };
                for (BlockState result : results) {
                    if (result != expected) {
                        problems.add(start + " set to waterlogged=" + waterlogged + " level=" + level + " gave " + result);
                        break;
                    }
                }
            }
        }
        assertTrue(helper, problems.isEmpty(), problems.size() + " problems: " + String.join(", ", problems.subList(0, Math.min(5, problems.size()))));
        helper.succeed();
    }

    /**
     * Every state of every registered block, set to every value of each of its properties, leads to the state with that
     * value and its other values unchanged, apart from the impossible waterlog states, which lead to the state the change
     * means. This checks the lookups states use to find each other, which leveled waterlogging fills in, and which are
     * shared between states from 1.21.2, or replaced by FerriteCore where it is loaded.
     */
    @GameTest
    public void everyStateLeadsToTheRightNeighbours(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                for (Property<?> property : state.getProperties()) {
                    for (Comparable<?> value : property.getPossibleValues()) {
                        String problem = neighbourProblem(state, property, value);
                        if (problem != null) problems.add(problem);
                    }
                }
            }
            if (problems.size() >= 5) break;
        }
        assertTrue(helper, problems.isEmpty(), String.join(", ", problems));
        helper.succeed();
    }

    private static String neighbourProblem(BlockState state, Property<?> changed, Comparable<?> value) {
        BlockState neighbour = withValue(state, changed, value);
        boolean leveled = state.hasProperty(FFWaterlogging.WATERLOG_LEVEL);
        boolean waterlogged = leveled && (changed == BlockStateProperties.WATERLOGGED ? (Boolean) value : state.getValue(BlockStateProperties.WATERLOGGED));
        int level = leveled ? (changed == FFWaterlogging.WATERLOG_LEVEL ? (Integer) value : state.getValue(FFWaterlogging.WATERLOG_LEVEL)) : 0;
        if (leveled && !waterlogged && level != FFWaterlogging.FULL) {
            // the impossible dry states below the full level, see FFWaterlogging.possibleStateFor
            if (changed == FFWaterlogging.WATERLOG_LEVEL) waterlogged = true;
            else level = FFWaterlogging.FULL;
        }
        for (Property<?> property : state.getProperties()) {
            Object expected;
            if (property == changed) expected = value;
            else expected = state.getValue(property);
            if (property == BlockStateProperties.WATERLOGGED && leveled) expected = waterlogged;
            if (property == FFWaterlogging.WATERLOG_LEVEL) expected = level;
            if (!expected.equals(neighbour.getValue(property))) {
                return state + " set to " + changed.getName() + "=" + value + " gave " + neighbour;
            }
        }
        return null;
    }

    private static <T extends Comparable<T>> BlockState withValue(BlockState state, Property<T> property, Comparable<?> value) {
        return state.setValue(property, property.getValueClass().cast(value));
    }

    /**
     * Partial waterlog levels hold the same data as their full level state, so they share its cache and shapes rather
     * than building copies, see MixinBlockState and MixinBlock, and from 1.21.2 to 1.21.11 states share their neighbour
     * arrays, see MixinStateHolder.
     */
    @GameTest
    public void partialLevelsShareTheDataOfTheirFullLevel(GameTestHelper helper) {
        // as on a tag reload, the full level hands its new cache to its partial levels, lazily built caches with ModernFix
        BlockState full = FFWaterlogging.withAmount(Blocks.OAK_SLAB.defaultBlockState(), FFWaterlogging.FULL);
        full.initCache();

        List<String> problems = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!block.defaultBlockState().hasProperty(FFWaterlogging.WATERLOG_LEVEL)) continue;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                BlockState fullLevel = FFWaterlogging.withDefaultLevel(state);
                if (fullLevel == state) continue;
                if (state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) != fullLevel.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
                    problems.add(state + " collision differs from its full level");
                }
                for (Direction direction : Direction.values()) {
                    if (state.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, direction) != fullLevel.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, direction)) {
                        problems.add(state + " " + direction + " face sturdiness differs from its full level");
                    }
                }
            }
            if (problems.size() >= 5) break;
        }
        assertTrue(helper, problems.isEmpty(), String.join(", ", problems));

        assertTrue(helper, FFStateSharingStats.SHARED_CACHES.get() > 0, "no partial level shared its full level's cache");
        assertTrue(helper, FFStateSharingStats.SHARED_SHAPES.get() > 0, "no partial level shared its full level's shape");
        //#if MC >= 12102 && MC < 26.1
        // FerriteCore replaces the neighbour arrays
        if (!isClassPresent("malte0811.ferritecore.fastmap.FastMap")) {
            assertTrue(helper, FFStateSharingStats.SHARED_NEIGHBOUR_ARRAYS.get() > 0, "no neighbour arrays were shared");
        }
        //#endif
        helper.succeed();
    }

    private static boolean isClassPresent(String name) {
        try {
            Class.forName(name, false, WaterloggingTests.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private static BlockState findState(BlockState like, boolean waterlogged, int level) {
        for (BlockState state : like.getBlock().getStateDefinition().getPossibleStates()) {
            if (state.getValue(BlockStateProperties.WATERLOGGED) != waterlogged || state.getValue(FFWaterlogging.WATERLOG_LEVEL) != level) continue;
            boolean same = true;
            for (Property<?> property : like.getProperties()) {
                if (property != BlockStateProperties.WATERLOGGED && property != FFWaterlogging.WATERLOG_LEVEL
                        && !state.getValue(property).equals(like.getValue(property))) {
                    same = false;
                    break;
                }
            }
            if (same) return state;
        }
        return null;
    }

    /**
     * Mod versions 2.0.x could save dry states below the full level, which no longer exist. They must read as dry, not
     * as partial water, whether read by a codec (chunks) or by NbtUtils (structures, falling blocks, pistons).
     */
    @GameTest
    public void oldDryStatesBelowTheFullLevelReadAsDry(GameTestHelper helper) {
        BlockState dry = Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, false);
        JsonElement saved = BlockState.CODEC.encodeStart(JsonOps.INSTANCE, FFWaterlogging.withAmount(dry, 3)).result().orElseThrow();
        assertTrue(helper, markDry(saved), "no waterlog_level in the saved state: " + saved);

        BlockState fromCodec = BlockState.CODEC.parse(JsonOps.INSTANCE, saved).result().orElseThrow();
        assertTrue(helper, fromCodec == dry, "read by the codec as " + fromCodec + " from " + saved);

        CompoundTag tag = (CompoundTag) JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, saved);
        BlockState fromNbt = NbtUtils.readBlockState(helper.getLevel().holderLookup(Registries.BLOCK), tag);
        assertTrue(helper, fromNbt == dry, "read by NbtUtils as " + fromNbt + " from " + tag);
        helper.succeed();
    }

    /** Sets waterlogged=false in the properties of a saved block state, keeping its level. */
    private static boolean markDry(JsonElement element) {
        if (!element.isJsonObject()) return false;
        JsonObject object = element.getAsJsonObject();
        if (object.has(FFWaterlogging.WATERLOG_LEVEL.getName())) {
            object.addProperty(BlockStateProperties.WATERLOGGED.getName(), "false");
            return true;
        }
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            if (markDry(entry.getValue())) return true;
        }
        return false;
    }

    /** A client receiving this server's config finds its block states match, see {@link FFConfig#serverBlockStatesMismatch}. */
    @GameTest
    public void ownConfigPacketMatchesTheseBlockStates(GameTestHelper helper) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        new FFConfig().encodeToByteBuffer(buffer);
        FFConfig received = new FFConfig(buffer);

        assertEquals(helper, FFConfig.PROTOCOL_VERSION, received.serverProtocolVersion, "protocol version");
        String mismatch = received.serverBlockStatesMismatch();
        assertTrue(helper, mismatch == null, "own config doesn't match: " + mismatch);
        assertTrue(helper, !buffer.isReadable(), buffer.readableBytes() + " bytes left unread");
        helper.succeed();
    }

    /**
     * Clients of 2.0.3 read the first value of the layout as the server's cap and refuse servers whose cap is negative,
     * Fabric doesn't refuse them by itself as Forge and NeoForge do.
     */
    @GameTest
    public void olderClientsReadANegativeCap(GameTestHelper helper) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        FFConfig.writeServerLayout(buffer);
        assertTrue(helper, buffer.readVarInt() < 0, "2.0.3 clients would read a cap they accept");
        helper.succeed();
    }

    @GameTest
    public void otherServerVersionsDontMatch(GameTestHelper helper) {
        // older than 2.0.3, no layout at all
        FFConfig received = new FFConfig();
        received.readServerLayout(new FriendlyByteBuf(Unpooled.buffer()));
        assertTrue(helper, String.valueOf(received.serverBlockStatesMismatch()).contains("older version"), "server without a layout");

        // 2.0.3, the cap and the leveled block count, even when both match this game's
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(FFLaunchConfig.leveledWaterloggingMaxBlockStates());
        buffer.writeVarInt(FFWaterlogging.countBlocksWithLevelProperty());
        received = new FFConfig();
        received.readServerLayout(buffer);
        assertEquals(helper, 1, received.serverProtocolVersion, "2.0.3 protocol version");
        assertTrue(helper, String.valueOf(received.serverBlockStatesMismatch()).contains("older version"), "2.0.3 server");

        // a newer version, whose layout may continue differently, so only its version is read
        buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(-(FFConfig.PROTOCOL_VERSION + 1));
        received = new FFConfig();
        received.readServerLayout(buffer);
        assertTrue(helper, String.valueOf(received.serverBlockStatesMismatch()).contains("newer version"), "newer server");
        helper.succeed();
    }

    /** Which vanilla blocks keep leveled waterlogging at the default cap of 128 states. */
    @GameTest
    public void defaultStateCapVanillaBlocks(GameTestHelper helper) {
        if (FFLaunchConfig.leveledWaterloggingMaxBlockStates() != FFLaunchConfig.DEFAULT_LEVELED_WATERLOGGING_MAX_BLOCK_STATES) {
            helper.succeed();// only meaningful with the default launch config
            return;
        }
        for (Block leveled : new Block[]{Blocks.OAK_SLAB, Blocks.OAK_STAIRS, Blocks.OAK_TRAPDOOR, Blocks.OAK_FENCE,
                Blocks.GLASS_PANE, Blocks.SCULK_SENSOR, Blocks.GLOW_LICHEN, Blocks.SCULK_VEIN}) {
            assertTrue(helper, FFWaterlogging.isLeveled(leveled.defaultBlockState()), leveled + " should be leveled");
        }
        for (Block capped : new Block[]{Blocks.COBBLESTONE_WALL, Blocks.CALIBRATED_SCULK_SENSOR}) {
            BlockState state = capped.defaultBlockState();
            assertTrue(helper, !state.hasProperty(FFWaterlogging.WATERLOG_LEVEL), capped + " should not have the level property");
            assertTrue(helper, FFWaterlogging.isLegacyWaterloggable(state), capped + " should be legacy waterloggable");
        }
        helper.succeed();
    }

    @GameTest
    public void stateCountIsTheProductOfPropertyValues(GameTestHelper helper) {
        StateDefinition.Builder<Block, BlockState> builder = new StateDefinition.Builder<>(Blocks.STONE);
        builder.add(BlockStateProperties.WATERLOGGED, BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.STAIRS_SHAPE);
        Map<String, Property<?>> declared = ((StateDefinitionBuilderAccessor) builder).ff$getProperties();
        assertEquals(helper, 2L * 4 * 5, FFWaterlogging.countBlockStates(declared), "state count");
        helper.succeed();
    }

    @GameTest
    public void levelPropertySkipsBlocksAboveTheStateCap(GameTestHelper helper) {
        int cap = FFLaunchConfig.leveledWaterloggingMaxBlockStates();
        StateDefinition.Builder<Block, BlockState> builder = new StateDefinition.Builder<>(Blocks.STONE);
        builder.add(BlockStateProperties.WATERLOGGED, BlockStateProperties.POWER);
        Map<String, Property<?>> declared = ((StateDefinitionBuilderAccessor) builder).ff$getProperties();
        // add 2-value properties until the block is over the cap, 32 states so far
        Property<?>[] extra = {BlockStateProperties.POWERED, BlockStateProperties.LIT, BlockStateProperties.OPEN,
                BlockStateProperties.ATTACHED, BlockStateProperties.DISARMED, BlockStateProperties.ENABLED,
                BlockStateProperties.EXTENDED, BlockStateProperties.HANGING, BlockStateProperties.INVERTED};
        for (int i = 0; i < extra.length && FFWaterlogging.countBlockStates(declared) <= cap; i++) {
            builder.add(extra[i]);
        }
        assertTrue(helper, FFWaterlogging.countBlockStates(declared) > cap, "test block should be over the cap of " + cap);

        FFWaterlogging.addLevelPropertyIfWaterloggable(declared, builder);

        assertTrue(helper, !declared.containsKey(FFWaterlogging.WATERLOG_LEVEL.getName()),
                "a block over the state cap should not get the level property");
        helper.succeed();
    }

    @GameTest
    public void amountRoundTripsThroughTheBlockState(GameTestHelper helper) {
        BlockState slab = Blocks.OAK_SLAB.defaultBlockState();
        for (int amount = 0; amount <= 8; amount++) {
            BlockState state = FFWaterlogging.withAmount(slab, amount);
            assertEquals(helper, amount, FFWaterlogging.getAmount(state), "amount stored");
            assertEquals(helper, amount, state.getFluidState().getAmount(), "fluid state amount");
        }
        // dry states keep the full level, so vanilla's setValue(WATERLOGGED, true) still means full
        assertEquals(helper, FFWaterlogging.FULL, FFWaterlogging.withAmount(slab, 0).getValue(FFWaterlogging.WATERLOG_LEVEL),
                "level of a dry state");
        helper.succeed();
    }

    @GameTest
    public void vanillaWaterloggingMeansFull(GameTestHelper helper) {
        BlockState state = Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        assertEquals(helper, 8, state.getFluidState().getAmount(), "fluid amount of a vanilla waterlogged slab");
        helper.succeed();
    }

    @GameTest
    public void settingAnAmountKeepsTheBlock(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        helper.setBlock(1, 1, 1, Blocks.OAK_SLAB);

        boolean set = FFFluidUtils.setFluidStateAtPosToNewAmount(helper.getLevel(), abs(helper, 1, 1, 1), Fluids.WATER, 5);

        assertTrue(helper, set, "setting the amount should succeed");
        helper.assertBlockPresent(Blocks.OAK_SLAB, 1, 1, 1);
        assertEquals(helper, 5, amountAt(helper, 1, 1, 1, Fluids.WATER), "water in the slab");
        helper.succeed();
    }

    @GameTest
    public void placingASlabIntoPartialWaterWaterlogsIt(GameTestHelper helper) {
        // vanilla only waterlogs a placed block in source water, see MixinBlockItem
        basin(helper, 1, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 4);

        asPlayerLookingDown(helper, 1, 4, 1, player -> useItemOnTopOf(helper, player, new ItemStack(Items.OAK_SLAB), 1, 0, 1));

        helper.assertBlockPresent(Blocks.OAK_SLAB, 1, 1, 1);
        assertEquals(helper, 4, amountAt(helper, 1, 1, 1, Fluids.WATER), "water in the slab");
        assertEquals(helper, 4, totalFluid(helper, Fluids.WATER), "water in all");
        helper.succeed();
    }

    @GameTest
    public void collectingFromWaterloggedBlockLeavesTheRest(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        helper.setBlock(1, 1, 1, FFWaterlogging.withAmount(Blocks.OAK_SLAB.defaultBlockState(), 6));

        int collected = FFFluidUtils.collectConnectedFluidAmountAndRemove(
                helper.getLevel(), abs(helper, 1, 1, 1), 1, 2, Fluids.WATER);

        assertEquals(helper, 2, collected, "collected amount");
        helper.assertBlockPresent(Blocks.OAK_SLAB, 1, 1, 1);
        assertEquals(helper, 4, amountAt(helper, 1, 1, 1, Fluids.WATER), "water left in the slab");
        helper.succeed();
    }

    @GameTest
    public void drainingWaterloggedBlockKeepsTheBlock(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        helper.setBlock(1, 1, 1, FFWaterlogging.withAmount(Blocks.OAK_SLAB.defaultBlockState(), 3));

        int collected = FFFluidUtils.collectConnectedFluidAmountAndRemove(
                helper.getLevel(), abs(helper, 1, 1, 1), 1, 8, Fluids.WATER);

        assertEquals(helper, 3, collected, "collected amount");
        helper.assertBlockPresent(Blocks.OAK_SLAB, 1, 1, 1);
        assertEquals(helper, 0, amountAt(helper, 1, 1, 1, Fluids.WATER), "water left in the slab");
        helper.succeed();
    }
}
