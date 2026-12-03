package com.pride.oritech.gui;

import com.pride.oritech.block.BlockReactor;
import com.pride.oritech.tile.TileReactor;
import com.pride.oritech.tile.TileReactorPort;
import net.minecraft.client.resources.I18n;

import java.util.List;

/** Oritech ReactorScreen (simplified): top-down grid of the reactor's columns, coloured by heat, with stats; fuel / absorber port screens. */
public class GuiReactor extends GuiBase {
    final ContainerSimple c;
    static final String[] LETTER = {"W", "V", "R", "P", "C", "F", "A", "1", "2", "4"};

    public GuiReactor(ContainerSimple c) { super(c); this.c = c; }

    boolean port() { return c.tile instanceof TileReactorPort; }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        background();
        if (port()) { slot(55, 35); return; }
        TileReactor r = (TileReactor) c.tile;
        inset(guiLeft + 8, guiTop + 18, 160, 126);
        if (r.viewW <= 0 || r.viewD <= 0) return;
        int cell = Math.max(4, Math.min(20, Math.min(156 / r.viewW, 122 / r.viewD)));
        int ox = guiLeft + 10, oy = guiTop + 20;
        for (int i = 0; i + 7 < r.view.length; i += 8) {
            int x = ox + r.view[i] * cell, y = oy + r.view[i + 1] * cell, heat = r.view[i + 3];
            float f = Math.min(1, heat / (float) TileReactor.MAX_HEAT);
            int col = 0xFF000000 | (int) (60 + 195 * f) << 16 | (int) (90 * (1 - f) + 40) << 8 | (int) (160 * (1 - f) + 30);
            drawRect(x, y, x + cell - 1, y + cell - 1, col);
            if (cell >= 8) fontRenderer.drawString(LETTER[r.view[i + 2]], x + (cell - 6) / 2, y + (cell - 8) / 2, 0xFFFFFF);
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        if (port()) {
            TileReactorPort p = (TileReactorPort) c.tile;
            String n = I18n.format(c.tile.getBlockType().getUnlocalizedName() + ".name");
            fontRenderer.drawString(n, (xSize - fontRenderer.getStringWidth(n)) / 2, 6, 0x404040);
            fontRenderer.drawString(p.available + " / " + p.capacity, 80, 40, 0x404040);
            return;
        }
        TileReactor r = (TileReactor) c.tile;
        String t = I18n.format("tile.oritech.reactor_controller.name") + (r.active ? "" : " (inactive)");
        fontRenderer.drawString(t, 8, 6, 0x404040);
        fontRenderer.drawString(String.format("%,d RF  %d/%d heat  %d rods", r.energy, r.hottest, TileReactor.MAX_HEAT, r.activeRods), 8, 148, 0x404040);
    }

    @Override
    void tooltips(int mx, int my, List<String> tip) {
        if (port()) return;
        TileReactor r = (TileReactor) c.tile;
        if (r.viewW <= 0 || r.viewD <= 0) return;
        int cell = Math.max(4, Math.min(20, Math.min(156 / r.viewW, 122 / r.viewD)));
        for (int i = 0; i + 7 < r.view.length; i += 8) {
            int x = 10 + r.view[i] * cell, y = 20 + r.view[i + 1] * cell;
            if (!in(mx, my, x, y, cell, cell)) continue;
            BlockReactor.Part part = BlockReactor.Part.values()[r.view[i + 2]];
            tip.add(I18n.format("tile.oritech.reactor_" + part.name().toLowerCase().replace("condenser", "condenser") + ".name"));
            tip.add("Heat: " + r.view[i + 3] + (part.rod() ? "  Pulses: " + r.view[i + 4] : "") + "  Change: " + r.view[i + 5]);
            if (r.view[i + 6] >= 0) tip.add("Fuel: " + r.view[i + 6] + " / " + r.view[i + 7]);
        }
    }
}
