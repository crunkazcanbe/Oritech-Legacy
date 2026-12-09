package com.pride.oritech.gui;

import com.pride.oritech.tile.TileMachine;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.SlotItemHandler;

public class ContainerMachine extends ContainerBase {
    public final TileMachine tile;
    /** data: 0 energy, 1 progress, 2 maxProgress, 3 working, 4 capacity, 5 flags(1 fluid addon, 2 boiler), 6 modules,
     *  7 speed*1000, 8 efficiency*1000, 9 chambers, 10 RF/t, then per tank (TANKS) amount + fluid index */
    static final int TANK0 = 11, TANKS = 6, AUG = TANK0 + TANKS * 2;
    final EntityPlayer player;

    public ContainerMachine(InventoryPlayer inv, TileMachine t) {
        super(TANK0 + TANKS * 2 + 2);
        tile = t;
        player = inv.player;
        int[][] sl = t.def.slots;
        for (int i = 0; i < sl.length; i++) {
            final int idx = i;
            addSlotToContainer(new SlotItemHandler(t.items, i, sl[i][0] + 1, sl[i][1] + 1) {
                @Override public boolean isItemValid(ItemStack s) { return idx < t.def.in && t.isItemValid(idx, s); }
                @Override public ItemStack decrStackSize(int n) { return t.rawExtract(idx, n, false); }
                @Override public boolean canTakeStack(EntityPlayer p) { return true; }
            });
        }
        machineSlots = sl.length;
        addPlayer(inv);
    }

    /** [0..3] = def tanks (input, outputs), 4 = boiler water, 5 = boiler steam */
    public static FluidTank tankAt(TileMachine t, int i) {
        if (i < 4) return i < t.tanks.length ? t.tanks[i] : null;
        return i == 4 ? t.boilerIn : t.boilerOut;
    }

    @Override void read() {
        data[0] = tile.energy.getEnergyStored();
        data[1] = tile.progress;
        data[2] = tile.maxProgress;
        data[3] = tile.working ? 1 : 0;
        data[4] = tile.energy.getMaxEnergyStored();
        data[5] = (tile.fluidAddon ? 1 : 0) | (tile.boiler ? 2 : 0);
        data[6] = tile.modules;
        data[7] = Math.round(tile.speed * 1000);
        data[8] = Math.round(tile.efficiency * 1000);
        data[9] = tile.chambers;
        data[10] = tile.def.isGenerator() ? tile.producedPerTick() : tile.energyPerTick();
        if (tile.augment != null) { // the viewing player's installed / disabled augments (bit = augment index)
            data[AUG] = com.pride.oritech.augment.Augments.mask(player, "installed");
            data[AUG + 1] = com.pride.oritech.augment.Augments.mask(player, "disabled");
        }
        for (int i = 0; i < TANKS; i++) {
            FluidTank t = tankAt(tile, i);
            boolean has = t != null && t.getFluid() != null;
            data[TANK0 + i * 2] = has ? t.getFluidAmount() : 0;
            data[TANK0 + i * 2 + 1] = has ? fluidIndex(t.getFluid().getFluid()) : -1;
        }
    }

    public int amount(int tank) { return data[TANK0 + tank * 2]; }
    public net.minecraftforge.fluids.Fluid fluid(int tank) { return fluidAt(data[TANK0 + tank * 2 + 1]); }

    /** Fluid <-> int for window properties: index in the sorted registered fluid names (same mods = same list). */
    static java.util.List<String> names() {
        java.util.List<String> l = new java.util.ArrayList<>(net.minecraftforge.fluids.FluidRegistry.getRegisteredFluids().keySet());
        java.util.Collections.sort(l);
        return l;
    }
    static int fluidIndex(net.minecraftforge.fluids.Fluid f) { return names().indexOf(f.getName()); }
    static net.minecraftforge.fluids.Fluid fluidAt(int i) {
        java.util.List<String> n = names();
        return i >= 0 && i < n.size() ? net.minecraftforge.fluids.FluidRegistry.getFluid(n.get(i)) : null;
    }

    /** enchanter selection arrives through the vanilla CPacketEnchantItem (id = enchantment registry id) */
    @Override
    public boolean enchantItem(EntityPlayer p, int id) {
        if (tile.augment != null) {
            if (id < 0) p.sendMessage(new net.minecraft.util.text.TextComponentTranslation("text.oritech.loaded_augments", tile.augment.load(p)));
            else tile.augment.operate(p, id / 4, id % 4);
            return true;
        }
        if (tile.arcane == null || tile.def != com.pride.oritech.MachineDef.ENCHANTER) return false;
        tile.arcane.select(id);
        return true;
    }

    @Override public boolean canInteractWith(EntityPlayer p) { return !tile.isInvalid() && p.getDistanceSq(tile.getPos()) < 64; }
}
