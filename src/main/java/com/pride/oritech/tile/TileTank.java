package com.pride.oritech.tile;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;

/** Oritech SmallTankEntity: 256 buckets (portableTankCapacityBuckets), drains into a tank below, comparator = fill level. */
public class TileTank extends TileEntity implements ITickable {
    public static final int CAPACITY = 256_000;
    private int lastSync = -1, lastComparator = -1;

    public final FluidTank tank = new FluidTank(CAPACITY) {
        @Override protected void onContentsChanged() { markDirty(); }
    };

    @Override
    public void update() {
        if (world.isRemote) return;
        if (tank.getFluidAmount() > 0) {
            TileEntity below = world.getTileEntity(pos.down());
            if (below instanceof TileTank) {
                FluidStack moved = tank.drain(((TileTank) below).tank.fill(tank.drain(CAPACITY, false), true), true);
                if (moved != null) below.markDirty();
            }
        }
        int c = comparator();
        if (c != lastComparator) { lastComparator = c; world.updateComparatorOutputLevel(pos, getBlockType()); }
        // client sees the level change in ~1% steps (or fluid type change)
        int key = tank.getFluid() == null ? -1 : tank.getFluid().getFluid().getName().hashCode() * 31 + tank.getFluidAmount() * 100 / CAPACITY;
        if (key != lastSync && world.getTotalWorldTime() % 10 == 0) {
            lastSync = key;
            IBlockState s = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, s, s, 2);
        }
    }

    public int comparator() {
        return tank.getFluidAmount() <= 0 ? 0 : (int) (1 + tank.getFluidAmount() / (float) CAPACITY * 14);
    }

    @Override public boolean hasCapability(Capability<?> cap, EnumFacing f) {
        return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, f);
    }

    @Override public <T> T getCapability(Capability<T> cap, EnumFacing f) {
        return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(tank) : super.getCapability(cap, f);
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); tank.writeToNBT(t); return t; }
    @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); tank.setFluid(null); tank.readFromNBT(t); }
    @Override public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }
    @Override public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }
    @Override public void onDataPacket(NetworkManager n, SPacketUpdateTileEntity p) { readFromNBT(p.getNbtCompound()); }
    @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
}
