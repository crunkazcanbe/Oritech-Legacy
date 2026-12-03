package com.pride.oritech.block;

import com.pride.oritech.Oritech;
import com.pride.oritech.tile.TileCore;
import com.pride.oritech.tile.TileMachine;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** Oritech machine core (tiers 1-7). Used cores are hidden inside the machine model and forward everything to the controller. */
public class BlockCore extends Block implements ITileEntityProvider {
    public static final PropertyBool USED = PropertyBool.create("used");
    public final int tier;

    public BlockCore(int tier) {
        super(Material.IRON);
        this.tier = tier;
        setHardness(2f);
        setResistance(8f);
        setHarvestLevel("pickaxe", 0);
        setDefaultState(blockState.getBaseState().withProperty(USED, false));
    }

    @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, USED); }
    @Override public IBlockState getStateFromMeta(int m) { return getDefaultState().withProperty(USED, m == 1); }
    @Override public int getMetaFromState(IBlockState s) { return s.getValue(USED) ? 1 : 0; }
    @Override public TileEntity createNewTileEntity(World w, int meta) { return new TileCore(); }
    @Override public boolean isOpaqueCube(IBlockState s) { return !s.getValue(USED); }
    @Override public boolean isFullCube(IBlockState s) { return !s.getValue(USED); }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    @Override public boolean doesSideBlockRendering(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing f) { return !s.getValue(USED); }

    public static TileMachine controller(IBlockAccess w, BlockPos p) {
        TileEntity t = w.getTileEntity(p);
        if (!(t instanceof TileCore) || ((TileCore) t).controller == null) return null;
        TileEntity c = w.getTileEntity(((TileCore) t).controller);
        return c instanceof TileMachine ? (TileMachine) c : null;
    }

    @Override
    public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (!s.getValue(USED)) return false;
        TileMachine m = controller(w, p);
        if (m == null) return false;
        BlockPos c = m.getPos();
        return w.getBlockState(c).getBlock().onBlockActivated(w, c, w.getBlockState(c), pl, hand, side, hx, hy, hz);
    }

    @Override
    public void breakBlock(World w, BlockPos p, IBlockState s) {
        if (s.getValue(USED)) {
            TileMachine m = controller(w, p);
            if (m != null) {
                m.cores.remove(p);
                m.disassemble();
                w.setBlockState(m.getPos(), w.getBlockState(m.getPos()).withProperty(BlockMachine.ASSEMBLED, false));
                m.sync();
            }
        }
        super.breakBlock(w, p, s);
    }
}
