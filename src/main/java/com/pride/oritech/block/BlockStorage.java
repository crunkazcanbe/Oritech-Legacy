package com.pride.oritech.block;

import com.pride.oritech.Oritech;
import com.pride.oritech.tile.TileStorage;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.util.text.TextFormatting;

import java.util.List;

/** Oritech small energy storage: accepts on every side, outputs on TARGET_DIR (the face that pointed at the player). Keeps energy when broken. */
public class BlockStorage extends Block implements ITileEntityProvider {
    public static final PropertyDirection TARGET = PropertyDirection.create("target_dir");

    public BlockStorage() {
        super(Material.IRON);
        setHardness(2.5f);
        setHarvestLevel("pickaxe", 0);
        setDefaultState(blockState.getBaseState().withProperty(TARGET, EnumFacing.NORTH));
    }

    @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, TARGET); }
    @Override public IBlockState getStateFromMeta(int m) { return getDefaultState().withProperty(TARGET, EnumFacing.getFront(m)); }
    @Override public int getMetaFromState(IBlockState s) { return s.getValue(TARGET).getIndex(); }
    @Override public TileEntity createNewTileEntity(World w, int meta) { return new TileStorage(); }
    @Override public boolean isOpaqueCube(IBlockState s) { return false; }
    @Override public boolean isFullCube(IBlockState s) { return false; }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int meta, EntityLivingBase placer) {
        return getDefaultState().withProperty(TARGET, EnumFacing.getDirectionFromEntityLiving(p, placer));
    }

    @Override
    public void onBlockPlacedBy(World w, BlockPos p, IBlockState s, EntityLivingBase placer, ItemStack stack) {
        TileEntity t = w.getTileEntity(p);
        if (t instanceof TileStorage && stack.hasTagCompound()) ((TileStorage) t).energy.set(stack.getTagCompound().getInteger("energy"));
    }

    @Override
    public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (!w.isRemote) pl.openGui(Oritech.INSTANCE, 1, w, p.getX(), p.getY(), p.getZ());
        return true;
    }

    private ItemStack withEnergy(IBlockAccess w, BlockPos p) {
        ItemStack st = new ItemStack(this);
        TileEntity t = w.getTileEntity(p);
        if (t instanceof TileStorage && ((TileStorage) t).energy.getEnergyStored() > 0) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("energy", ((TileStorage) t).energy.getEnergyStored());
            st.setTagCompound(tag);
        }
        return st;
    }

    @Override
    public void getDrops(net.minecraft.util.NonNullList<ItemStack> drops, IBlockAccess w, BlockPos p, IBlockState s, int fortune) {
        drops.add(withEnergy(w, p));
    }

    // keep the TE alive until getDrops ran
    @Override public boolean removedByPlayer(IBlockState s, World w, BlockPos p, EntityPlayer pl, boolean willHarvest) {
        return willHarvest || super.removedByPlayer(s, w, p, pl, false);
    }
    @Override public void harvestBlock(World w, EntityPlayer pl, BlockPos p, IBlockState s, TileEntity te, ItemStack tool) {
        super.harvestBlock(w, pl, p, s, te, tool);
        w.setBlockToAir(p);
    }

    @Override public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return withEnergy(w, p); }

    @Override
    public void addInformation(ItemStack st, World w, List<String> tip, ITooltipFlag f) {
        int e = st.hasTagCompound() ? st.getTagCompound().getInteger("energy") : 0;
        tip.add(TextFormatting.GRAY + String.format("%,d / %,d RF", e, TileStorage.CAPACITY));
    }
}
