package com.pride.oritech.gui;

import com.pride.oritech.tile.TileAccelerator;
import net.minecraft.client.resources.I18n;

import java.util.ArrayList;
import java.util.List;

/** Oritech AcceleratorScreen: status text of the last particle event (speed, gate distance, curve distance, collision). */
public class GuiAccel extends GuiBase {
    final ContainerAccel c;

    public GuiAccel(ContainerAccel c) { super(c); this.c = c; }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        background();
        slot(7, 10);
        slot(7, 60);
        inset(guiLeft + 30, guiTop + 6, 138, 72);
    }

    List<String> lines() {
        TileAccelerator t = c.tile;
        List<String> l = new ArrayList<>();
        String bp = t.eventPos.getX() + " " + t.eventPos.getY() + " " + t.eventPos.getZ();
        switch (t.event) {
            case IDLE:
                l.add(I18n.format("text.oritech.accelerator.ui.waiting." + (int) (t.getWorld().getTotalWorldTime() / 10 % 3)));
                l.add(I18n.format("text.oritech.accelerator.ui.waiting"));
                break;
            case ERROR: l.add(I18n.format("text.oritech.accelerator.ui.error")); l.add(I18n.format("text.oritech.accelerator.ui.nogate")); break;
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
                add(l, I18n.format("text.oritech.accelerator.ui.exited.stats", bp, String.format("%.1f", t.eventBend),
                        String.format("%.1f", TileAccelerator.requiredBendDist(t.eventSpeed))));
                break;
            case EXITED_NO_GATE:
                l.add(I18n.format("text.oritech.accelerator.ui.exited"));
                add(l, I18n.format("text.oritech.accelerator.ui.exited.nogate", bp, String.format("%.1f", TileAccelerator.maxGateDist(t.eventSpeed))));
                l.add(I18n.format("text.oritech.accelerator.ui.nogate.more").replace("\\n", " "));
                break;
        }
        return l;
    }

    static void add(List<String> l, String s) { for (String p : s.split("\\\\n|\n")) l.add(p); }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        int y = 10;
        for (String s : lines()) for (String w : fontRenderer.listFormattedStringToWidth(s, 132)) { fontRenderer.drawString(w, 34, y, 0xFFFFFF, true); y += 10; }
    }

    @Override void tooltips(int mx, int my, List<String> tip) {}
}
