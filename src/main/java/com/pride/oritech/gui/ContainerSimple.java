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
    @Override public boolean canInteractWith(EntityPlayer p) { return !tile.isInvalid() && p.getDistanceSq(tile.getPos()) < 64; }
}
