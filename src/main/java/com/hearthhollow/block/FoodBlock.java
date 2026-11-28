package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Set;

/**
 * Food you can eat straight off the block: each right-click is one serving that fills hunger and heals you a little.
 * BITES counts servings taken. Wheels and pies are gone after the last one; baskets and pots stay behind empty and
 * are refilled by using the right food on them.
 */
public class FoodBlock extends FacingShapedBlock {
    public static final IntegerProperty BITES = IntegerProperty.create("bites", 0, 4);

    private final int servings, nutrition;
    private final float saturation, heal;
    private final boolean keepsWhenEmpty;
    private final Set<Item> refills;
    private final ItemStack crumbs;

    public FoodBlock(Properties props, VoxelShape north, int servings, int nutrition, float saturation, float heal,
                     boolean keepsWhenEmpty, ItemStack crumbs, Item... refills) {
        super(props, north);
        this.servings = servings;
        this.nutrition = nutrition;
        this.saturation = saturation;
        this.heal = heal;
        this.keepsWhenEmpty = keepsWhenEmpty;
        this.crumbs = crumbs;
        this.refills = Set.of(refills);
        registerDefaultState(defaultBlockState().setValue(BITES, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(BITES);
    }

    public boolean isEmpty(BlockState state) {
        return state.getValue(BITES) >= servings;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (state.getValue(BITES) > 0 && isRefill(held)) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(BITES, 0), 3);
                level.playSound(null, pos, refillSound(held), SoundSource.BLOCKS, 0.8F, 1.0F);
                if (!player.getAbilities().instabuild) {
                    ItemStack bowl = refillRemainder(held);
                    held.shrink(1);
                    if (!bowl.isEmpty() && !player.getInventory().add(bowl)) player.drop(bowl, false);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (isEmpty(state)) return InteractionResult.PASS;
        if (level.isClientSide) {
            serveParticles(level, pos);
            return InteractionResult.SUCCESS;
        }
        player.getFoodData().eat(nutrition, saturation);
        player.heal(heal);
        served(level, pos, player);
        level.playSound(null, pos, serveSound(), SoundSource.PLAYERS, 0.8F, 0.9F + level.random.nextFloat() * 0.2F);
        level.gameEvent(player, serveEvent(), pos);
        int bites = state.getValue(BITES) + 1;
        if (bites >= servings && !keepsWhenEmpty) {
            level.removeBlock(pos, false);
            level.gameEvent(player, GameEvent.BLOCK_DESTROY, pos);
        } else {
            level.setBlock(pos, state.setValue(BITES, Math.min(bites, servings)), 3);
        }
        return InteractionResult.CONSUME;
    }

    public int servings() {
        return servings;
    }

    protected boolean isRefill(ItemStack held) {
        return refills.contains(held.getItem());
    }

    /** What's left in your hand after topping it up (the bowl from a stew, the bottle from a drink). */
    protected ItemStack refillRemainder(ItemStack held) {
        return held.getItem().getCraftingRemainingItem(held);
    }

    protected SoundEvent refillSound(ItemStack held) {
        return SoundEvents.ITEM_FRAME_ADD_ITEM;
    }

    /** Called on the server after each serving, for anything beyond hunger and healing. */
    protected void served(Level level, BlockPos pos, Player player) {
    }

    protected SoundEvent serveSound() {
        return SoundEvents.GENERIC_EAT;
    }

    protected GameEvent serveEvent() {
        return GameEvent.EAT;
    }

    protected void serveParticles(Level level, BlockPos pos) {
        for (int i = 0; i < 6; i++) {
            level.addParticle(new ItemParticleOption(ParticleTypes.ITEM, crumbs), pos.getX() + 0.3 + level.random.nextDouble() * 0.4,
                    pos.getY() + 0.4, pos.getZ() + 0.3 + level.random.nextDouble() * 0.4, 0, 0.05, 0);
        }
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return Math.max(0, (servings - state.getValue(BITES)) * 15 / servings);
    }
}
