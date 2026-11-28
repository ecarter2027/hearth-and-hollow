package com.hearthhollow.compat.epicfight;

import com.hearthhollow.HearthHollow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.eventbus.api.IEventBus;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.AnimationManager.AnimationBuilder;
import yesman.epicfight.api.animation.AnimationManager.AnimationRegistryEvent;
import yesman.epicfight.api.animation.LivingMotions;
import yesman.epicfight.api.animation.property.AnimationProperty.AttackAnimationProperty;
import yesman.epicfight.api.animation.property.AnimationProperty.AttackPhaseProperty;
import yesman.epicfight.api.animation.types.AirSlashAnimation;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.animation.types.AttackAnimation.Phase;
import yesman.epicfight.api.animation.types.BasicAttackAnimation;
import yesman.epicfight.api.animation.types.DashAttackAnimation;
import yesman.epicfight.api.animation.types.MovementAnimation;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.api.animation.property.AnimationEvent;
import yesman.epicfight.api.animation.property.AnimationEvent.InTimeEvent;
import yesman.epicfight.api.forgeevent.SkillBuildEvent;
import yesman.epicfight.api.forgeevent.WeaponCapabilityPresetRegistryEvent;
import yesman.epicfight.api.utils.math.ValueModifier;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.gameasset.Armatures;
import yesman.epicfight.gameasset.ColliderPreset;
import yesman.epicfight.gameasset.EpicFightSounds;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.skill.weaponinnate.SimpleWeaponInnateSkill;
import yesman.epicfight.skill.weaponinnate.WeaponInnateSkill;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.item.CapabilityItem.Styles;
import yesman.epicfight.world.capabilities.item.CapabilityItem.WeaponCategories;
import yesman.epicfight.world.capabilities.item.WeaponCapability;
import yesman.epicfight.world.damagesource.StunType;

/**
 * The mithril sword's own Epic Fight moveset (only loaded when Epic Fight is installed).
 *
 * With the sword alone it is held in both hands (and stands, walks, runs and guards so too): a four-hit combo - Silver Feint, Moonrise, Whirling Leaf and the Falling Star finisher - with the
 * Silver Comet dash attack, the Starfall air attack (a front somersault into a downward strike) and the innate skill
 * Mithril Tempest; both skills throw out light as they land (MithrilEffects). With a sword in the off hand too it fights with its own two-sword set: Twin Fang, Left Crescent,
 * Crossed Moons and the Cyclone, the Twin Comet dash, the Falling Stars air attack and the Moonlit Dance skill.
 * The animations are keyframed from scratch on Epic Fight's biped skeleton by
 * tools/gen_animations.py (assets/hearthhollow/animmodels/animations/biped/combat); the timings below are the ones
 * it prints.
 * The data file capabilities/weapons/mithril_sword.json gives the sword this preset.
 */
public final class MithrilMoveset {
    private MithrilMoveset() {}

    public static AnimationAccessor<BasicAttackAnimation> AUTO1, AUTO2, AUTO3, AUTO4;
    public static AnimationAccessor<DashAttackAnimation> DASH;
    public static AnimationAccessor<AirSlashAnimation> AIR;
    public static AnimationAccessor<AttackAnimation> TEMPEST;
    public static AnimationAccessor<BasicAttackAnimation> DUAL_AUTO1, DUAL_AUTO2, DUAL_AUTO3, DUAL_AUTO4;
    public static AnimationAccessor<DashAttackAnimation> DUAL_DASH;
    public static AnimationAccessor<AirSlashAnimation> DUAL_AIR;
    public static AnimationAccessor<AttackAnimation> MOONLIT_DANCE;
    public static AnimationAccessor<StaticAnimation> IDLE, GUARD;
    public static AnimationAccessor<MovementAnimation> WALK, RUN;
    public static Skill TEMPEST_SKILL, MOONLIT_DANCE_SKILL;

    public static void register(IEventBus bus) {
        bus.addListener(MithrilMoveset::animations);
        bus.addListener(MithrilMoveset::skills);
        bus.addListener(MithrilMoveset::presets);
    }

    private static void animations(AnimationRegistryEvent event) {
        event.newBuilder(HearthHollow.MOD_ID, builder -> {
            AUTO1 = builder.nextAccessor("biped/combat/mithril_auto1", a ->
                    new BasicAttackAnimation(0.1F, 0.13F, 0.22F, 0.45F, null, Armatures.BIPED.get().toolR, a, Armatures.BIPED)
                            .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F));
            AUTO2 = builder.nextAccessor("biped/combat/mithril_auto2", a ->
                    new BasicAttackAnimation(0.1F, 0.12F, 0.21F, 0.45F, null, Armatures.BIPED.get().toolR, a, Armatures.BIPED)
                            .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F));
            AUTO3 = builder.nextAccessor("biped/combat/mithril_auto3", a ->
                    new BasicAttackAnimation(0.1F, 0.18F, 0.2F, 0.5F, 0.7F, null, Armatures.BIPED.get().toolR, a, Armatures.BIPED)
                            .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F));
            AUTO4 = builder.nextAccessor("biped/combat/mithril_auto4", a -> {
                // the finisher hits harder and staggers longer
                BasicAttackAnimation anim = new BasicAttackAnimation(0.15F, 0.28F, 0.4F, 0.75F, null, Armatures.BIPED.get().toolR, a, Armatures.BIPED);
                anim.addProperty(AttackPhaseProperty.DAMAGE_MODIFIER, ValueModifier.multiplier(1.3F));
                anim.addProperty(AttackPhaseProperty.STUN_TYPE, StunType.LONG);
                anim.addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F);
                return anim;
            });
            DASH = builder.nextAccessor("biped/combat/mithril_dash", a ->
                    new DashAttackAnimation(0.1F, 0.14F, 0.18F, 0.32F, 0.5F, null, Armatures.BIPED.get().toolR, a, Armatures.BIPED, true)
                            .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F));
            AIR = builder.nextAccessor("biped/combat/mithril_air", a ->
                    new AirSlashAnimation(0.1F, 0.36F, 0.47F, 0.7F, null, Armatures.BIPED.get().toolR, a, Armatures.BIPED)
                            .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F));
            // the rising cut leaves a silver arc, each turn of the spin a ring of moonlight, the cleave a shockwave
            TEMPEST = builder.nextAccessor("biped/combat/mithril_tempest", a ->
                    new AttackAnimation(0.1F, a, Armatures.BIPED,
                            new Phase(0.0F, 0.12F, 0.21F, 0.37F, 0.37F, Armatures.BIPED.get().toolR, null),
                            new Phase(0.37F, 0.37F, 0.77F, 0.83F, 0.83F, Armatures.BIPED.get().toolR, null),
                            new Phase(0.83F, 0.99F, 1.11F, 1.46F, Float.MAX_VALUE, Armatures.BIPED.get().toolR, null))
                            .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F)
                            .addEvents(at(0.17F, e -> MithrilEffects.arc(e, -70, 70, 0.5, 2.0, 2.0)),
                                    at(0.5F, e -> MithrilEffects.ring(e, 2.1, 1.2, 1)),
                                    at(0.62F, e -> MithrilEffects.ring(e, 2.1, 1.2, 1)),
                                    at(0.74F, e -> MithrilEffects.ring(e, 2.1, 1.2, 2)),
                                    at(1.08F, e -> MithrilEffects.shockwave(e, 1.8))));

            // the two-handed holds between blows
            IDLE = builder.nextAccessor("biped/combat/mithril_idle", a -> new StaticAnimation(true, a, Armatures.BIPED));
            WALK = builder.nextAccessor("biped/combat/mithril_walk", a -> new MovementAnimation(true, a, Armatures.BIPED));
            RUN = builder.nextAccessor("biped/combat/mithril_run", a -> new MovementAnimation(true, a, Armatures.BIPED));
            GUARD = builder.nextAccessor("biped/combat/mithril_guard", a -> new StaticAnimation(0.25F, true, a, Armatures.BIPED));

            // two swords: Twin Fang (right), Left Crescent (left), Crossed Moons and the Cyclone (both blades), the
            // Twin Comet dash, the Falling Stars air attack, and the Moonlit Dance skill
            dual(builder);
        });
    }

    private static Phase both(float start, float antic, float preDelay, float contact, float recovery, float end) {
        return new Phase(start, antic, preDelay, contact, recovery, end, InteractionHand.MAIN_HAND,
                AttackAnimation.JointColliderPair.of(Armatures.BIPED.get().toolR, null),
                AttackAnimation.JointColliderPair.of(Armatures.BIPED.get().toolL, null));
    }

    private static void dual(AnimationBuilder builder) {
        DUAL_AUTO1 = builder.nextAccessor("biped/combat/mithril_dual_auto1", a ->
                new BasicAttackAnimation(0.1F, 0.13F, 0.22F, 0.45F, null, Armatures.BIPED.get().toolR, a, Armatures.BIPED)
                        .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F));
        DUAL_AUTO2 = builder.nextAccessor("biped/combat/mithril_dual_auto2", a ->
                new BasicAttackAnimation(0.1F, 0.12F, 0.21F, 0.45F, InteractionHand.OFF_HAND, null, Armatures.BIPED.get().toolL, a, Armatures.BIPED)
                        .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F));
        DUAL_AUTO3 = builder.nextAccessor("biped/combat/mithril_dual_auto3", a ->
                new BasicAttackAnimation(0.1F, a, Armatures.BIPED, both(0.0F, 0.15F, 0.15F, 0.26F, 0.5F, Float.MAX_VALUE))
                        .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F));
        DUAL_AUTO4 = builder.nextAccessor("biped/combat/mithril_dual_auto4", a ->
                new BasicAttackAnimation(0.1F, a, Armatures.BIPED, both(0.0F, 0.19F, 0.19F, 0.68F, 0.85F, Float.MAX_VALUE))
                        .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F));
        DUAL_DASH = builder.nextAccessor("biped/combat/mithril_dual_dash", a ->
                new DashAttackAnimation(0.1F, a, Armatures.BIPED, both(0.0F, 0.14F, 0.18F, 0.32F, 0.52F, Float.MAX_VALUE))
                        .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F));
        DUAL_AIR = builder.nextAccessor("biped/combat/mithril_dual_air", a ->
                new AirSlashAnimation(0.1F, a, Armatures.BIPED, both(0.0F, 0.36F, 0.36F, 0.47F, 0.7F, Float.MAX_VALUE))
                        .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F));
        MOONLIT_DANCE = builder.nextAccessor("biped/combat/mithril_moonlit_dance", a ->
                new AttackAnimation(0.1F, a, Armatures.BIPED,
                        new Phase(0.0F, 0.13F, 0.13F, 0.22F, 0.34F, 0.34F, InteractionHand.MAIN_HAND,
                                AttackAnimation.JointColliderPair.of(Armatures.BIPED.get().toolR, null)),
                        new Phase(0.34F, 0.39F, 0.39F, 0.48F, 0.6F, 0.6F, InteractionHand.OFF_HAND,
                                AttackAnimation.JointColliderPair.of(Armatures.BIPED.get().toolL, null)),
                        both(0.6F, 0.72F, 0.72F, 1.21F, 1.28F, 1.28F),
                        both(1.28F, 1.33F, 1.33F, 1.44F, 1.68F, Float.MAX_VALUE))
                        .addProperty(AttackAnimationProperty.BASIS_ATTACK_SPEED, 1.6F)
                        // a crescent from each blade, double rings through the Cyclone, a crossing of light to finish
                        .addEvents(at(0.18F, e -> MithrilEffects.arc(e, 60, -60, 2.0, 0.4, 2.0)),
                                at(0.44F, e -> MithrilEffects.arc(e, 70, -70, 0.5, 2.0, 2.0)),
                                at(0.8F, e -> MithrilEffects.ring(e, 2.0, 1.3, 2)),
                                at(0.95F, e -> MithrilEffects.ring(e, 2.0, 1.3, 2)),
                                at(1.1F, e -> MithrilEffects.ring(e, 2.0, 1.3, 2)),
                                at(1.4F, MithrilEffects::cross)));
    }

    /** An effect fired on the server at a moment in an animation. */
    private static AnimationEvent<?, ?> at(float time, java.util.function.Consumer<net.minecraft.world.entity.LivingEntity> effect) {
        return InTimeEvent.create(time, (AnimationEvent.E0) (patch, animation, params) -> effect.accept(patch.getOriginal()),
                AnimationEvent.Side.SERVER);
    }

    private static void skills(SkillBuildEvent event) {
        SkillBuildEvent.ModRegistryWorker worker = event.createRegistryWorker(HearthHollow.MOD_ID);
        WeaponInnateSkill skill = worker.build("mithril_tempest", SimpleWeaponInnateSkill::new,
                SimpleWeaponInnateSkill.createSimpleWeaponInnateBuilder().setAnimations(TEMPEST));
        // the two cuts hit a little harder than a swing; the leaping cleave hits twice as hard and knocks down
        skill.newProperty()
                .addProperty(AttackPhaseProperty.DAMAGE_MODIFIER, ValueModifier.multiplier(1.2F))
                .addProperty(AttackPhaseProperty.MAX_STRIKES_MODIFIER, ValueModifier.adder(2.0F))
                .newProperty()
                .addProperty(AttackPhaseProperty.DAMAGE_MODIFIER, ValueModifier.multiplier(1.2F))
                .addProperty(AttackPhaseProperty.MAX_STRIKES_MODIFIER, ValueModifier.adder(2.0F))
                .newProperty()
                .addProperty(AttackPhaseProperty.DAMAGE_MODIFIER, ValueModifier.multiplier(2.0F))
                .addProperty(AttackPhaseProperty.MAX_STRIKES_MODIFIER, ValueModifier.adder(3.0F))
                .addProperty(AttackPhaseProperty.ARMOR_NEGATION_MODIFIER, ValueModifier.adder(20.0F))
                .addProperty(AttackPhaseProperty.STUN_TYPE, StunType.KNOCKDOWN);
        TEMPEST_SKILL = skill;

        // with two swords: a cut from each, the Cyclone's two turns (striking all round), and Crossed Moons to finish
        WeaponInnateSkill dance = worker.build("mithril_moonlit_dance", SimpleWeaponInnateSkill::new,
                SimpleWeaponInnateSkill.createSimpleWeaponInnateBuilder().setAnimations(MOONLIT_DANCE));
        dance.newProperty()
                .addProperty(AttackPhaseProperty.DAMAGE_MODIFIER, ValueModifier.multiplier(1.2F))
                .newProperty()
                .addProperty(AttackPhaseProperty.DAMAGE_MODIFIER, ValueModifier.multiplier(1.2F))
                .newProperty()
                .addProperty(AttackPhaseProperty.DAMAGE_MODIFIER, ValueModifier.multiplier(1.1F))
                .addProperty(AttackPhaseProperty.MAX_STRIKES_MODIFIER, ValueModifier.adder(4.0F))
                .newProperty()
                .addProperty(AttackPhaseProperty.DAMAGE_MODIFIER, ValueModifier.multiplier(1.8F))
                .addProperty(AttackPhaseProperty.MAX_STRIKES_MODIFIER, ValueModifier.adder(2.0F))
                .addProperty(AttackPhaseProperty.STUN_TYPE, StunType.LONG);
        MOONLIT_DANCE_SKILL = dance;
    }

    private static void presets(WeaponCapabilityPresetRegistryEvent event) {
        event.getTypeEntry().put(new ResourceLocation(HearthHollow.MOD_ID, "mithril_sword"), item -> WeaponCapability.builder()
                .category(WeaponCategories.SWORD)
                .styleProvider(patch -> patch.getHoldingItemCapability(InteractionHand.OFF_HAND).getWeaponCategory() == WeaponCategories.SWORD
                        ? Styles.TWO_HAND : Styles.ONE_HAND)
                .collider(ColliderPreset.SWORD)
                .hitSound(EpicFightSounds.BLADE_HIT.get())
                .newStyleCombo(Styles.ONE_HAND, AUTO1, AUTO2, AUTO3, AUTO4, DASH, AIR)
                .newStyleCombo(Styles.TWO_HAND, DUAL_AUTO1, DUAL_AUTO2, DUAL_AUTO3, DUAL_AUTO4, DUAL_DASH, DUAL_AIR)
                .newStyleCombo(Styles.MOUNT, Animations.SWORD_MOUNT_ATTACK)
                .innateSkill(Styles.ONE_HAND, stack -> TEMPEST_SKILL)
                .innateSkill(Styles.TWO_HAND, stack -> MOONLIT_DANCE_SKILL)
                .livingMotionModifier(Styles.ONE_HAND, LivingMotions.IDLE, IDLE)
                .livingMotionModifier(Styles.ONE_HAND, LivingMotions.KNEEL, IDLE)
                .livingMotionModifier(Styles.ONE_HAND, LivingMotions.WALK, WALK)
                .livingMotionModifier(Styles.ONE_HAND, LivingMotions.CHASE, WALK)
                .livingMotionModifier(Styles.ONE_HAND, LivingMotions.RUN, RUN)
                .livingMotionModifier(Styles.ONE_HAND, LivingMotions.BLOCK, GUARD)
                .livingMotionModifier(Styles.TWO_HAND, LivingMotions.BLOCK, Animations.SWORD_DUAL_GUARD)
                .livingMotionModifier(Styles.TWO_HAND, LivingMotions.IDLE, Animations.BIPED_HOLD_DUAL_WEAPON)
                .livingMotionModifier(Styles.TWO_HAND, LivingMotions.WALK, Animations.BIPED_HOLD_DUAL_WEAPON)
                .livingMotionModifier(Styles.TWO_HAND, LivingMotions.RUN, Animations.BIPED_RUN_DUAL)
                .weaponCombinationPredicator(patch -> EpicFightCapabilities.getItemStackCapability(patch.getOriginal().getOffhandItem())
                        .getWeaponCategory() == WeaponCategories.SWORD));
    }
}
