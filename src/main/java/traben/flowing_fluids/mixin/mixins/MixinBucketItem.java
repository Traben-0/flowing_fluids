package traben.flowing_fluids.mixin.mixins;


//#if MC >= 26.2
//$$ import net.minecraft.advancements.triggers.CriteriaTriggers;
//#else
import net.minecraft.advancements.CriteriaTriggers;
//#endif
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
//#if MC > 12001
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
//#endif
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
//#if MC > 12100
import net.minecraft.world.InteractionResult;
//#else
//$$ import net.minecraft.world.InteractionResultHolder;
//#endif
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import traben.flowing_fluids.FFBucketItem;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FFWaterlogging;
import traben.flowing_fluids.FlowingFluids;

import static traben.flowing_fluids.FFFluidUtils.dimensionEvaporatesWaterVanilla;


/**
 * Partial buckets: a bucket holds 1 to 8 levels of fluid, stored as the item's damage, {@code 8 - amount}, so the
 * durability bar shows how full it is. Emptying a bucket places what it holds into the fluid it is used on, spreading
 * what doesn't fit into the connected fluid, filling one takes up to 8 levels from the connected fluid, see
 * MixinLiquidBlock#ff$modifyBucket.
 */
@Mixin(BucketItem.class)
public abstract class MixinBucketItem extends Item implements FFBucketItem {

    @Shadow
    @Final
    private Fluid content;

    public MixinBucketItem(final Properties properties) {
        super(properties);
    }

    @Shadow
    public static ItemStack getEmptySuccessItem(final ItemStack itemStack, final Player player) {
        return null;
    }

    //#if MC >= 12105
    @Shadow public abstract void checkExtraContent(@Nullable final LivingEntity player, final Level level, final ItemStack itemStack, final BlockPos blockPos);
    @Shadow protected abstract void playEmptySound(@Nullable final LivingEntity player, final LevelAccessor levelAccessor, final BlockPos blockPos);
    //#else
    //$$ @Shadow public abstract void checkExtraContent(@Nullable final Player player, final Level level, final ItemStack itemStack, final BlockPos blockPos);
    //$$ @Shadow protected abstract void playEmptySound(@Nullable final Player player, final LevelAccessor levelAccessor, final BlockPos blockPos);
    //#endif

    /** Lets an empty bucket target flowing fluid, not just source blocks, as any amount of fluid can be collected. */
    @ModifyArg(
            method = "use",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/BucketItem;getPlayerPOVHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/ClipContext$Fluid;)Lnet/minecraft/world/phys/BlockHitResult;"),
            index = 2
    )
    private ClipContext.Fluid flowing_fluids$allowAnyFluid(final ClipContext.Fluid par3) {
        if (FlowingFluids.config.enableMod && par3 == ClipContext.Fluid.SOURCE_ONLY) {
            return ClipContext.Fluid.ANY;
        }
        return par3;
    }

    /**
     * Replaces the use of a bucket holding an allowed fluid: pours the bucket's amount into the clicked fluid or
     * waterloggable block if it has room, else into the block next to the clicked face, and gives back what's left, as a
     * partial bucket, or an empty bucket if it was all placed.
     */
    //always place if partial
    @Inject(method = "use", at = @At(value = "HEAD"), cancellable = true)
    private void flowing_fluids$alterBehaviourIfPartial(final Level level, final Player player, final InteractionHand interactionHand,
                                                        //#if MC > 12100
                                                        CallbackInfoReturnable<InteractionResult> cir
                                                        //#else
                                                        //$$ CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir
                                                        //#endif
    ) {
        if (FlowingFluids.config.enableMod
                && content instanceof FlowingFluid
                && FlowingFluids.config.isFluidAllowed(content)
        ) {//not empty and is flowing
            ItemStack heldBucket = player.getItemInHand(interactionHand);

            //todo infinite logic

            BlockHitResult blockHitResult = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
            if (blockHitResult.getType() == HitResult.Type.MISS || blockHitResult.getType() != HitResult.Type.BLOCK) {
                cir.setReturnValue(
                        //#if MC > 12100
                        InteractionResult.PASS
                        //#else
                        //$$ InteractionResultHolder.pass(heldBucket)
                        //#endif
                );
            } else {
                BlockPos blockPos = blockHitResult.getBlockPos();
                Direction direction = blockHitResult.getDirection();
                BlockPos blockPos2 = blockPos.relative(direction);
                if (level.mayInteract(player, blockPos) && player.mayUseItemAt(blockPos2, direction, heldBucket)) {

                    BlockState blockState = level.getBlockState(blockPos);
                    var fluidState = blockState.getFluidState();
                    BlockPos blockPos3 = (blockState.getBlock() instanceof LiquidBlockContainer && this.content == Fluids.WATER)
                            || (FFFluidUtils.isSame(this.content, fluidState.getType()) && fluidState.getAmount() < 8)
                            ? blockPos : blockPos2;
                    int amount = 8 - heldBucket.getDamageValue();
                    int remainder = this.ff$emptyContents_AndGetRemainder(player, level, blockPos3, blockHitResult, amount, false);
                    if (remainder != amount) {
                        this.checkExtraContent(player, level, heldBucket, blockPos3);
                        if (player instanceof ServerPlayer) {
                            CriteriaTriggers.PLACED_BLOCK.trigger((ServerPlayer) player, blockPos3, heldBucket);
                        }

                        player.awardStat(Stats.ITEM_USED.get(this));
                        ItemStack resultBucket;
                        if (remainder == 0) {
                            resultBucket = getEmptySuccessItem(heldBucket, player);
                        } else {
                            resultBucket = ff$bucketOfAmount(heldBucket,remainder);
                        }

                        ItemStack itemStack2 = ItemUtils.createFilledResult(heldBucket, player, resultBucket);
                        cir.setReturnValue(
                                //#if MC > 12100
                                InteractionResult.SUCCESS.heldItemTransformedTo(itemStack2)
                                //#else
                                //$$ InteractionResultHolder.sidedSuccess(itemStack2, level.isClientSide())
                                //#endif
                        );
                    } else {
                        cir.setReturnValue(
                                //#if MC > 12100
                                InteractionResult.FAIL
                                //#else
                                //$$ InteractionResultHolder.fail(heldBucket)
                                //#endif
                        );
                    }
                } else {
                    cir.setReturnValue(
                            //#if MC > 12100
                            InteractionResult.FAIL
                            //#else
                            //$$ InteractionResultHolder.fail(heldBucket)
                            //#endif
                    );
                }
            }
        }
        // continue normally
    }

    @Override
    /**
     * Pours the amount into the position, trying in order:
     * <ul>
     *     <li>a leveled waterloggable block, topped up with any amount,</li>
     *     <li>a legacy waterloggable block, only with a full bucket,</li>
     *     <li>air, a replaceable block (which is broken and dropped) or the same fluid, topping it up and spreading the
     *     rest into the connected fluid unless {@code onlyModifyThatBlock}.</li>
     * </ul>
     * A full or blocked position retries once at the block next to the clicked face, as vanilla does. Water poured in a
     * dimension that evaporates it is lost with vanilla's smoke effect.
     */
    public int ff$emptyContents_AndGetRemainder(@Nullable Player player, Level level, BlockPos blockPos, @Nullable BlockHitResult blockHitResult, int amount, boolean onlyModifyThatBlock) {
        if (!(this.content instanceof FlowingFluid flowingFluid)
                || !FlowingFluids.config.isFluidAllowed(content)) {
            return amount;
        } else {

            var state = level.getBlockState(blockPos);

            // leveled waterloggable blocks can be topped up with any amount of water
            if (FFWaterlogging.isLeveled(state) && FFWaterlogging.canHold(state, level, blockPos, this.content)) {
                if (dimensionEvaporatesWaterVanilla(level)) {
                    ff$evaporateEffects(player, level, blockPos);
                    return 0;
                }
                int current = FFWaterlogging.getAmount(state);
                if (current < FFWaterlogging.FULL) {
                    int newAmount = Math.min(FFWaterlogging.FULL, current + amount);
                    if (!FFWaterlogging.setAmount(level, blockPos, state, newAmount)) return amount;
                    this.playEmptySound(player, level, blockPos);
                    return current + amount - newAmount;
                }
                // already full, so like vanilla try the block next to the clicked face instead
                if (blockHitResult == null) return amount;
                return this.ff$emptyContents_AndGetRemainder(player, level, blockHitResult.getBlockPos().relative(blockHitResult.getDirection()), null, amount, onlyModifyThatBlock);
            }

            var fluidState = state.getFluidState();

            boolean fluidIsSameAsContent = FFFluidUtils.isSame(this.content, fluidState.getType());
            boolean canPlaceLiquidInPos = state.canBeReplaced(this.content) || state.isAir() || fluidIsSameAsContent;

            if (!canPlaceLiquidInPos && state.getBlock() instanceof LiquidBlockContainer container) {
                if (container.canPlaceLiquid(
                        //#if MC > 12001
                        player,
                        //#endif
                            level, blockPos, state,
                        //#if MC >= 26.4
                        //$$ this.content.defaultFluidState()
                        //#else
                        this.content
                        //#endif
                )) {
                    if (amount != 8) return amount;
                    container.placeLiquid(level, blockPos, level.getBlockState(blockPos), FFFluidUtils.sourceStateOf(flowingFluid));
                    this.playEmptySound(player, level, blockPos);
                    return 0;
                }
            }

            if (!canPlaceLiquidInPos) {
                if (blockHitResult == null) return amount;
                return this.ff$emptyContents_AndGetRemainder(player, level, blockHitResult.getBlockPos().relative(blockHitResult.getDirection()), null, amount, onlyModifyThatBlock);
            }else if (dimensionEvaporatesWaterVanilla(level) && FFFluidUtils.isSame(this.content, Fluids.WATER)) {
                ff$evaporateEffects(player, level, blockPos);
                return 0;
            } else {

                // the level is unchanged since {state} was read, all paths that modify it return earlier
                if (!level.isClientSide() && state.canBeReplaced(this.content) && !state.liquid()) {
                    level.destroyBlock(blockPos, true);
                }

                boolean success;
                int remainder;
                if (fluidIsSameAsContent) {
                    int levelAtBlock = fluidState.getAmount();
                    int total = levelAtBlock + amount;
                    if (total > 8){
                        if (onlyModifyThatBlock) {
                            success = level.setBlock(blockPos, FFFluidUtils.getBlockForFluidByAmount(content, 8), 11);
                            remainder = total - 8;
                        } else {
                            remainder = FFFluidUtils.addAmountToFluidAtPosWithRemainderAndTrySpreadIfFull(level, blockPos, flowingFluid, amount);
                            success = remainder != amount;
                        }
                    } else {
                        success = level.setBlock(blockPos, FFFluidUtils.getBlockForFluidByAmount(content, total), 11);
                        remainder = 0;
                    }
                } else {
                    success = level.setBlock(blockPos, FFFluidUtils.getBlockForFluidByAmount(content, amount), 11);
                    remainder = 0;
                }

                if (success) this.playEmptySound(player, level, blockPos);
                return success ? remainder : amount;
            }
        }
    }


    /** Vanilla's sound and smoke particles for water evaporating when poured in the nether. */
    @Unique
    private static void ff$evaporateEffects(@Nullable Player player, Level level, BlockPos blockPos) {
        int i = blockPos.getX();
        int j = blockPos.getY();
        int k = blockPos.getZ();
        level.playSound(player, blockPos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F + (level.random.nextFloat() - level.random.nextFloat()) * 0.8F);

        for (int l = 0; l < 8; ++l) {
            level.addParticle(ParticleTypes.LARGE_SMOKE, (double) i + Math.random(), (double) j + Math.random(), (double) k + Math.random(), 0.0, 0.0, 0.0);
        }
    }

    /**
     * Vanilla always gives a full bucket when picking up from a waterlogged block, partially waterlogged blocks
     * instead give a partial bucket, collecting from connected water like partial fluid blocks do.
     */
    @WrapOperation(
            method = "use",
            at = @At(value = "INVOKE",
                    //#if MC >= 12105
                    target = "Lnet/minecraft/world/level/block/BucketPickup;pickupBlock(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/item/ItemStack;"
                    //#elseif MC > 12001
                    //$$ target = "Lnet/minecraft/world/level/block/BucketPickup;pickupBlock(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/item/ItemStack;"
                    //#else
                    //$$ target = "Lnet/minecraft/world/level/block/BucketPickup;pickupBlock(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/item/ItemStack;"
                    //#endif
            ))
    private ItemStack ff$partialWaterlogPickup(final BucketPickup instance,
                                               //#if MC >= 12105
                                               @Nullable final LivingEntity entity,
                                               //#elseif MC > 12001
                                               //$$ @Nullable final Player entity,
                                               //#endif
                                               final LevelAccessor level, final BlockPos pos, final BlockState state,
                                               final Operation<ItemStack> original) {
        if (FFWaterlogging.isLeveled(state)
                && FlowingFluids.config.enableMod
                && FlowingFluids.config.isWaterAllowed()) {
            int amount = FFWaterlogging.getAmount(state);
            if (amount > 0 && amount < FFWaterlogging.FULL) {
                int found = FFFluidUtils.collectConnectedFluidAmountAndRemove(level, pos, 1, FFWaterlogging.FULL, Fluids.WATER);
                if (found <= 0) return ItemStack.EMPTY;
                ItemStack bucket = new ItemStack(Items.WATER_BUCKET);
                if (found >= FFWaterlogging.FULL) return bucket; // vanilla friendly full bucket
                return ((FFBucketItem) Items.WATER_BUCKET).ff$bucketOfAmount(bucket, found);
            }
        }
        return original.call(instance,
                //#if MC > 12001
                entity,
                //#endif
                level, pos, state);
    }

    /** See {@link FFBucketItem#ff$bucketOfAmount}. Sets max damage 8, so the durability bar shows the amount. */
    @Override
    public ItemStack ff$bucketOfAmount(ItemStack originalItemData ,final int amount) {
        if (amount == 0) {
            return Items.BUCKET.getDefaultInstance();
        } else if(!FlowingFluids.config.isFluidAllowed(content)){
            return originalItemData;
        } else {
            var resultBucket = originalItemData.copy();

            //#if MC > 12001
            resultBucket.applyComponents(DataComponentMap.builder()
                    .set(DataComponents.DAMAGE, 8 - amount)
                    .set(DataComponents.MAX_DAMAGE, 8).build());
            //#else
            //$$ resultBucket.setDamageValue(8 - amount);
            //#endif
            return resultBucket;
        }
    }

    //#if MC <= 12001
    //$$ @Inject(method = "<init>", at = @At(value = "TAIL"))
    //$$ public void getMaxDamage(final CallbackInfo ci) {
    //$$     maxDamage = 8;
    //$$ }
    //#endif

    /** Colours the durability bar of a partial bucket with the fluid's map colour, e.g. blue for water. */
    @Override
    public int getBarColor(final ItemStack itemStack) {
        if (FlowingFluids.config.enableMod && FlowingFluids.config.isFluidAllowed(content)) {
            return content.defaultFluidState().createLegacyBlock().getMapColor(null,null).col;
        }
        return super.getBarColor(itemStack);
    }

    @Override
    public Fluid ff$getFluid() {
        return content;
    }
}
