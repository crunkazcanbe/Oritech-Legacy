package com.pride.oritech.gui;

import com.pride.oritech.tile.TileAccelerator;
import net.minecraft.client.resources.I18n;

import java.util.ArrayList;
import java.util.List;

/** Oritech AcceleratorScreen: status text of the last particle event (speed, gate distance, curve distance, collision). */
public class GuiAccel extends GuiBase {
    final ContainerAccel c;

    public GuiAccel(ContainerAccel c) { super(c); this.c = c; }

    @Override net.minecraft.item.ItemStack titleIcon() { return new net.minecraft.item.ItemStack(c.tile.getWorld().getBlockState(c.tile.getPos()).getBlock()); }
    @Override String titleText() { return c.tile.getWorld().getBlockState(c.tile.getPos()).getBlock().getLocalizedName(); }

    @Override
    void drawBack(int mx, int my) {
        slot(7, 10);
        slot(7, 60);
        TileAccelerator t = c.tile;
        if (t.event == TileAccelerator.Event.ACCELERATING) item(t.activeItem, 7, 34, 16);
        texture(tex("modular/particle_background_arrow.png"), 3, 27, 24, 30, 24, 30);
        List<String> l = lines();
        // AcceleratorScreen: bold black title (left while waiting), right-aligned black value, wrapped dark grey status
        String title = "\u00a7l" + l.get(0);
        if (t.event == TileAccelerator.Event.IDLE) text(title, 34, 15, 0x000000);
        else center(title, 34, 15, 126, 0x000000);
        if (l.size() > 1) right(l.get(1), 37, 40, 133, 0x000000);
        int y = 52;
        for (int i = 2; i < l.size(); i++)
            for (String w : fontRenderer.listFormattedStringToWidth(l.get(i), 133)) { right(w, 37, y, 133, 0x555555); y += 9; }
    }

    List<String> lines() {
        TileAccelerator t = c.tile;
        List<String> l = new ArrayList<>();
        String bp = t.eventPos.getX() + " " + t.eventPos.getY() + " " + t.eventPos.getZ();
        switch (t.event) {
            case IDLE:
                l.add(I18n.format("text.oritech.accelerator.ui.waiting." + (int) (t.getWorld().getTotalWorldTime() / 20 % 3)));
                l.add(I18n.format("text.oritech.accelerator.ui.waiting"));
                break;
            case ERROR:
                l.add(I18n.format("text.oritech.accelerator.ui.error"));
                l.add(I18n.format("text.oritech.accelerator.ui.nogate"));
                add(l, I18n.format("text.oritech.accelerator.ui.nogate.more"));
                break;
            case ACCELERATING:
                l.add(I18n.format("text.oritech.accelerator.ui.accelerating"));
                l.add(I18n.format("text.oritech.accelerator.ui.accelerating.speed", t.eventSpeed));
                add(l, I18n.format("text.oritech.accelerator.ui.accelerating.stats", String.format("%.1f", TileAccelerator.maxGateDist(t.eventSpeed)),
                        String.format("%.1f", TileAccelerator.requiredBendDist(t.eventSpeed))));
                break;
            case COLLIDED:
                l.add(I18n.format("text.oritech.accelerator.ui.collision"));
                l.add(I18n.format("text.oritech.accelerator.ui.collision.stats", t.eventSpeed));
                l.add(I18n.format("text.oritech.accelerator.ui.collision.position", bp));
                break;
            case EXITED_FAST:
                l.add(I18n.format("text.oritech.accelerator.ui.exited"));
                l.add(I18n.format("text.oritech.accelerator.ui.accelerating.speed", t.eventSpeed));
                add(l, I18n.format("text.oritech.accelerator.ui.exited.stats", bp, String.format("%.1f", TileAccelerator.requiredBendDist(t.eventSpeed)),
                        String.format("%.1f", t.eventBend)));
                break;
            case EXITED_NO_GATE:
                l.add(I18n.format("text.oritech.accelerator.ui.exited"));
                l.add(I18n.format("text.oritech.accelerator.ui.accelerating.speed", t.eventSpeed));
                add(l, I18n.format("text.oritech.accelerator.ui.exited.nogate", bp, String.format("%.1f", TileAccelerator.maxGateDist(t.eventSpeed))));
                break;
        }
        return l;
    }

    static void add(List<String> l, String s) { for (String p : s.split("\\\\n|\n")) l.add(p); }

    @Override void tooltips(int mx, int my, List<String> tip) {}
}
