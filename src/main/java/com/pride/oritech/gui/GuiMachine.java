package com.pride.oritech.gui;

import com.pride.oritech.MachineDef;
import com.pride.oritech.Oritech;
import com.pride.oritech.tile.TileAddon;
import com.pride.oritech.tile.TileMachine;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Oritech OritechMachineScreen + UpgradableOritechScreen (+ EnchanterScreen, CatalystScreen, DroneScreen, EnergyStorageScreen)
 * for every TileMachine: title tab, slots, energy bar, core quality rings, progress arrow, fluid gauges, the "Details" side
 * panel (speed, efficiency, chambers, options, steam, redstone, Addons button) and the addon overlay.
 */
public class GuiMachine extends GuiBase {
    final ContainerMachine c;
    final TileMachine t;
    final EnergyStats stats = new EnergyStats();
    boolean showOutput;
    String lastDroneStatus;

    public GuiMachine(ContainerMachine c) {
        super(c);
        this.c = c;
        this.t = c.tile;
        lastDroneStatus = t.drone == null ? "" : t.drone.status;
    }

    MachineDef.Kind kind() { return t.def.kind; }

    @Override ItemStack titleIcon() { Block b = Oritech.MACHINES.get(t.def.name); return b == null ? ItemStack.EMPTY : new ItemStack(b); }
    @Override String titleText() { return I18n.format("tile.oritech." + t.def.name + ".name"); }

    boolean upgradable() { return t.def.addons.length > 0; }

    /** ScreenProvider.getEnergyConfiguration per block entity */
    int[] energyBar() {
        if (t.def == MachineDef.ATOMIC_FORGE || t.def == MachineDef.ENCHANTER || t.def == MachineDef.CATALYST || t.def == MachineDef.REFINERY)
            return new int[]{8, 7, 18, 71};
        if (kind() == MachineDef.Kind.STORAGE) return new int[]{8, 24, 17, 54};
        if (kind() == MachineDef.Kind.POLE) return new int[]{8, 6, 18, 72};
        return new int[]{8, 24, 16, 54};
    }

    int[] arrowPos() {
        if (t.def == MachineDef.ENCHANTER) return new int[]{73, 58};
        if (t.def.isGenerator()) return t.def.in == 0 ? new int[]{80, 35} : new int[]{74, 45};
        return new int[]{80, 35};
    }

    boolean showArrow() {
        MachineDef.Kind k = kind();
        return k != MachineDef.Kind.STORAGE && k != MachineDef.Kind.GEN_SOLAR && k != MachineDef.Kind.TREEFELLER && k != MachineDef.Kind.POLE && k != MachineDef.Kind.CATALYST && k != MachineDef.Kind.DRONE;
    }

    boolean fluidAddon() { return (c.data[5] & 1) != 0; }
    boolean boiler() { return (c.data[5] & 2) != 0; }

    /** visible tank gauges: {tank index, x, y, w, h} */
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

    // ---------------------------------------------------------------- details panel (OritechMachineScreen.buildExtensionPanel)
    static final int P_X = 166, P_Y = 8, P_W = 85, CX = P_X + 7 + 4 + 3, CY0 = P_Y + 7 + 4;
    /** row: {kind 0 label / 1 separator / 2 addons button / 3 redstone torch + level, y}, text, tooltip */
    final List<Object[]> rows = new ArrayList<>();
    int insetH, panelH;

    boolean showDetails() {
        MachineDef.Kind k = kind();
        return k != MachineDef.Kind.CHARGER && k != MachineDef.Kind.POLE && k != MachineDef.Kind.AUGMENTER && k != MachineDef.Kind.ENCHANTER
                && k != MachineDef.Kind.CATALYST;
    }

    void buildRows() {
        rows.clear();
        int cy = CY0;
        cy = row(cy, 0, tr("title.oritech.details"), null, 10);
        if (t.def == MachineDef.REFINERY) cy = row(cy, 0, "▣: " + c.data[6], tr("tooltip.oritech.refinery_module_count"), 10);
        if (upgradable()) {
            cy = row(cy, 1, null, null, 1);
            int speed = Math.round(Math.round(100000f / Math.max(1, c.data[7])) / 5f) * 5;
            float eff = c.data[8] / 1000f;
            String effText = "100";
            if (eff > 1.03f) effText = "-" + Math.round((eff - 1) * 100 / 5f) * 5;
            else if (eff < 0.97f) effText = "+" + Math.round(((1f / eff) - 1) * 100 / 5f) * 5;
            cy = row(cy, 0, tr("title.oritech.machine_speed", speed), tr("tooltip.oritech.machine_speed"), 10);
            cy = row(cy, 0, tr("title.oritech.machine_efficiency", effText), tr("tooltip.oritech.machine_efficiency"), 10);
            if (c.data[9] > 0) cy = row(cy, 0, tr("title.oritech.chambers", c.data[9]), tr("tooltip.oritech.chambers"), 10);
            if (t.def == MachineDef.PULVERIZER || t.def == MachineDef.FRAGMENT_FORGE)
                cy = row(cy, 0, tr("title.oritech.machine_option_enabled"), tr("tooltip.oritech.pulverizer_dust_combine"), 10);
            if (boiler()) cy = row(cy, 0, tr("title.oritech.steam_production", c.data[10]), tr("tooltip.oritech.steam_production"), 10);
            cy = row(cy, 2, tr("button.oritech.machine.addons"), null, 14);
        }
        TileAddon.Control ctl = control();
        if (ctl != null) {
            cy = row(cy, 1, null, null, 1);
            rows.add(new Object[]{3, cy - 1, null, null});
            cy = row(cy, 4, tr("text.oritech.redstone_power", ctl.isPowered ? 15 : 0), null, 10);
        }
        int contentH = Math.max(0, cy - CY0 - 4);
        insetH = contentH + 8;
        panelH = insetH + 14;
    }

    int row(int cy, int kind, String text, String tip, int h) {
        rows.add(new Object[]{kind, cy, text, tip});
        return cy + h + 4;
    }

    TileAddon.Control control() {
        for (BlockPos p : t.addonPos) {
            net.minecraft.tileentity.TileEntity te = t.getWorld().getTileEntity(p);
            if (te instanceof TileAddon.Control) return (TileAddon.Control) te;
        }
        return null;
    }

    @Override
    void drawBehind(int mx, int my) {
        if (!showDetails()) return;
        buildRows();
        nine(PANEL, P_X, P_Y, P_W, panelH);
        inset(P_X + 7, P_Y + 7, P_W - 14, insetH);
    }

    void drawDetails(int mx, int my) {
        if (!showDetails()) return;
        for (Object[] r : rows) {
            int k = (int) r[0], y = (int) r[1];
            String s = (String) r[2];
            if (k == 0 && s.startsWith("\u26CF")) { // 1.12 fonts lack the pickaxe glyph: draw the item instead
                String rest = s.substring(1).trim();
                int w = 10 + fontRenderer.getStringWidth(rest), x0 = CX + (60 - w) / 2;
                GlStateManager.pushMatrix();
                item(new ItemStack(net.minecraft.init.Items.IRON_PICKAXE), x0 - 1, y - 2, 11);
                GlStateManager.popMatrix();
                text(rest, x0 + 10, y, BRIGHT);
            } else if (k == 0) center(s, CX, y, 60, BRIGHT);
            else if (k == 4) center(s, CX + 10, y + 1, 50, BRIGHT);
            else if (k == 1) separator(CX, y, k == 1 && rows.indexOf(r) + 1 < rows.size() && (int) rows.get(rows.indexOf(r) + 1)[0] == 3 ? 63 : 60);
            else if (k == 2) button(CX + 5, y, 50, 14, s, false, true, DARK, mx, my, 0, 2);
            else if (k == 3) item(new ItemStack(Blocks.REDSTONE_TORCH), CX - 2, y - 5, 16); // BlockWidget(-3, -7, 20)
        }
    }

    @Override
    List<Rectangle> extraAreas() {
        List<Rectangle> l = super.extraAreas();
        if (showDetails()) l.add(new Rectangle(guiLeft + P_X, guiTop + P_Y, P_W, Math.max(panelH, 40)));
        return l;
    }

    // ---------------------------------------------------------------- drawing
    @Override
    void drawBack(int mx, int my) {
        for (int[] s : t.def.slots) slot(s[0], s[1]);
        int[] e = energyBar();
        if (t.def == MachineDef.CATALYST) {
            soulBar(e);
            texture(tex("modular/book_slot_background.png"), t.def.slots[0][0] + 1, t.def.slots[0][1] + 1, 16, 16, 16, 16);
        } else energy(e[0], e[1], e[2], e[3], c.data[0], c.data[4]);
        if (upgradable()) core(e[0] - 5, e[1] - 23, t.coreQuality);
        if (showArrow()) { int[] a = arrowPos(); arrow(a[0], a[1], c.data[2] <= 0 ? 0 : c.data[1] / (float) c.data[2]); }
        for (int[] b : bars()) fluid(b[1], b[2], b[3], b[4], c.fluid(b[0]), c.amount(b[0]), capacity(b[0]));
        drawDetails(mx, my);
        if (t.def == MachineDef.ENCHANTER) drawEnchanter(mx, my);
        if (kind() == MachineDef.Kind.STORAGE) drawStorageStats(mx, my);
    }

    void soulBar(int[] e) {
        GlStateManager.color(1, 1, 1, 1);
        bind(COMPONENTS_SOULS);
        int x = guiLeft + e[0], y = guiTop + e[1], w = e[2], h = e[3];
        drawScaledCustomSizeModalRect(x, y, 24, 0, 24, 96, w, h, 98, 96);
        float f = t.arcane.maxSouls <= 0 ? 0 : Math.min(1f, t.arcane.souls / (float) t.arcane.maxSouls);
        int fh = (int) (h * f);
        if (fh > 0) { int srcY = 96 - (int) (96 * f); drawScaledCustomSizeModalRect(x, y + h - fh, 0, srcY, 24, 96 - srcY, w, fh, 98, 96); }
    }

    @Override
    void drawFront(int mx, int my) {
        if (t.def == MachineDef.CATALYST) {
            int cost = t.arcane.displayedCost();
            if (cost > 0) text(tr("message.oritech.catalyst.cost", cost), 56, 58, 0x000000);
            text(tr("title.oritech.catalyst." + stability()), 101, 39, 0x000000);
        }
    }

    /** CatalystScreen.getStabilizationTitle */
    String stability() {
        int cur = t.arcane.souls, base = com.pride.oritech.tile.ArcaneLogic.BASE_SOULS, max = t.arcane.maxSouls, free = max - cur;
        if (max - base > 0 && cur >= base) return free > 5 ? "stabilized" : free > 0 ? "semi_stable" : "unstable";
        return free > 0 && free <= 5 ? "semi_stable" : "stable";
    }

    // ---------------------------------------------------------------- energy storage (EnergyStorageScreen)
    @Override
    public void updateScreen() {
        super.updateScreen();
        stats.sample(c.data[0]);
        if (t.drone != null && !t.drone.status.equals(lastDroneStatus)) {
            lastDroneStatus = t.drone.status;
            if (!lastDroneStatus.isEmpty()) overlay = new DroneMessage(this, I18n.format(lastDroneStatus).replace("\\n", "\n"));
        }
    }

    void drawStorageStats(int mx, int my) {
        int px = 74;
        toggle(px, 5, showOutput, in(mx, my, px, 5, 30, 16), tr("title.oritech.item_filter.toggle_energy_statistics"));
        if (!showOutput) {
            inset(px, 23, 94, 56);
            text(tr("title.oritech.energy.inLastTick", energyText(stats.lastIn())), px + 6, 29, BRIGHT);
            text(tr("title.oritech.energy.inAvgSecond", energyText(stats.avg(stats.in))), px + 6, 41, BRIGHT);
            text(tr("title.oritech.energy.inPeak", energyText(stats.peak(stats.in))), px + 6, 53, BRIGHT);
            text(tr("title.oritech.energy.inSources", stats.lastIn() > 0 ? 1 : 0), px + 6, 65, BRIGHT);
        } else {
            inset(px, 23, 94, 44);
            text(tr("title.oritech.energy.outLastTick", energyText(stats.lastOut())), px + 6, 29, BRIGHT);
            text(tr("title.oritech.energy.outAvgSecond", energyText(stats.avg(stats.out))), px + 6, 41, BRIGHT);
            text(tr("title.oritech.energy.outPeak", energyText(stats.peak(stats.out))), px + 6, 53, BRIGHT);
        }
    }

    // ---------------------------------------------------------------- enchanter (EnchanterScreen)
    List<Enchantment> choices() {
        List<Enchantment> l = new ArrayList<>();
        ItemStack in = t.inv.get(0);
        if (in.isEmpty()) return l;
        for (Enchantment e : Enchantment.REGISTRY) if (e.canApply(in)) l.add(e);
        return l;
    }

    String enchanterLabel() {
        if (t.inv.get(0).isEmpty()) return tr("message.oritech.enchanter.insert_item");
        Enchantment e = t.arcane.selectedEnchantment();
        return e == null ? tr("tooltip.oritech.enchanter_selection") : I18n.format(e.getName());
    }

    void drawEnchanter(int mx, int my) {
        boolean active = !choices().isEmpty();
        String l = fontRenderer.trimStringToWidth(enchanterLabel(), 106);
        button(40, 33, 110, 20, l, true, active, BRIGHT, mx, my, 0, 0);
        if (t.arcane.required >= 0 && t.arcane.selected >= 0)
            center("§8" + I18n.format("title.oritech.enchanter.catalysts", t.arcane.available, t.arcane.required), 40, 20, 110, DARK);
    }

    ItemStack lastEnchantItem = ItemStack.EMPTY;

    @Override
    public void drawScreen(int mx, int my, float pt) {
        if (t.def == MachineDef.ENCHANTER) { // EnchanterScreen.onStackChanged: a new item with nothing chosen opens the list
            ItemStack s = t.inv.get(0);
            if (!ItemStack.areItemStacksEqual(s, lastEnchantItem)) {
                lastEnchantItem = s.copy();
                if (!s.isEmpty() && t.arcane.selectedEnchantment() == null && !choices().isEmpty()) overlay = new EnchantList(this);
                else if (s.isEmpty() && overlay instanceof EnchantList) overlay = null;
            }
        }
        super.drawScreen(mx, my, pt);
    }

    void selectEnchantment(int id) { send(id); }

    @Override
    boolean clicked(int mx, int my, int button) {
        if (button != 0) return false;
        if (t.def == MachineDef.ENCHANTER && in(mx, my, 40, 33, 110, 20) && !choices().isEmpty()) {
            click();
            selectEnchantment(-1);
            overlay = new EnchantList(this);
            return true;
        }
        if (kind() == MachineDef.Kind.STORAGE && in(mx, my, 74, 5, 30, 16)) { click(); showOutput = !showOutput; return true; }
        if (showDetails()) for (Object[] r : rows)
            if ((int) r[0] == 2 && in(mx, my, CX + 5, (int) r[1], 50, 14)) { click(); overlay = new AddonList(this); return true; }
        return false;
    }

    // ---------------------------------------------------------------- tooltips
    @Override
    void tooltips(int mx, int my, List<String> tip) {
        int[] e = energyBar();
        if (in(mx, my, e[0], e[1], e[2], e[3])) {
            if (t.def == MachineDef.CATALYST) tip.add(I18n.format("tooltip.oritech.spawner.collected_souls", t.arcane.souls, t.arcane.maxSouls));
            else {
                tip.add(rf(c.data[0]) + " / " + rf(c.data[4]) + " RF");
                tip.add((t.def.isGenerator() ? "+" : "-") + rf(c.data[3] == 1 ? c.data[10] : 0) + " RF/t");
            }
            return;
        }
        if (upgradable() && in(mx, my, e[0] - 5, e[1] - 23, 25, 25)) {
            String q = I18n.format("tooltip.oritech.machine.quality", (int) t.coreQuality, String.format("%.2f", t.coreQuality));
            tip.addAll(Arrays.asList(q.split("\\\\n|\n")));
            return;
        }
        int[] a = arrowPos();
        if (showArrow() && in(mx, my, a[0], a[1], 29, 16) && c.data[2] > 0)
            tip.add(t.def.isGenerator() ? I18n.format("tooltip.oritech.legacy.burn", c.data[1] / 20, c.data[2] / 20)
                    : I18n.format("tooltip.oritech.legacy.progress", c.data[1], c.data[2]));
        for (int[] b : bars())
            if (in(mx, my, b[1], b[2], b[3], b[4])) {
                Fluid fl = c.fluid(b[0]);
                tip.add(fl == null ? "Empty" : new FluidStack(fl, 1).getLocalizedName());
                tip.add(rf(c.amount(b[0])) + " / " + rf(capacity(b[0])) + " mB");
            }
        if (showDetails()) for (Object[] r : rows)
            if ((int) r[0] == 0 && r[3] != null && in(mx, my, CX, (int) r[1], 60, 10)) tip.addAll(Arrays.asList(((String) r[3]).split("\\\\n|\n")));
    }
}
