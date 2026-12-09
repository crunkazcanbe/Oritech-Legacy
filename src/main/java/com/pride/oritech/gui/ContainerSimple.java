package com.pride.oritech.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.SlotItemHandler;

/** A container for blocks with a few slots of an item handler (reactor ports) or none (reactor controller). */
public class ContainerSimple extends ContainerBase {
    public final TileEntity tile;

    public ContainerSimple(InventoryPlayer inv, TileEntity t, IItemHandler h, int[][] slots, boolean playerInv) {
        super(0);
        tile = t;
        for (int i = 0; h != null && i < slots.length; i++) addSlotToContainer(new SlotItemHandler(h, i, slots[i][0] + 1, slots[i][1] + 1));
        machineSlots = inventorySlots.size();
        if (playerInv) addPlayer(inv);
    }

    @Override void read() {}

    /** reactor warning threshold from the ReactorScreen slider (vanilla enchant packet, id = heat) */
    @Override
    public boolean enchantItem(net.minecraft.entity.player.EntityPlayer p, int id) {
        if (!(tile instanceof com.pride.oritech.tile.TileReactor)) return false;
        ((com.pride.oritech.tile.TileReactor) tile).warning = Math.max(0, Math.min(3000, id));
        tile.markDirty();
        return true;
    }
    @Override public boolean canInteractWith(EntityPlayer p) { return !tile.isInvalid() && p.getDistanceSq(tile.getPos()) < 64; }
}
