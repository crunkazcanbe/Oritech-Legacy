package com.pride.oritech.tile;

import com.pride.oritech.block.BlockStorage;
import com.pride.oritech.util.Energy;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

/** Small energy storage (Oritech smallEnergyStorage: 1,000,000 RF, 5,000 RF/t in and out). */
public class TileStorage extends TileEntity implements ITickable {
    public static final int CAPACITY = 1_000_000, RATE = 5_000;
    public final Energy energy = new Energy(CAPACITY, RATE, RATE, this::markDirty);

    private final IEnergyStorage input = new IEnergyStorage() {
        public int receiveEnergy(int m, boolean s) { return energy.receiveEnergy(m, s); }
        public int extractEnergy(int m, boolean s) { return 0; }
        public int getEnergyStored() { return energy.getEnergyStored(); }
        public int getMaxEnergyStored() { return CAPACITY; }
        public boolean canExtract() { return false; }
        public boolean canReceive() { return true; }
    };
    private final IEnergyStorage output = new IEnergyStorage() {
        public int receiveEnergy(int m, boolean s) { return 0; }
        public int extractEnergy(int m, boolean s) { return energy.extractEnergy(m, s); }
        public int getEnergyStored() { return energy.getEnergyStored(); }
        public int getMaxEnergyStored() { return CAPACITY; }
        public boolean canExtract() { return true; }
        public boolean canReceive() { return false; }
    };

    public EnumFacing target() {
        IBlockState s = world.getBlockState(pos);
        return s.getBlock() instanceof BlockStorage ? s.getValue(BlockStorage.TARGET) : EnumFacing.NORTH;
    }

    @Override
    public void update() {
        if (!world.isRemote) energy.pushTo(world, pos, target(), RATE);
    }

    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == CapabilityEnergy.ENERGY || super.hasCapability(c, f); }

    @Override @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> c, EnumFacing f) {
        if (c == CapabilityEnergy.ENERGY) return (T) (f == null ? energy : f == target() ? output : input);
        return super.getCapability(c, f);
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setInteger("energy", energy.getEnergyStored()); return t; }
    @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); energy.set(t.getInteger("energy")); }
    @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
}
