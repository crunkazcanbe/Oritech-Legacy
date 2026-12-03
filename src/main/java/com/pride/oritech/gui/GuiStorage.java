package com.pride.oritech.gui;

import com.pride.oritech.tile.TileStorage;
import net.minecraft.client.resources.I18n;

import java.util.List;

public class GuiStorage extends GuiBase {
    final ContainerStorage c;

    public GuiStorage(ContainerStorage c) {
        super(c);
        this.c = c;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        background();
        energy(70, 20, 36, 58, c.data[0], TileStorage.CAPACITY);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        String name = I18n.format("tile.oritech.small_storage_block.name");
        fontRenderer.drawString(name, (xSize - fontRenderer.getStringWidth(name)) / 2, 6, 0x404040);
        int pct = (int) (100L * c.data[0] / TileStorage.CAPACITY);
        fontRenderer.drawString(pct + "%", 112, 44, 0x404040);
    }

    @Override
    void tooltips(int mx, int my, List<String> tip) {
        if (in(mx, my, 70, 20, 36, 58)) {
            tip.add(rf(c.data[0]) + " / " + rf(TileStorage.CAPACITY) + " RF");
            tip.add((c.data[1] >= 0 ? "+" : "") + rf(c.data[1]) + " RF/t");
        }
    }
}
