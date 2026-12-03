package com.pride.oritech.gui;

import com.pride.oritech.MachineDef;
import com.pride.oritech.tile.TileMachine;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

public class GuiMachine extends GuiBase {
    final ContainerMachine c;
    final TileMachine t;

    public GuiMachine(ContainerMachine c) {
        super(c);
        this.c = c;
        this.t = c.tile;
    }

    int[] arrowPos() {
        if (t.def == MachineDef.ENCHANTER) return new int[]{73, 58};
        if (t.def.isGenerator()) return t.def.in == 0 ? new int[]{80, 35} : new int[]{74, 45};
        return new int[]{80, 35};
    }

    boolean fluidAddon() { return (c.data[5] & 1) != 0; }
    boolean boiler() { return (c.data[5] & 2) != 0; }

    /** visible tank bars: {tank index, x, y, w, h} */
    List<int[]> bars() {
        List<int[]> l = new ArrayList<>();
        boolean show = t.def.tanks.length > 0 && (t.def != MachineDef.CENTRIFUGE && t.def != MachineDef.DRONE_PORT || fluidAddon());
        if (show) {
            int n = t.def.tanks.length;
            if (t.def == MachineDef.REFINERY) n = 2 + c.data[6]; // module tanks appear with their modules
            for (int i = 0; i < n && i < t.def.tankGui.length; i++) {
                int[] p = t.def.tankGui[i];
                l.add(p[1] == 6 ? new int[]{i, p[0], 6, 21, 74} : new int[]{i, p[0], p[1], 12, 54});
            }
        }
        if (boiler()) { l.add(new int[]{4, 30, 24, 12, 54}); l.add(new int[]{5, 46, 24, 12, 54}); }
        return l;
    }

    int capacity(int tank) {
        net.minecraftforge.fluids.FluidTank ft = ContainerMachine.tankAt(t, tank);
        return ft == null ? 1 : ft.getCapacity();
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        background();
        for (int[] s : t.def.slots) slot(s[0], s[1]);
        energy(8, 24, 16, 54, c.data[0], c.data[4]);
        int[] a = arrowPos();
        if (t.def.kind != MachineDef.Kind.STORAGE && t.def.kind != MachineDef.Kind.GEN_SOLAR && t.def.kind != MachineDef.Kind.CATALYST && t.def.kind != MachineDef.Kind.DRONE)
            arrow(a[0], a[1], c.data[2] <= 0 ? 0 : c.data[1] / (float) c.data[2]);
        for (int[] b : bars()) fluidBar(b[0], b[1], b[2], b[3], b[4]);
    }

    void fluidBar(int tank, int x, int y, int w, int h) {
        inset(guiLeft + x, guiTop + y, w, h);
        int amount = c.amount(tank);
        Fluid fl = c.fluid(tank);
        if (fl == null || amount <= 0) return;
        FluidStack fs = new FluidStack(fl, amount);
        TextureAtlasSprite sp = mc.getTextureMapBlocks().getAtlasSprite(fl.getStill(fs).toString());
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        int fh = Math.max(1, (int) ((long) h * amount / capacity(tank)));
        int col = fl.getColor(fs);
        GlStateManager.color((col >> 16 & 255) / 255f, (col >> 8 & 255) / 255f, (col & 255) / 255f, 1);
        for (int yy = 0; yy < fh; yy += 16)
            for (int xx = 0; xx < w; xx += 16)
                drawTexturedModalRect(guiLeft + x + xx, guiTop + y + h - Math.min(fh, yy + 16), sp, Math.min(16, w - xx), Math.min(16, fh - yy));
        GlStateManager.color(1, 1, 1, 1);
    }

    // ---------------------------------------------------------------- enchanter (Oritech EnchanterScreen: pick an enchantment)
    int page;

    List<net.minecraft.enchantment.Enchantment> choices() {
        List<net.minecraft.enchantment.Enchantment> l = new ArrayList<>();
        net.minecraft.item.ItemStack in = t.inv.get(0).isEmpty() ? t.inv.get(1) : t.inv.get(0);
        if (in.isEmpty()) return l;
        for (net.minecraft.enchantment.Enchantment e : net.minecraft.enchantment.Enchantment.REGISTRY) if (e.canApply(in)) l.add(e);
        return l;
    }

    static final int PER_PAGE = 6;

    @Override
    public void initGui() {
        super.initGui();
        buttonList.clear();
        if (t.def != MachineDef.ENCHANTER) return;
        for (int i = 0; i < PER_PAGE; i++) buttonList.add(new net.minecraft.client.gui.GuiButton(i, guiLeft + 30 + (i % 2) * 70, guiTop + 16 + (i / 2) * 13, 68, 12, ""));
        buttonList.add(new net.minecraft.client.gui.GuiButton(100, guiLeft + 150, guiTop + 3, 10, 10, "<"));
        buttonList.add(new net.minecraft.client.gui.GuiButton(101, guiLeft + 161, guiTop + 3, 10, 10, ">"));
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (t.def != MachineDef.ENCHANTER) return;
        List<net.minecraft.enchantment.Enchantment> l = choices();
        int pages = Math.max(1, (l.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.min(page, pages - 1);
        for (net.minecraft.client.gui.GuiButton b : buttonList) {
            if (b.id >= PER_PAGE) { b.visible = pages > 1; continue; }
            int idx = page * PER_PAGE + b.id;
            b.visible = idx < l.size();
            if (!b.visible) continue;
            net.minecraft.enchantment.Enchantment e = l.get(idx);
            String n = I18n.format(e.getName());
            if (fontRenderer.getStringWidth(n) > 62) n = fontRenderer.trimStringToWidth(n, 58) + ".";
            boolean sel = net.minecraft.enchantment.Enchantment.getEnchantmentID(e) == t.arcane.selected;
            b.displayString = (sel ? "\u00a7e" : "") + n;
        }
    }

    @Override
    protected void actionPerformed(net.minecraft.client.gui.GuiButton b) {
        if (b.id == 100) { page = Math.max(0, page - 1); return; }
        if (b.id == 101) { page++; return; }
        List<net.minecraft.enchantment.Enchantment> l = choices();
        int idx = page * PER_PAGE + b.id;
        if (idx < l.size()) mc.playerController.sendEnchantPacket(inventorySlots.windowId, net.minecraft.enchantment.Enchantment.getEnchantmentID(l.get(idx)));
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        String name = I18n.format("tile.oritech." + t.def.name + ".name");
        fontRenderer.drawString(name, (xSize - fontRenderer.getStringWidth(name)) / 2, 6, 0x404040);
        if (t.def == MachineDef.ENCHANTER) {
            net.minecraft.enchantment.Enchantment e = t.arcane.selectedEnchantment();
            String line = e == null ? I18n.format("tooltip.oritech.enchanter_selection")
                    : t.arcane.required < 0 ? I18n.format(e.getName()) : I18n.format("title.oritech.enchanter.catalysts", t.arcane.available, t.arcane.required);
            fontRenderer.drawString(line, 30, 75, 0x404040);
            return;
        }
        if (t.drone != null) {
            String st = t.drone.status.isEmpty() ? (t.drone.target == null ? "Insert a target designator" : "Target: " + t.drone.target.getX() + " " + t.drone.target.getY() + " " + t.drone.target.getZ())
                    : I18n.format(t.drone.status).split("\\\\n|\n")[0];
            GlStateManager.pushMatrix();
            GlStateManager.scale(0.6, 0.6, 1);
            fontRenderer.drawString(st, (int) (46 / 0.6), (int) (74 / 0.6), 0x404040);
            GlStateManager.popMatrix();
            return;
        }
        if (t.def == MachineDef.CATALYST) {
            fontRenderer.drawString(I18n.format("tooltip.oritech.spawner.collected_souls", t.arcane.souls, t.arcane.maxSouls), 98, 30, 0x404040);
            int cost = t.arcane.displayedCost();
            if (cost > 0) fontRenderer.drawString("Cost: " + cost, 98, 42, 0x404040);
            String st = t.arcane.souls > t.arcane.maxSouls ? "unstable" : t.arcane.maxSouls > com.pride.oritech.tile.ArcaneLogic.BASE_SOULS ? "stabilized"
                    : t.arcane.souls > t.arcane.maxSouls * 0.8 ? "semi_stable" : "stable";
            fontRenderer.drawString(I18n.format("tooltip.oritech.catalyst_" + st), 98, 54, st.equals("unstable") ? 0xAA0000 : 0x404040);
            return;
        }
        // addon summary (Oritech shows these in its side panel)
        List<String> parts = new ArrayList<>();
        if (c.data[7] != 1000) parts.add(String.format("Speed %d%%", Math.round(100000f / c.data[7])));
        if (c.data[8] != 1000) parts.add(String.format("Energy %d%%", Math.round(c.data[8] / 10f)));
        if (c.data[9] > 0) parts.add("+" + c.data[9] + " chamber");
        if (t.extraCapacity > 0) parts.add(String.format("%,d RF max", c.data[4]));
        if (t.def == MachineDef.REFINERY) parts.add("Modules " + c.data[6] + "/2");
        if (boiler()) parts.add("Steam boiler");
        if (!parts.isEmpty()) {
            String s = String.join("  ", parts);
            GlStateManager.pushMatrix();
            GlStateManager.scale(0.6, 0.6, 1); // in the gap between the bars and the player inventory
            fontRenderer.drawString(s, (int) (8 / 0.6), (int) (79 / 0.6), 0x404040);
            GlStateManager.popMatrix();
        }
    }

    @Override
    void tooltips(int mx, int my, List<String> tip) {
        if (in(mx, my, 8, 24, 16, 54)) {
            tip.add(rf(c.data[0]) + " / " + rf(c.data[4]) + " RF");
            tip.add((t.def.isGenerator() ? "+" : "-") + rf(c.data[3] == 1 ? c.data[10] : 0) + " RF/t");
        }
        int[] a = arrowPos();
        if (in(mx, my, a[0], a[1], 29, 16) && c.data[2] > 0)
            tip.add(t.def.isGenerator() ? I18n.format("tooltip.oritech.legacy.burn", c.data[1] / 20, c.data[2] / 20)
                    : I18n.format("tooltip.oritech.legacy.progress", c.data[1], c.data[2]));
        for (int[] b : bars())
            if (in(mx, my, b[1], b[2], b[3], b[4])) {
                Fluid fl = c.fluid(b[0]);
                String role = b[0] == 0 ? "In" : b[0] == 4 ? "Water" : b[0] == 5 ? "Steam" : "Out";
                tip.add(role + ": " + (fl == null ? "-" : new FluidStack(fl, 1).getLocalizedName()) + " " + rf(c.amount(b[0])) + " / " + rf(capacity(b[0])) + " mB");
            }
    }
}
