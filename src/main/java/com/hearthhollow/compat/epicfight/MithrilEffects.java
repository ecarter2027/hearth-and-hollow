package com.hearthhollow.compat.epicfight;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The mithril sword skills' effects: arcs of silver light along the cuts, rings of moonlight round the spins, a
 * shockwave where the cleave lands. Fired by animation events at the moment each blow lands (MithrilMoveset), on the
 * server, so everyone near sees them. Angles are degrees round the swordsman, 0 straight ahead and + to the right.
 */
public final class MithrilEffects {
    private MithrilEffects() {}

    private static final DustParticleOptions SILVER = new DustParticleOptions(new Vector3f(0.82F, 0.9F, 1.0F), 1.3F);
    private static final DustParticleOptions MOONLIGHT = new DustParticleOptions(new Vector3f(0.62F, 0.78F, 1.0F), 1.7F);

    /** An arc of light from one angle and height round the swordsman to another, at the blade's reach. */
    public static void arc(LivingEntity e, float fromDeg, float toDeg, double fromH, double toH, double radius) {
        if (!(e.level() instanceof ServerLevel level)) return;
        int n = 22;
        for (int i = 0; i <= n; i++) {
            float f = i / (float) n;
            Vec3 at = around(e, Mth.lerp(f, fromDeg, toDeg), radius, Mth.lerp(f, fromH, toH));
            level.sendParticles(SILVER, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0);
            if (i % 3 == 0) level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0.01);
        }
        Vec3 mid = around(e, (fromDeg + toDeg) / 2, radius * 0.8, (fromH + toH) / 2);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, mid.x, mid.y, mid.z, 1, 0, 0, 0, 0);
        sound(e, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8F, 1.5F);
    }

    /** A ring of moonlight right round the swordsman, as a spinning blade passes. */
    public static void ring(LivingEntity e, double radius, double height, int rings) {
        if (!(e.level() instanceof ServerLevel level)) return;
        for (int k = 0; k < rings; k++) {
            double r = radius + k * 0.5, h = height + k * 0.25;
            for (int i = 0; i < 36; i++) {
                Vec3 at = around(e, i * 10, r, h);
                level.sendParticles(MOONLIGHT, at.x, at.y, at.z, 1, 0.03, 0.03, 0.03, 0);
                if (i % 4 == 0) level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0.02);
            }
        }
        sound(e, SoundEvents.TRIDENT_RIPTIDE_2, 0.6F, 1.6F);
    }

    /** The cleave lands: the ground cracks in a ring before the swordsman, dust and light thrown up. */
    public static void shockwave(LivingEntity e, double reach) {
        if (!(e.level() instanceof ServerLevel level)) return;
        Vec3 hit = around(e, 0, reach, 0);
        BlockPos below = BlockPos.containing(hit.x, e.getY() - 0.5, hit.z);
        BlockState ground = level.getBlockState(below);
        ParticleOptions chips = ground.isAir() ? ParticleTypes.POOF : new BlockParticleOption(ParticleTypes.BLOCK, ground);
        for (double r = 0.5; r <= 3.0; r += 0.5) {
            int n = (int) (r * 14);
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n;
                double x = hit.x + Math.cos(a) * r, z = hit.z + Math.sin(a) * r;
                level.sendParticles(chips, x, e.getY() + 0.1, z, 2, 0.1, 0.05, 0.1, 0.15);
                if (i % 2 == 0) level.sendParticles(SILVER, x, e.getY() + 0.15, z, 1, 0.05, 0.05, 0.05, 0);
            }
        }
        level.sendParticles(ParticleTypes.END_ROD, hit.x, e.getY() + 0.3, hit.z, 24, 0.4, 0.1, 0.4, 0.12);
        level.sendParticles(ParticleTypes.CLOUD, hit.x, e.getY() + 0.2, hit.z, 10, 0.6, 0.05, 0.6, 0.03);
        sound(e, SoundEvents.GENERIC_EXPLODE, 0.5F, 1.5F);
        sound(e, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F, 0.8F);
    }

    /** Two cuts crossing before the swordsman, and moonbeams rising where they meet. */
    public static void cross(LivingEntity e) {
        arc(e, -55, 55, 2.0, 0.4, 2.0);
        arc(e, 55, -55, 2.0, 0.4, 2.0);
        if (!(e.level() instanceof ServerLevel level)) return;
        Vec3 at = around(e, 0, 1.6, 1.0);
        for (int i = 0; i < 12; i++) {
            level.sendParticles(MOONLIGHT, at.x, at.y + i * 0.2, at.z, 3, 0.15, 0.05, 0.15, 0);
        }
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 30, 0.3, 0.6, 0.3, 0.08);
        sound(e, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.7F);
    }

    /** A point round the swordsman: angle (0 ahead, + to the right), distance, height above the feet. */
    private static Vec3 around(LivingEntity e, double deg, double radius, double height) {
        double yaw = Math.toRadians(e.getYRot());
        Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        double a = Math.toRadians(deg);
        return e.position().add(fwd.scale(Math.cos(a) * radius)).add(right.scale(Math.sin(a) * radius)).add(0, height, 0);
    }

    private static void sound(LivingEntity e, SoundEvent s, float volume, float pitch) {
        e.level().playSound(null, e.getX(), e.getY(), e.getZ(), s, SoundSource.PLAYERS, volume, pitch);
    }
}
