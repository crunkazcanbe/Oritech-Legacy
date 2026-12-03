package com.pride.oritech.gui;

import com.pride.oritech.augment.Augments;
import com.pride.oritech.tile.AugmentLogic;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Oritech augment screen, compact: augment list (research state colours) on the left, the selected augment's text, costs and
 * station on the right, buttons research / apply / remove / toggle. Operations go through the vanilla enchant packet.
 */
public class GuiAugment extends GuiBase {
    final ContainerMachine c;
    int scroll, sel = -1;
    static final int ROWS = 5;

    public GuiAugment(ContainerMachine c) { super(c); this.c = c; }

    AugmentLogic a() { return c.tile.augment; }
    boolean installed(int i) { return (c.data[ContainerMachine.AUG] >> i & 1) != 0; }
    boolean disabled(int i) { return (c.data[ContainerMachine.AUG + 1] >> i & 1) != 0; }

    @Override
    public void initGui() {
        super.initGui();
        buttonList.clear();
        String[] n = {"oritech.text.augment_op.research", "oritech.text.augment_op.apply", "oritech.text.augment_op.remove", "Toggle"};
        for (int i = 0; i < 4; i++) buttonList.add(new GuiButton(i, guiLeft + 100 + (i % 2) * 36, guiTop + 54 + (i / 2) * 13, 35, 12, I18n.format(n[i]).trim()));
        buttonList.add(new GuiButton(10, guiLeft + 82, guiTop + 16, 10, 10, "^"));
        buttonList.add(new GuiButton(11, guiLeft + 82, guiTop + 44, 10, 10, "v"));
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        Augments.Augment s = sel >= 0 && sel < Augments.ALL.size() ? Augments.ALL.get(sel) : null;
        for (GuiButton b : buttonList) {
            if (b.id >= 10) continue;
            b.visible = s != null;
            if (s == null) continue;
            boolean res = a().researched.contains(s.name);
            if (b.id == 0) b.enabled = !res && !a().busy(s.name) && a().requirementsMet(s);
            if (b.id == 1) b.enabled = res && !installed(sel);
            if (b.id == 2) b.enabled = installed(sel);
            if (b.id == 3) b.enabled = installed(sel) && (s.toggleable || "portal".equals(s.custom));
        }
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        if (b.id == 10) { scroll = Math.max(0, scroll - 1); return; }
        if (b.id == 11) { scroll = Math.min(Math.max(0, Augments.ALL.size() - ROWS), scroll + 1); return; }
        if (sel >= 0) mc.playerController.sendEnchantPacket(inventorySlots.windowId, sel * 4 + b.id);
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws java.io.IOException {
        super.mouseClicked(mx, my, button);
        for (int r = 0; r < ROWS; r++) if (in(mx, my, 8, 16 + r * 9, 72, 9) && scroll + r < Augments.ALL.size()) sel = scroll + r;
    }

    @Override
    public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int w = org.lwjgl.input.Mouse.getEventDWheel();
        if (w != 0) scroll = Math.max(0, Math.min(Math.max(0, Augments.ALL.size() - ROWS), scroll + (w > 0 ? -1 : 1)));
    }

    int color(int i) {
        Augments.Augment s = Augments.ALL.get(i);
        if (installed(i)) return disabled(i) ? 0x888800 : 0x00AA00;
        if (a().busy(s.name)) return 0xAA6600;
        if (a().researched.contains(s.name)) return 0x2255CC;
        return a().requirementsMet(s) ? 0x404040 : 0x999999;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        background();
        for (int[] s : c.tile.def.slots) slot(s[0], s[1]);
        inset(guiLeft + 7, guiTop + 15, 74, 46);
        inset(guiLeft + 95, guiTop + 15, 74, 37);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        String name = I18n.format("tile.oritech.augment_application_block.name");
        fontRenderer.drawString(name, 8, 5, 0x404040);
        for (int r = 0; r < ROWS && scroll + r < Augments.ALL.size(); r++) {
            int i = scroll + r;
            String n = fontRenderer.trimStringToWidth(I18n.format(Augments.ALL.get(i).key()), 72);
            if (i == sel) drawRect(8, 16 + r * 9, 80, 25 + r * 9, 0xFFC6C6C6);
            fontRenderer.drawString(n, 9, 17 + r * 9, color(i));
        }
        List<String> lines = new ArrayList<>();
        lines.add(String.format("Stored: %,d RF", c.data[0]));
        Augments.Augment s = sel >= 0 && sel < Augments.ALL.size() ? Augments.ALL.get(sel) : null;
        if (s == null) lines.add("Pick an augment on the left");
        if (s != null) {
        lines.add(raw(s.key() + ".desc.1"));
        lines.add(I18n.format("tile.oritech." + s.station + ".name"));
        lines.add(String.format("%,d RF, %ds", s.rf, s.time / 20));
        if (s.scale()) lines.add("(no effect in 1.12)");
        if (a().busy(s.name)) lines.add(I18n.format("oritech.text.augment_op.pending").trim());
        }
        GlStateManager.pushMatrix();
        GlStateManager.scale(0.5, 0.5, 1);
        int y = 32;
        for (String l : lines) for (String w : fontRenderer.listFormattedStringToWidth(l, 140)) { if (y > 100) break; fontRenderer.drawString(w, 194, y, 0x202020); y += 9; }
        GlStateManager.popMatrix();
    }

    @Override
    void tooltips(int mx, int my, List<String> tip) {
        for (int r = 0; r < ROWS && scroll + r < Augments.ALL.size(); r++) {
            if (!in(mx, my, 8, 16 + r * 9, 72, 9)) continue;
            Augments.Augment s = Augments.ALL.get(scroll + r);
            tip.add(I18n.format(s.key()));
            for (int k = 0; k < 4; k++) if (I18n.hasKey(s.key() + ".desc" + (k == 0 ? "" : "." + k))) tip.add("§7" + raw(s.key() + ".desc" + (k == 0 ? "" : "." + k)));
            tip.add("§6" + I18n.format("oritech.text.augment_op.research").trim() + ":");
            for (Augments.Cost co : s.research) tip.add("  " + co.count + "x " + name(co));
            tip.add("§6" + I18n.format("oritech.text.augment_op.apply").trim() + ":");
            for (Augments.Cost co : s.apply) tip.add("  " + co.count + "x " + name(co));
            if (!s.requirements.isEmpty()) {
                StringBuilder b = new StringBuilder("§cNeeds: ");
                for (String q : s.requirements) b.append(I18n.format("oritech.text.augment." + q)).append(" ");
                tip.add(b.toString());
            }
        }
    }

    /** lang lines with a literal % ("50%") break String.format */
    static String raw(String key) { return net.minecraft.util.text.translation.I18n.translateToLocal(key); }

    static String name(Augments.Cost c) {
        List<ItemStack> m = c.ing.matching();
        return m.isEmpty() ? "?" : m.get(0).getDisplayName();
    }
}
