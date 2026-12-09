package com.pride.oritech.gui;

import com.pride.oritech.block.BlockAddon;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/** UpgradableOritechScreen.toggleAddonOverlay: block preview of machine + addons on top, scrollable addon details below. */
public class AddonList extends GuiOverlay {
    static final int SPEED = 0x219EBC, EFFICIENCY = 0x8ECAE6, CAPACITY = 0x023047, THROUGHPUT = 0xFFB703;
    final GuiMachine g;
    int scroll;

    AddonList(GuiMachine g) { this.g = g; }

    int cx() { return g.width / 2; }
    int cy() { return g.height / 2; }

    /** relative (to the gui) helpers take guiLeft/Top away again */
    int rx(int x) { return x - g.getGuiLeft(); }
    int ry(int y) { return y - g.getGuiTop(); }

    int contentH() { return Math.max(15, g.t.addonPos.size() * 29); }

    @Override
    void draw(int mx, int my) {
        Gui.drawRect(0, 0, g.width, g.height, 0x80000000);
        int px = cx() - 93, py = cy() - 125;
        g.nine(GuiBase.PANEL, rx(px - 4), ry(py - 4), 194, 108);
        List<ItemStack> items = new ArrayList<>();
        List<int[]> rel = new ArrayList<>();
        BlockPos o = g.t.getPos();
        int minX = 0, minY = 0, minZ = 0;
        List<BlockPos> all = new ArrayList<>(g.t.addonPos);
        all.add(o);
        for (BlockPos p : all) { minX = Math.min(minX, p.getX() - o.getX()); minY = Math.min(minY, p.getY() - o.getY()); minZ = Math.min(minZ, p.getZ() - o.getZ()); }
        for (BlockPos p : all) {
            IBlockState st = g.t.getWorld().getBlockState(p);
            items.add(new ItemStack(st.getBlock(), 1, st.getBlock().damageDropped(st)));
            rel.add(new int[]{p.getX() - o.getX() - minX, p.getY() - o.getY() - minY, p.getZ() - o.getZ() - minZ});
        }
        int maxX = 1, maxZ = 1;
        for (int[] r : rel) { maxX = Math.max(maxX, r[0] + 1); maxZ = Math.max(maxZ, r[2] + 1); }
        float drawW = Math.min(150, 60 + 18 * (maxX + maxZ));
        g.isoBlocks(items, rel, rx(px) + (int) ((186 - drawW) / 2), ry(py), drawW, 0, 62);

        int lx = cx() - 100, ly = cy() - 10;
        g.nine(GuiBase.PANEL, rx(lx - 6), ry(ly - 6), 212, 142);
        ScaledResolution sr = new ScaledResolution(g.mc);
        int f = sr.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(lx * f, (g.height - ly - 130) * f, 200 * f, 130 * f);
        int y0 = ly - scroll;
        g.inset(rx(lx), ry(y0), 194, contentH());
        if (g.t.addonPos.isEmpty()) g.text(GuiBase.tr("title.oritech.machine.no_addons"), rx(lx + 12), ry(y0 + 3), GuiBase.BRIGHT);
        int yo = y0;
        for (BlockPos p : g.t.addonPos) {
            IBlockState st = g.t.getWorld().getBlockState(p);
            Block b = st.getBlock();
            ItemStack icon = new ItemStack(b, 1, b.damageDropped(st));
            g.item(icon, rx(lx + 3), ry(yo + 3), 20);
            g.text(icon.getDisplayName(), rx(lx + 28), ry(yo + 4), GuiBase.BRIGHT);
            if (b instanceof BlockAddon) {
                BlockAddon.Def d = ((BlockAddon) b).addon;
                int sx = lx + 28, sy = yo + 17;
                int speed = Math.round((1 - d.speed) * 100), eff = Math.round((1 - d.efficiency) * 100);
                if (speed != 0) { g.text(GuiBase.tr("title.oritech.machine_speed", speed), rx(sx), ry(sy), SPEED); sx += 42; }
                if (eff != 0) { g.text(GuiBase.tr("title.oritech.machine_efficiency", eff), rx(sx), ry(sy), EFFICIENCY); sx += 42; }
                if (d.capacity > 0) { g.text(GuiBase.tr("title.oritech.machine.capacitor_added_capacity", d.capacity), rx(sx), ry(sy), CAPACITY); sx += 62; }
                if (d.insert > 0) g.text(GuiBase.tr("title.oritech.machine.capacitor_added_throughput", d.insert), rx(sx), ry(sy), THROUGHPUT);
            }
            yo += 28;
            g.separator(rx(lx), ry(yo), 192);
            yo += 1;
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    @Override
    boolean click(int mx, int my, int button) {
        boolean inPreview = mx >= cx() - 97 && mx < cx() + 97 && my >= cy() - 129 && my < cy() - 21;
        boolean inList = mx >= cx() - 106 && mx < cx() + 106 && my >= cy() - 16 && my < cy() + 126;
        return inPreview || inList;
    }

    @Override
    void scroll(int dir) { scroll = Math.max(0, Math.min(Math.max(0, contentH() - 130), scroll + dir * 16)); }

    @Override
    void tooltips(int mx, int my, List<String> tip) {
        int lx = g.width / 2 - 100, ly = g.height / 2 - 10;
        if (mx < lx || mx >= lx + 200 || my < ly || my >= ly + 130) return;
        int row = (my - ly + scroll) / 29;
        if (row < 0 || row >= g.t.addonPos.size()) return;
        int x = mx - lx - 28;
        if (my - ly + scroll - row * 29 < 15) return;
        IBlockState st = g.t.getWorld().getBlockState(g.t.addonPos.get(row));
        if (!(st.getBlock() instanceof BlockAddon)) return;
        BlockAddon.Def d = ((BlockAddon) st.getBlock()).addon;
        List<String> keys = new ArrayList<>();
        if (Math.round((1 - d.speed) * 100) != 0) keys.add("tooltip.oritech.machine_speed");
        if (Math.round((1 - d.efficiency) * 100) != 0) keys.add("tooltip.oritech.machine_efficiency");
        int i = x / 42;
        if (x >= 0 && i < keys.size()) tip.add(GuiBase.tr(keys.get(i)));
    }
}
