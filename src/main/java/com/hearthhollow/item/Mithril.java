package com.hearthhollow.item;

import com.hearthhollow.HearthHollow;
import com.hearthhollow.registry.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.ForgeTier;
import net.minecraftforge.common.TierSortingRegistry;

import java.util.List;

/**
 * Mithril, the elven metal: as hard as diamond and a little better, far lighter and tougher - the sword hits for 9, it digs faster than
 * netherite, takes enchantments like gold, and the armour turns blows nearly as well as netherite's.
 */
public final class Mithril {
    private Mithril() {}

    /** Loads the class during mod construction, so the tier joins Forge's tier order before items are made. */
    public static void init() {}

    public static final Tier TIER = TierSortingRegistry.registerTier(
            new ForgeTier(4, 2400, 10.0F, 4.0F, 22, BlockTags.NEEDS_DIAMOND_TOOL, () -> Ingredient.of(ModItems.MITHRIL_INGOT.get())),
            new ResourceLocation(HearthHollow.MOD_ID, "mithril"), List.of(Tiers.DIAMOND), List.of(Tiers.NETHERITE));

    public static final ArmorMaterial ARMOR = new ArmorMaterial() {
        private static final int[] DURABILITY = {13, 15, 16, 11};

        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return DURABILITY[type.getSlot().getIndex()] * 35;
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return switch (type) {
                case HELMET -> 3;
                case CHESTPLATE -> 8;
                case LEGGINGS -> 6;
                case BOOTS -> 3;
            };
        }

        @Override
        public int getEnchantmentValue() {
            return 22;
        }

        @Override
        public SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_CHAIN;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(ModItems.MITHRIL_INGOT.get());
        }

        /** Also the texture name: textures/models/armor/mithril_layer_1.png and _layer_2.png. */
        @Override
        public String getName() {
            return HearthHollow.MOD_ID + ":mithril";
        }

        @Override
        public float getToughness() {
            return 2.5F;
        }

        @Override
        public float getKnockbackResistance() {
            return 0.05F;
        }
    };
}
