package com.pride.oritech.armor;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

/** RF stored in an armor stack's NBT ("energy"), sizes from Oritech OritechStartupConfig. */
public final class Energy {
    private Energy() {}

    public static int capacity(ItemStack s) {
        if (s.getItem() instanceof ItemJetpack) return ((ItemJetpack) s.getItem()).capacity;
        if (s.getItem() instanceof ItemExoArmor && ((ItemExoArmor) s.getItem()).backStorage()) return 5_000_000;
        return 0;
    }

    static int maxIn(ItemStack s) { return s.getItem() instanceof ItemJetpack ? ((ItemJetpack) s.getItem()).charge : 10_000; }
    static int maxOut(ItemStack s) { return 10_000; }

    public static int get(ItemStack s) { return s.hasTagCompound() ? s.getTagCompound().getInteger("energy") : 0; }

    public static void set(ItemStack s, int e) {
        if (!s.hasTagCompound()) s.setTagCompound(new NBTTagCompound());
        s.getTagCompound().setInteger("energy", Math.max(0, Math.min(capacity(s), e)));
    }

    static class Provider implements ICapabilityProvider {
        final IEnergyStorage e;
        Provider(ItemStack s) {
            e = new IEnergyStorage() {
                public int receiveEnergy(int max, boolean sim) {
                    int n = Math.min(capacity(s) - get(s), Math.min(maxIn(s), max));
                    if (!sim && n > 0) set(s, get(s) + n);
                    return n;
                }
                public int extractEnergy(int max, boolean sim) { return 0; }
                public int getEnergyStored() { return get(s); }
                public int getMaxEnergyStored() { return capacity(s); }
                public boolean canExtract() { return false; }
                public boolean canReceive() { return true; }
            };
        }
        @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == CapabilityEnergy.ENERGY; }
        @Override public <T> T getCapability(Capability<T> c, EnumFacing f) { return c == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(e) : null; }
    }
}
