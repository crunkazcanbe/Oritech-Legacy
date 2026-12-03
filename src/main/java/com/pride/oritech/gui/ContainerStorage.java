package com.pride.oritech.gui;

import com.pride.oritech.tile.TileStorage;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;

public class ContainerStorage extends ContainerBase {
    public final TileStorage tile;
    private int lastEnergy;

    public ContainerStorage(InventoryPlayer inv, TileStorage t) {
        super(2);
        tile = t;
        addPlayer(inv);
    }

    @Override void read() {
        int e = tile.energy.getEnergyStored();
        data[0] = e;
        data[1] = e - lastEnergy; // change per sync (~1 tick)
        lastEnergy = e;
    }

    @Override public boolean canInteractWith(EntityPlayer p) { return !tile.isInvalid() && p.getDistanceSq(tile.getPos()) < 64; }
}
