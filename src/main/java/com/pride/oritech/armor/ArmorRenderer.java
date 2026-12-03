package com.pride.oritech.armor;

import net.minecraft.util.ResourceLocation;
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
}
