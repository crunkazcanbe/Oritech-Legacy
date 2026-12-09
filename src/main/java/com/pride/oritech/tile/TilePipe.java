package com.pride.oritech.tile;

import com.pride.oritech.block.BlockPipe;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.*;

/**
 * Pipe network node. Extracting faces pull from the neighbour and deliver to every other machine connection in the
 * network (BFS over same-kind pipes, cached until any pipe or neighbour changes). Rates are Oritech's config defaults:
 * items 8 per 5 ticks, fluids 500 mB per 3 ticks, energy 10,000 RF/t. Energy pipes also accept pushed energy.
 */
public class TilePipe extends TileEntity implements ITickable {
    public static int VERSION;
    public static final int ITEMS = 8, ITEM_PERIOD = 5, FLUID = 500, FLUID_PERIOD = 3, RF = 10_000;

    private int extractMask;
    private int cacheVersion = -1;
    private List<Target> cache = Collections.emptyList();
    private int rr;

    static class Target {
        final BlockPos pos; final EnumFacing face;
        Target(BlockPos p, EnumFacing f) { pos = p; face = f; }
    }

    public static boolean has(TileEntity t, BlockPipe.Kind k, EnumFacing f) {
        if (t instanceof TilePipe) return false;
        return t.hasCapability(cap(k), f);
    }

    static Capability<?> cap(BlockPipe.Kind k) {
        return k == BlockPipe.Kind.ITEM ? CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
                : k == BlockPipe.Kind.FLUID ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY : CapabilityEnergy.ENERGY;
    }

    /** Oritech superConductorTransferRate 4,194,304 RF/t, energy pipes 10,000 */
    int rf() { return world.getBlockState(pos).getBlock().getRegistryName().getResourcePath().startsWith("superconductor") ? 4_194_304 : RF; }

    public BlockPipe.Kind kind() {
        Block b = world.getBlockState(pos).getBlock();
        return b instanceof BlockPipe ? ((BlockPipe) b).kind : BlockPipe.Kind.ITEM;
    }

    public boolean extracting(EnumFacing f) { return (extractMask & (1 << f.getIndex())) != 0; }

    public void toggle(EnumFacing f) {
        extractMask ^= 1 << f.getIndex();
        VERSION++;
        markDirty();
    }

    /** All non-extracting machine connections of this pipe network (excluding `except`). */
    private List<Target> sinks() {
        if (cacheVersion == VERSION) return cache;
        Block me = world.getBlockState(pos).getBlock();
        if (!(me instanceof BlockPipe)) return Collections.emptyList();
        BlockPipe bp = (BlockPipe) me;
        List<Target> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> q = new ArrayDeque<>();
        q.add(pos);
        seen.add(pos);
        while (!q.isEmpty() && seen.size() < 4096) {
            BlockPos p = q.poll();
            if (!world.isBlockLoaded(p)) continue;
            TileEntity pt = world.getTileEntity(p);
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = p.offset(f);
                if (bp.sameNet(world.getBlockState(n).getBlock())) {
                    if (seen.add(n)) q.add(n);
                } else if (bp.side(world, p, f) == 2 && !(pt instanceof TilePipe && ((TilePipe) pt).extracting(f))) {
                    out.add(new Target(n, f.getOpposite()));
                }
            }
        }
        cache = out;
        cacheVersion = VERSION;
        return out;
    }

    @Override
    public void update() {
        if (world.isRemote || extractMask == 0) return;
        BlockPipe.Kind k = kind();
        long t = world.getTotalWorldTime() + pos.toLong();
        if (k == BlockPipe.Kind.ITEM && t % ITEM_PERIOD != 0) return;
        if (k == BlockPipe.Kind.FLUID && t % FLUID_PERIOD != 0) return;
        for (EnumFacing f : EnumFacing.VALUES) {
            if (!extracting(f)) continue;
            TileEntity src = world.getTileEntity(pos.offset(f));
            if (src == null || !src.hasCapability(cap(k), f.getOpposite())) continue;
            if (k == BlockPipe.Kind.ITEM) moveItems(src.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f.getOpposite()));
            else if (k == BlockPipe.Kind.FLUID) moveFluid(src.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, f.getOpposite()));
            else moveEnergy(src.getCapability(CapabilityEnergy.ENERGY, f.getOpposite()), pos.offset(f));
        }
    }

    private <T> T capOf(Target t, Capability<T> c) {
        TileEntity te = world.getTileEntity(t.pos);
        return te != null && te.hasCapability(c, t.face) ? te.getCapability(c, t.face) : null;
    }

    private void moveItems(IItemHandler src) {
        if (src == null) return;
        List<Target> sinks = sinks();
        if (sinks.isEmpty()) return;
        int budget = ITEMS;
        for (int slot = 0; slot < src.getSlots() && budget > 0; slot++) {
            ItemStack sim = src.extractItem(slot, budget, true);
            if (sim.isEmpty()) continue;
            for (int i = 0; i < sinks.size() && !sim.isEmpty(); i++) {
                Target tg = sinks.get((rr + i) % sinks.size());
                IItemHandler dst = capOf(tg, CapabilityItemHandler.ITEM_HANDLER_CAPABILITY);
                if (dst == null || dst == src) continue;
                ItemStack left = ItemHandlerHelper.insertItemStacked(dst, sim.copy(), true);
                int n = sim.getCount() - left.getCount();
                if (n <= 0) continue;
                ItemStack got = src.extractItem(slot, n, false);
                ItemStack rest = ItemHandlerHelper.insertItemStacked(dst, got, false);
                if (!rest.isEmpty()) src.insertItem(slot, rest, false);
                budget -= n;
                sim = src.extractItem(slot, budget, true);
            }
        }
        rr++;
    }

    private void moveFluid(IFluidHandler src) {
        if (src == null) return;
        FluidStack sim = src.drain(FLUID, false);
        if (sim == null || sim.amount <= 0) return;
        List<Target> sinks = sinks();
        for (int i = 0; i < sinks.size() && sim != null && sim.amount > 0; i++) {
            IFluidHandler dst = capOf(sinks.get((rr + i) % sinks.size()), CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY);
            if (dst == null || dst == src) continue;
            int n = dst.fill(sim, false);
            if (n <= 0) continue;
            FluidStack got = src.drain(new FluidStack(sim, n), true);
            if (got != null) dst.fill(got, true);
            sim = src.drain(FLUID, false);
        }
        rr++;
    }

    private void moveEnergy(IEnergyStorage src, BlockPos from) {
        if (src == null || !src.canExtract()) return;
        int avail = src.extractEnergy(rf(), true);
        if (avail <= 0) return;
        int sent = distribute(avail, from, true);
        if (sent > 0) distribute(src.extractEnergy(sent, false), from, false);
    }

    /** Spread energy over all sinks (except the block it came from). */
    int distribute(int amount, BlockPos from, boolean simulate) {
        List<Target> sinks = sinks();
        int moved = 0;
        for (int i = 0; i < sinks.size() && moved < amount; i++) {
            Target tg = sinks.get((rr + i) % sinks.size());
            if (tg.pos.equals(from)) continue;
            IEnergyStorage dst = capOf(tg, CapabilityEnergy.ENERGY);
            if (dst == null || !dst.canReceive()) continue;
            moved += dst.receiveEnergy(amount - moved, simulate);
        }
        if (!simulate) rr++;
        return moved;
    }

    // energy pipes accept energy that generators / batteries push into them
    private final IEnergyStorage[] faces = new IEnergyStorage[6];

    private IEnergyStorage face(EnumFacing f) {
        if (faces[f.getIndex()] == null) faces[f.getIndex()] = new IEnergyStorage() {
            public int receiveEnergy(int m, boolean s) { return world == null || world.isRemote ? 0 : distribute(Math.min(m, rf()), pos.offset(f), s); }
            public int extractEnergy(int m, boolean s) { return 0; }
            public int getEnergyStored() { return 0; }
            public int getMaxEnergyStored() { return rf(); }
            public boolean canExtract() { return false; }
            public boolean canReceive() { return true; }
        };
        return faces[f.getIndex()];
    }

    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) {
        return (c == CapabilityEnergy.ENERGY && f != null && world != null && kind() == BlockPipe.Kind.ENERGY) || super.hasCapability(c, f);
    }

    @Override @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> c, EnumFacing f) {
        if (c == CapabilityEnergy.ENERGY && f != null && kind() == BlockPipe.Kind.ENERGY) return (T) face(f);
        return super.getCapability(c, f);
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setByte("extract", (byte) extractMask); return t; }
    @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); extractMask = t.getByte("extract"); VERSION++; }
    @Override public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }
    @Override public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }
    @Override public void onDataPacket(NetworkManager n, SPacketUpdateTileEntity p) {
        readFromNBT(p.getNbtCompound());
        world.markBlockRangeForRenderUpdate(pos, pos);
    }
    @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
}
