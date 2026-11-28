package com.hearthhollow.item;

import com.hearthhollow.client.MithrilArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

/** Mithril armour, worn as a 3D model (MithrilArmorModel) instead of the flat vanilla armour boxes. */
public class MithrilArmorItem extends ArmorItem {
    public MithrilArmorItem(Type type, Properties props) {
        super(Mithril.ARMOR, type, props);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                return MithrilArmorModel.get(slot);
            }
        });
    }
}
