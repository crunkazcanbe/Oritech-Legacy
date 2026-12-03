package com.pride.oritech.armor;

import com.google.common.collect.Multimap;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.PlayState;
import software.bernie.geckolib3.core.controller.AnimationController;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;
import software.bernie.geckolib3.item.GeoArmorItem;

import java.util.List;
import java.util.UUID;

/**
 * Oritech ExoArmorItem (iron armor stats, unbreakable): helmet = night vision, chestplate = 5M RF back storage that charges
 * the energy items in your inventory, leggings = +20% speed, boots = no fall damage (OriEvents).
 */
public class ItemExoArmor extends GeoArmorItem implements IAnimatable {
    static final UUID SPEED = UUID.fromString("4f3c7e0e-6a5e-4c0c-9a51-2b0d8f6e0b11");
    private final AnimationFactory factory = new AnimationFactory(this);

    public ItemExoArmor(EntityEquipmentSlot slot) { this(ArmorMaterial.IRON, slot); }

    protected ItemExoArmor(ArmorMaterial mat, EntityEquipmentSlot slot) {
        super(mat, 0, slot);
        setMaxDamage(0);
        setMaxStackSize(1);
    }

    public boolean backStorage() { return armorType == EntityEquipmentSlot.CHEST && getArmorMaterial() == ArmorMaterial.IRON; }

    @Override
    public void onArmorTick(World w, EntityPlayer p, ItemStack s) {
        if (w.isRemote) return;
        PotionEffect nv = p.getActivePotionEffect(MobEffects.NIGHT_VISION);
        if (armorType == EntityEquipmentSlot.HEAD && (nv == null || nv.getDuration() < 220)) // at once when put on, then topped up
            p.addPotionEffect(new PotionEffect(MobEffects.NIGHT_VISION, 400, 0, false, false));
        if (backStorage() && w.getTotalWorldTime() % 10 == 0) distributePower(p, s);
    }

    @Override
    public void onUpdate(ItemStack s, World w, net.minecraft.entity.Entity e, int slot, boolean selected) {
        // ItemArmor.onArmorTick only runs for worn armor; nothing else to do here
    }

    /** Oritech BackstorageExoArmorItem.distributePower: 10,000 RF per 10 ticks into the inventory's energy items */
    static void distributePower(EntityPlayer p, ItemStack pack) {
        if (Energy.get(pack) < 10) return;
        for (int i = 0; i < p.inventory.getSizeInventory(); i++) {
            ItemStack s = p.inventory.getStackInSlot(i);
            if (s.isEmpty() || s == pack || !s.hasCapability(CapabilityEnergy.ENERGY, null)) continue;
            IEnergyStorage st = s.getCapability(CapabilityEnergy.ENERGY, null);
            if (st == null || !st.canReceive()) continue;
            int moved = st.receiveEnergy(Math.min(Energy.get(pack), Energy.maxOut(pack)), false);
            Energy.set(pack, Energy.get(pack) - moved);
        }
    }

    @Override
    public Multimap<String, AttributeModifier> getAttributeModifiers(EntityEquipmentSlot slot, ItemStack s) {
        Multimap<String, AttributeModifier> m = super.getAttributeModifiers(slot, s);
        if (slot == armorType && armorType == EntityEquipmentSlot.LEGS)
            m.put(SharedMonsterAttributes.MOVEMENT_SPEED.getName(), new AttributeModifier(SPEED, "Exo speed", 0.2, 1));
        return m;
    }

    @Override public boolean isDamageable() { return false; }
    @Override public boolean showDurabilityBar(ItemStack s) { return Energy.capacity(s) > 0; }
    @Override public double getDurabilityForDisplay(ItemStack s) { return 1 - Energy.get(s) / (double) Math.max(1, Energy.capacity(s)); }
    @Override public int getRGBDurabilityForDisplay(ItemStack s) { return 0xff7007; }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack s, World w, List<String> tip, ITooltipFlag f) {
        tip.add(TextFormatting.GRAY + I18n.format("tooltip.oritech." + getRegistryName().getResourcePath()));
        if (Energy.capacity(s) > 0) tip.add(TextFormatting.GOLD + I18n.format("tooltip.oritech.energy_indicator", Energy.get(s), Energy.capacity(s)));
    }

    @Override
    public net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(ItemStack s, net.minecraft.nbt.NBTTagCompound nbt) {
        return Energy.capacity(s) > 0 ? new Energy.Provider(s) : null;
    }

    @Override public void registerControllers(AnimationData data) { data.addAnimationController(new AnimationController<>(this, "c", 20, e -> PlayState.STOP)); }
    @Override public AnimationFactory getFactory() { return factory; }
}
