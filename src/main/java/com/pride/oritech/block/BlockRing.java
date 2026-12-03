package com.pride.oritech.block;

import net.minecraft.block.Block;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Oritech AcceleratorRingBlock: guide ring, right click turns the front end (straight, left, right), redstone switches a bent ring
 * straight. BENT + FACING live in meta; REDSTONE_STATE (0-2 = stored bend, 3 = never powered) in a tiny tile entity.
 */
public class BlockRing extends BlockFacing {
    public static final PropertyInteger BENT = PropertyInteger.create("bent", 0, 2);
    public static final PropertyInteger REDSTONE = PropertyInteger.create("redstone_state", 0, 3);

    public BlockRing() {
        super(Tile::new);
        box(2, 0, 2, 14, 12, 14);
        tip("tooltip.oritech.accelerator_ring");
        setDefaultState(getDefaultState().withProperty(BENT, 0).withProperty(REDSTONE, 3));
    }

    public static class Tile extends TileEntity {
        public int redstone = 3;
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setInteger("rs", redstone); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); redstone = t.hasKey("rs") ? t.getInteger("rs") : 3; }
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

    @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, BENT, REDSTONE); }
    @Override public IBlockState getStateFromMeta(int m) { return super.getStateFromMeta(m).withProperty(BENT, Math.min(2, m >> 2)); }
    @Override public int getMetaFromState(IBlockState s) { return super.getMetaFromState(s) | s.getValue(BENT) << 2; }

    @Override
    public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
        TileEntity t = w.getTileEntity(p);
        return s.withProperty(REDSTONE, t instanceof Tile ? ((Tile) t).redstone : 3);
    }

    public static int redstone(World w, BlockPos p) {
        TileEntity t = w.getTileEntity(p);
        return t instanceof Tile ? ((Tile) t).redstone : 3;
    }

    static void setRedstone(World w, BlockPos p, int v) {
        TileEntity t = w.getTileEntity(p);
        if (t instanceof Tile) { ((Tile) t).redstone = v; t.markDirty(); }
    }

    private void set(World w, BlockPos p, IBlockState s, int bent, int rs) {
        w.setBlockState(p, s.withProperty(BENT, bent), 3);
        setRedstone(w, p, rs);
        IBlockState n = w.getBlockState(p);
        w.notifyBlockUpdate(p, n, n, 3);
    }

    @Override
    public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (!w.isRemote) set(w, p, s, (s.getValue(BENT) + 1) % 3, 3);
        return true;
    }

    @Override public boolean canProvidePower(IBlockState s) { return true; } // lets redstone dust connect

    @Override
    public void neighborChanged(IBlockState s, World w, BlockPos p, Block b, BlockPos from) {
        if (w.isRemote) return;
        boolean powered = w.isBlockPowered(p);
        int lastRs = redstone(w, p), lastBent = s.getValue(BENT);
        if (lastBent == 0 && lastRs == 3) return; // straight rings ignore redstone
        if (powered && (lastRs == 0 || lastRs == 3)) set(w, p, s, 0, lastBent);
        else if (!powered && lastRs != 3 && lastRs != 0) set(w, p, s, lastRs, 0);
    }

}
