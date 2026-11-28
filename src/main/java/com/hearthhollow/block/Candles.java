package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * Candle lights (candelabras, chandeliers, sconces) behave like vanilla candles: an empty hand snuffs them out, flint
 * and steel or a fire charge lights them again. Water puts them out too.
 */
public final class Candles {
    private Candles() {}

    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public static int light(BlockState state, int level) {
        return state.getValue(LIT) ? level : 0;
    }

    /** The lit state for a freshly placed light: lit unless it went in under water. */
    public static BlockState placed(BlockState state) {
        return state == null ? null : state.setValue(LIT, !state.getValue(FacingShapedBlock.WATERLOGGED));
    }

    public static InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        boolean lit = state.getValue(LIT);
        if (lit && held.isEmpty() && hand == InteractionHand.MAIN_HAND) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(LIT, false), 11);
                level.playSound(null, pos, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
                level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
            } else {
                for (int i = 0; i < 4; i++) {
                    level.addParticle(ParticleTypes.SMOKE, pos.getX() + 0.3 + level.random.nextDouble() * 0.4, pos.getY() + 0.5 + level.random.nextDouble() * 0.4,
                            pos.getZ() + 0.3 + level.random.nextDouble() * 0.4, 0, 0.05, 0);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!lit && !state.getValue(FacingShapedBlock.WATERLOGGED) && (held.is(Items.FLINT_AND_STEEL) || held.is(Items.FIRE_CHARGE))) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(LIT, true), 11);
                boolean charge = held.is(Items.FIRE_CHARGE);
                level.playSound(null, pos, charge ? SoundEvents.FIRECHARGE_USE : SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
                level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
                if (charge) {
                    if (!player.getAbilities().instabuild) held.shrink(1);
                } else {
                    held.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }
}
