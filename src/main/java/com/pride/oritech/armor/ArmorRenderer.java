package com.pride.oritech.armor;

import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Rotations;
import software.bernie.geckolib3.model.AnimatedGeoModel;
import software.bernie.geckolib3.renderers.geo.GeoArmorRenderer;

/** Oritech ExosuitArmorRenderer: geo/entity/armor/<model>.geo.json with the matching armor texture. */
public class ArmorRenderer extends GeoArmorRenderer<ItemExoArmor> {
    public ArmorRenderer(String model, String texture) {
        super(new AnimatedGeoModel<ItemExoArmor>() {
            @Override public ResourceLocation getModelLocation(ItemExoArmor o) { return new ResourceLocation("oritech", "geo/entity/armor/" + model + ".geo.json"); }
            @Override public ResourceLocation getTextureLocation(ItemExoArmor o) { return new ResourceLocation("oritech", "textures/entity/armor/" + texture + ".png"); }
            @Override public ResourceLocation getAnimationFileLocation(ItemExoArmor o) { return new ResourceLocation("oritech", "animations/entity/armor/exo_armor.animation.json"); }
        });
    }

    /**
     * GeckoLib 3 skips the limb rotations for armor stands, so the (shared) armor model kept whatever pose the last player had:
     * exosuit pieces swung off the stand. Use the stand's own pose here (like vanilla ModelArmorStandArmor).
     */
    EntityLivingBase wearer;
    ItemStack worn = ItemStack.EMPTY;
    EntityEquipmentSlot wornSlot;

    @Override
    public void setCurrentItem(EntityLivingBase e, ItemStack s, EntityEquipmentSlot slot) {
        // GeckoLib's fitToBiped skips stands; hand it no entity so it copies the biped pose we set from the stand below
        super.setCurrentItem(e instanceof EntityArmorStand ? null : e, s, slot);
        wearer = e;
        worn = s;
        wornSlot = slot;
    }

    /** same key as GeckoLib's, from our own copy of the wearer (GeckoLib's may be null for stands, see above) */
    @Override
    public Integer getUniqueID(ItemExoArmor a) {
        return java.util.Objects.hash(wornSlot, worn.getItem(), worn.getCount(), worn.hasTagCompound() ? worn.getTagCompound().toString() : 1,
                wearer == null ? "" : wearer.getUniqueID().toString());
    }

    @Override
    public void render(float partialTicks) {
        if (wearer instanceof EntityArmorStand) {
            EntityArmorStand s = (EntityArmorStand) wearer;
            pose(bipedHead, s.getHeadRotation());
            pose(bipedBody, s.getBodyRotation());
            pose(bipedLeftArm, s.getLeftArmRotation());
            pose(bipedRightArm, s.getRightArmRotation());
            pose(bipedLeftLeg, s.getLeftLegRotation());
            pose(bipedRightLeg, s.getRightLegRotation());
        }
        super.render(partialTicks);
    }

    static void pose(ModelRenderer r, Rotations rot) {
        r.rotateAngleX = 0.017453292F * rot.getX();
        r.rotateAngleY = 0.017453292F * rot.getY();
        r.rotateAngleZ = 0.017453292F * rot.getZ();
    }

}
