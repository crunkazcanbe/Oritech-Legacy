package com.pride.oritech.gui;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.inventory.Container;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** Draws Oritech's real modular GUI art (gui_base, item slots, energy bar, arrow). */
public abstract class GuiBase extends GuiContainer {
    static final ResourceLocation BASE = new ResourceLocation("oritech", "textures/gui/modular/gui_base.png");
    static final ResourceLocation SLOT = new ResourceLocation("oritech", "textures/gui/modular/itemslot.png");
    static final ResourceLocation COMPONENTS = new ResourceLocation("oritech", "textures/gui/modular/machine_gui_components.png");
    static final ResourceLocation ARROW_EMPTY = new ResourceLocation("oritech", "textures/gui/modular/arrow_empty.png");
    static final ResourceLocation ARROW_FULL = new ResourceLocation("oritech", "textures/gui/modular/arrow_full.png");

    GuiBase(Container c) {
        super(c);
        xSize = 176;
        ySize = 166;
    }

    void bind(ResourceLocation r) { mc.getTextureManager().bindTexture(r); }

    void inset(int x, int y, int w, int h) {
        drawRect(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF373737);
        drawRect(x, y, x + w + 1, y + h + 1, 0xFFFFFFFF);
        drawRect(x, y, x + w, y + h, 0xFF8B8B8B);
    }

    void slot(int x, int y) {
        GlStateManager.color(1, 1, 1, 1);
        bind(SLOT);
        drawModalRectWithCustomSizedTexture(guiLeft + x, guiTop + y, 0, 0, 18, 18, 18, 18);
    }

    /** EnergyDisplayWidget: empty region u=24, filled region u=0, 24x96 scaled into the bar. */
    void energy(int x, int y, int w, int h, int e, int cap) {
        inset(guiLeft + x, guiTop + y, w, h);
        GlStateManager.color(1, 1, 1, 1);
        bind(COMPONENTS);
        drawScaledCustomSizeModalRect(guiLeft + x, guiTop + y, 24, 0, 24, 96, w, h, 98, 96);
        float f = cap <= 0 ? 0 : Math.min(1f, e / (float) cap);
        int fh = (int) (h * f);
        if (fh > 0) {
            int srcY = 96 - (int) (96 * f);
            drawScaledCustomSizeModalRect(guiLeft + x, guiTop + y + h - fh, 0, srcY, 24, 96 - srcY, w, fh, 98, 96);
        }
    }

    void arrow(int x, int y, float f) {
        GlStateManager.color(1, 1, 1, 1);
        bind(ARROW_EMPTY);
        drawModalRectWithCustomSizedTexture(guiLeft + x, guiTop + y, 0, 0, 29, 16, 29, 16);
        int fw = (int) (29 * Math.min(1, f));
        if (fw > 0) {
            bind(ARROW_FULL);
            drawModalRectWithCustomSizedTexture(guiLeft + x, guiTop + y, 0, 0, fw, 16, 29, 16);
        }
    }

    boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= guiLeft + x && mx < guiLeft + x + w && my >= guiTop + y && my < guiTop + y + h;
    }

    static String rf(int v) { return String.format("%,d", v); }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        super.drawScreen(mx, my, pt);
        List<String> tip = new ArrayList<>();
        tooltips(mx, my, tip);
        if (!tip.isEmpty()) drawHoveringText(tip, mx, my);
        else renderHoveredToolTip(mx, my);
    }

    abstract void tooltips(int mx, int my, List<String> tip);

    void background() {
        GlStateManager.color(1, 1, 1, 1);
        bind(BASE);
        drawModalRectWithCustomSizedTexture(guiLeft, guiTop, 0, 0, xSize, ySize, 176, 166);
    }
}
