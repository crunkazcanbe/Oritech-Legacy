package com.pride.oritech.gui;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraft.enchantment.Enchantment;
import org.lwjgl.opengl.GL11;

import java.util.List;

/** EnchanterScreen.openSelectionPanel: panel over the machine screen, title + dark scroll list of enchantment buttons. */
public class EnchantList extends GuiOverlay {
    final GuiMachine g;
    int scroll;
    static final int PX = 10, PY = 8, ROW = 26;

    EnchantList(GuiMachine g) { this.g = g; }

    int pw() { return g.getXSize() - 20; }
    int ph() { return g.getYSize() - 16; }
    int listX() { return PX + 8; }
    int listY() { return PY + 24; }
    int listW() { return pw() - 16; }
    int listH() { return ph() - 32; }

    @Override
    void draw(int mx, int my) {
        int l = g.getGuiLeft(), t = g.getGuiTop();
        Gui.drawRect(l, t, l + g.getXSize(), t + g.getYSize(), 0x73000000);
        g.nine(GuiBase.PANEL, PX, PY, pw(), ph());
        g.center(I18n.format("tooltip.oritech.enchanter_selection"), PX + 8, PY + 8, pw() - 16, GuiBase.DARK);
        g.nine(GuiBase.PANEL_DARK, listX(), listY(), listW(), listH());
        ScaledResolution sr = new ScaledResolution(g.mc);
        int f = sr.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((l + listX()) * f, (g.height - t - listY() - listH()) * f, listW() * f, listH() * f);
        List<Enchantment> all = g.choices();
        for (int i = 0; i < all.size(); i++) {
            int y = listY() + 4 + i * ROW - scroll;
            if (y + 22 < listY() || y > listY() + listH()) continue;
            String n = g.mc.fontRenderer.trimStringToWidth(I18n.format(all.get(i).getName()), pw() - 34);
            boolean hov = my >= t + listY() && my < t + listY() + listH();
            g.button(listX() + 4, y, pw() - 28, 22, n, true, true, GuiBase.BRIGHT, hov ? mx : -1000, hov ? my : -1000, 0, 0);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    @Override
    boolean click(int mx, int my, int button) {
        if (!g.in(mx, my, PX, PY, pw(), ph())) return false;
        if (!g.in(mx, my, listX(), listY(), listW(), listH())) return true;
        List<Enchantment> all = g.choices();
        int rel = my - g.getGuiTop() - listY() - 4 + scroll;
        int i = rel / ROW;
        if (rel >= 0 && rel % ROW < 22 && i < all.size()) {
            g.click();
            g.selectEnchantment(Enchantment.getEnchantmentID(all.get(i)));
            g.overlay = null;
        }
        return true;
    }

    @Override
    void scroll(int dir) {
        int max = Math.max(0, g.choices().size() * ROW + 8 - listH());
        scroll = Math.max(0, Math.min(max, scroll + dir * 16));
    }
}
