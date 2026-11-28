package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A keg holds up to twelve bottles' worth of one drink: water, milk or honey. A bucket is three bottles. Pour in with a
 * bucket or bottle, draw off with an empty bucket or glass bottle; an empty hand tells you what's in it. Kegs found in
 * cellars and storehouses come full of honey.
 */
public class KegBlock extends FacingShapedBlock {
    public enum Content implements StringRepresentable {
        EMPTY, WATER, MILK, HONEY;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final int CAPACITY = 12, BUCKET = 3;
    public static final EnumProperty<Content> CONTENT = EnumProperty.create("content", Content.class);
    public static final IntegerProperty AMOUNT = IntegerProperty.create("amount", 0, CAPACITY);

    public KegBlock(Properties props, VoxelShape north) {
        super(props, north);
        registerDefaultState(defaultBlockState().setValue(CONTENT, Content.HONEY).setValue(AMOUNT, CAPACITY));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CONTENT, AMOUNT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return super.getStateForPlacement(ctx).setValue(CONTENT, Content.EMPTY).setValue(AMOUNT, 0);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        Content content = state.getValue(CONTENT);
        int amount = state.getValue(AMOUNT);

        // pouring in
        Content in = null;
        int units = 1;
        if (held.is(Items.WATER_BUCKET)) { in = Content.WATER; units = BUCKET; }
        else if (held.is(Items.MILK_BUCKET)) { in = Content.MILK; units = BUCKET; }
        else if (held.is(Items.POTION) && PotionUtils.getPotion(held) == Potions.WATER) in = Content.WATER;
        else if (held.is(Items.HONEY_BOTTLE)) in = Content.HONEY;
        if (in != null) {
            if ((content != Content.EMPTY && content != in) || amount + units > CAPACITY) {
                if (!level.isClientSide) status(player, content, amount, true);
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            ItemStack empty = new ItemStack(units == BUCKET ? Items.BUCKET : Items.GLASS_BOTTLE);
            return change(state, level, pos, player, hand, held, empty, in, amount + units,
                    units == BUCKET ? SoundEvents.BUCKET_EMPTY : SoundEvents.BOTTLE_EMPTY);
        }

        // drawing off
        if (held.is(Items.BUCKET) && (content == Content.WATER || content == Content.MILK) && amount >= BUCKET) {
            return change(state, level, pos, player, hand, held, new ItemStack(content == Content.WATER ? Items.WATER_BUCKET : Items.MILK_BUCKET),
                    content, amount - BUCKET, content == Content.MILK ? SoundEvents.COW_MILK : SoundEvents.BUCKET_FILL);
        }
        if (held.is(Items.GLASS_BOTTLE) && (content == Content.WATER || content == Content.HONEY) && amount >= 1) {
            ItemStack drink = content == Content.WATER ? PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WATER) : new ItemStack(Items.HONEY_BOTTLE);
            return change(state, level, pos, player, hand, held, drink, content, amount - 1, SoundEvents.BOTTLE_FILL);
        }

        // a look inside (an empty main hand, or a container that doesn't fit what's in it)
        if ((held.isEmpty() && hand == InteractionHand.MAIN_HAND) || held.is(Items.BUCKET) || held.is(Items.GLASS_BOTTLE)) {
            if (!level.isClientSide) status(player, content, amount, false);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    private InteractionResult change(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, ItemStack held, ItemStack result,
                                     Content content, int amount, SoundEvent sound) {
        if (!level.isClientSide) {
            player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, result));
            level.setBlock(pos, state.setValue(CONTENT, amount == 0 ? Content.EMPTY : content).setValue(AMOUNT, amount), 3);
            level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
            level.gameEvent(player, GameEvent.FLUID_PLACE, pos);
            status(player, amount == 0 ? Content.EMPTY : content, amount, false);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void status(Player player, Content content, int amount, boolean refused) {
        Component text;
        if (content == Content.EMPTY || amount == 0) {
            text = Component.translatable("block.hearthhollow.keg.empty");
        } else {
            text = Component.translatable(refused ? "block.hearthhollow.keg.refused" : "block.hearthhollow.keg.contents", amount, CAPACITY,
                    Component.translatable("block.hearthhollow.keg." + content.getSerializedName()));
        }
        player.displayClientMessage(text, true);
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return state.getValue(AMOUNT) * 15 / CAPACITY;
    }
}
