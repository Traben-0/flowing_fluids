package traben.flowing_fluids.mixin.mixins;

import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
//#if MC > 12100 || MC == 12001
import net.minecraft.world.InteractionResult;
//#else
//$$ import net.minecraft.world.ItemInteractionResult;
//#endif
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import traben.flowing_fluids.FFBucketItem;
import traben.flowing_fluids.FlowingFluids;

//#if MC >= 26.1
//$$ import static net.minecraft.core.cauldron.CauldronInteractions.*;
//#else
import static net.minecraft.core.cauldron.CauldronInteraction.*;
//#endif

/**
 * Cauldrons with partial buckets. A cauldron's 3 levels and a bucket's 8 don't divide evenly, so a cauldron at level
 * 1, 2 and 3 counts as 2, 5 and 8 bucket levels, see {@link #fillCauldron} and {@link #emptyCauldron}. Nothing is
 * exchanged when the amounts don't fit.
 */
@Mixin(Bootstrap.class)
public abstract class MixinCauldronInteraction {

    //#if MC >= 26.1
    //$$ @Inject(method = "bootStrap", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/cauldron/CauldronInteractions;bootStrap()V", shift =  At.Shift.AFTER))
    //#else
    @Inject(method = "bootStrap", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/cauldron/CauldronInteraction;bootStrap()V", shift =  At.Shift.AFTER))
    //#endif
    /**
     * Replaces the cauldron interactions of buckets after vanilla registers them: filling an empty or water cauldron from a
     * partial water bucket, taking a partial bucket of water from a cauldron, only full lava buckets filling a cauldron,
     * and refusing to mix fluids or powder snow into a cauldron holding something else. Each falls back to the vanilla
     * interaction while the mod or that fluid is disabled.
     */
    private static void ff$bootStrap(CallbackInfo ci) {

        //TODO keep an eye on the tags map added in 26.1, no need to add anything yet but might be usable for easier modded support

        // todo api for mods, will require making these real generic somehow
        EMPTY
                //#if MC >= 26.1
                //$$ .items
                //#elseif MC > 1.20.1
                .map()
                //#endif
                .compute(Items.LAVA_BUCKET, (k, prev) ->  (blockState, level, blockPos, player, interactionHand, itemStack) -> {
            if (!allow(Fluids.LAVA)) return prev.interact(blockState, level, blockPos, player, interactionHand, itemStack);
            if (!level.isClientSide()) {
                if (isUnderWater(level, blockPos)
                        // only full lava buckets can fill cauldrons
                        || itemStack.getDamageValue() != 0)
                    return result(false);
                player.setItemInHand(interactionHand, Items.BUCKET.getDefaultInstance());
                player.awardStat(Stats.FILL_CAULDRON);
                player.awardStat(Stats.ITEM_USED.get(itemStack.getItem()));
                level.setBlockAndUpdate(blockPos, Blocks.LAVA_CAULDRON.defaultBlockState());
                level.playSound(null, blockPos, SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.BLOCKS, 1.0F, 1.0F);
                level.gameEvent(null, GameEvent.FLUID_PLACE, blockPos);
                return result(true);
            }
            return result(true);
        });

        EMPTY
                //#if MC >= 26.1
                //$$ .items
                //#elseif MC > 1.20.1
                .map()
                //#endif
                .compute(Items.WATER_BUCKET, (k, prev) ->  (blockState, level, blockPos, player, interactionHand, itemStack) -> {
            if (!allow(Fluids.WATER)) return prev.interact(blockState, level, blockPos, player, interactionHand, itemStack);
            if (!level.isClientSide()) {
                return fillCauldron(blockState, level, blockPos, player, interactionHand, itemStack,
                        Blocks.WATER_CAULDRON.defaultBlockState());
            }
            return result(true);
        });

        WATER
                //#if MC >= 26.1
                //$$ .items
                //#elseif MC > 1.20.1
                .map()
                //#endif
                .compute(Items.WATER_BUCKET, (k, prev) ->  (blockState, level, blockPos, player, interactionHand, itemStack) -> {
            if (!allow(Fluids.WATER)) return prev.interact(blockState, level, blockPos, player, interactionHand, itemStack);
            if (!level.isClientSide()) {
                if (fillCauldron(blockState, level, blockPos, player, interactionHand, itemStack,
                        Blocks.WATER_CAULDRON.defaultBlockState()) != result(true)) {
                    return emptyCauldron(blockState, level, blockPos, player, interactionHand, itemStack,
                            Items.WATER_BUCKET.getDefaultInstance(), SoundEvents.BUCKET_FILL);
                }
            }
            return result(true);
        });

        WATER
                //#if MC >= 26.1
                //$$ .items
                //#elseif MC > 1.20.1
                .map()
                //#endif
                .compute(Items.LAVA_BUCKET, (k, prev) ->  (blockState, level, blockPos, player, interactionHand, itemStack) -> {
            if (!allow(Fluids.LAVA)) return prev.interact(blockState, level, blockPos, player, interactionHand, itemStack);
            return result(false);
        });

        WATER
                //#if MC >= 26.1
                //$$ .items
                //#elseif MC > 1.20.1
                .map()
                //#endif
                .compute(Items.POWDER_SNOW_BUCKET, (k, prev) ->  (blockState, level, blockPos, player, interactionHand, itemStack) -> {
            if (!allow()) return prev.interact(blockState, level, blockPos, player, interactionHand, itemStack);
            return result(false);
        });

        WATER
                //#if MC >= 26.1
                //$$ .items
                //#elseif MC > 1.20.1
                .map()
                //#endif
                .compute(Items.BUCKET, (k, prev) ->  (blockState, level, blockPos, player, interactionHand, itemStack) -> {
            if (!allow(Fluids.WATER)) return prev.interact(blockState, level, blockPos, player, interactionHand, itemStack);
            if (!level.isClientSide()) {
                return emptyCauldron(blockState, level, blockPos, player, interactionHand, itemStack,
                            Items.WATER_BUCKET.getDefaultInstance(), SoundEvents.BUCKET_FILL);
            }
            return result(true);
        });

        LAVA
                //#if MC >= 26.1
                //$$ .items
                //#elseif MC > 1.20.1
                .map()
                //#endif
                .compute(Items.WATER_BUCKET, (k, prev) ->  (blockState, level, blockPos, player, interactionHand, itemStack) -> {
            if (!allow(Fluids.WATER)) return prev.interact(blockState, level, blockPos, player, interactionHand, itemStack);
            return result(false);
        });

        LAVA
                //#if MC >= 26.1
                //$$ .items
                //#elseif MC > 1.20.1
                .map()
                //#endif
                .compute(Items.POWDER_SNOW_BUCKET, (k, prev) ->  (blockState, level, blockPos, player, interactionHand, itemStack) -> {
            if (!allow()) return prev.interact(blockState, level, blockPos, player, interactionHand, itemStack);
            return result(false);
        });

        POWDER_SNOW
                //#if MC >= 26.1
                //$$ .items
                //#elseif MC > 1.20.1
                .map()
                //#endif
                .compute(Items.LAVA_BUCKET, (k, prev) ->  (blockState, level, blockPos, player, interactionHand, itemStack) -> {
            if (!allow(Fluids.LAVA)) return prev.interact(blockState, level, blockPos, player, interactionHand, itemStack);
            return result(false);
        });

        POWDER_SNOW
                //#if MC >= 26.1
                //$$ .items
                //#elseif MC > 1.20.1
                .map()
                //#endif
                .compute(Items.WATER_BUCKET, (k, prev) ->  (blockState, level, blockPos, player, interactionHand, itemStack) -> {
            if (!allow(Fluids.WATER)) return prev.interact(blockState, level, blockPos, player, interactionHand, itemStack);
            return result(false);
        });
    }

    /** Whether the block above the cauldron holds water, which would turn lava poured into it into obsidian. */
    @Unique
    private static boolean isUnderWater(Level arg, BlockPos arg2) {
        FluidState fluidState = arg.getFluidState(arg2.above());
        return fluidState.is(FluidTags.WATER);
    }


    /** Whether the mod handles cauldron interactions for this fluid. */
    @Unique
    private static boolean allow(Fluid fluid) {
        return allow() && FlowingFluids.config.isFluidAllowed(fluid);
    }

    /** Whether the mod is enabled. */
    @Unique
    private static boolean allow() {
        return FlowingFluids.config.enableMod;
    }

    /** The interaction result for success or failure, its type differs between versions. */
    //#if MC > 12100 || MC == 12001
    @Unique
    private static InteractionResult result(boolean pass) {
        return pass ? InteractionResult.SUCCESS : InteractionResult.FAIL;
    }
    //#else
    //$$ @Unique
    //$$ private static ItemInteractionResult result(boolean pass) {
    //$$     return pass ? ItemInteractionResult.SUCCESS : ItemInteractionResult.FAIL;
    //$$ }
    //#endif


    /**
     * Pours as much of a bucket into a cauldron as makes whole cauldron levels: an empty cauldron takes 8, 5 or 2 levels
     * for 3, 2 or 1 cauldron levels, one needing 2 more takes 6 or 3, one needing 1 more takes 3.
     *
     * @param defaultFilledCauldronState the filled cauldron block for the bucket's fluid
     * @return success if anything was poured, the bucket then holding the rest
     */
    @Unique
    private static
    //#if MC > 12100 || MC == 12001
    InteractionResult
    //#else
    //$$ ItemInteractionResult
    //#endif
    fillCauldron(BlockState cauldron, Level level, BlockPos blockPos, Player player, InteractionHand interactionHand, ItemStack bucket,
                                                      BlockState defaultFilledCauldronState) {
        int bucketAmount = 8 - bucket.getDamageValue();
        int ogAmount = bucketAmount;
        int cauldronNeeds = cauldron.is(Blocks.CAULDRON) ? 3 : 3 - cauldron.getValue(LayeredCauldronBlock.LEVEL);
        switch (cauldronNeeds) {
            case 1:
                if (bucketAmount >= 3) {
                    bucketAmount -= 3;
                    level.setBlockAndUpdate(blockPos, defaultFilledCauldronState.setValue(LayeredCauldronBlock.LEVEL, 3));
                }
                break;
            case 2:
                if (bucketAmount >= 6) {
                    bucketAmount -= 6;
                    level.setBlockAndUpdate(blockPos, defaultFilledCauldronState.setValue(LayeredCauldronBlock.LEVEL, 3));
                } else if (bucketAmount >= 3) {
                    bucketAmount -= 3;
                    level.setBlockAndUpdate(blockPos, defaultFilledCauldronState.setValue(LayeredCauldronBlock.LEVEL, 2));
                }
                break;
            case 3:
                if (bucketAmount >= 8) {
                    bucketAmount -= 8;
                    level.setBlockAndUpdate(blockPos, defaultFilledCauldronState.setValue(LayeredCauldronBlock.LEVEL, 3));
                } else if (bucketAmount >= 5) {
                    bucketAmount -= 5;
                    level.setBlockAndUpdate(blockPos, defaultFilledCauldronState.setValue(LayeredCauldronBlock.LEVEL, 2));
                } else if (bucketAmount >= 2) {
                    bucketAmount -= 2;
                    level.setBlockAndUpdate(blockPos, defaultFilledCauldronState.setValue(LayeredCauldronBlock.LEVEL, 1));
                }
                break;
            default:
                break;
        }

        if (bucketAmount != ogAmount) {
            player.setItemInHand(interactionHand, ((FFBucketItem) bucket.getItem()).ff$bucketOfAmount(bucket, bucketAmount));
            player.awardStat(Stats.FILL_CAULDRON);
            player.awardStat(Stats.ITEM_USED.get(bucket.getItem()));
            level.playSound(null, blockPos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
            level.gameEvent(null, GameEvent.FLUID_PLACE, blockPos);
            return result(true);
        }
        return result(false);
    }

    /**
     * Takes as much from a cauldron as fits in the bucket, the reverse of {@link #fillCauldron}. Emptying the cauldron
     * gives 8, 5 or 2 levels from level 3, 2 or 1, matching what filling it took. Taking only part of it gives 2 levels
     * per cauldron level from level 3 to 2 or 2 to 1, and 5 from 3 to 1, while filling those same levels takes 3 and 6.
     *
     * @param defaultFilledBucket a full bucket of the cauldron's fluid, the result is made from it
     * @param soundEvent          the sound of filling the bucket
     * @return success if anything was taken
     */
    @Unique
    private static
    //#if MC > 12100 || MC == 12001
    InteractionResult
    //#else
    //$$ ItemInteractionResult
    //#endif
    emptyCauldron(BlockState cauldron, Level level, BlockPos blockPos, Player player, InteractionHand interactionHand, ItemStack bucket,
                                      ItemStack defaultFilledBucket, SoundEvent soundEvent) {
        int bucketAmount = bucket.is(Items.BUCKET) ? 0 : 8 - bucket.getDamageValue();
        int ogAmount = bucketAmount;
        int cauldronHas = cauldron.getValue(LayeredCauldronBlock.LEVEL);
        switch (cauldronHas) {
            case 1:
                if (bucketAmount <= 6) {
                    bucketAmount += 2;
                    level.setBlockAndUpdate(blockPos, Blocks.CAULDRON.defaultBlockState());
                }
                break;
            case 2:
                if (bucketAmount <= 3) {
                    bucketAmount += 5;
                    level.setBlockAndUpdate(blockPos, Blocks.CAULDRON.defaultBlockState());
                } else if (bucketAmount <= 6) {
                    bucketAmount += 2;
                    level.setBlockAndUpdate(blockPos, cauldron.setValue(LayeredCauldronBlock.LEVEL, 1));
                }
                break;
            case 3:
                if (bucketAmount <= 0) {
                    bucketAmount += 8;
                    level.setBlockAndUpdate(blockPos, Blocks.CAULDRON.defaultBlockState());
                } else if (bucketAmount <= 3) {
                    bucketAmount += 5;
                    level.setBlockAndUpdate(blockPos, cauldron.setValue(LayeredCauldronBlock.LEVEL, 1));
                } else if (bucketAmount <= 6) {
                    bucketAmount += 2;
                    level.setBlockAndUpdate(blockPos, cauldron.setValue(LayeredCauldronBlock.LEVEL, 2));
                }
                break;
            default:
                break;
        }
        if (bucketAmount != ogAmount) {
            player.setItemInHand(interactionHand, ((FFBucketItem) defaultFilledBucket.getItem()).ff$bucketOfAmount(defaultFilledBucket, bucketAmount));
            player.awardStat(Stats.USE_CAULDRON);
            player.awardStat(Stats.ITEM_USED.get(bucket.getItem()));
            level.playSound(null, blockPos, soundEvent, SoundSource.BLOCKS, 1.0F, 1.0F);
            level.gameEvent(null, GameEvent.FLUID_PICKUP, blockPos);
            return result(true);
        }
        return result(false);
    }
}