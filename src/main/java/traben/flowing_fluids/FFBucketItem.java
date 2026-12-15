package traben.flowing_fluids;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** Added to bucket items by MixinBucketItem, so the mod's other mixins can use partial buckets. */
public interface FFBucketItem {

    /**
     * Pours an amount of the bucket's fluid at a position, into the fluid there and the fluid connected to it, or into a
     * waterloggable block.
     *
     * @param onlyModifyThatBlock only place into the block at the position, never spreading into connected fluid
     * @return the amount that could not be placed
     */
    int ff$emptyContents_AndGetRemainder(@Nullable Player player, Level level, BlockPos blockPos, @Nullable BlockHitResult blockHitResult, int amount, boolean onlyModifyThatBlock);

    /**
     * A bucket of this fluid holding the amount: an empty bucket for 0, otherwise a copy of the original stack with its
     * damage set to {@code 8 - amount}, the amount the mod reads back from it. Ignored fluids return the original.
     */
    ItemStack ff$bucketOfAmount(ItemStack originalItemData ,int amount);

    /** The fluid this bucket holds, {@code Fluids.EMPTY} for an empty bucket. */
    Fluid ff$getFluid();
}
