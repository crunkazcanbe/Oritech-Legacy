package com.pride.oritech.gui;

import com.pride.oritech.tile.TileStorage;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

import java.util.List;

/** Oritech EnergyStorageScreen for the small / creative energy storage: energy bar, Show Output toggle, statistics inset. */
public class GuiStorage extends GuiBase {
    final ContainerStorage c;
    final EnergyStats stats = new EnergyStats();
    boolean showOutput;

    public GuiStorage(ContainerStorage c) {
        super(c);
        this.c = c;
    }

    Block block() { return c.tile.getWorld().getBlockState(c.tile.getPos()).getBlock(); }

    @Override ItemStack titleIcon() { return new ItemStack(block()); }
    @Override String titleText() { return block().getLocalizedName(); }

    @Override
    public void updateScreen() {
        super.updateScreen();
        stats.sample(c.data[0]);
    }

    @Override
    void drawBack(int mx, int my) {
        energy(8, 24, 17, 54, c.data[0], TileStorage.CAPACITY);
        int px = 74;
        toggle(px, 5, showOutput, in(mx, my, px, 5, 30, 16), tr("title.oritech.item_filter.toggle_energy_statistics"));
        if (!showOutput) {
            inset(px, 23, 94, 56);
            text(tr("title.oritech.energy.inLastTick", energyText(stats.lastIn())), px + 6, 29, BRIGHT);
            text(tr("title.oritech.energy.inAvgSecond", energyText(stats.avg(stats.in))), px + 6, 41, BRIGHT);
            text(tr("title.oritech.energy.inPeak", energyText(stats.peak(stats.in))), px + 6, 53, BRIGHT);
            text(tr("title.oritech.energy.inSources", stats.lastIn() > 0 ? 1 : 0), px + 6, 65, BRIGHT);
        } else {
            inset(px, 23, 94, 44);
            text(tr("title.oritech.energy.outLastTick", energyText(stats.lastOut())), px + 6, 29, BRIGHT);
            text(tr("title.oritech.energy.outAvgSecond", energyText(stats.avg(stats.out))), px + 6, 41, BRIGHT);
            text(tr("title.oritech.energy.outPeak", energyText(stats.peak(stats.out))), px + 6, 53, BRIGHT);
        }
    }

    @Override
    boolean clicked(int mx, int my, int button) {
        if (button == 0 && in(mx, my, 74, 5, 30, 16)) { click(); showOutput = !showOutput; return true; }
        return false;
    }

    @Override
    void tooltips(int mx, int my, List<String> tip) {
        if (in(mx, my, 8, 24, 17, 54)) {
            tip.add(rf(c.data[0]) + " / " + rf(TileStorage.CAPACITY) + " RF");
            tip.add((c.data[1] >= 0 ? "+" : "") + rf(c.data[1]) + " RF/t");
        }
        String[] keys = showOutput ? new String[]{"outLastTick", "outAvgSecond", "outPeak"} : new String[]{"inLastTick", "inAvgSecond", "inPeak", "inSources"};
        for (int i = 0; i < keys.length; i++)
            if (in(mx, my, 80, 29 + i * 12, 84, 9)) tip.addAll(java.util.Arrays.asList(tr("title.oritech.energy." + keys[i] + ".tooltip").split("\\\\n|\n")));
    }
}
