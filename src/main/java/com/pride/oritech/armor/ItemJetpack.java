package com.pride.oritech.armor;

import com.pride.oritech.OriFluids;
import com.pride.oritech.Oritech;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/**
 * Oritech JetpackItem / JetpackExoArmorItem: hold jump in the air to fly. Uses turbofuel first (x2.5 power), else RF.
 * Flight runs on the client (like Oritech) and reports the new energy/fuel to the server.
 */
public class ItemJetpack extends ItemExoArmor {
    public final int capacity, charge, rfUse, fuelCap, fuelUse;
    public final float speed;
    public final boolean exo;
    /** Oritech JetpackElytraItem / JetpackExoElytraItem: glides like an elytra (mixins), thrust only while gliding */
    public final boolean elytra;

    public ItemJetpack(boolean exo) { this(exo, false); }

    public ItemJetpack(boolean exo, boolean elytra) {
        super(exo ? ArmorMaterial.IRON : ArmorMaterial.LEATHER, EntityEquipmentSlot.CHEST);
        this.exo = exo;
        this.elytra = elytra;
        // OritechStartupConfig basicJetpack / exoJetpack / elytraJetpack / exoElytraJetpack
        capacity = exo ? 5_000_000 : 100_000;
        fuelCap = exo ? 32_000 : 4_000;
        rfUse = exo ? 256 : 128;
        fuelUse = exo ? 15 : 10;
        charge = exo ? 10_000 : 1024;
        speed = elytra ? (exo ? 1.4f : 0.6f) : exo ? 1.5f : 0.4f;
    }

    /** mixin hook: vanilla compares getItem() with Items.ELYTRA; elytra jetpacks answer ELYTRA */
    public static net.minecraft.item.Item asElytra(ItemStack s) {
        net.minecraft.item.Item i = s.getItem();
        return i instanceof ItemJetpack && ((ItemJetpack) i).elytra ? net.minecraft.init.Items.ELYTRA : i;
    }

    /** mixin hook: ItemElytra.isUsable (durability) - elytra jetpacks are unbreakable */
    public static boolean elytraUsable(ItemStack s) {
        return s.getItem() instanceof ItemJetpack ? ((ItemJetpack) s.getItem()).elytra : net.minecraft.item.ItemElytra.isUsable(s);
    }

    @Override public boolean backStorage() { return exo; }

    public static int fuel(ItemStack s) { return s.hasTagCompound() ? s.getTagCompound().getInteger("fuel") : 0; }

    public static void setFuel(ItemStack s, int f) {
        if (!s.hasTagCompound()) s.setTagCompound(new NBTTagCompound());
        s.getTagCompound().setInteger("fuel", Math.max(0, f));
    }

    static Fluid turbofuel() { return OriFluids.get("turbofuel"); }

    @Override
    public void onArmorTick(World w, EntityPlayer p, ItemStack s) {
        super.onArmorTick(w, p, s);
        if (w.isRemote) Oritech.PROXY.jetpackTick(p, s, this);
    }

    @Override
    public double getDurabilityForDisplay(ItemStack s) {
        if (fuel(s) > fuelUse) return 1 - fuel(s) / (double) fuelCap;
        return super.getDurabilityForDisplay(s);
    }

    @Override public int getRGBDurabilityForDisplay(ItemStack s) { return fuel(s) > fuelUse ? 0xbafc03 : 0xff7007; }
    @Override public boolean showDurabilityBar(ItemStack s) { return true; }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack s, World w, List<String> tip, ITooltipFlag f) {
        tip.add(TextFormatting.GRAY + "" + TextFormatting.ITALIC + I18n.format("tooltip.oritech.jetpack_usage"));
        tip.add(TextFormatting.GRAY + "" + TextFormatting.ITALIC + I18n.format("tooltip.oritech.jetpack_usage2"));
        if (exo) tip.add(TextFormatting.GRAY + I18n.format("tooltip.oritech.exo_jetpack"));
        tip.add(TextFormatting.GOLD + I18n.format("tooltip.oritech.energy_indicator", Energy.get(s), capacity));
        tip.add(String.format("%d/%d mB Turbofuel", fuel(s), fuelCap));
    }

    @Override
    public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound nbt) {
        Energy.Provider energy = new Energy.Provider(s);
        IFluidHandlerItem fluid = new IFluidHandlerItem() {
            @Override public ItemStack getContainer() { return s; }
            @Override public IFluidTankProperties[] getTankProperties() {
                return new IFluidTankProperties[]{new FluidTankProperties(fuel(s) > 0 ? new FluidStack(turbofuel(), fuel(s)) : null, fuelCap, true, false)};
            }
            @Override public int fill(FluidStack r, boolean doFill) {
                if (r == null || r.getFluid() != turbofuel()) return 0; // Oritech TURBOFUEL tag
                int n = Math.min(r.amount, fuelCap - fuel(s));
                if (doFill && n > 0) setFuel(s, fuel(s) + n);
                return n;
            }
            @Override public FluidStack drain(FluidStack r, boolean d) { return null; }
            @Override public FluidStack drain(int m, boolean d) { return null; }
        };
        return new ICapabilityProvider() {
            @Override public boolean hasCapability(Capability<?> c, EnumFacing f) {
                return c == CapabilityEnergy.ENERGY || c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
            }
            @Override public <T> T getCapability(Capability<T> c, EnumFacing f) {
                if (c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY) return CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY.cast(fluid);
                return energy.getCapability(c, f);
            }
        };
    }
}
