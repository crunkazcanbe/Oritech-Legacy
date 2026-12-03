package com.pride.oritech.tile;

import com.pride.oritech.block.BlockCore;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;

/** Used machine core: forwards item/energy/fluid access to its controller (Oritech MachineCoreEntity). */
public class TileCore extends TileEntity {
    public BlockPos controller;

    public TileMachine ctrl() {
        if (controller == null || world == null) return null;
        TileEntity t = world.getTileEntity(controller);
        return t instanceof TileMachine ? (TileMachine) t : null;
    }

    @Override public boolean hasCapability(Capability<?> cap, EnumFacing f) {
        TileMachine m = ctrl();
        return m != null && m.assembled ? m.hasCapability(cap, f) : super.hasCapability(cap, f);
    }

    @Override public <T> T getCapability(Capability<T> cap, EnumFacing f) {
        TileMachine m = ctrl();
        return m != null && m.assembled ? m.getCapability(cap, f) : super.getCapability(cap, f);
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound t) {
        super.writeToNBT(t);
        if (controller != null) t.setLong("ctrl", controller.toLong());
        return t;
    }

    @Override public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t);
        controller = t.hasKey("ctrl") ? BlockPos.fromLong(t.getLong("ctrl")) : null;
    }

    @Override public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }
    @Override public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }
    @Override public void onDataPacket(NetworkManager n, SPacketUpdateTileEntity p) { readFromNBT(p.getNbtCompound()); }
    @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
}
