package com.pride.oritech;

import com.pride.oritech.block.BlockMachine;
import com.pride.oritech.block.BlockStorage;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Oritech wrench: rotate energy storage output / single-block machines; sneak-use breaks Oritech blocks instantly. */
public class ItemWrench extends Item {
    public ItemWrench() { setMaxStackSize(1); }

    @Override
    public EnumActionResult onItemUseFirst(EntityPlayer p, World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, EnumHand hand) {
        IBlockState s = w.getBlockState(pos);
        if (!s.getBlock().getRegistryName().getResourceDomain().equals(Oritech.MODID)) return EnumActionResult.PASS;
        if (w.isRemote) return EnumActionResult.SUCCESS;
        if (p.isSneaking()) {
            if (s.getBlock() instanceof com.pride.oritech.block.BlockCore && s.getValue(com.pride.oritech.block.BlockCore.USED)) return EnumActionResult.PASS;
            s.getBlock().harvestBlock(w, p, pos, s, w.getTileEntity(pos), p.getHeldItem(hand));
            w.setBlockToAir(pos);
        } else if (s.getBlock() instanceof BlockStorage) {
            w.setBlockState(pos, s.withProperty(BlockStorage.TARGET, side));
        } else if (s.getBlock() instanceof BlockMachine && !((BlockMachine) s.getBlock()).def.isMultiblock()) {
            w.setBlockState(pos, s.withProperty(BlockMachine.FACING, s.getValue(BlockMachine.FACING).rotateY()));
        } else return EnumActionResult.PASS;
        w.playSound(null, pos, SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, SoundCategory.BLOCKS, 0.6f, 1.4f);
        return EnumActionResult.SUCCESS;
    }

    /** Oritech wrench in the air: ride a power pole cable (zipline) */
    @Override
    public net.minecraft.util.ActionResult<net.minecraft.item.ItemStack> onItemRightClick(World w, EntityPlayer p, EnumHand hand) {
        if (w.isRemote && hand == EnumHand.MAIN_HAND && Oritech.PROXY.zipline(p))
            return new net.minecraft.util.ActionResult<>(EnumActionResult.SUCCESS, p.getHeldItem(hand));
        return super.onItemRightClick(w, p, hand);
    }
}
