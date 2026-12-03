package com.pride.oritech.tile;

import net.minecraft.block.Block;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Oritech BlackHoleBlockEntity: eats the nearest block within 16 (manhattan), the block flies in for distance x 8 ticks, then 5
 * tachyon rays (50,000 RF each) shoot out the far side towards Tachyon Absorbers. Glass is ignored (Oritech black_hole_blacklist).
 */
public class TileBlackHole extends TileEntity implements ITickable {
    static final int RANGE = 16, PULL_MULT = 8, IDLE = 200, TACHYON = 50_000;
    static List<BlockPos> offsets;

    public IBlockState pulling;
    public BlockPos pullFrom;
    public long pullStart, pullTime;
    int wait;

    static List<BlockPos> offsets() {
        if (offsets == null) {
            List<BlockPos> l = new ArrayList<>();
            for (BlockPos p : BlockPos.getAllInBox(-RANGE, -RANGE, -RANGE, RANGE, RANGE, RANGE))
                if (Math.abs(p.getX()) + Math.abs(p.getY()) + Math.abs(p.getZ()) <= RANGE * 3) l.add(p.toImmutable());
            l.sort(Comparator.comparingInt(p -> Math.abs(p.getX()) + Math.abs(p.getY()) + Math.abs(p.getZ())));
            offsets = l;
        }
        return offsets;
    }

    @Override
    public void update() {
        if (world.isRemote || wait-- > 0) return;
        if (pullFrom != null && pullStart + pullTime - 5 < world.getTotalWorldTime()) { finish(); pullFrom = null; pulling = null; sync(); }
        if (pullFrom != null) return;
        for (BlockPos o : offsets()) {
            if (o.equals(BlockPos.ORIGIN)) continue;
            BlockPos c = pos.add(o);
            IBlockState s = world.getBlockState(c);
            Block b = s.getBlock();
            if (b.isAir(s, world, c) || s.getMaterial().isLiquid() || b == Blocks.PISTON_EXTENSION || b == getBlockType() || s.getBlockHardness(world, c) < 0
                    || b instanceof BlockGlass || b instanceof BlockStainedGlass || b instanceof BlockPane) continue;
            pullFrom = c;
            pulling = s;
            pullStart = world.getTotalWorldTime();
            pullTime = (long) (Math.abs(o.getX()) + Math.abs(o.getY()) + Math.abs(o.getZ())) * PULL_MULT;
            world.setBlockToAir(c);
            sync();
            return;
        }
        wait = IDLE;
    }

    void finish() {
        Vec3d c = new Vec3d(pos).addVector(0.5, 0.5, 0.5);
        Vec3d dir = new Vec3d(pos.subtract(pullFrom)).normalize();
        for (int i = 0; i < 5; i++) {
            Vec3d shot = dir.addVector((world.rand.nextDouble() - 0.5), (world.rand.nextDouble() - 0.5), (world.rand.nextDouble() - 0.5)).normalize();
            BlockPos hit = TileAccelerator.raycast(world, c.add(dir.scale(1.2)), shot, 12);
            TileAccelerator.emission(world, c, hit != null ? new Vec3d(hit).addVector(0.5, 0.5, 0.5) : c.add(shot.scale(15)));
            if (hit == null) break;
            TileEntity t = world.getTileEntity(hit);
            if (!(t instanceof TileEnergyCell)) break; // Oritech: one ray only if nothing was caught
            ((TileEnergyCell) t).tachyon(TACHYON);
        }
    }

    void sync() { markDirty(); IBlockState s = world.getBlockState(pos); world.notifyBlockUpdate(pos, s, s, 3); }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound t) {
        super.writeToNBT(t);
        if (pullFrom != null && pulling != null) {
            t.setLong("from", pullFrom.toLong());
            t.setTag("state", NBTUtil.writeBlockState(new NBTTagCompound(), pulling));
            t.setLong("start", pullStart);
            t.setLong("time", pullTime);
        }
        return t;
    }
    @Override public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t);
        pullFrom = t.hasKey("from") ? BlockPos.fromLong(t.getLong("from")) : null;
        pulling = t.hasKey("state") ? NBTUtil.readBlockState(t.getCompoundTag("state")) : null;
        pullStart = t.getLong("start");
        pullTime = t.getLong("time");
    }
    @Override public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }
    @Override public net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() { return new net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }
    @Override public void onDataPacket(net.minecraft.network.NetworkManager n, net.minecraft.network.play.server.SPacketUpdateTileEntity p) { readFromNBT(p.getNbtCompound()); }
    @Override public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(pos).grow(RANGE + 1); }
}
