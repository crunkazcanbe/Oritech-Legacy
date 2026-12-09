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
    /** control unit mode / watched slot; inventory proxy slot */
    public int mode = 4, slot;
    public static final String[] MODES = {"output_power", "output_slot", "output_progress", "output_active", "input_control"};

    public TileMachine machine() {
        if (controller == null || world == null) return null;
        TileEntity t = world.getTileEntity(controller);
        return t instanceof TileMachine ? (TileMachine) t : null;
    }

    private boolean passFluids() {
        String n = getBlockType().getRegistryName().getResourcePath();
        return n.equals("steam_boiler_addon") || n.equals("machine_fluid_addon");
    }

    boolean proxy() { return getBlockType().getRegistryName().getResourcePath().equals("machine_inventory_proxy_addon"); }

    /** Oritech InventoryProxyAddonBlockEntity: one slot of the machine, reachable from the addon block */
    final net.minecraftforge.items.IItemHandler proxyItems = new net.minecraftforge.items.IItemHandler() {
        net.minecraftforge.items.IItemHandler h() { TileMachine m = machine(); return m == null ? null : m.items; }
        boolean ok() { return h() != null && slot < h().getSlots(); }
        @Override public int getSlots() { return 1; }
        @Override public net.minecraft.item.ItemStack getStackInSlot(int s) { return ok() ? h().getStackInSlot(slot) : net.minecraft.item.ItemStack.EMPTY; }
        @Override public net.minecraft.item.ItemStack insertItem(int s, net.minecraft.item.ItemStack st, boolean sim) { return ok() ? h().insertItem(slot, st, sim) : st; }
        @Override public net.minecraft.item.ItemStack extractItem(int s, int n, boolean sim) { return ok() ? h().extractItem(slot, n, sim) : net.minecraft.item.ItemStack.EMPTY; }
        @Override public int getSlotLimit(int s) { return 64; }
    };

    @Override public boolean hasCapability(Capability<?> cap, EnumFacing f) {
        if (cap == net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && proxy()) return machine() != null;
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && passFluids()) {
            TileMachine m = machine();
            return m != null && m.hasFluids();
        }
        return super.hasCapability(cap, f);
    }

    @Override @SuppressWarnings("unchecked") public <T> T getCapability(Capability<T> cap, EnumFacing f) {
        if (cap == net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && proxy()) return machine() != null ? (T) proxyItems : null;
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
        t.setInteger("mode", mode);
        t.setInteger("slot", slot);
        return t;
    }

    @Override public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t);
        controller = t.hasKey("ctrl") ? BlockPos.fromLong(t.getLong("ctrl")) : null;
        combi = t.hasKey("combi") ? t.getCompoundTag("combi") : null;
        if (t.hasKey("mode")) mode = t.getInteger("mode");
        slot = t.getInteger("slot");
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

    /** Oritech RedstoneAddonBlockEntity: comparator output of the machine's energy / one slot / progress / active state,
     *  or (input control) a redstone signal pauses the machine. */
    public static class Control extends TileAddon implements net.minecraft.util.ITickable {
        public int output;
        public boolean isPowered;

        public void powered(boolean p) {
            if (p != isPowered) { isPowered = p; markDirty(); world.notifyBlockUpdate(pos, world.getBlockState(pos), world.getBlockState(pos), 3); }
            TileMachine m = machine();
            if (m != null) m.redstoneOff = mode == 4 && p;
        }

        @Override
        public void update() {
            if (world.isRemote || world.getTotalWorldTime() % 4 != 0) return;
            TileMachine m = machine();
            int out = 0;
            if (m != null) switch (mode) {
                case 0: out = m.energy.getMaxEnergyStored() <= 0 ? 0 : (int) (m.energy.getEnergyStored() / (float) m.energy.getMaxEnergyStored() * 15); break;
                case 1: {
                    if (slot < m.inv.size() && !m.inv.get(slot).isEmpty()) {
                        net.minecraft.item.ItemStack st = m.inv.get(slot);
                        out = 1 + (int) (st.getCount() / (float) Math.min(64, st.getMaxStackSize()) * 14);
                    }
                    break;
                }
                case 2: out = m.maxProgress <= 0 ? 0 : (int) (m.progress / (float) m.maxProgress * 15); break;
                case 3: out = m.working ? 15 : 0; break;
                default: m.redstoneOff = isPowered; break;
            }
            out = Math.min(15, out);
            if (out != output) { output = out; markDirty(); world.updateComparatorOutputLevel(pos, getBlockType()); }
        }

        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setBoolean("powered", isPowered); t.setInteger("out", output); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); isPowered = t.getBoolean("powered"); output = t.getInteger("out"); }
    }
}
