package com.pride.oritech.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** Player inventory + int sync (each int sent as two 16-bit window properties). */
public abstract class ContainerBase extends Container {
    public final int[] data;
    private final int[] last;
    protected int machineSlots;

    ContainerBase(int ints) {
        data = new int[ints];
        last = new int[ints];
        java.util.Arrays.fill(last, Integer.MIN_VALUE);
    }

    void addPlayer(InventoryPlayer inv) {
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlotToContainer(new Slot(inv, c + r * 9 + 9, 8 + c * 18, 84 + r * 18));
        for (int c = 0; c < 9; c++) addSlotToContainer(new Slot(inv, c, 8 + c * 18, 142));
    }

    abstract void read();

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        read();
        for (int i = 0; i < data.length; i++) {
            if (data[i] == last[i]) continue;
            last[i] = data[i];
            for (IContainerListener l : listeners) {
                l.sendWindowProperty(this, i * 2, data[i] & 0xFFFF);
                l.sendWindowProperty(this, i * 2 + 1, data[i] >>> 16);
            }
        }
    }

    @Override
    public void updateProgressBar(int id, int v) {
        int i = id / 2;
        if (i >= data.length) return;
        data[i] = id % 2 == 0 ? (data[i] & 0xFFFF0000) | (v & 0xFFFF) : (data[i] & 0xFFFF) | (v << 16);
    }

    /**
     * Vanilla mergeItemStack tops up existing stacks without asking Slot.isItemValid, so shift-click could push items into
     * output slots or wrong inputs (seen: small nickel clumps in the centrifuge input). Every target slot is checked here.
     */
    @Override
    protected boolean mergeItemStack(ItemStack st, int start, int end, boolean reverse) {
        boolean moved = false;
        for (int pass = 0; pass < 2 && !st.isEmpty(); pass++)
            for (int k = 0; k < end - start && !st.isEmpty(); k++) {
                Slot s = inventorySlots.get(reverse ? end - 1 - k : start + k);
                ItemStack cur = s.getStack();
                if (!s.isItemValid(st) || (pass == 0) == cur.isEmpty()) continue;
                int max = Math.min(s.getItemStackLimit(st), st.getMaxStackSize());
                if (cur.isEmpty()) {
                    s.putStack(st.splitStack(Math.min(max, st.getCount())));
                    moved = true;
                } else if (ItemStack.areItemsEqual(cur, st) && ItemStack.areItemStackTagsEqual(cur, st) && cur.getCount() < max) {
                    int n = Math.min(max - cur.getCount(), st.getCount());
                    st.shrink(n);
                    cur.grow(n);
                    s.onSlotChanged();
                    moved = true;
                }
            }
        return moved;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer p, int idx) {
        Slot s = inventorySlots.get(idx);
        if (s == null || !s.getHasStack()) return ItemStack.EMPTY;
        ItemStack st = s.getStack(), copy = st.copy();
        if (idx < machineSlots) {
            if (!mergeItemStack(st, machineSlots, inventorySlots.size(), true)) return ItemStack.EMPTY;
        } else if (machineSlots == 0 || !mergeItemStack(st, 0, machineSlots, false)) {
            return ItemStack.EMPTY;
        }
        if (st.isEmpty()) s.putStack(ItemStack.EMPTY);
        else s.onSlotChanged();
        return copy;
    }
}
