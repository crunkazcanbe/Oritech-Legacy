package com.pride.oritech.gui;

import com.pride.oritech.tile.TileAccelerator;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraftforge.items.SlotItemHandler;

/** Oritech AcceleratorScreenHandler: input slot (7,10), output slot (7,60) */
public class ContainerAccel extends ContainerBase {
    public final TileAccelerator tile;

    public ContainerAccel(InventoryPlayer inv, TileAccelerator t) {
        super(0);
        tile = t;
        addSlotToContainer(new SlotItemHandler(t.inv, 0, 8, 11));
        addSlotToContainer(new SlotItemHandler(t.inv, 1, 8, 61) { @Override public boolean isItemValid(net.minecraft.item.ItemStack s) { return false; } });
        machineSlots = 2;
        addPlayer(inv);
    }

    @Override void read() {}
    @Override public boolean canInteractWith(EntityPlayer p) { return !tile.isInvalid() && p.getDistanceSq(tile.getPos()) < 64; }
}
