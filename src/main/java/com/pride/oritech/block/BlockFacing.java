package com.pride.oritech.block;

import com.pride.oritech.Oritech;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.List;
import java.util.function.Supplier;

/**
 * A JSON-model block facing the player when placed (Oritech HorizontalDirectionalBlock + getHorizontalDirection().getOpposite()),
 * with an optional tile entity and GUI. Used by the accelerator parts, frames, drone port, enchanter, ...
 */
public class BlockFacing extends Block implements ITileEntityProvider {
    public static final PropertyDirection FACING = BlockHorizontal.FACING;
    final Supplier<TileEntity> tile;
    int gui = -1;
    AxisAlignedBB box = FULL_BLOCK_AABB;
    String tooltip;
    boolean full = true;

    public BlockFacing(Supplier<TileEntity> tile) {
        super(Material.IRON);
        this.tile = tile;
        setHardness(2f);
        setResistance(6f);
        setHarvestLevel("pickaxe", 0);
        setDefaultState(blockState.getBaseState().withProperty(prop(), EnumFacing.NORTH));
    }

    public BlockFacing gui(int id) { gui = id; return this; }
    public BlockFacing box(double x0, double y0, double z0, double x1, double y1, double z1) {
        box = new AxisAlignedBB(x0 / 16, y0 / 16, z0 / 16, x1 / 16, y1 / 16, z1 / 16);
        full = false;
        return this;
    }
    public BlockFacing tip(String key) { tooltip = key; return this; }
    public BlockFacing notFull() { full = false; return this; }

    public PropertyDirection prop() { return FACING; }
    public static EnumFacing facing(IBlockState s) {
        return s.getBlock() instanceof BlockFacing ? s.getValue(((BlockFacing) s.getBlock()).prop()) : EnumFacing.NORTH;
    }

    @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }
    @Override public IBlockState getStateFromMeta(int m) { return getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(m & 3)); }
    @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex(); }

    @Override
    public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int meta, EntityLivingBase placer) {
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override public TileEntity createNewTileEntity(World w, int meta) { return tile == null ? null : tile.get(); }
    @Override public boolean hasTileEntity(IBlockState s) { return tile != null; }
    @Override public boolean isOpaqueCube(IBlockState s) { return full; }
    @Override public boolean isFullCube(IBlockState s) { return full; }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return box; }

    @Override
    public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (gui < 0) return false;
        if (!w.isRemote) pl.openGui(Oritech.INSTANCE, gui, w, p.getX(), p.getY(), p.getZ());
        return true;
    }

    @Override
    public void breakBlock(World w, BlockPos p, IBlockState s) {
        TileEntity t = w.getTileEntity(p);
        if (t != null && t.hasCapability(net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
            net.minecraftforge.items.IItemHandler h = t.getCapability(net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            for (int i = 0; i < h.getSlots(); i++)
                net.minecraft.inventory.InventoryHelper.spawnItemStack(w, p.getX(), p.getY(), p.getZ(), h.getStackInSlot(i).copy());
        }
        super.breakBlock(w, p, s);
    }

    @Override
    public void addInformation(ItemStack st, World w, List<String> tip, ITooltipFlag f) {
        if (tooltip == null) return;
        for (String l : I18n.translateToLocal(tooltip).split("\\\\n")) tip.add(TextFormatting.GRAY + l);
    }

    /** 6-direction variant (Oritech DirectionalBlock, placed facing the player: tachyon absorber) */
    public static class All extends BlockFacing {
        public static final PropertyDirection ALL = net.minecraft.block.BlockDirectional.FACING;
        public All(Supplier<TileEntity> tile) { super(tile); }
        @Override public PropertyDirection prop() { return ALL; }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, ALL); }
        @Override public IBlockState getStateFromMeta(int m) { return getDefaultState().withProperty(ALL, EnumFacing.getFront(m)); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(ALL).getIndex(); }
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int meta, EntityLivingBase placer) {
            return getDefaultState().withProperty(ALL, EnumFacing.getDirectionFromEntityLiving(p, placer));
        }
    }
}
