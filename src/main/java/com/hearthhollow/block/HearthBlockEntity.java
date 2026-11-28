package com.hearthhollow.block;

import com.hearthhollow.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * The cottage hearth cooks like a campfire: up to four pieces of raw food on the grate over the logs, each cooked in
 * its own time while the fire is lit (cooling back off when it isn't), then pushed out onto the hearthstone in front.
 */
public class HearthBlockEntity extends BlockEntity {
    public static final int SLOTS = 4;

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private final int[] progress = new int[SLOTS];
    private final int[] total = new int[SLOTS];
    private final RecipeManager.CachedCheck<Container, CampfireCookingRecipe> recipes = RecipeManager.createCheck(RecipeType.CAMPFIRE_COOKING);

    public HearthBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HEARTH.get(), pos, state);
    }

    public NonNullList<ItemStack> getItems() {
        return items;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HearthBlockEntity hearth) {
        boolean lit = state.getValue(HearthBlock.LIT), changed = false;
        for (int i = 0; i < SLOTS; i++) {
            ItemStack raw = hearth.items.get(i);
            if (raw.isEmpty()) continue;
            if (lit) {
                changed = true;
                if (++hearth.progress[i] >= hearth.total[i]) {
                    Container in = new SimpleContainer(raw);
                    ItemStack cooked = hearth.recipes.getRecipeFor(in, level).map(r -> r.assemble(in, level.registryAccess())).orElse(raw);
                    if (cooked.isItemEnabled(level.enabledFeatures())) {
                        Direction front = state.getValue(HearthBlock.FACING);
                        Containers.dropItemStack(level, pos.getX() + 0.5 + front.getStepX() * 0.45, pos.getY() + 0.2,
                                pos.getZ() + 0.5 + front.getStepZ() * 0.45, cooked);
                        hearth.items.set(i, ItemStack.EMPTY);
                        level.sendBlockUpdated(pos, state, state, 3);
                        level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(state));
                    }
                }
            } else if (hearth.progress[i] > 0) {
                changed = true;
                hearth.progress[i] = Mth.clamp(hearth.progress[i] - 2, 0, hearth.total[i]);
            }
        }
        if (changed) setChanged(level, pos, state);
    }

    /** The campfire recipe for this food, if there's room on the grate for it. */
    public Optional<CampfireCookingRecipe> recipeFor(ItemStack stack) {
        if (level == null || items.stream().noneMatch(ItemStack::isEmpty)) return Optional.empty();
        return recipes.getRecipeFor(new SimpleContainer(stack), level);
    }

    public boolean placeFood(@Nullable Entity who, ItemStack stack, int cookTime) {
        for (int i = 0; i < SLOTS; i++) {
            if (items.get(i).isEmpty()) {
                total[i] = cookTime;
                progress[i] = 0;
                items.set(i, stack.split(1));
                if (level != null) level.gameEvent(GameEvent.BLOCK_CHANGE, worldPosition, GameEvent.Context.of(who, getBlockState()));
                markUpdated();
                return true;
            }
        }
        return false;
    }

    /** Takes the last piece put on back off the grate (uncooked), or nothing. */
    public ItemStack takeBack() {
        for (int i = SLOTS - 1; i >= 0; i--) {
            if (!items.get(i).isEmpty()) {
                ItemStack stack = items.get(i);
                items.set(i, ItemStack.EMPTY);
                progress[i] = 0;
                markUpdated();
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public void dropAll() {
        if (level != null) Containers.dropContents(level, worldPosition, items);
    }

    private void markUpdated() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        items.clear();
        ContainerHelper.loadAllItems(tag, items);
        int[] p = tag.getIntArray("CookingTimes"), t = tag.getIntArray("CookingTotalTimes");
        System.arraycopy(p, 0, progress, 0, Math.min(SLOTS, p.length));
        System.arraycopy(t, 0, total, 0, Math.min(SLOTS, t.length));
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, items, true);
        tag.putIntArray("CookingTimes", progress);
        tag.putIntArray("CookingTotalTimes", total);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        ContainerHelper.saveAllItems(tag, items, true);
        return tag;
    }
}
