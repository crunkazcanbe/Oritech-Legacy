package com.pride.oritech.gui;

import com.pride.oritech.tile.TileMachine;
import com.pride.oritech.tile.TileStorage;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;

public class GuiHandler implements IGuiHandler {
    @Override
    public Object getServerGuiElement(int id, EntityPlayer p, World w, int x, int y, int z) {
        TileEntity t = w.getTileEntity(new BlockPos(x, y, z));
        if (t instanceof TileMachine) return new ContainerMachine(p.inventory, (TileMachine) t);
        if (t instanceof TileStorage) return new ContainerStorage(p.inventory, (TileStorage) t);
        if (t instanceof com.pride.oritech.tile.TileAccelerator) return new ContainerAccel(p.inventory, (com.pride.oritech.tile.TileAccelerator) t);
        if (t instanceof com.pride.oritech.tile.TileReactor || t instanceof com.pride.oritech.tile.TileReactorPort) return simple(p, t);
        return null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer p, World w, int x, int y, int z) {
        TileEntity t = w.getTileEntity(new BlockPos(x, y, z));
        if (t instanceof TileMachine && ((TileMachine) t).augment != null) return new GuiAugment(new ContainerMachine(p.inventory, (TileMachine) t));
        if (t instanceof TileMachine) return new GuiMachine(new ContainerMachine(p.inventory, (TileMachine) t));
        if (t instanceof TileStorage) return new GuiStorage(new ContainerStorage(p.inventory, (TileStorage) t));
        if (t instanceof com.pride.oritech.tile.TileAccelerator) return new GuiAccel(new ContainerAccel(p.inventory, (com.pride.oritech.tile.TileAccelerator) t));
        if (t instanceof com.pride.oritech.tile.TileReactor || t instanceof com.pride.oritech.tile.TileReactorPort) return new GuiReactor(simple(p, t));
        return null;
    }

    static ContainerSimple simple(EntityPlayer p, TileEntity t) {
        if (t instanceof com.pride.oritech.tile.TileReactorPort)
            return new ContainerSimple(p.inventory, t, ((com.pride.oritech.tile.TileReactorPort) t).inv, new int[][]{{55, 35}}, true);
        return new ContainerSimple(p.inventory, t, null, new int[0][], false);
    }
}
