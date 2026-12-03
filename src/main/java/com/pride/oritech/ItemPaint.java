package com.pride.oritech;

import com.pride.oritech.block.BlockCore;
import com.pride.oritech.tile.TileMachine;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.client.resources.I18n;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.List;

/** Oritech ColorCartridgeItem: sneak + right-click a machine (or one of its cores) to repaint it. */
public class ItemPaint extends Item {
    final int color;

    public ItemPaint(int color) { this.color = color; }

    @Override
    public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (w.isRemote) return EnumActionResult.SUCCESS;
        TileEntity t = w.getTileEntity(pos);
        if (!(t instanceof TileMachine)) t = BlockCore.controller(w, pos);
        if (!(t instanceof TileMachine)) return EnumActionResult.PASS;
        TileMachine m = (TileMachine) t;
        if (!m.colorable() || m.color == color) return EnumActionResult.PASS;
        m.color = color;
        m.markDirty();
        m.sync();
        if (!p.capabilities.isCreativeMode) p.getHeldItem(hand).shrink(1);
        w.playSound(null, m.getPos(), SoundEvents.ENTITY_BOBBER_SPLASH, SoundCategory.PLAYERS, 1f, 0.6f);
        List<BlockPos> parts = new ArrayList<>(m.cores);
        parts.add(m.getPos());
        for (BlockPos b : parts)
            ((WorldServer) w).spawnParticle(EnumParticleTypes.CLOUD, b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 2, 0.4, 0.4, 0.4, 0.05);
        return EnumActionResult.SUCCESS;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack s, World w, List<String> tip, ITooltipFlag f) {
        tip.add(TextFormatting.GRAY + "" + TextFormatting.ITALIC + I18n.format("tooltip.oritech.paint.1"));
        tip.add(TextFormatting.GRAY + "" + TextFormatting.ITALIC + I18n.format("tooltip.oritech.paint.2"));
    }
}
