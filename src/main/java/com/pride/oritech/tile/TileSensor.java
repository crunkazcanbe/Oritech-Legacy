package com.pride.oritech.tile;

import net.minecraft.util.ITickable;

/** Oritech AcceleratorSensorBlockEntity: comparator signal from the last particle speed, reset 8 ticks after it passed */
public class TileSensor extends net.minecraft.tileentity.TileEntity implements ITickable {
    long speed, time;
    boolean dirty;

    void measure(long v) { speed = v; time = world.getTotalWorldTime(); dirty = true; }

    @Override
    public void update() {
        if (world.isRemote) return;
        if (speed != 0 && world.getTotalWorldTime() - time > 8) { speed = 0; dirty = true; }
        if (dirty) { dirty = false; world.updateComparatorOutputLevel(pos, getBlockType()); }
    }

    static final long[] STEPS = {0, 10, 50, 75, 100, 150, 250, 500, 750, 1000, 2500, 5000, 7500, 10000, 15000};

    public int signal() {
        for (int i = 0; i < STEPS.length; i++) if (speed <= STEPS[i]) return i;
        return 15;
    }
}
