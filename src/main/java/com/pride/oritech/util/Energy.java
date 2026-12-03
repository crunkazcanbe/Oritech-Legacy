package com.pride.oritech.util;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;

/** Forge Energy buffer with direct access, plus a push helper. */
public class Energy extends EnergyStorage {
    private final Runnable dirty;

    public Energy(int cap, int in, int out, Runnable dirty) {
        super(cap, in, out);
        this.dirty = dirty;
    }

    public void set(int e) { energy = Math.max(0, Math.min(capacity, e)); }
    public void add(int e) { set(energy + e); dirty.run(); }
    public int space() { return capacity - energy; }
    public int getMaxExtract() { return maxExtract; }
    public int getMaxReceive() { return maxReceive; }

    /** addons change capacity and rates (Oritech updateEnergyContainer) */
    public void setLimits(int cap, int in, int out) {
        capacity = cap; maxReceive = in; maxExtract = out;
        energy = Math.min(energy, capacity);
    }

    @Override public int receiveEnergy(int max, boolean sim) {
        int r = super.receiveEnergy(max, sim);
        if (r > 0 && !sim) dirty.run();
        return r;
    }

    @Override public int extractEnergy(int max, boolean sim) {
        int r = super.extractEnergy(max, sim);
        if (r > 0 && !sim) dirty.run();
        return r;
    }

    /** Push up to maxExtract into the block on side `side` of `pos`. Returns amount moved. */
    public int pushTo(World w, BlockPos pos, EnumFacing side, int limit) {
        if (energy <= 0) return 0;
        TileEntity te = w.getTileEntity(pos.offset(side));
        if (te == null || !te.hasCapability(CapabilityEnergy.ENERGY, side.getOpposite())) return 0;
        IEnergyStorage t = te.getCapability(CapabilityEnergy.ENERGY, side.getOpposite());
        if (t == null || !t.canReceive()) return 0;
        int moved = t.receiveEnergy(Math.min(energy, limit), false);
        if (moved > 0) { energy -= moved; dirty.run(); }
        return moved;
    }
}
