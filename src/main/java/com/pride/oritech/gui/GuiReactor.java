package com.pride.oritech.gui;

import com.pride.oritech.block.BlockReactor;
import com.pride.oritech.tile.TileReactor;
import com.pride.oritech.tile.TileReactorPort;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Oritech ReactorScreen (340x200): isometric preview of the reactor layer with heat markers and hover stats, production /
 * hottest / heat stats, status, warning threshold slider, big energy bar. Fuel / absorber ports: Oritech machine screen.
 */
public class GuiReactor extends GuiBase {
    final ContainerSimple c;
    static final float DRAW_W = 170, MARGIN = 10, BASELINE = 100;
    static final int PV_X = 6, PV_Y = 16, PV_W = 175, PV_H = 164, SL_X = 189, SL_Y = 120, SL_W = 48, SL_MAX = 3000;
    boolean dragging;

    public GuiReactor(ContainerSimple c) {
        super(c);
        this.c = c;
        if (!port()) { xSize = 340; ySize = 200; drawBase = false; }
    }

    boolean port() { return c.tile instanceof TileReactorPort; }
    TileReactor r() { return (TileReactor) c.tile; }

    @Override ItemStack titleIcon() { return new ItemStack(c.tile.getBlockType()); }
    @Override String titleText() { return I18n.format(c.tile.getBlockType().getUnlocalizedName() + ".name"); }
    @Override boolean showTitle() { return port(); }
    @Override boolean helpButton() { return port(); }

    static ItemStack part(BlockReactor.Part p) {
        Item i = Item.getByNameOrId("oritech:reactor_" + p.name().toLowerCase());
        return i == null ? ItemStack.EMPTY : new ItemStack(i);
    }

    /** preview cells {ox, oy, oz, view index or -1} for the floor, the wall ring and the component layer */
    List<int[]> cells() {
        TileReactor r = r();
        List<int[]> l = new ArrayList<>();
        int w = r.viewW, d = r.viewD;
        for (int x = 0; x < w + 2; x++) for (int z = 0; z < d + 2; z++) l.add(new int[]{x, 0, z, -1});
        for (int x = 0; x < w + 2; x++) for (int z = 0; z < d + 2; z++) if (x == 0 || z == 0 || x == w + 1 || z == d + 1) l.add(new int[]{x, 1, z, -1});
        for (int i = 0; i + 7 < r.view.length; i += 8) l.add(new int[]{r.view[i] + 1, 1, r.view[i + 1] + 1, i});
        return l;
    }

    int[] drawPos(int[] cell) {
        TileReactor r = r();
        int bs = isoSize(r.viewW + 2, r.viewD + 2, DRAW_W);
        int[] p = isoAt(cell[0], cell[1], cell[2], r.viewW + 2, r.viewD + 2, bs, DRAW_W, MARGIN, BASELINE);
        return new int[]{PV_X + p[0], PV_Y + p[1], bs};
    }

    int hovered(int mx, int my) {
        if (!in(mx, my, PV_X, PV_Y, PV_W, PV_H)) return -1;
        List<int[]> cells = cells();
        for (int k = cells.size() - 1; k >= 0; k--) {
            int[] cl = cells.get(k);
            if (cl[3] < 0) continue;
            int[] d = drawPos(cl);
            if (in(mx, my, d[0], d[1], d[2], d[2])) return cl[3];
        }
        return -1;
    }

    @Override
    void drawBack(int mx, int my) {
        if (port()) { slot(55, 35); return; }
        TileReactor r = r();
        nine(PANEL, 0, 0, xSize, ySize);
        center(I18n.format("tile.oritech.reactor_controller.name"), 0, 4, xSize, DARK);
        inset(PV_X, PV_Y, PV_W, PV_H);
        if (r.viewW > 0 && r.viewD > 0) {
            List<ItemStack> items = new ArrayList<>();
            List<int[]> rel = new ArrayList<>();
            for (int[] cl : cells()) {
                items.add(cl[3] < 0 ? part(BlockReactor.Part.WALL) : part(BlockReactor.Part.values()[r.view[cl[3] + 2]]));
                rel.add(new int[]{cl[0], cl[1], cl[2]});
            }
            isoBlocks(items, rel, PV_X, PV_Y, DRAW_W, MARGIN, BASELINE);
            for (int[] cl : cells()) { // heat indicator (REACTOR_COLD / MEDIUM / HOT_INDICATOR)
                if (cl[3] < 0) continue;
                BlockReactor.Part p = BlockReactor.Part.values()[r.view[cl[3] + 2]];
                int heat = r.view[cl[3] + 3];
                if (!(p.rod() || p == BlockReactor.Part.HEAT_PIPE) || heat <= 10) continue;
                int col = heat > 1000 ? 0xA0FF3020 : heat > 200 ? 0xA0FFA020 : 0xA040A0FF;
                int[] d = drawPos(cl);
                int s = Math.max(2, d[2] / 4);
                Gui.drawRect(guiLeft + d[0] + d[2] / 2 - s / 2, guiTop + d[1] + d[2] / 4 - s / 2, guiLeft + d[0] + d[2] / 2 + s - s / 2, guiTop + d[1] + d[2] / 4 + s - s / 2, col);
            }
            int h = hovered(mx, my);
            if (h >= 0) for (int[] cl : cells()) if (cl[3] == h) {
                int[] d = drawPos(cl);
                Gui.drawRect(guiLeft + d[0], guiTop + d[1], guiLeft + d[0] + d[2], guiTop + d[1] + d[2], 0x40FFFFFF);
            }
        }
        // stats
        long prod = 0, heatProd = 0;
        for (int i = 0; i + 7 < r.view.length; i += 8) {
            prod += (long) r.view[i + 4] * TileReactor.RF_PER_PULSE * r.viewH;
            if (r.view[i + 4] > 0) heatProd += r.view[i + 5];
        }
        inset(183, 16, 148, 54);
        text(I18n.format("text.oritech.reactor.rf_production", energyText(prod)), 189, 22, BRIGHT);
        text(I18n.format("text.oritech.reactor.hottest_part", r.hottest), 189, 36, BRIGHT);
        text(I18n.format("text.oritech.reactor.heat_production", heatProd), 189, 50, BRIGHT);
        // status
        String st = "idle", fmt = "§f";
        if (prod + heatProd > 0) {
            if (r.hottest < 100) st = "stable";
            else if (r.hottest < 1200) { st = "heating_up"; fmt = "§e"; }
            else if (r.hottest < 1700) { st = "unstable"; fmt = "§c"; }
            else { st = "explosion_imminent"; fmt = "§4"; }
        }
        inset(183, 74, 101, 20);
        center(fmt + "§l" + I18n.format("text.oritech.reactor." + st), 183, 80, 101, BRIGHT);
        // warning threshold (SliderWidget)
        inset(183, 104, 101, 44);
        text(I18n.format("label.oritech.reactor.warning_threshold"), 189, 108, BRIGHT);
        int v = Math.min(r.warning, SL_MAX);
        inset(SL_X, SL_Y + 5, SL_W, 4);
        int kx = SL_X + Math.round(v / (float) SL_MAX * (SL_W - 6));
        boolean kh = dragging || in(mx, my, kx, SL_Y, 6, 14);
        nine(kh ? PANEL_HOVER : PANEL, kx, SL_Y, 6, 14);
        text(v + " °C", SL_X + SL_W + 4, SL_Y + 3, BRIGHT);
        // energy bar (frame + components texture, 36x110)
        inset(293, 74, 38, 112);
        GlStateManager.color(1, 1, 1, 1);
        bind(COMPONENTS);
        drawScaledCustomSizeModalRect(guiLeft + 294, guiTop + 75, 24, 0, 24, 96, 36, 110, 98, 96);
        float f = Math.min(1f, r.energy / (float) TileReactor.MAX_ENERGY);
        int fh = (int) (110 * f);
        if (fh > 0) { int srcY = 96 - (int) (96 * f); drawScaledCustomSizeModalRect(guiLeft + 294, guiTop + 75 + 110 - fh, 0, srcY, 24, 96 - srcY, 36, fh, 98, 96); }
    }

    @Override
    void drawFront(int mx, int my) {
        if (port()) {
            TileReactorPort p = (TileReactorPort) c.tile;
            text(p.available + " / " + p.capacity, 80, 40, DARK);
        }
    }

    // ---------------------------------------------------------------- slider
    @Override
    boolean clicked(int mx, int my, int button) {
        if (port() || button != 0 || !in(mx, my, SL_X - 3, SL_Y, SL_W + 6, 14)) return false;
        dragging = true;
        slide(mx);
        return true;
    }

    @Override
    protected void mouseClickMove(int mx, int my, int button, long time) {
        if (dragging) slide(mx);
        else super.mouseClickMove(mx, my, button, time);
    }

    @Override
    protected void mouseReleased(int mx, int my, int state) {
        if (dragging) { dragging = false; send(r().warning); return; }
        super.mouseReleased(mx, my, state);
    }

    /** ReactorScreen.createNiceHeatSteps: 50 steps, 25 between 1800 and 2200 */
    void slide(int mx) {
        float f = Math.max(0, Math.min(1, (mx - guiLeft - SL_X - 3) / (float) (SL_W - 6)));
        int v = Math.round(f * SL_MAX);
        int step = v >= 1800 && v <= 2200 ? 25 : 50;
        r().warning = Math.round(v / (float) step) * step;
    }

    @Override
    void tooltips(int mx, int my, List<String> tip) {
        if (port()) return;
        TileReactor r = r();
        if (in(mx, my, 294, 75, 36, 110)) { tip.add(I18n.format("tooltip.oritech.energy_indicator", r.energy, TileReactor.MAX_ENERGY)); return; }
        int i = hovered(mx, my);
        if (i < 0) return;
        BlockReactor.Part part = BlockReactor.Part.values()[r.view[i + 2]];
        int heat = r.view[i + 3], pulses = r.view[i + 4], change = r.view[i + 5];
        tip.add("§l" + part(part).getDisplayName());
        if (part.rod()) {
            int internal = pulses == 0 ? 0 : part.internalPulses();
            tip.add(I18n.format("text.oritech.reactor.rod_count", part.rods()));
            tip.add(I18n.format("text.oritech.reactor.generated_pulses", internal));
            tip.add(I18n.format("text.oritech.reactor.received_pulses", pulses - internal));
            tip.add(I18n.format("text.oritech.reactor.generated_heat", change));
            tip.add(I18n.format("text.oritech.reactor.generated_energy", TileReactor.RF_PER_PULSE * pulses));
            tip.add(I18n.format("text.oritech.reactor.heat", heat));
            if (r.view[i + 6] >= 0) tip.add(I18n.format("text.oritech.reactor.fuel", r.view[i + 6], r.view[i + 7]));
        } else if (part == BlockReactor.Part.HEAT_PIPE) {
            tip.add(I18n.format("text.oritech.reactor.collected_heat", change));
            tip.add(I18n.format("text.oritech.reactor.heat", heat));
        } else if (part == BlockReactor.Part.VENT) {
            tip.add(I18n.format("text.oritech.reactor.removed_heat", change));
        } else if (part == BlockReactor.Part.CONDENSER && r.view[i + 6] >= 0) {
            tip.add(I18n.format("text.oritech.reactor.absorbed_heat", change));
            tip.add(I18n.format("text.oritech.reactor.absorbant", r.view[i + 6], r.view[i + 7]));
        }
    }
}
