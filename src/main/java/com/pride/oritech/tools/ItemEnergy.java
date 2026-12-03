package com.pride.oritech.tools;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

/** Oritech OritechEnergyItem: RF in the stack NBT ("energy"), FE capability for chargers. */
public final class ItemEnergy {
    private ItemEnergy() {}

    public static int get(ItemStack s) { return s.hasTagCompound() ? s.getTagCompound().getInteger("energy") : 0; }

    public static void set(ItemStack s, int e, int cap) {
        if (!s.hasTagCompound()) s.setTagCompound(new NBTTagCompound());
        s.getTagCompound().setInteger("energy", Math.max(0, Math.min(cap, e)));
    }

    /** Oritech tryUseEnergy: creative players use none */
    public static boolean use(ItemStack s, int amount, int cap, net.minecraft.entity.player.EntityPlayer p) {
        if (p != null && p.capabilities.isCreativeMode) return true;
        if (get(s) < amount) return false;
        set(s, get(s) - amount, cap);
        return true;
    }

    public static ICapabilityProvider provider(ItemStack s, int cap, int maxIn) {
        IEnergyStorage e = new IEnergyStorage() {
            public int receiveEnergy(int max, boolean sim) {
                int n = Math.min(cap - get(s), Math.min(maxIn, max));
                if (!sim && n > 0) set(s, get(s) + n, cap);
                return Math.max(0, n);
            }
            public int extractEnergy(int max, boolean sim) { return 0; }
            public int getEnergyStored() { return get(s); }
            public int getMaxEnergyStored() { return cap; }
            public boolean canExtract() { return false; }
            public boolean canReceive() { return true; }
        };
        return new ICapabilityProvider() {
            @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == CapabilityEnergy.ENERGY; }
            @Override public <T> T getCapability(Capability<T> c, EnumFacing f) { return c == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(e) : null; }
        };
    }

    public static String text(ItemStack s, int cap) { return String.format("%,d / %,d RF", get(s), cap); }
}
