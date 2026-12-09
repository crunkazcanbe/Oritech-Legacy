package com.pride.oritech.gui;

import com.pride.oritech.augment.Augments;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** PlayerModifierScreen.showAugmentDialog: augment text, station, time, energy, resource cost, Cancel / Confirm (+ Toggle). */
public class AugmentDialog extends GuiOverlay {
    static final int W = 320;
    final GuiAugment g;
    final int index, op;
    final Augments.Augment a;
    final List<Object[]> labels = new ArrayList<>(); // {text, x, y, color}
    final List<Object[]> items = new ArrayList<>();  // {stack, x, y, cost}
    int px, py, cursorY, buttonY, panelH;
    boolean confirmAllowed, creativeMark;

    AugmentDialog(GuiAugment g, int index) {
        this.g = g;
        this.index = index;
        this.a = Augments.ALL.get(index);
        this.op = g.operation(index);
        layout();
    }

    void layout() {
        px = (g.width - W) / 2;
        py = (g.height - 210) / 2;
        int cw = W - 24, x = px + 12;
        cursorY = py + 10;
        labels.add(new Object[]{"§0§l" + I18n.format(a.key()), -1, cursorY, 0});
        cursorY += 20;
        for (String d : GuiAugment.desc(a)) cursorY = wrap("§7§o" + d, x, cursorY, cw);
        cursorY += 4;
        cursorY = wrap(I18n.format("oritech.text.required_station", I18n.format("tile.oritech." + a.station + ".name")), x, cursorY, cw);
        boolean creative = g.mc.player.capabilities.isCreativeMode;
        boolean station = false;
        for (int i = 0; i < 3; i++) station |= g.a().station[i].equals(a.station) && g.a().selected[i].isEmpty();
        boolean energy = true, resources = true;
        if (op == 0) {
            cursorY = wrap(I18n.format("oritech.text.augment_research_time", a.time / 20), x, cursorY, cw);
            cursorY = wrap(I18n.format("oritech.text.energy_cost", GuiBase.energyText(a.rf)), x, cursorY, cw);
            energy = g.c.data[0] >= a.rf;
        }
        if (op != 2) {
            List<Augments.Cost> cost = op == 1 ? a.apply : a.research;
            resources = Augments.pay(cost, g.c.tile.inv, g.mc.player, false);
            cursorY += 4;
            cursorY = wrap(I18n.format("oritech.text.augment_resource_cost"), x, cursorY, cw);
            int ix = x;
            for (Augments.Cost co : cost) {
                List<ItemStack> m = co.ing.matching();
                if (m.isEmpty()) continue;
                ItemStack s = m.get(0).copy();
                s.setCount(co.count);
                items.add(new Object[]{s, ix, cursorY, co});
                ix += 20;
            }
            cursorY += 24;
        }
        switch (op) {
            case 3: confirmAllowed = false; break;
            case 0: confirmAllowed = station && resources && energy; break;
            case 1: confirmAllowed = resources; break;
            default: confirmAllowed = true;
        }
        if ((!resources || !energy) && creative && op != 3) { confirmAllowed = op != 0 || station; creativeMark = true; }
        buttonY = cursorY + 8;
        panelH = buttonY - py + 30;
    }

    int wrap(String s, int x, int y, int w) {
        List<String> l = g.mc.fontRenderer.listFormattedStringToWidth(s, w);
        for (int i = 0; i < l.size(); i++) labels.add(new Object[]{l.get(i), x, y + i * 9, GuiBase.BRIGHT});
        return y + Math.max(10, l.size() * 9) + 4;
    }

    String confirmText() {
        String k = op == 1 ? "text.oritech.install" : op == 2 ? "text.oritech.remove" : op == 3 ? "text.oritech.noop" : "text.oritech.begin_research";
        return (creativeMark ? "§d[C] §f" : "") + I18n.format(k);
    }

    boolean toggleable() { return op == 2 && (a.toggleable || "portal".equals(a.custom)); }

    /** {x, w} of cancel, confirm, toggle */
    int[][] buttons() {
        int cw = g.mc.fontRenderer.getStringWidth(confirmText()) + 4, xw = g.mc.fontRenderer.getStringWidth(I18n.format("text.oritech.cancel")) + 4;
        int confirmX = px + W - cw - 8, cancelX = confirmX - 12 - xw;
        int tw = g.mc.fontRenderer.getStringWidth("Toggle") + 4;
        return new int[][]{{cancelX, xw}, {confirmX, cw}, {px + 8, tw}};
    }

    @Override
    void draw(int mx, int my) {
        Gui.drawRect(0, 0, g.width, g.height, 0x40000000);
        g.nine(GuiBase.PANEL, px, py, W, panelH);
        g.inset(px + 5, py + 25, W - 10, cursorY - py - 23);
        for (Object[] l : labels) {
            String s = (String) l[0];
            int x = (int) l[1];
            if (x < 0) g.center(s, px + 12, (int) l[2], W - 24, (int) l[3]);
            else g.text(s, x, (int) l[2], (int) l[3]);
        }
        for (Object[] it : items) g.itemCount((ItemStack) it[0], (int) it[1], (int) it[2]);
        int[][] b = buttons();
        g.button(b[0][0], buttonY, b[0][1], 16, I18n.format("text.oritech.cancel"), true, true, GuiBase.BRIGHT, mx, my, 3, 3);
        g.button(b[1][0], buttonY, b[1][1], 16, confirmText(), true, confirmAllowed, GuiBase.BRIGHT, mx, my, 3, 3);
        if (toggleable()) g.button(b[2][0], buttonY, b[2][1], 16, "Toggle", true, true, GuiBase.BRIGHT, mx, my, 3, 3);
    }

    @Override
    boolean click(int mx, int my, int button) {
        int[][] b = buttons();
        if (in(mx, my, b[0][0], b[0][1])) { g.click(); g.overlay = null; return true; }
        if (in(mx, my, b[1][0], b[1][1]) && confirmAllowed) { g.click(); g.send(index * 4 + op); g.overlay = null; return true; }
        if (toggleable() && in(mx, my, b[2][0], b[2][1])) { g.click(); g.send(index * 4 + 3); g.overlay = null; return true; }
        return mx >= px && mx < px + W && my >= py && my < py + panelH;
    }

    boolean in(int mx, int my, int x, int w) { return mx >= x - 3 && mx < x + w + 3 && my >= buttonY - 3 && my < buttonY + 19; }

    @Override
    void tooltips(int mx, int my, List<String> tip) {
        for (Object[] it : items) {
            int x = (int) it[1], y = (int) it[2];
            if (mx < x || mx >= x + 16 || my < y || my >= y + 16) continue;
            tip.add("§7§l" + I18n.format("oritech.text.augment_ingredient_tip"));
            for (ItemStack s : ((Augments.Cost) it[3]).ing.matching()) tip.add(s.getDisplayName());
        }
    }
}
