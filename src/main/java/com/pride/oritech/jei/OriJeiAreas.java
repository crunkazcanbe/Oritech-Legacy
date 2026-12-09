package com.pride.oritech.jei;

import com.pride.oritech.gui.GuiBase;
import mezz.jei.api.gui.IAdvancedGuiHandler;

import java.awt.Rectangle;
import java.util.List;

/** keeps JEI's item list clear of the Oritech title tab, Details side panel and "?" button */
public class OriJeiAreas implements IAdvancedGuiHandler<GuiBase> {
    @Override public Class<GuiBase> getGuiContainerClass() { return GuiBase.class; }
    @Override public List<Rectangle> getGuiExtraAreas(GuiBase g) { return g.getExtraAreas(); }
}
