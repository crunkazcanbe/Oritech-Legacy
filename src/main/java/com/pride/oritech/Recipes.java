package com.pride.oritech;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.util.NonNullList;
import net.minecraftforge.oredict.OreDictionary;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Oritech machine recipes, converted from the 1.21 data by tools/convert.py and read from assets/oritech/machine_recipes. */
public class Recipes {
    public static final Map<String, List<MachineRecipe>> BY_TYPE = new HashMap<>();

    public static class Ing {
        final List<ItemStack> stacks = new ArrayList<>();
        final List<String> ores = new ArrayList<>();

        public boolean test(ItemStack s) {
            if (s.isEmpty()) return false;
            for (ItemStack t : stacks) if (OreDictionary.itemMatches(t, s, false)) return true;
            for (String o : ores) for (ItemStack t : OreDictionary.getOres(o, false)) if (OreDictionary.itemMatches(t, s, false)) return true;
            return false;
        }

        public List<ItemStack> matching() {
            List<ItemStack> l = new ArrayList<>(stacks);
            for (String o : ores) l.addAll(OreDictionary.getOres(o, false));
            return l;
        }

        boolean resolvable() { return !matching().isEmpty(); }
    }

    public static class MachineRecipe {
        public String name;
        public final List<Ing> inputs = new ArrayList<>();
        public final List<ItemStack> outputs = new ArrayList<>();
        public int time;
        public String fluid;
        public int fluidAmount;
        /** output fluids: names + amounts (refinery A/B/C, centrifuge, cooler none) */
        public final List<String> fluidOut = new ArrayList<>();
        public final List<Integer> fluidOutAmount = new ArrayList<>();

        public boolean fluidOk(net.minecraftforge.fluids.FluidStack tank) {
            if (fluid == null || fluidAmount <= 0) return true;
            return tank != null && tank.getFluid().getName().equals(fluid) && tank.amount >= fluidAmount;
        }

        public net.minecraftforge.fluids.FluidStack out(int i, int mult) {
            net.minecraftforge.fluids.Fluid f = OriFluids.get(fluidOut.get(i));
            return f == null ? null : new net.minecraftforge.fluids.FluidStack(f, fluidOutAmount.get(i) * mult);
        }
    }

    public static Ing ingredient(JsonObject o) { return ing(o, new Ing()); }

    static Ing ing(JsonObject o, Ing into) {
        if (o.has("ore")) into.ores.add(o.get("ore").getAsString());
        else if (o.has("any")) for (JsonElement e : o.getAsJsonArray("any")) ing(e.getAsJsonObject(), into);
        else {
            Item i = Item.getByNameOrId(o.get("item").getAsString());
            if (i != null) into.stacks.add(new ItemStack(i, 1, o.has("data") ? o.get("data").getAsInt() : 0));
        }
        return into;
    }

    public static void load() {
        BY_TYPE.clear();
        for (String type : new String[]{"pulverizer", "grinder", "assembler", "foundry", "centrifuge", "bio_generator", "lava_generator", "atomic_forge", "cooler",
                "centrifuge_fluid", "refinery", "fuel_generator", "steam_engine", "deep_drill", "laser", "particle_collision", "reactor"}) {
            List<MachineRecipe> list = new ArrayList<>();
            InputStream in = Recipes.class.getResourceAsStream("/assets/oritech/machine_recipes/" + type + ".json");
            if (in == null) continue;
            JsonArray arr = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonArray.class);
            for (JsonElement e : arr) {
                JsonObject o = e.getAsJsonObject();
                MachineRecipe r = new MachineRecipe();
                r.name = o.get("name").getAsString();
                r.time = o.get("time").getAsInt();
                boolean ok = true;
                for (JsonElement i : o.getAsJsonArray("inputs")) {
                    Ing g = ing(i.getAsJsonObject(), new Ing());
                    if (!g.resolvable()) ok = false;
                    r.inputs.add(g);
                }
                for (JsonElement i : o.getAsJsonArray("outputs")) {
                    JsonObject j = i.getAsJsonObject();
                    Item it = Item.getByNameOrId(j.get("item").getAsString());
                    if (it == null) { ok = false; break; }
                    r.outputs.add(new ItemStack(it, j.get("count").getAsInt(), j.get("data").getAsInt()));
                }
                if (o.has("fluidInput")) {
                    r.fluid = o.getAsJsonObject("fluidInput").get("fluid").getAsString();
                    r.fluidAmount = o.getAsJsonObject("fluidInput").get("amount").getAsInt();
                    if (OriFluids.get(r.fluid) == null) ok = false;
                }
                if (o.has("fluidOutputs")) for (JsonElement fo : o.getAsJsonArray("fluidOutputs")) {
                    String n = fo.getAsJsonObject().get("fluid").getAsString();
                    if (OriFluids.get(n) == null) ok = false;
                    r.fluidOut.add(n);
                    r.fluidOutAmount.add(fo.getAsJsonObject().get("amount").getAsInt());
                }
                if (ok) list.add(r);
                else Oritech.LOG.debug("Oritech recipe {} skipped (missing items/ores)", r.name);
            }
            list.sort((a, b) -> b.inputs.size() - a.inputs.size()); // Oritech refinery: recipes with item inputs win
            BY_TYPE.put(type, list);
            Oritech.LOG.info("Oritech: {} {} recipes", list.size(), type);
        }
    }

    public static List<MachineRecipe> of(String type) {
        return BY_TYPE.getOrDefault(type, Collections.emptyList());
    }

    /** Shapeless match like Oritech's complexMatch: every ingredient takes one item from some input slot. */
    public static MachineRecipe find(String type, NonNullList<ItemStack> inv, int start, int count) {
        return find(type, inv, start, count, null);
    }

    /** Items and (when the recipe needs one) the input tank must both match, like Oritech recipeInputMatchesTank. */
    public static MachineRecipe find(String type, NonNullList<ItemStack> inv, int start, int count, net.minecraftforge.fluids.FluidStack tank) {
        boolean any = tank != null && tank.amount > 0;
        for (int i = start; i < start + count; i++) if (!inv.get(i).isEmpty()) any = true;
        if (!any) return null;
        for (MachineRecipe r : of(type)) {
            if (r.inputs.isEmpty() && r.fluid == null) continue;
            if (r.fluidOk(tank) && take(r, inv, start, count, false)) return r;
        }
        return null;
    }

    /** Checks (and when doIt, removes) one item per ingredient. */
    public static boolean take(MachineRecipe r, NonNullList<ItemStack> inv, int start, int count, boolean doIt) {
        int[] used = new int[count];
        int[] pick = new int[r.inputs.size()];
        outer:
        for (int k = 0; k < r.inputs.size(); k++) {
            for (int i = 0; i < count; i++) {
                ItemStack s = inv.get(start + i);
                if (s.getCount() - used[i] > 0 && r.inputs.get(k).test(s)) {
                    used[i]++;
                    pick[k] = i;
                    continue outer;
                }
            }
            return false;
        }
        if (doIt) for (int k = 0; k < pick.length; k++) inv.get(start + pick[k]).shrink(1);
        return true;
    }

    public static ItemStack smelt(ItemStack in) {
        return in.isEmpty() ? ItemStack.EMPTY : FurnaceRecipes.instance().getSmeltingResult(in);
    }
}
