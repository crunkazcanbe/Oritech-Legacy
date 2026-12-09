package com.pride.oritech.gui;

import java.util.List;

/** Oritech OverlayWidget: a modal layer over the whole screen (dimmed background); a click outside its content dismisses it. */
public abstract class GuiOverlay {
    /** screen coordinates */
    abstract void draw(int mx, int my);

    /** true = the click was inside the overlay (keep it open) */
    abstract boolean click(int mx, int my, int button);

    void scroll(int dir) {}

    void tooltips(int mx, int my, List<String> tip) {}
}
