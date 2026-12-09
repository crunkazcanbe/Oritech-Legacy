package com.pride.oritech.gui;

import net.minecraft.client.gui.Gui;

import java.util.ArrayList;
import java.util.List;

/** DroneScreen message overlay: grey veil, wrapped status message on a panel; any click outside closes it. */
public class DroneMessage extends GuiOverlay {
    final GuiBase g;
    final List<String> lines = new ArrayList<>();

    DroneMessage(GuiBase g, String msg) {
        this.g = g;
        for (String p : msg.split("\n")) lines.addAll(g.mc.fontRenderer.listFormattedStringToWidth(p, 150));
    }

    int textH() { return lines.size() * 9; }
    int labelY() { int ph = Math.max(22, textH() + 14); return 16 + Math.max(7, (ph - textH()) / 2); }

    @Override
    void draw(int mx, int my) {
        Gui.drawRect(0, 0, g.width, g.height, 0x804D4D4D);
        g.nine(GuiBase.PANEL, 4, labelY() - 6, 162, textH() + 12);
        int y = labelY();
        for (String l : lines) { g.center(l, 10, y, 150, 0x000000); y += 9; }
    }

    @Override
    boolean click(int mx, int my, int button) { return g.in(mx, my, 4, labelY() - 6, 162, textH() + 12); }
}
