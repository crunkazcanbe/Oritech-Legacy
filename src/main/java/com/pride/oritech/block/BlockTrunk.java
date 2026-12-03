package com.pride.oritech.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import java.util.Random;

/** Oritech PumpTrunkBlock: the pipe the pump lowers to the fluid; drops nothing. */
public class BlockTrunk extends Block {
    static final AxisAlignedBB BOX = new AxisAlignedBB(5 / 16.0, 0, 5 / 16.0, 11 / 16.0, 1, 11 / 16.0);

    public BlockTrunk() {
        super(Material.IRON);
        setHardness(1f);
        setCreativeTab(null);
    }

    @Override public Item getItemDropped(IBlockState s, Random r, int fortune) { return net.minecraft.init.Items.AIR; }
    @Override public boolean isOpaqueCube(IBlockState s) { return false; }
    @Override public boolean isFullCube(IBlockState s) { return false; }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }
}
