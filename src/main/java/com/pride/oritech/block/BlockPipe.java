package com.pride.oritech.block;

import com.pride.oritech.tile.TilePipe;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Oritech item / fluid / energy pipe. Side value: 0 none, 1 pipe, 2 machine, 3 machine + extracting.
 * Right click a machine connection (empty hand) to toggle extraction, like Oritech's pipe connection blocks.
 */
public class BlockPipe extends Block implements ITileEntityProvider {
    public enum Kind { ITEM, FLUID, ENERGY }

    public static final PropertyInteger[] SIDES = new PropertyInteger[6];
    public static final PropertyBool STRAIGHT = PropertyBool.create("straight");

    static {
        for (EnumFacing f : EnumFacing.VALUES) SIDES[f.getIndex()] = PropertyInteger.create(f.getName(), 0, 3);
    }

    public final Kind kind;

    public BlockPipe(Kind kind) {
        super(Material.IRON);
        this.kind = kind;
        setHardness(0.8f);
        setHarvestLevel("pickaxe", 0);
        IBlockState s = blockState.getBaseState().withProperty(STRAIGHT, false);
        for (PropertyInteger p : SIDES) s = s.withProperty(p, 0);
        setDefaultState(s);
    }

    @Override protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, SIDES[0], SIDES[1], SIDES[2], SIDES[3], SIDES[4], SIDES[5], STRAIGHT);
    }
    @Override public int getMetaFromState(IBlockState s) { return 0; }
    @Override public TileEntity createNewTileEntity(World w, int meta) { return new TilePipe(); }
    @Override public boolean isOpaqueCube(IBlockState s) { return false; }
    @Override public boolean isFullCube(IBlockState s) { return false; }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    /** pipes and their ducts form one network (Oritech GenericPipeDuctBlock); superconductors never join energy pipes */
    public static String net(Block b) { return b.getRegistryName().getResourcePath().replace("_duct_block", ""); }
    public boolean sameNet(Block b) { return b == this || b instanceof BlockPipe && net(b).equals(net(this)); }

    /** Oritech pipe ducts: full solid blocks that carry the same network */
    public static class Duct extends BlockPipe {
        public Duct(Kind k) { super(k); setHardness(1.5f); }
        @Override public boolean isOpaqueCube(IBlockState s) { return true; }
        @Override public boolean isFullCube(IBlockState s) { return true; }
        @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.SOLID; }
        @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return FULL_BLOCK_AABB; }
        @Override public void addCollisionBoxToList(IBlockState s, World w, BlockPos p, AxisAlignedBB box, List<AxisAlignedBB> out, @Nullable Entity e, boolean actual) {
            addCollisionBoxToList(p, box, out, FULL_BLOCK_AABB);
        }
    }

    public int side(IBlockAccess w, BlockPos p, EnumFacing f) {
        BlockPos n = p.offset(f);
        IBlockState o = w.getBlockState(n);
        if (sameNet(o.getBlock())) return 1;
        if (o.getBlock() instanceof BlockPipe) return 0;
        TileEntity t = w.getTileEntity(n);
        if (t == null || !TilePipe.has(t, kind, f.getOpposite())) return 0;
        TileEntity me = w.getTileEntity(p);
        return me instanceof TilePipe && ((TilePipe) me).extracting(f) ? 3 : 2;
    }

    @Override
    public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
        int[] v = new int[6];
        int count = 0;
        for (EnumFacing f : EnumFacing.VALUES) {
            v[f.getIndex()] = side(w, p, f);
            if (v[f.getIndex()] != 0) count++;
            s = s.withProperty(SIDES[f.getIndex()], v[f.getIndex()]);
        }
        boolean straight = false;
        if (count == 2) for (int a = 0; a < 6; a += 2) if (v[a] == 1 && v[a + 1] == 1) straight = true;
        return s.withProperty(STRAIGHT, straight);
    }

    @Override
    public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (!pl.getHeldItem(hand).isEmpty() && !(pl.getHeldItem(hand).getItem() instanceof com.pride.oritech.ItemWrench)) return false;
        EnumFacing f = hitSide(hx, hy, hz, side);
        if (side(w, p, f) < 2) {
            // clicked the core: pick the only machine connection, if there is exactly one
            EnumFacing only = null;
            for (EnumFacing g : EnumFacing.VALUES) if (side(w, p, g) >= 2) { if (only != null) return false; only = g; }
            if (only == null) return false;
            f = only;
        }
        if (w.isRemote) return true;
        TileEntity t = w.getTileEntity(p);
        if (t instanceof TilePipe) {
            ((TilePipe) t).toggle(f);
            w.playSound(null, p, SoundEvents.BLOCK_WOOD_BUTTON_CLICK_ON, SoundCategory.BLOCKS, 0.9f, 1.2f);
            w.notifyBlockUpdate(p, s, s, 3);
        }
        return true;
    }

    /** Which arm of the pipe was clicked (the hit point's largest offset from the centre). */
    static EnumFacing hitSide(float x, float y, float z, EnumFacing fallback) {
        float dx = x - 0.5f, dy = y - 0.5f, dz = z - 0.5f;
        float ax = Math.abs(dx), ay = Math.abs(dy), az = Math.abs(dz);
        if (Math.max(ax, Math.max(ay, az)) < 0.26f) return fallback;
        if (ax >= ay && ax >= az) return dx > 0 ? EnumFacing.EAST : EnumFacing.WEST;
        if (ay >= az) return dy > 0 ? EnumFacing.UP : EnumFacing.DOWN;
        return dz > 0 ? EnumFacing.SOUTH : EnumFacing.NORTH;
    }

    private static final AxisAlignedBB CORE = new AxisAlignedBB(6 / 16d, 6 / 16d, 6 / 16d, 10 / 16d, 10 / 16d, 10 / 16d);

    private static AxisAlignedBB arm(EnumFacing f) {
        double a = 6 / 16d, b = 10 / 16d;
        switch (f) {
            case DOWN: return new AxisAlignedBB(a, 0, a, b, a, b);
            case UP: return new AxisAlignedBB(a, b, a, b, 1, b);
            case NORTH: return new AxisAlignedBB(a, a, 0, b, b, a);
            case SOUTH: return new AxisAlignedBB(a, a, b, b, b, 1);
            case WEST: return new AxisAlignedBB(0, a, a, a, b, b);
            default: return new AxisAlignedBB(b, a, a, 1, b, b);
        }
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
        AxisAlignedBB bb = CORE;
        for (EnumFacing f : EnumFacing.VALUES) if (side(w, p, f) != 0) bb = bb.union(arm(f));
        return bb;
    }

    @Override
    public void addCollisionBoxToList(IBlockState s, World w, BlockPos p, AxisAlignedBB box, List<AxisAlignedBB> out, @Nullable Entity e, boolean actual) {
        addCollisionBoxToList(p, box, out, CORE);
        for (EnumFacing f : EnumFacing.VALUES) if (side(w, p, f) != 0) addCollisionBoxToList(p, box, out, arm(f));
    }

    @Override public void neighborChanged(IBlockState s, World w, BlockPos p, Block b, BlockPos from) { TilePipe.VERSION++; }
    @Override public void onBlockAdded(World w, BlockPos p, IBlockState s) { TilePipe.VERSION++; }
    @Override public void breakBlock(World w, BlockPos p, IBlockState s) { TilePipe.VERSION++; super.breakBlock(w, p, s); }
}
