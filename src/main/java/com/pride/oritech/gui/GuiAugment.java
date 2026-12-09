package com.pride.oritech.gui;

import com.pride.oritech.augment.Augments;
import com.pride.oritech.tile.AugmentLogic;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * Oritech PlayerModifierScreen (augment application): full-screen research tree (nodes at the augment uiX / uiY, dependency
 * lines, state backgrounds, blocked veil), research station panels on the right, energy panel with "load augments" and
 * "open inventory" buttons on the left, confirm dialog per augment. The inventory view is the plain Oritech machine screen.
 */
public class GuiAugment extends GuiBase {
    static final int NODE = 32, ICON = 24, PAD = 8, LEFT = 20, CONTENT_W = 900;
    /** ponytail: Oritech's line colour (0x1A2633) is invisible on its own dark backdrop; lightened so the tree reads */
    static final int GRAPH_BG = 0xF21C212B, HIGHLIGHT = 0xE6B3B3B3, BLOCKER = 0xC74D6666, LINE = 0xFF4A5A6C;
    final ContainerMachine c;
    boolean inventory;
    int scrollX, dragX = Integer.MIN_VALUE;
    final int[][] slotPos;

    public GuiAugment(ContainerMachine c) {
        super(c);
        this.c = c;
        slotPos = new int[c.inventorySlots.size()][];
        for (int i = 0; i < slotPos.length; i++) slotPos[i] = new int[]{c.inventorySlots.get(i).xPos, c.inventorySlots.get(i).yPos};
    }

    AugmentLogic a() { return c.tile.augment; }
    boolean installed(int i) { return (c.data[ContainerMachine.AUG] >> i & 1) != 0; }

    @Override ItemStack titleIcon() { return new ItemStack(c.tile.getBlockType()); }
    @Override String titleText() { return I18n.format("tile.oritech.augment_application_block.name"); }
    @Override boolean showTitle() { return inventory; }
    @Override boolean helpButton() { return inventory; }

    @Override
    public void initGui() {
        drawBase = inventory;
        if (inventory) { xSize = 176; ySize = 166; } else { xSize = width; ySize = height; }
        for (int i = 0; i < slotPos.length; i++) {
            Slot s = c.inventorySlots.get(i);
            s.xPos = inventory ? slotPos[i][0] : -10000;
            s.yPos = inventory ? slotPos[i][1] : -10000;
        }
        super.initGui();
    }

    // ---------------------------------------------------------------- layout (PlayerModifierScreen.buildComponents)
    int mainW() { return Math.min(width - 240, 600); }
    int mainX() { return (width - mainW()) / 2; }
    int mainY() { return (height - 260) / 2; }
    int viewX() { return mainX() + PAD; }
    int viewY() { return mainY() + PAD; }
    int viewW() { return mainW() - PAD * 2; }
    int viewH() { return 260 - PAD * 2; }
    int graphH() { return Math.max(140, viewH() - 10); }
    int nodeX(Augments.Augment g) { return viewX() + LEFT + g.uiX * 4 - NODE / 2 - scrollX; }
    int nodeY(Augments.Augment g) { return viewY() + (int) (g.uiY / 100f * graphH()) - NODE / 2; }
    int energyX() { return mainX() - 30 + 1; }
    int energyY() { return mainY() + 24; }

    /** AugmentApplicatorOperation: 0 research, 1 add, 2 remove, 3 none (researching) */
    int operation(int i) {
        Augments.Augment g = Augments.ALL.get(i);
        if (installed(i)) return 2;
        if (a().researched.contains(g.name)) return 1;
        if (a().busy(g.name)) return 3;
        return 0;
    }

    boolean hasStation(Augments.Augment g) { for (String s : a().station) if (s.equals(g.station)) return true; return false; }

    boolean blocked(int i) {
        Augments.Augment g = Augments.ALL.get(i);
        return operation(i) == 0 && (!a().requirementsMet(g) || !hasStation(g));
    }

    int hoveredNode(int mx, int my) {
        if (mx < viewX() || mx >= viewX() + viewW() || my < viewY() || my >= viewY() + viewH()) return -1;
        for (int i = 0; i < Augments.ALL.size(); i++) {
            Augments.Augment g = Augments.ALL.get(i);
            if (mx >= nodeX(g) && mx < nodeX(g) + NODE && my >= nodeY(g) && my < nodeY(g) + NODE) return i;
        }
        return -1;
    }

    // ---------------------------------------------------------------- drawing
    @Override
    void drawBack(int mx, int my) {
        if (inventory) {
            for (int[] s : c.tile.def.slots) slot(s[0], s[1]);
            energy(8, 24, 16, 54, c.data[0], c.data[4]);
            boolean h = in(mx, my, -26, 4, 19, 18);
            nine(h ? PANEL_DARK_HOVER : PANEL_DARK, -26, 4, 19, 18);
            center("←", -26, 9 + (h ? 1 : 0), 19, BRIGHT);
            return;
        }
        int mX = mainX(), mY = mainY(), mW = mainW();
        // energy panel (behind the main panel)
        int ex = energyX(), ey = energyY();
        nine(PANEL, ex, ey, 30, 140);
        energy(ex + 7, ey + 8, 17, 80, c.data[0], c.data[4]);
        boolean h1 = in(mx, my, ex + 6, ey + 93, 19, 18), h2 = in(mx, my, ex + 6, ey + 114, 19, 18);
        nine(h1 ? PANEL_DARK_HOVER : PANEL_DARK, ex + 6, ey + 93, 19, 18);
        center("⚗", ex + 6, ey + 98 + (h1 ? 1 : 0), 19, BRIGHT);
        nine(h2 ? PANEL_DARK_HOVER : PANEL_DARK, ex + 6, ey + 114, 19, 18);
        center("⚒", ex + 6, ey + 119 + (h2 ? 1 : 0), 19, BRIGHT);
        // main panel, inset, graph backdrop
        nine(PANEL, mX, mY, mW, 260);
        inset(viewX(), viewY(), viewW(), viewH());
        Gui.drawRect(mX + PAD + 3, mY + PAD + 3, mX + mW - PAD - 3, mY + 260 - PAD - 3, GRAPH_BG);
        // research stations
        int sy = mY + 8;
        long now = c.tile.getWorld().getTotalWorldTime();
        for (int i = 0; i < 3; i++) {
            if (a().station[i].isEmpty()) continue;
            int sx = mX + mW;
            nine(PANEL, sx, sy, 130, 52);
            List<String> title = fontRenderer.listFormattedStringToWidth("§l" + I18n.format("tile.oritech." + a().station[i] + ".name"), 118);
            for (int k = 0; k < title.size(); k++) center(title.get(k), sx + 6, sy + 7 + k * 9, 118, DARK);
            String st = a().selected[i].isEmpty() ? I18n.format("text.oritech.accelerator.ui.waiting." + (now % 20 / 7))
                    : I18n.format("text.oritech.augmenter_active", Math.max(0, (a().start[i] + a().time[i] - now) / 20));
            center(st, sx + 6, sy + 30, 118, DARK);
            sy += 62;
        }
        // graph: lines then nodes, clipped to the viewport
        ScaledResolution sr = new ScaledResolution(mc);
        int f = sr.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(viewX() * f, (height - viewY() - viewH()) * f, viewW() * f, viewH() * f);
        for (Augments.Augment g : Augments.ALL)
            for (String r : g.requirements) {
                Augments.Augment d = Augments.byName(r);
                if (d != null) line(nodeX(g) + 16, nodeY(g) + 16, nodeX(d) + 16, nodeY(d) + 16, LINE);
            }
        int hov = hoveredNode(mx, my);
        String[] bg = {"background_open", "background_completed", "background_installed", "background_pending"};
        for (int i = 0; i < Augments.ALL.size(); i++) {
            Augments.Augment g = Augments.ALL.get(i);
            int x = nodeX(g), y = nodeY(g);
            if (i == hov) Gui.drawRect(x - 1, y - 1, x + NODE + 1, y + NODE + 1, HIGHLIGHT);
            texture(tex("augment/" + bg[operation(i)] + ".png"), x, y, NODE, NODE, 16, 16);
            texture(tex("augment/" + g.name + ".png"), x + 4, y + 4, ICON, ICON, 24, 24);
            if (blocked(i)) Gui.drawRect(x + 2, y + 2, x + NODE - 2, y + NODE - 2, BLOCKER);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    /** 2 px wide quad line (PlayerModifierScreen.drawLine) */
    static void line(int x1, int y1, int x2, int y2, int col) {
        double dx = x2 - x1, dy = y2 - y1, len = Math.sqrt(dx * dx + dy * dy);
        if (len == 0) return;
        float nx = (float) (-dy / len), ny = (float) (dx / len);
        GlStateManager.disableTexture2D();
        GlStateManager.disableCull();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.color((col >> 16 & 255) / 255f, (col >> 8 & 255) / 255f, (col & 255) / 255f, (col >>> 24) / 255f);
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        b.pos(x1 - nx, y1 - ny, 0).endVertex();
        b.pos(x2 - nx, y2 - ny, 0).endVertex();
        b.pos(x2 + nx, y2 + ny, 0).endVertex();
        b.pos(x1 + nx, y1 + ny, 0).endVertex();
        Tessellator.getInstance().draw();
        GlStateManager.enableTexture2D();
        GlStateManager.enableCull();
        GlStateManager.enableDepth();
        GlStateManager.color(1, 1, 1, 1);
    }

    // ---------------------------------------------------------------- input
    @Override
    boolean clicked(int mx, int my, int button) {
        if (inventory) {
            if (button == 0 && in(mx, my, -26, 4, 19, 18)) { click(); inventory = false; initGui(); return true; }
            return false;
        }
        int ex = energyX(), ey = energyY();
        if (button == 0 && in(mx, my, ex + 6, ey + 93, 19, 18)) { click(); send(-1); mc.player.closeScreen(); return true; }
        if (button == 0 && in(mx, my, ex + 6, ey + 114, 19, 18)) { click(); inventory = true; initGui(); return true; }
        int n = hoveredNode(mx, my);
        if (button == 0 && n >= 0) {
            if (!blocked(n)) { click(); overlay = new AugmentDialog(this, n); }
            return true;
        }
        if (mx >= viewX() && mx < viewX() + viewW() && my >= viewY() && my < viewY() + viewH()) { dragX = mx; return true; }
        return false;
    }

    @Override
    protected void mouseClickMove(int mx, int my, int button, long time) {
        if (dragX != Integer.MIN_VALUE) { scrollBy(dragX - mx); dragX = mx; return; }
        super.mouseClickMove(mx, my, button, time);
    }

    @Override
    protected void mouseReleased(int mx, int my, int state) {
        dragX = Integer.MIN_VALUE;
        super.mouseReleased(mx, my, state);
    }

    @Override
    public void handleMouseInput() throws java.io.IOException {
        int w = org.lwjgl.input.Mouse.getEventDWheel();
        if (w != 0 && overlay == null && !inventory) { scrollBy(w > 0 ? -16 : 16); return; }
        super.handleMouseInput();
    }

    void scrollBy(int d) { scrollX = Math.max(0, Math.min(Math.max(0, CONTENT_W - viewW()), scrollX + d)); }

    // ---------------------------------------------------------------- tooltips
    static final String[] OP_KEY = {"oritech.text.augment_op.research", "oritech.text.augment_op.apply", "oritech.text.augment_op.remove", "oritech.text.augment_op.pending"};

    @Override
    void tooltips(int mx, int my, List<String> tip) {
        if (inventory) {
            if (in(mx, my, 8, 24, 16, 54)) tip.add(rf(c.data[0]) + " / " + rf(c.data[4]) + " RF");
            return;
        }
        int ex = energyX(), ey = energyY();
        if (in(mx, my, ex + 7, ey + 8, 17, 80)) { tip.add(rf(c.data[0]) + " / " + rf(c.data[4]) + " RF"); return; }
        if (in(mx, my, ex + 6, ey + 93, 19, 18)) { tip.add(I18n.format("text.oritech.load_augments.tooltip")); return; }
        if (in(mx, my, ex + 6, ey + 114, 19, 18)) { tip.add(I18n.format("text.oritech.open_inv.tooltip")); return; }
        int n = hoveredNode(mx, my);
        if (n < 0) return;
        Augments.Augment g = Augments.ALL.get(n);
        int op = operation(n);
        tip.add(raw(OP_KEY[op]).trim() + " §l" + I18n.format(g.key()));
        for (String d : desc(g)) tip.add("§7§o" + d);
        if (op == 0) {
            tip.add(I18n.format("oritech.text.augment_research_time", g.time / 20));
            tip.add(I18n.format("oritech.text.energy_cost", energyText(g.rf)));
        }
        List<String> missing = new ArrayList<>();
        if (op == 0) {
            for (String r : g.requirements) if (!a().researched.contains(r)) missing.add("§c§o" + I18n.format("oritech.text.augment." + r));
            if (!hasStation(g)) missing.add("§c" + I18n.format("oritech.text.required_station", I18n.format("tile.oritech." + g.station + ".name")));
        }
        if (!missing.isEmpty()) { tip.add("§c§l" + I18n.format("oritech.text.missing_requirements_title")); tip.addAll(missing); }
        if (Augments.ALL.get(n).scale()) tip.add("§8(no effect in 1.12)");
    }

    static List<String> desc(Augments.Augment g) {
        List<String> l = new ArrayList<>();
        for (int k = 0; k < 8; k++) {
            String key = g.key() + ".desc" + (k == 0 ? "" : "." + k);
            if (I18n.hasKey(key)) l.add(raw(key));
        }
        return l;
    }

    /** lang lines with a literal % ("50%") break String.format */
    static String raw(String key) { return net.minecraft.util.text.translation.I18n.translateToLocal(key); }

    static String name(Augments.Cost c) {
        List<ItemStack> m = c.ing.matching();
        return m.isEmpty() ? "?" : m.get(0).getDisplayName();
    }
}
