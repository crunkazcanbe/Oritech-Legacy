package com.pride.oritech.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.List;

/** Oritech MachineFrameBlock: thin beam that joins neighbouring frames (and beams / frames above and below). */
public class BlockFrame extends Block {
    public static final PropertyBool[] SIDES = new PropertyBool[6];
    static { for (EnumFacing f : EnumFacing.VALUES) SIDES[f.getIndex()] = PropertyBool.create(f.getName()); }
    static final AxisAlignedBB CENTER = new AxisAlignedBB(5 / 16d, 5 / 16d, 5 / 16d, 11 / 16d, 11 / 16d, 11 / 16d);

    /** Oritech SpawnerCageBlock: full cube, hides the faces between cage blocks */
    final boolean cage;

    public BlockFrame() { this(false); }

    public BlockFrame(boolean cage) {
        super(Material.IRON);
        this.cage = cage;
        setHardness(1f);
        setResistance(3f);
        IBlockState s = blockState.getBaseState();
        for (PropertyBool p : SIDES) s = s.withProperty(p, false);
        setDefaultState(s);
    }

    @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, SIDES); }
    @Override public int getMetaFromState(IBlockState s) { return 0; }

    boolean support(IBlockState s) {
        String n = s.getBlock().getRegistryName() == null ? "" : s.getBlock().getRegistryName().getResourcePath();
        return s.getBlock() == this || n.equals("metal_beam_block");
    }

    @Override
    public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
        for (EnumFacing f : EnumFacing.VALUES) {
            IBlockState o = w.getBlockState(p.offset(f));
            s = s.withProperty(SIDES[f.getIndex()], f.getAxis() == EnumFacing.Axis.Y && !cage ? support(o) : o.getBlock() == this);
        }
        return s;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
        if (cage) return FULL_BLOCK_AABB;
        AxisAlignedBB b = CENTER;
        s = getActualState(s, w, p);
        for (EnumFacing f : EnumFacing.VALUES) if (s.getValue(SIDES[f.getIndex()])) b = b.union(CENTER.offset(f.getFrontOffsetX() * 5 / 16d, f.getFrontOffsetY() * 5 / 16d, f.getFrontOffsetZ() * 5 / 16d));
        return b;
    }

    @Override public boolean isOpaqueCube(IBlockState s) { return false; }
    @Override public boolean isFullCube(IBlockState s) { return false; }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public void addInformation(ItemStack st, World w, List<String> tip, ITooltipFlag f) {
        if (cage) { tip.add(TextFormatting.GRAY + I18n.translateToLocal("tooltip.oritech.spawner_cage")); return; }
        tip.add(TextFormatting.GRAY + "" + TextFormatting.ITALIC + I18n.translateToLocal("tooltip.oritech.machine_frame"));
        tip.add(TextFormatting.GRAY + I18n.translateToLocalFormatted("tooltip.oritech.machine_frame.1", 64, 64));
    }

    /** a block that only exists to be drawn by a renderer (tool heads, gantry arm, quarry ring): no item */
    public static class ModelOnly extends Block {
        public ModelOnly() { super(Material.IRON); setCreativeTab(null); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }
}
