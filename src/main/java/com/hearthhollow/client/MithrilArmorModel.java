package com.hearthhollow.client;

import com.hearthhollow.HearthHollow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/**
 * The mithril armour in 3D: vanilla's armour boxes, fitted closer than vanilla's (so its textures keep vanilla's 64 x 32
 * layout in the left half of a 128 x 64 sheet), with fine elven trim added on - a crested helm with a nasal and small
 * swept-back wings, a ridge down the breastplate and a thin plated skirt, small pauldrons and narrow bracers, knee
 * guards on the leggings and cuffed boots. The added
 * plates take their texture from the sheet's right half (plain polished plate).
 */
public class MithrilArmorModel extends HumanoidModel<LivingEntity> {
    public static final ModelLayerLocation OUTER = new ModelLayerLocation(new ResourceLocation(HearthHollow.MOD_ID, "mithril_armor"), "outer");
    public static final ModelLayerLocation INNER = new ModelLayerLocation(new ResourceLocation(HearthHollow.MOD_ID, "mithril_armor"), "inner");

    private static MithrilArmorModel outer, inner;

    public MithrilArmorModel(net.minecraft.client.model.geom.ModelPart root) {
        super(root);
    }

    /** The leggings use the inner (closer-fitting) model, everything else the outer one; baked on first use. */
    public static MithrilArmorModel get(EquipmentSlot slot) {
        if (outer == null) {
            outer = new MithrilArmorModel(Minecraft.getInstance().getEntityModels().bakeLayer(OUTER));
            inner = new MithrilArmorModel(Minecraft.getInstance().getEntityModels().bakeLayer(INNER));
        }
        return slot == EquipmentSlot.LEGS ? inner : outer;
    }

    /** Called when resources reload, so a changed layer gets baked again. */
    public static void reset() {
        outer = inner = null;
    }

    private static CubeListBuilder plate(int u, int v) {
        return CubeListBuilder.create().texOffs(64 + u, v);
    }

    public static LayerDefinition createOuter() {
        // half vanilla's inflation: the armour fits close, like fine elven plate rather than a knight's steel shell
        CubeDeformation d = new CubeDeformation(0.5F);
        MeshDefinition mesh = HumanoidModel.createMesh(d, 0.0F);
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.getChild("head");
        // helm (outer faces at +-4.5, top at -8.5): a slim crest, a nasal, small wings swept back from the temples
        head.addOrReplaceChild("crest", plate(0, 0).addBox(-0.5F, -9.5F, -4.5F, 1, 1, 9), PartPose.ZERO);
        head.addOrReplaceChild("nasal", plate(26, 0).addBox(-0.5F, -5.5F, -4.75F, 1, 3, 0.25F), PartPose.ZERO);
        head.addOrReplaceChild("wing_r", plate(36, 0).addBox(-0.25F, -2.0F, 0.0F, 0.5F, 2, 4),
                PartPose.offsetAndRotation(-4.5F, -6.0F, -1.0F, 0.35F, -0.25F, 0.0F));
        head.addOrReplaceChild("wing_l", plate(36, 0).mirror().addBox(-0.25F, -2.0F, 0.0F, 0.5F, 2, 4),
                PartPose.offsetAndRotation(4.5F, -6.0F, -1.0F, 0.35F, 0.25F, 0.0F));
        // breastplate (faces at z -2.5 / 2.5): a thin ridge down the middle, a thin skirt of plate front and back
        PartDefinition body = root.getChild("body");
        body.addOrReplaceChild("ridge", plate(0, 20).addBox(-0.5F, 1.0F, -2.75F, 1, 5, 0.25F), PartPose.ZERO);
        body.addOrReplaceChild("skirt_front", plate(20, 20).addBox(-4.5F, 10.0F, -2.75F, 9, 3, 0.25F), PartPose.ZERO);
        body.addOrReplaceChild("skirt_back", plate(20, 26).addBox(-4.5F, 10.0F, 2.5F, 9, 3, 0.25F), PartPose.ZERO);
        // shoulders: small pauldrons just proud of the arm; forearms: narrow bracers
        for (String side : new String[]{"right_arm", "left_arm"}) {
            boolean right = side.startsWith("right");
            PartDefinition arm = root.getChild(side);
            CubeListBuilder upper = plate(0, 40);
            if (!right) upper.mirror();
            arm.addOrReplaceChild("pauldron", upper.addBox(right ? -3.75F : -1.25F, -2.75F, -2.75F, 5, 2, 5.5F), PartPose.ZERO);
            arm.addOrReplaceChild("bracer", plate(28, 40).addBox(right ? -3.75F : -1.75F, 6.0F, -2.75F, 5.5F, 1.5F, 5.5F), PartPose.ZERO);
        }
        // boots: a narrow cuff
        for (String side : new String[]{"right_leg", "left_leg"}) {
            root.getChild(side).addOrReplaceChild("cuff", plate(30, 52).addBox(-2.75F, 8.0F, -2.75F, 5.5F, 1, 5.5F), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, 128, 64);
    }

    public static LayerDefinition createInner() {
        MeshDefinition mesh = HumanoidModel.createMesh(new CubeDeformation(0.25F), 0.0F);
        PartDefinition root = mesh.getRoot();
        // leggings (faces at +-2.25): a small buckle, thin knee guards
        root.getChild("body").addOrReplaceChild("buckle", plate(0, 0).addBox(-1.0F, 9.75F, -2.5F, 2, 1.5F, 0.25F), PartPose.ZERO);
        for (String side : new String[]{"right_leg", "left_leg"}) {
            root.getChild(side).addOrReplaceChild("knee", plate(10, 0).addBox(-1.75F, 4.0F, -2.5F, 3.5F, 2, 0.25F), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, 128, 64);
    }
}
