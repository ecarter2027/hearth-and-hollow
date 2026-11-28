package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.ToolActions;
import com.hearthhollow.registry.ModBlockEntities;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * A little stone fireplace. Placed lit; a shovel puts it out, flint and steel (or a fire charge) lights it again.
 * Raw food put on it cooks like on a campfire (see {@link HearthBlockEntity}); an empty hand takes the last piece back.
 * A {@link ChimneyBlock} anywhere above a lit hearth smokes.
 */
public class HearthBlock extends FacingShapedBlock implements EntityBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public HearthBlock(Properties props, VoxelShape north) {
        super(props, north);
        registerDefaultState(defaultBlockState().setValue(LIT, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState state = super.getStateForPlacement(ctx);
        return state.setValue(LIT, !state.getValue(WATERLOGGED));
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        boolean lit = state.getValue(LIT);
        if (lit && stack.canPerformAction(ToolActions.SHOVEL_FLATTEN)) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(LIT, false), 11);
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.7F, 1.0F);
                level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
                stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
            } else {
                for (int i = 0; i < 12; i++) smoke(level, pos, level.random, true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!lit && !state.getValue(WATERLOGGED) && (stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE))) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(LIT, true), 11);
                boolean charge = stack.is(Items.FIRE_CHARGE);
                level.playSound(null, pos, charge ? SoundEvents.FIRECHARGE_USE : SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
                level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
                if (charge) {
                    if (!player.getAbilities().instabuild) stack.shrink(1);
                } else {
                    stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.getBlockEntity(pos) instanceof HearthBlockEntity hearth) {
            Optional<CampfireCookingRecipe> recipe = hearth.recipeFor(stack);
            if (recipe.isPresent()) {
                if (!level.isClientSide && hearth.placeFood(player, player.getAbilities().instabuild ? stack.copy() : stack, recipe.get().getCookingTime())) {
                    player.awardStat(Stats.INTERACT_WITH_CAMPFIRE);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            if (stack.isEmpty() && hand == InteractionHand.MAIN_HAND && hearth.getItems().stream().anyMatch(i -> !i.isEmpty())) {
                if (!level.isClientSide) {
                    ItemStack back = hearth.takeBack();
                    if (!player.getInventory().add(back)) player.drop(back, false);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return InteractionResult.PASS;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HearthBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlockEntities.HEARTH.get()) return null;
        return (l, p, s, be) -> HearthBlockEntity.serverTick(l, p, s, (HearthBlockEntity) be);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof HearthBlockEntity hearth) hearth.dropAll();
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) return;
        if (random.nextInt(8) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.CAMPFIRE_CRACKLE,
                    SoundSource.BLOCKS, 0.6F + random.nextFloat(), random.nextFloat() * 0.7F + 0.6F, false);
        }
        Direction front = state.getValue(FACING);
        double x = pos.getX() + 0.5 + front.getStepX() * 0.1 + (random.nextDouble() - 0.5) * 0.4;
        double z = pos.getZ() + 0.5 + front.getStepZ() * 0.1 + (random.nextDouble() - 0.5) * 0.4;
        double y = pos.getY() + 0.2 + random.nextDouble() * 0.25;
        level.addParticle(ParticleTypes.FLAME, x, y, z, 0, 0.005, 0);
        if (random.nextInt(3) == 0) level.addParticle(ParticleTypes.SMALL_FLAME, x, y + 0.1, z, 0, 0.01, 0);
        if (random.nextInt(4) == 0) smoke(level, pos, random, false);
    }

    private static void smoke(Level level, BlockPos pos, RandomSource random, boolean burst) {
        level.addParticle(ParticleTypes.SMOKE, pos.getX() + 0.3 + random.nextDouble() * 0.4, pos.getY() + 0.45 + random.nextDouble() * 0.2,
                pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, burst ? 0.07 : 0.02, 0);
    }

    /** Lit hearths, campfires and furnaces make a chimney above them smoke. */
    public static boolean isLitHeatSource(BlockState state) {
        return state.hasProperty(LIT) && state.getValue(LIT)
                && (state.getBlock() instanceof HearthBlock || state.is(BlockTags.CAMPFIRES)
                || state.getBlock() instanceof AbstractFurnaceBlock);
    }
}
