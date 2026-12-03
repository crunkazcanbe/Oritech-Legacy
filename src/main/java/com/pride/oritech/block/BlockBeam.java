package com.pride.oritech.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

/** Oritech MetalBeamBlock: 0 = foot, 1 = inner, 2 = head, from beams above/below. */
public class BlockBeam extends Block {
    public static final PropertyInteger BEAM = PropertyInteger.create("beam", 0, 2);
    static final AxisAlignedBB BOX = new AxisAlignedBB(4 / 16d, 0, 4 / 16d, 12 / 16d, 1, 12 / 16d);

    public BlockBeam() {
        super(Material.IRON);
        setHardness(2f);
        setResistance(6f);
        setHarvestLevel("pickaxe", 0);
    }

    @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BEAM); }
    @Override public int getMetaFromState(IBlockState s) { return 0; }

    @Override public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
        boolean below = w.getBlockState(p.down()).getBlock() == this, above = w.getBlockState(p.up()).getBlock() == this;
        return s.withProperty(BEAM, below && above ? 1 : below ? 2 : 0);
    }

    @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }
    @Override public boolean isOpaqueCube(IBlockState s) { return false; }
    @Override public boolean isFullCube(IBlockState s) { return false; }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
