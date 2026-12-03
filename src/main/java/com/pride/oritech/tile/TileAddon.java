package com.pride.oritech.tile;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;

/** Oritech AddonBlockEntity: remembers its machine. Steam boiler / fluid addons pass pipes through to the machine. */
public class TileAddon extends TileEntity {
    public BlockPos controller;
    /** machine combi addon: the stats the shrinker packed into it */
    public NBTTagCompound combi;

    public TileMachine machine() {
        if (controller == null || world == null) return null;
        TileEntity t = world.getTileEntity(controller);
        return t instanceof TileMachine ? (TileMachine) t : null;
    }

    private boolean passFluids() {
        String n = getBlockType().getRegistryName().getResourcePath();
        return n.equals("steam_boiler_addon") || n.equals("machine_fluid_addon");
    }

    @Override public boolean hasCapability(Capability<?> cap, EnumFacing f) {
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && passFluids()) {
            TileMachine m = machine();
            return m != null && m.hasFluids();
        }
        return super.hasCapability(cap, f);
    }

    @Override public <T> T getCapability(Capability<T> cap, EnumFacing f) {
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && passFluids()) {
            TileMachine m = machine();
            return m != null ? m.getCapability(cap, f) : null;
        }
        return super.getCapability(cap, f);
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound t) {
        super.writeToNBT(t);
        if (controller != null) t.setLong("ctrl", controller.toLong());
        if (combi != null) t.setTag("combi", combi);
        return t;
    }

    @Override public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t);
        controller = t.hasKey("ctrl") ? BlockPos.fromLong(t.getLong("ctrl")) : null;
        combi = t.hasKey("combi") ? t.getCompoundTag("combi") : null;
    }

    @Override public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }
    @Override public net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() {
        return new net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }
    @Override public void onDataPacket(net.minecraft.network.NetworkManager n, net.minecraft.network.play.server.SPacketUpdateTileEntity p) {
        readFromNBT(p.getNbtCompound());
        world.markBlockRangeForRenderUpdate(pos, pos);
    }

    @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
}
