package com.pride.oritech.gui;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

/**
 * Oritech 1.21 screen framework (OritechWidgetScreen / OritechMachineScreen / OritechSurface) on a 1.12 GuiContainer:
 * gui_base background, bedrock 9-patch panels, the programmatic PANEL_INSET, the floating title tab (block icon + name above
 * the panel), item slot frames, energy / fluid / progress widgets, machine core quality rings, the "?" help button, Oritech
 * buttons and modal overlays. All Oritech art used here is CC0 (Oritech LICENSE).
 */
public abstract class GuiBase extends GuiContainer {
    static final ResourceLocation BASE = tex("modular/gui_base.png");
    static final ResourceLocation SLOT = tex("modular/itemslot.png");
    static final ResourceLocation COMPONENTS = tex("modular/machine_gui_components.png");
    static final ResourceLocation COMPONENTS_SOULS = tex("modular/machine_gui_components_souls.png");
    static final ResourceLocation ARROW_EMPTY = tex("modular/arrow_empty.png");
    static final ResourceLocation ARROW_FULL = tex("modular/arrow_full.png");
    static final ResourceLocation CORE_CENTER = tex("modular/machine_core/center.png");
    static final ResourceLocation PANEL = tex("bedrock_panel.png");
    static final ResourceLocation PANEL_DARK = tex("bedrock_panel_dark.png");
    static final ResourceLocation PANEL_HOVER = tex("bedrock_panel_hover.png");
    static final ResourceLocation PANEL_DARK_HOVER = tex("bedrock_panel_dark_hover.png");
    static final ResourceLocation PANEL_PRESSED = tex("bedrock_panel_pressed.png");
    static final ResourceLocation TOGGLE_ON = tex("modular/toggle_on.png"), TOGGLE_OFF = tex("modular/toggle_off.png");
    static final ResourceLocation TOGGLE_ON_HOVER = tex("modular/toggle_on_hover.png"), TOGGLE_OFF_HOVER = tex("modular/toggle_off_hover.png");

    /** LabelWidget.BRIGHT_TEXT / DARK_TEXT, OritechWidgetScreen.SEPARATOR_COLOR */
    static final int BRIGHT = 0xF2F7FC, DARK = 0x404040, SEPARATOR = 0xFFCCCCCC, DISABLED = 0x787878;

    static ResourceLocation tex(String p) { return new ResourceLocation("oritech", "textures/gui/" + p); }

    /** draw gui_base.png behind everything (Oritech machine screens); special screens (reactor, augments) draw panels instead */
    boolean drawBase = true;
    /** the active modal overlay (Oritech OverlayWidget), drawn above everything and eating clicks */
    GuiOverlay overlay;

    GuiBase(Container c) {
        super(c);
        xSize = 176;
        ySize = 166;
    }

    void bind(ResourceLocation r) { mc.getTextureManager().bindTexture(r); }

    // ------------------------------------------------------------------ title tab (OritechWidgetScreen.addTitle)
    ItemStack titleIcon() { return ItemStack.EMPTY; }
    String titleText() { return ""; }
    boolean showTitle() { return true; }
    int titleY() { return -27; }

    int titleX() {
        int w = 28 + fontRenderer.getStringWidth(titleText()) + 10 + 2;
        return titleText().length() > 15 ? xSize - w : (xSize - w) * 65 / 100;
    }

    void drawTitle() {
        if (!showTitle()) return;
        String t = titleText();
        int tx = titleX(), ty = titleY(), tw = fontRenderer.getStringWidth(t);
        int lx = tx + 36, ly = ty + 9;
        nine(PANEL, lx - 10, ly - 5, tw + 20, 20);
        nine(PANEL, tx - 2, ty, 32, 31);
        item(titleIcon(), tx, ty, 28);
        fontRenderer.drawString(t, guiLeft + lx, guiTop + ly, DARK);
        GlStateManager.color(1, 1, 1, 1);
    }

    // ------------------------------------------------------------------ surfaces (relative to guiLeft / guiTop)
    /** NinePatchRenderer: 16x16 texture, 4 px corners, stretched edges and center */
    void nine(ResourceLocation tex, int x, int y, int w, int h) {
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableBlend();
        bind(tex);
        x += guiLeft;
        y += guiTop;
        int c = 4, sw = w - 8, sh = h - 8;
        blit(x, y, 0, 0, c, c, c, c);
        blit(x + w - c, y, 12, 0, c, c, c, c);
        blit(x, y + h - c, 0, 12, c, c, c, c);
        blit(x + w - c, y + h - c, 12, 12, c, c, c, c);
        if (sw > 0) { blit(x + c, y, 4, 0, 8, c, sw, c); blit(x + c, y + h - c, 4, 12, 8, c, sw, c); }
        if (sh > 0) { blit(x, y + c, 0, 4, c, 8, c, sh); blit(x + w - c, y + c, 12, 4, c, 8, c, sh); }
        if (sw > 0 && sh > 0) blit(x + c, y + c, 4, 4, 8, 8, sw, sh);
    }

    private void blit(int x, int y, int u, int v, int uw, int vh, int w, int h) {
        drawScaledCustomSizeModalRect(x, y, u, v, uw, vh, w, h, 16, 16);
    }

    /** OritechSurface.PANEL_INSET: dark fill, 1 px shadow top/left, 1 px highlight bottom/right */
    void inset(int x, int y, int w, int h) {
        x += guiLeft;
        y += guiTop;
        drawRect(x, y, x + w, y + h, 0xFF38383D);
        drawRect(x, y, x + w, y + 1, 0x66000000);
        drawRect(x, y, x + 1, y + h, 0x66000000);
        drawRect(x, y + h - 1, x + w, y + h, 0x26FFFFFF);
        drawRect(x + w - 1, y, x + w, y + h, 0x26FFFFFF);
        GlStateManager.color(1, 1, 1, 1);
    }

    /** ItemSlotWidget: 18x18 frame around a 16x16 slot whose item sits at (x+1, y+1) */
    void slot(int x, int y) {
        GlStateManager.color(1, 1, 1, 1);
        bind(SLOT);
        drawModalRectWithCustomSizedTexture(guiLeft + x, guiTop + y, 0, 0, 18, 18, 18, 18);
    }

    void texture(ResourceLocation r, int x, int y, int w, int h, int tw, int th) {
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableBlend();
        bind(r);
        drawScaledCustomSizeModalRect(guiLeft + x, guiTop + y, 0, 0, tw, th, w, h, tw, th);
    }

    void item(ItemStack s, int x, int y, int size) {
        if (s == null || s.isEmpty()) return;
        GlStateManager.pushMatrix();
        GlStateManager.translate(guiLeft + x, guiTop + y, 0);
        GlStateManager.scale(size / 16f, size / 16f, 1);
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(s, 0, 0);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
        GlStateManager.color(1, 1, 1, 1);
    }


    /** ItemWidget with overlay: 16 px item + stack count */
    void itemCount(ItemStack s, int x, int y) {
        item(s, x, y, 16);
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemOverlayIntoGUI(fontRenderer, s, guiLeft + x, guiTop + y, null);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.color(1, 1, 1, 1);
    }

    // ------------------------------------------------------------------ isometric block preview (ReactorPreviewWidget / BlockPreviewWidget)
    static final float ISO_X = 0.43f, ISO_Y = 0.224f, ISO_H = 0.5f;

    /** block size for an area xs wide (x) and zs deep (z) drawn into drawW pixels */
    static int isoSize(int xs, int zs, float drawW) { return Math.max(1, Math.round(drawW / (xs + zs + 3) * 2.2f)); }

    /** draw position (relative to the preview origin) of offset ox/oy/oz */
    static int[] isoAt(int ox, int oy, int oz, int xs, int zs, int bs, float drawW, float margin, float baseline) {
        float xOffset = zs / (float) (xs + zs + 3) * drawW + margin;
        float px = ox * ISO_X - oz * ISO_X, py = ox * ISO_Y + oz * ISO_Y + oy * ISO_H;
        return new int[]{Math.round(px * bs + xOffset), Math.round(baseline - py * bs)};
    }

    /**
     * Painter's algorithm with block item models: back to front (Oritech zIndex = y - x - z), the depth buffer cleared before
     * each block so a nearer block always covers the one behind it. rel = {ox, oy, oz} >= 0, x/y relative to the gui.
     */
    void isoBlocks(List<ItemStack> items, List<int[]> rel, int x, int y, float drawW, float margin, float baseline) {
        int xs = 1, zs = 1;
        for (int[] r : rel) { xs = Math.max(xs, r[0] + 1); zs = Math.max(zs, r[2] + 1); }
        int bs = isoSize(xs, zs, drawW);
        Integer[] order = new Integer[rel.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        final int fxs = xs, fzs = zs;
        java.util.Arrays.sort(order, (a, b) -> {
            int[] p = rel.get(a), q = rel.get(b);
            int za = p[1] - p[0] - p[2], zb = q[1] - q[0] - q[2];
            if (za != zb) return Integer.compare(za, zb);
            return Integer.compare(isoAt(p[0], p[1], p[2], fxs, fzs, bs, drawW, margin, baseline)[1], isoAt(q[0], q[1], q[2], fxs, fzs, bs, drawW, margin, baseline)[1]);
        });
        for (int i : order) {
            int[] p = rel.get(i);
            int[] d = isoAt(p[0], p[1], p[2], xs, zs, bs, drawW, margin, baseline);
            GlStateManager.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT);
            item(items.get(i), x + d[0], y + d[1], bs);
        }
        GlStateManager.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT);
    }

    // ------------------------------------------------------------------ data widgets
    /** EnergyDisplayWidget with PANEL_INSET and 1 px padding: empty region u=24, filled region u=0 (24x96 of 98x96) */
    void energy(int x, int y, int w, int h, long e, long cap) { energy(COMPONENTS, x, y, w, h, e, cap); }

    void energy(ResourceLocation comp, int x, int y, int w, int h, long e, long cap) {
        inset(x - 1, y - 1, w + 2, h + 2);
        GlStateManager.color(1, 1, 1, 1);
        bind(comp);
        drawScaledCustomSizeModalRect(guiLeft + x, guiTop + y, 24, 0, 24, 96, w, h, 98, 96);
        float f = cap <= 0 ? 0 : Math.min(1f, e / (float) cap);
        int fh = (int) (h * f);
        if (fh > 0) {
            int srcY = 96 - (int) (96 * f);
            drawScaledCustomSizeModalRect(guiLeft + x, guiTop + y + h - fh, 0, srcY, 24, 96 - srcY, w, fh, 98, 96);
        }
    }

    /** FluidDisplayWidget: dark blue back, tinted fluid sprite, grey cover over the empty part, gauge frame u=48 (14x50) */
    void fluid(int x, int y, int w, int h, Fluid fl, int amount, int cap) {
        int ax = guiLeft + x, ay = guiTop + y;
        drawRect(ax, ay, ax + w, ay + h, 0xFF0F2E3D);
        float f = cap <= 0 || fl == null ? 0 : Math.min(1f, amount / (float) cap);
        if (fl != null && amount > 0) {
            FluidStack fs = new FluidStack(fl, amount);
            TextureAtlasSprite sp = mc.getTextureMapBlocks().getAtlasSprite(fl.getStill(fs).toString());
            bind(TextureMap.LOCATION_BLOCKS_TEXTURE);
            int col = fl == net.minecraftforge.fluids.FluidRegistry.WATER ? 0x3F76E4 : fl.getColor(fs); // vanilla water tint
            GlStateManager.color((col >> 16 & 255) / 255f, (col >> 8 & 255) / 255f, (col & 255) / 255f, 1);
            for (int yy = 0; yy < h; yy += 16)
                for (int xx = 0; xx < w; xx += 16)
                    drawTexturedModalRect(ax + xx, ay + yy, sp, Math.min(16, w - xx), Math.min(16, h - yy));
            GlStateManager.color(1, 1, 1, 1);
        }
        int cover = (int) (h * (1f - f) * 0.98f);
        if (cover > 0) drawRect(ax, ay, ax + w, ay + cover, 0xFF4F4F4F);
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableBlend();
        bind(COMPONENTS);
        drawScaledCustomSizeModalRect(ax, ay, 48, 0, 14, 50, w, h, 98, 96);
    }

    /** ProgressDisplayWidget: arrow_empty + arrow_full cut to the progress */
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

    /** UpgradableOritechScreen.addCoreQualityOverlay: 25x25 core with one ring per quality level above 1 */
    void core(int x, int y, float quality) {
        int rings = (int) quality - 1;
        if (rings >= 6) { texture(tex("modular/machine_core/ring_6.png"), x, y, 25, 25, 64, 64); rings = 5; }
        texture(CORE_CENTER, x, y, 25, 25, 64, 64);
        for (int i = 1; i <= rings; i++) texture(tex("modular/machine_core/ring_" + i + ".png"), x, y, 25, 25, 64, 64);
    }

    /** ToggleWidget: 30x16 switch + label */
    void toggle(int x, int y, boolean on, boolean hover, String label) {
        texture(on ? (hover ? TOGGLE_ON_HOVER : TOGGLE_ON) : (hover ? TOGGLE_OFF_HOVER : TOGGLE_OFF), x, y, 30, 16, 30, 16);
        fontRenderer.drawString(label, guiLeft + x + 34, guiTop + y + 4, DARK);
    }

    /** horizontal separator line (BoxWidget.filled with SEPARATOR_COLOR) */
    void separator(int x, int y, int w) { drawRect(guiLeft + x, guiTop + y, guiLeft + x + w, guiTop + y + 1, SEPARATOR); }

    void text(String s, int x, int y, int col) { fontRenderer.drawString(s, guiLeft + x, guiTop + y, col); }

    void center(String s, int x, int y, int w, int col) { text(s, x + (w - fontRenderer.getStringWidth(s)) / 2, y, col); }

    void right(String s, int x, int y, int w, int col) { text(s, x + w - fontRenderer.getStringWidth(s), y, col); }

    /** 1.12 fonts have no glyphs above U+FFFF: Oritech's emoji labels get BMP symbols (or lose the emoji) */
    static String glyphs(String s) {
        s = s.replace("🥣", "⊕").replace("🔨", "⛏").replace("🛞", "♨")
             .replace("🔋", "⚡").replace("📦", "▣").replace("🍀", "☘")
             .replace("📈", "▲").replace("📉", "▼").replace("🔬", "⚗")
             .replace("🧰", "⚒").replace("📊", "▤");
        StringBuilder b = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) if (!Character.isSurrogate(ch)) b.append(ch);
        return b.toString().trim();
    }

    /** translate + fix glyphs; lang lines with a literal % are formatted by I18n only when args are given */
    static String tr(String key, Object... args) { return glyphs(I18n.format(key, args)); }

    boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= guiLeft + x && mx < guiLeft + x + w && my >= guiTop + y && my < guiTop + y + h;
    }

    static String rf(long v) { return String.format("%,d", v); }

    /** TooltipHelper.getEnergyText: 1.2 K / 3.4 M RF */
    static String energyText(long v) {
        if (v >= 1_000_000_000L) return String.format("%.1f G", v / 1e9);
        if (v >= 1_000_000L) return String.format("%.1f M", v / 1e6);
        if (v >= 10_000L) return String.format("%.1f K", v / 1e3);
        return String.valueOf(v);
    }

    // ------------------------------------------------------------------ "?" help button (OritechMachineScreen.buildOracleButton)
    boolean helpButton() { return true; }

    void drawHelp(int mx, int my) {
        if (!helpButton()) return;
        int x = -10, y = ySize - 13;
        boolean h = in(mx, my, x - 1, y - 2, 18, 18);
        nine(h ? PANEL_DARK_HOVER : PANEL_DARK, x - 1, y - 2, 18, 18);
        center("?", x, y + 3 + (h ? 1 : 0), 14, 0xE6E6E6);
    }

    // ------------------------------------------------------------------ screen plumbing
    /** extra areas outside xSize x ySize (title tab, side panels) so JEI keeps its item list clear of them */
    List<Rectangle> extraAreas() {
        List<Rectangle> l = new ArrayList<>();
        if (showTitle()) l.add(new Rectangle(guiLeft + titleX() - 2, guiTop + titleY(), 40 + fontRenderer.getStringWidth(titleText()) + 10, 31));
        if (helpButton()) l.add(new Rectangle(guiLeft - 11, guiTop + ySize - 15, 18, 18));
        return l;
    }

    public List<Rectangle> getExtraAreas() { return extraAreas(); }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        GlStateManager.color(1, 1, 1, 1);
        drawBehind(mx, my);
        if (drawBase) {
            bind(BASE);
            drawModalRectWithCustomSizedTexture(guiLeft, guiTop, 0, 0, xSize, ySize, xSize, ySize);
        }
        drawBack(mx, my);
        drawTitle();
        drawHelp(mx, my);
        GlStateManager.color(1, 1, 1, 1);
    }

    /** side panels that tuck under the main panel (z -10 in Oritech) */
    void drawBehind(int mx, int my) {}

    /** panel content behind the slots, in absolute screen space via the relative helpers */
    abstract void drawBack(int mx, int my);

    /** text etc. on top of the slots (relative helpers still work: drawn after a translate back to 0,0) */
    void drawFront(int mx, int my) {}

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(-guiLeft, -guiTop, 0);
        drawFront(mx, my);
        GlStateManager.popMatrix();
        GlStateManager.color(1, 1, 1, 1);
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        boolean modal = overlay != null;
        super.drawScreen(modal ? -1000 : mx, modal ? -1000 : my, pt);
        if (modal) {
            RenderHelper.disableStandardItemLighting(); // GuiContainer.drawScreen leaves item lighting on
            GlStateManager.disableLighting();
            GlStateManager.color(1, 1, 1, 1);
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, 0, 400);
            overlay.draw(mx, my);
            GlStateManager.popMatrix();
            List<String> tip = new ArrayList<>();
            overlay.tooltips(mx, my, tip);
            if (!tip.isEmpty()) drawHoveringText(tip, mx, my);
            return;
        }
        List<String> tip = new ArrayList<>();
        if (helpButton() && in(mx, my, -11, ySize - 15, 18, 18)) tip.add(tr("tooltip.oritech.oracle_missing"));
        tooltips(mx, my, tip);
        if (!tip.isEmpty()) drawHoveringText(tip, mx, my);
        else renderHoveredToolTip(mx, my);
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws java.io.IOException {
        if (overlay != null) {
            if (!overlay.click(mx, my, button)) overlay = null;
            return;
        }
        if (clicked(mx, my, button)) return;
        super.mouseClicked(mx, my, button);
    }

    @Override
    protected void keyTyped(char ch, int key) throws java.io.IOException {
        if (overlay != null && key == org.lwjgl.input.Keyboard.KEY_ESCAPE) { overlay = null; return; }
        super.keyTyped(ch, key);
    }

    @Override
    public void handleMouseInput() throws java.io.IOException {
        int w = org.lwjgl.input.Mouse.getEventDWheel();
        if (w != 0 && overlay != null) { overlay.scroll(w > 0 ? -1 : 1); return; }
        super.handleMouseInput();
    }

    /** own widgets (details panel buttons, toggles); true = consumed */
    boolean clicked(int mx, int my, int button) { return false; }

    abstract void tooltips(int mx, int my, List<String> tip);

    /** Oritech ButtonWidget.panel / darkPanel drawn at relative x,y; returns hovered */
    boolean button(int x, int y, int w, int h, String label, boolean dark, boolean active, int textCol, int mx, int my, int padX, int padY) {
        boolean hov = active && in(mx, my, x, y, w, h);
        ResourceLocation s = !active ? PANEL_DARK : dark ? (hov ? PANEL_DARK_HOVER : PANEL_DARK) : (hov ? PANEL_HOVER : PANEL);
        nine(s, x - padX, y - padY, w + padX * 2, h + padY * 2);
        center(label, x, y + (h - 8) / 2 + (hov ? 1 : 0), w, active ? textCol : DISABLED);
        GlStateManager.color(1, 1, 1, 1);
        return hov;
    }

    /** container.enchantItem(player, id) on the server */
    void send(int id) { com.pride.oritech.Oritech.NET.sendToServer(new ButtonMessage(inventorySlots.windowId, id)); }

    void click() {
        mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.getMasterRecord(net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}
