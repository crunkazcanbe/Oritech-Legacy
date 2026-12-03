package com.pride.oritech;

import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/** Oritech LaserTargetDesignator: right-click a block to store it, then right-click an enderic laser to aim it there. */
public class ItemDesignator extends Item {
    public ItemDesignator() { setMaxStackSize(1); }

    public static BlockPos stored(ItemStack s) {
        return s.hasTagCompound() && s.getTagCompound().hasKey("target") ? BlockPos.fromLong(s.getTagCompound().getLong("target")) : null;
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (w.isRemote) return EnumActionResult.SUCCESS;
        if (w.isAirBlock(pos)) return EnumActionResult.PASS;
        ItemStack s = p.getHeldItem(hand);
        NBTTagCompound t = s.hasTagCompound() ? s.getTagCompound() : new NBTTagCompound();
        t.setLong("target", pos.toLong());
        s.setTagCompound(t);
        p.sendMessage(new TextComponentTranslation("message.oritech.target_designator.position_stored"));
        return EnumActionResult.SUCCESS;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack s, World w, List<String> tip, ITooltipFlag f) {
        BlockPos b = stored(s);
        tip.add(b == null ? I18n.format("tooltip.oritech.target_designator.no_target")
                : I18n.format("tooltip.oritech.target_designator.set_to", b.getX() + ", " + b.getY() + ", " + b.getZ()));
    }
}
