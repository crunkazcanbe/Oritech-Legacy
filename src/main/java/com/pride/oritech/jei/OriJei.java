package com.pride.oritech.jei;

import com.pride.oritech.MachineDef;
import com.pride.oritech.Oritech;
import com.pride.oritech.Recipes;
import com.pride.oritech.gui.GuiMachine;
import mezz.jei.api.IGuiHelper;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IDrawableAnimated;
import mezz.jei.api.gui.IDrawableStatic;
import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeCategoryRegistration;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import java.util.*;

@JEIPlugin
public class OriJei implements IModPlugin {
    /** recipe type -> machine shown as catalyst */
    /** {machine, recipe type}: centrifuge appears twice (item mode, and fluid mode with the fluid addon) */
    static final Object[][] SHOWN = {{MachineDef.PULVERIZER, "pulverizer"}, {MachineDef.FRAGMENT_FORGE, "grinder"},
            {MachineDef.ASSEMBLER, "assembler"}, {MachineDef.FOUNDRY, "foundry"}, {MachineDef.CENTRIFUGE, "centrifuge"},
            {MachineDef.CENTRIFUGE, "centrifuge_fluid"}, {MachineDef.REFINERY, "refinery"}, {MachineDef.COOLER, "cooler"},
            {MachineDef.BIO_GENERATOR, "bio_generator"}, {MachineDef.LAVA_GENERATOR, "lava_generator"},
            {MachineDef.FUEL_GENERATOR, "fuel_generator"}, {MachineDef.STEAM_ENGINE, "steam_engine"},
            {MachineDef.ATOMIC_FORGE, "atomic_forge"}, {MachineDef.DEEP_DRILL, "deep_drill"}, {MachineDef.LASER_ARM, "laser"}};
    static final int OX = 30, OY = 12;

    static String uid(String type) { return "oritech." + type; }

    @Override
    public void registerCategories(IRecipeCategoryRegistration r) {
        IGuiHelper h = r.getJeiHelpers().getGuiHelper();
        for (Object[] o : SHOWN) r.addRecipeCategories(new Cat((MachineDef) o[0], (String) o[1], h));
    }

    @Override
    public void register(IModRegistry r) {
        r.addAdvancedGuiHandlers(new OriJeiAreas());
        for (Object[] o : SHOWN) {
            MachineDef d = (MachineDef) o[0];
            String type = (String) o[1];
            List<Wrap> l = new ArrayList<>();
            for (Recipes.MachineRecipe m : Recipes.of(type)) l.add(new Wrap(d, m));
            r.addRecipes(l, uid(type));
            r.addRecipeCatalyst(new ItemStack(Oritech.MACHINES.get(d.name)), uid(type));
            if (type.equals("centrifuge_fluid"))
                r.addRecipeCatalyst(new ItemStack(net.minecraft.item.Item.getByNameOrId("oritech:machine_fluid_addon")), uid(type));
        }
        r.addRecipeCatalyst(new ItemStack(Oritech.MACHINES.get(MachineDef.POWERED_FURNACE.name)), VanillaRecipeCategoryUid.SMELTING);
        r.addRecipeCatalyst(new ItemStack(Oritech.MACHINES.get(MachineDef.BASIC_GENERATOR.name)), VanillaRecipeCategoryUid.FUEL);
    }

    static class Wrap implements IRecipeWrapper {
        final MachineDef d;
        final Recipes.MachineRecipe r;

        Wrap(MachineDef d, Recipes.MachineRecipe r) { this.d = d; this.r = r; }

        @Override
        public void getIngredients(IIngredients ing) {
            List<List<ItemStack>> in = new ArrayList<>();
            for (Recipes.Ing i : r.inputs) in.add(i.matching());
            ing.setInputLists(VanillaTypes.ITEM, in);
            ing.setOutputs(VanillaTypes.ITEM, r.outputs);
            if (r.fluid != null && com.pride.oritech.OriFluids.get(r.fluid) != null)
                ing.setInput(VanillaTypes.FLUID, new net.minecraftforge.fluids.FluidStack(com.pride.oritech.OriFluids.get(r.fluid), r.fluidAmount));
            List<net.minecraftforge.fluids.FluidStack> fo = new ArrayList<>();
            for (int i = 0; i < r.fluidOut.size(); i++) fo.add(r.out(i, 1));
            if (!fo.isEmpty()) ing.setOutputs(VanillaTypes.FLUID, fo);
        }

        @Override
        public void drawInfo(Minecraft mc, int w, int h, int mx, int my) {
            String s;
            if (d.isGenerator()) s = String.format("%,d RF  (%ds)", (long) r.time * d.rfPerTick, r.time / 20);
            else s = String.format("%,d RF  %.1fs", (long) r.time * d.rfPerTick, r.time / 20f);
            if (d.kind == MachineDef.Kind.GEN_STEAM) s = "up to ~320 RF/t per engine (tank fill = speed)";
            if (d.kind == MachineDef.Kind.ATOMIC) s = String.format("%,d RF from an enderic laser", (long) r.time * d.rfPerTick);
            if (d.kind == MachineDef.Kind.DEEP_DRILL) s = "20,480 RF per ore, laser powered";
            if (d.kind == MachineDef.Kind.LASER) s = "enderic laser breaks the block";
            mc.fontRenderer.drawString(s, 2, h - 10, 0x606060);
            if (d == MachineDef.REFINERY && r.fluidOut.size() > 1)
                mc.fontRenderer.drawString("2nd/3rd fluid need modules", 2, 0, 0x808080);
        }
    }

    static class Cat implements IRecipeCategory<Wrap> {
        final MachineDef d;
        final String type;
        final IDrawable bg, icon;
        final IDrawableStatic slot;
        final IDrawableAnimated arrow;
        final IDrawableStatic arrowEmpty;

        Cat(MachineDef d, String type, IGuiHelper h) {
            this.d = d;
            this.type = type;
            bg = h.createBlankDrawable(160, 62);
            icon = h.createDrawableIngredient(new ItemStack(Oritech.MACHINES.get(d.name)));
            slot = h.getSlotDrawable();
            arrowEmpty = h.createDrawable(new ResourceLocation("oritech", "textures/gui/modular/arrow_empty.png"), 0, 0, 29, 16, 29, 16);
            arrow = h.createAnimatedDrawable(h.createDrawable(new ResourceLocation("oritech", "textures/gui/modular/arrow_full.png"), 0, 0, 29, 16, 29, 16),
                    60, IDrawableAnimated.StartDirection.LEFT, false);
        }

        @Override public String getUid() { return uid(type); }
        @Override public String getTitle() {
            String t = I18n.format("tile.oritech." + d.name + ".name");
            return type.equals("centrifuge_fluid") ? t + " + " + I18n.format("tile.oritech.machine_fluid_addon.name") : t;
        }
        @Override public String getModName() { return "Oritech Legacy"; }
        @Override public IDrawable getBackground() { return bg; }
        @Override public IDrawable getIcon() { return icon; }

        int[] pos(int i) {
            if (d.isGenerator() || i < 0) return new int[]{40, 20}; // generators and the drill/laser block input
            return new int[]{d.slots[i][0] - OX, d.slots[i][1] - OY};
        }

        @Override
        public void drawExtras(Minecraft mc) {
            int n = d.isGenerator() ? (d.in > 0 ? 1 : 0) : d.slots.length;
            for (int i = 0; i < n; i++) slot.draw(mc, pos(i)[0], pos(i)[1]);
            if (!d.isGenerator() && d.in == 0) slot.draw(mc, 40, 20);
            int ax = d.isGenerator() ? 70 : 80 - OX, ay = d.isGenerator() ? 21 : 35 - OY;
            arrowEmpty.draw(mc, ax, ay);
            arrow.draw(mc, ax, ay);
        }

        @Override
        public void setRecipe(IRecipeLayout layout, Wrap w, IIngredients ing) {
            IGuiItemStackGroup g = layout.getItemStacks();
            List<List<ItemStack>> in = ing.getInputs(VanillaTypes.ITEM);
            int slotIdx = 0;
            for (int i = 0; i < in.size(); i++, slotIdx++) {
                int[] p = pos(Math.min(i, d.in - 1));
                g.init(slotIdx, true, p[0], p[1]);
                g.set(slotIdx, in.get(i));
            }
            for (int i = 0; i < w.r.outputs.size() && i < d.out; i++, slotIdx++) {
                int[] p = pos(d.in + i);
                g.init(slotIdx, false, p[0], p[1]);
                g.set(slotIdx, w.r.outputs.get(i));
            }
            // fluids: input tank left of the slots, outputs on the right
            mezz.jei.api.gui.IGuiFluidStackGroup fg = layout.getFluidStacks();
            List<List<net.minecraftforge.fluids.FluidStack>> fin = ing.getInputs(VanillaTypes.FLUID);
            if (!fin.isEmpty() && !fin.get(0).isEmpty()) {
                fg.init(0, true, 0, 4, 12, 50, Math.max(1000, fin.get(0).get(0).amount), true, null);
                fg.set(0, fin.get(0));
            }
            List<List<net.minecraftforge.fluids.FluidStack>> fout = ing.getOutputs(VanillaTypes.FLUID);
            for (int i = 0; i < fout.size(); i++) {
                if (fout.get(i).isEmpty()) continue;
                fg.init(1 + i, false, 112 + i * 14, 4, 12, 50, Math.max(1000, fout.get(i).get(0).amount), true, null);
                fg.set(1 + i, fout.get(i));
            }
        }
    }
}
