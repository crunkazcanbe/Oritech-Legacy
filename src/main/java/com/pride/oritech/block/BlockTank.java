package com.pride.oritech.block;

import com.pride.oritech.tile.TileTank;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;

import java.util.List;

/** Oritech small tank. Keeps its fluid when broken. No GUI: use buckets/pipes; sneak + empty hand shows the contents. */
public class BlockTank extends Block implements ITileEntityProvider {
    public BlockTank() {
        super(Material.GLASS);
        setHardness(1.5f);
        setResistance(6f);
        setHarvestLevel("pickaxe", 0);
    }

    @Override public TileEntity createNewTileEntity(World w, int meta) { return new TileTank(); }
    @Override public boolean isOpaqueCube(IBlockState s) { return false; }
    @Override public boolean isFullCube(IBlockState s) { return false; }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        TileEntity t = w.getTileEntity(p);
        if (!(t instanceof TileTank)) return false;
        if (FluidUtil.interactWithFluidHandler(pl, hand, ((TileTank) t).tank)) return true;
        if (!w.isRemote && pl.getHeldItem(hand).isEmpty()) {
            FluidStack f = ((TileTank) t).tank.getFluid();
            pl.sendStatusMessage(new TextComponentString(f == null ? "Empty" : String.format("%s: %,d / %,d mB", f.getLocalizedName(), f.amount, TileTank.CAPACITY)), true);
        }
        return !pl.getHeldItem(hand).isEmpty() || !w.isRemote;
    }

    @Override
    public void onBlockPlacedBy(World w, BlockPos p, IBlockState s, EntityLivingBase placer, ItemStack st) {
        TileEntity t = w.getTileEntity(p);
        if (t instanceof TileTank && st.hasTagCompound()) ((TileTank) t).tank.readFromNBT(st.getTagCompound());
    }

    ItemStack drop(IBlockAccess w, BlockPos p) {
        ItemStack st = new ItemStack(this);
        TileEntity t = w.getTileEntity(p);
        if (t instanceof TileTank && ((TileTank) t).tank.getFluidAmount() > 0) st.setTagCompound(((TileTank) t).tank.writeToNBT(new NBTTagCompound()));
        return st;
    }

    // keep the TE alive until the drop is made (same trick as vanilla shulker boxes)
    @Override public boolean removedByPlayer(IBlockState s, World w, BlockPos p, EntityPlayer pl, boolean harvest) {
        if (harvest) return true;
        return super.removedByPlayer(s, w, p, pl, harvest);
    }

    @Override public void harvestBlock(World w, EntityPlayer pl, BlockPos p, IBlockState s, TileEntity te, ItemStack tool) {
        super.harvestBlock(w, pl, p, s, te, tool);
        w.setBlockToAir(p);
    }

    @Override public void getDrops(NonNullList<ItemStack> drops, IBlockAccess w, BlockPos p, IBlockState s, int fortune) { drops.add(drop(w, p)); }

    @Override public ItemStack getPickBlock(IBlockState s, RayTraceResult r, World w, BlockPos p, EntityPlayer pl) { return drop(w, p); }

    @Override public boolean hasComparatorInputOverride(IBlockState s) { return true; }
    @Override public int getComparatorInputOverride(IBlockState s, World w, BlockPos p) {
        TileEntity t = w.getTileEntity(p);
        return t instanceof TileTank ? ((TileTank) t).comparator() : 0;
    }

    @Override
    public void addInformation(ItemStack st, World w, List<String> tip, ITooltipFlag flag) {
        FluidStack f = st.hasTagCompound() ? FluidStack.loadFluidStackFromNBT(st.getTagCompound()) : null;
        tip.add(TextFormatting.GRAY + (f == null ? "Empty" : String.format("%s: %,d mB", f.getLocalizedName(), f.amount)) + " / 256 B");
    }
}
