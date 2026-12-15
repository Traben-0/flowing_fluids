package traben.flowing_fluids.mixin.mixins;

import net.minecraft.core.BlockPos;
//#if MC > 12001
import net.minecraft.core.dispenser.BlockSource;
//#else
//$$ import net.minecraft.core.BlockSource;
//#endif
//#if MC >= 26.4
//$$ import net.minecraft.core.dispenser.DispenseBehavior;
//$$ import net.minecraft.core.dispenser.EmptyBucketDispenseBehavior;
//$$ import net.minecraft.core.dispenser.FillBucketDispenseBehavior;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#else
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.dispenser.DispenseItemBehavior;
//#endif
import net.minecraft.world.item.DispensibleContainerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.material.FlowingFluid;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import traben.flowing_fluids.FFBucketItem;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FlowingFluids;

import java.util.Map;
import java.util.function.BiFunction;

/**
 * Dispensers with partial buckets: an empty bucket takes up to 8 levels from partial fluid in front of it, collecting
 * from the connected fluid, and a partial or full bucket pours into fluid or partial waterlogged blocks in front of it.
 * A bucket that can't pour stays in the dispenser rather than being thrown out, so fluid machines don't clog.
 * Full buckets into empty space and anything while the mod is disabled use the vanilla behaviour.
 */
//#if MC >= 26.4
//$$ @Mixin(value = {FillBucketDispenseBehavior.class, EmptyBucketDispenseBehavior.class}, priority = 2000)
//#else
@Mixin(value = DispenserBlock.class, priority = 2000)
//#endif
public class MixinDispenserBlock {

    //#if MC >= 26.4
    //$$ // 26.4+ dispense behaviours are data driven via the DISPENSE_BEHAVIOR item component, so intercept the vanilla bucket behaviours directly
    //$$ @Inject(method = "execute", at = @At(value = "HEAD"), cancellable = true)
    //$$ private void ff$bucketDispense(final BlockSource blockSource, final ItemStack item, final CallbackInfoReturnable<DispenseBehavior.DispenseResult> cir) {
    //$$     if (!FlowingFluids.config.enableMod || !(item.getItem() instanceof FFBucketItem bucket)) return;
    //$$
    //$$     BlockPos blockPos = blockSource.pos().relative(blockSource.state().getValue(DispenserBlock.FACING));
    //$$     Level level = blockSource.level();
    //$$     var fState = level.getFluidState(blockPos);
    //$$
    //$$     if ((Object) this == FillBucketDispenseBehavior.INSTANCE) {
    //$$         if (bucket != Items.BUCKET) return;
    //$$         if (fState.getType() instanceof FlowingFluid flowingFluid
    //$$                 && FlowingFluids.config.isFluidAllowed(fState)
    //$$                 && fState.getAmount() > 0 && fState.getAmount() < 8) {
    //$$             //we intervene for partial blocks
    //$$             int found = FFFluidUtils.collectConnectedFluidAmountAndRemove(level, blockPos, 1, 8, flowingFluid);
    //$$             if (found > 0) {
    //$$                 cir.setReturnValue(DispenseBehavior.consumeWithRemainder(blockSource, item, bucket.ff$bucketOfAmount(FFFluidUtils.bucketOf(flowingFluid).getDefaultInstance(), found)));
    //$$             } else {
    //$$                 //this should never be reached as there will always be a partial fluid block to draw from
    //$$                 cir.setReturnValue(DispenseBehavior.DispenseResult.stoppingFailure());
    //$$             }
    //$$         }
    //$$     } else if ((Object) this == EmptyBucketDispenseBehavior.INSTANCE) {
    //$$         if (!FlowingFluids.config.isFluidAllowed(bucket.ff$getFluid())) return;
    //$$         if (fState.getAmount() > 0 || item.getDamageValue() > 0) {
    //$$             //we intervene if the block can only accept partial water or if the bucket is not full
    //$$             int amountInBucket = 8 - item.getDamageValue();
    //$$             int remainder = bucket.ff$emptyContents_AndGetRemainder(null, level, blockPos, null, amountInBucket, false);
    //$$             if (remainder != amountInBucket) {
    //$$                 ((DispensibleContainerItem) bucket).checkExtraContent(null, level, item, blockPos);
    //$$                 cir.setReturnValue(DispenseBehavior.consumeWithRemainder(blockSource, item, bucket.ff$bucketOfAmount(item, remainder)));
    //$$             } else {
    //$$                 //no change, and stop here so later behaviours don't toss the bucket, we want to prevent clogs from breaking these systems
    //$$                 cir.setReturnValue(DispenseBehavior.DispenseResult.stoppingFailure());
    //$$             }
    //$$         }
    //$$     }
    //$$ }
    //#else

    @Shadow
    @Final
    public static Map<Item, DispenseItemBehavior> DISPENSER_REGISTRY;

    /**
     * Wraps the dispense behaviour of every bucket as it is registered, at the tail so other mods' changes to the behaviour
     * are kept as the fallback.
     */
    @Inject(method = "registerBehavior", at = @At(value = "TAIL"))
    private static void ff$wrapBehaviour(final ItemLike item, final DispenseItemBehavior behavior, final CallbackInfo ci) {
        //execute on tail to allow any other mixins to apply
        if (item.asItem() instanceof FFBucketItem bucket){

            if (bucket == Items.BUCKET){
                DISPENSER_REGISTRY.put(item.asItem(), new DefaultDispenseItemBehavior() {
                    public @NotNull ItemStack execute(BlockSource blockSource, ItemStack item) {
                        if (FlowingFluids.config.enableMod && item.getItem() instanceof FFBucketItem bucket) {
                            BlockPos blockPos = blockSource.
                                    //#if MC == 12001
                                    //$$ getPos()
                                    //#else
                                    pos()
                                    //#endif
                                        .relative(blockSource.
                                                //#if MC == 12001
                                                //$$ getBlockState()
                                                //#else
                                                state()
                                                //#endif
                                    .getValue(DispenserBlock.FACING));
                            Level level = blockSource.
                                //#if MC == 12001
                                //$$ getLevel();
                                //#else
                                level();
                                //#endif
                            var fState = level.getFluidState(blockPos);
                            if (fState.getType() instanceof FlowingFluid flowingFluid
                                    && FlowingFluids.config.isFluidAllowed(fState)
                                    && fState.getAmount() > 0 && fState.getAmount() < 8){
                                //we intervene for partial blocks
                                int found = FFFluidUtils.collectConnectedFluidAmountAndRemove(level, blockPos, 1, 8, flowingFluid);
                                if (found > 0){
                                    //#if MC == 12001
                                    //$$ return bucket.ff$bucketOfAmount(FFFluidUtils.bucketOf(flowingFluid).getDefaultInstance(), found);
                                    //#else
                                    return this.consumeWithRemainder(blockSource, item, bucket.ff$bucketOfAmount(flowingFluid.getBucket().getDefaultInstance(),found));
                                    //#endif
                                }
                                //this should never be reached as there will always be a partial fluid block to draw from
                                return item;
                            }
                        }
                        //vanilla handling
                        return behavior.dispense(blockSource, item); //delegate.apply(blockSource, item);
                    }
                });
            }else{
                DISPENSER_REGISTRY.put(item.asItem(), new DefaultDispenseItemBehavior() {
                    public @NotNull ItemStack execute(BlockSource blockSource, ItemStack item) {
                        if (FlowingFluids.config.enableMod
                                && item.getItem() instanceof FFBucketItem bucket
                                && FlowingFluids.config.isFluidAllowed(bucket.ff$getFluid())) {
                            BlockPos blockPos = blockSource.
                                    //#if MC == 12001
                                    //$$ getPos()
                                    //#else
                                            pos()
                                    //#endif
                                    .relative(blockSource.
                                            //#if MC == 12001
                                            //$$ getBlockState()
                                            //#else
                                                    state()
                                            //#endif
                                            .getValue(DispenserBlock.FACING));
                            Level level = blockSource.
                                    //#if MC == 12001
                                    //$$ getLevel();
                                    //#else
                                            level();
                            //#endif
                            var fState = level.getFluidState(blockPos);
                            if (fState.getAmount() > 0 || item.getDamageValue() > 0){
                                //we intervene if the block can only accept partial water or if the bucket is not full
                                int amountInBucket = 8 - item.getDamageValue();
                                int remainder = bucket.ff$emptyContents_AndGetRemainder(null, level, blockPos, null, amountInBucket, false);
                                if (remainder != amountInBucket){
                                    ((DispensibleContainerItem)bucket).checkExtraContent(null, level, item, blockPos);
                                    //#if MC == 12001
                                    //$$ return bucket.ff$bucketOfAmount(item, remainder);
                                    //#else
                                    return this.consumeWithRemainder(blockSource, item, bucket.ff$bucketOfAmount(item,remainder));
                                    //#endif
                                }
                                return item;//no change and don't toss bucket as we want to prevent clogs from breaking these systems
                            }
                        }
                        //vanilla handling
                        return behavior.dispense(blockSource, item); //delegate.apply(blockSource, item);
                    }
                });
            }
        }
    }
    //#endif
}
