package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Something to drink, a cup or a sip a right-click. The teapot is filled with water (a bottle or a bucket) and pours
 * four cups of tea that mend you a little; the tankards are filled with honey bottles and hold three draughts of mead
 * that put a spring in your arm. Placed empty; the ones found in houses and castles come full.
 */
public class DrinkBlock extends FoodBlock {
    public enum Kind { TEA, MEAD }

    private final Kind kind;

    public DrinkBlock(Properties props, VoxelShape north, Kind kind, int servings, int nutrition, float saturation, float heal) {
        super(props, north, servings, nutrition, saturation, heal, true, ItemStack.EMPTY);
        this.kind = kind;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return super.getStateForPlacement(ctx).setValue(BITES, servings());
    }

    private static boolean isWater(ItemStack held) {
        return held.is(Items.WATER_BUCKET) || held.is(Items.POTION) && PotionUtils.getPotion(held) == Potions.WATER;
    }

    @Override
    protected boolean isRefill(ItemStack held) {
        return kind == Kind.TEA ? isWater(held) : held.is(Items.HONEY_BOTTLE);
    }

    @Override
    protected ItemStack refillRemainder(ItemStack held) {
        return new ItemStack(held.is(Items.WATER_BUCKET) ? Items.BUCKET : Items.GLASS_BOTTLE);
    }

    @Override
    protected SoundEvent refillSound(ItemStack held) {
        return held.is(Items.WATER_BUCKET) ? SoundEvents.BUCKET_EMPTY : SoundEvents.BOTTLE_EMPTY;
    }

    @Override
    protected void served(Level level, BlockPos pos, Player player) {
        if (kind == Kind.TEA) {
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 0));
        } else {
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 1200, 0));
        }
    }

    @Override
    protected SoundEvent serveSound() {
        return SoundEvents.GENERIC_DRINK;
    }

    @Override
    protected GameEvent serveEvent() {
        return GameEvent.DRINK;
    }

    @Override
    protected void serveParticles(Level level, BlockPos pos) {
        for (int i = 0; i < 6; i++) {
            level.addParticle(ParticleTypes.SPLASH, pos.getX() + 0.3 + level.random.nextDouble() * 0.4, pos.getY() + 0.45,
                    pos.getZ() + 0.3 + level.random.nextDouble() * 0.4, 0, 0.05, 0);
        }
    }

    /** A full teapot steams gently from its spout (toward the model's -z, the front). */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (kind != Kind.TEA || isEmpty(state) || random.nextInt(3) != 0) return;
        Direction front = state.getValue(FACING);
        double sink = state.getOffset(level, pos).y;
        level.addParticle(ParticleTypes.WHITE_ASH, pos.getX() + 0.5 + front.getStepX() * 0.3, pos.getY() + sink + 0.45,
                pos.getZ() + 0.5 + front.getStepZ() * 0.3, 0, 0.02, 0);
        if (random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.CLOUD, pos.getX() + 0.5 + front.getStepX() * 0.3, pos.getY() + sink + 0.5,
                    pos.getZ() + 0.5 + front.getStepZ() * 0.3, 0, 0.015, 0);
        }
    }
}
