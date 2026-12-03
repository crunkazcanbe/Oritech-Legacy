package com.pride.oritech;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.BlockFluidClassic;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Oritech fluids (FluidContent: textures + tint colours 1:1). Forge names are shared on purpose: if another mod already
 * registered "oil"/"steam"/..., we use that fluid (same as every 1.12 tech mod) and only add the missing ones.
 */
public class OriFluids {
    /** forge name -> Oritech id (still_<id>), texture, ARGB tint, gaseous */
    static final Object[][] DEFS = {
            {"oil", "oil", "fluid_gas_dark", 0xFF7A7A7A, false},
            {"turbofuel", "fuel", "fluid_strange_pale_2", 0xFF2D3D48, false},
            {"biofuel", "biofuel", "fluid_strange_pale_2", 0xFF405116, false},
            {"steam", "steam", "fluid_steam", 0xFFFFFFFF, true},
            {"heavy_oil", "heavy_oil", "fluid_molten", 0xFF222222, false},
            {"diesel", "diesel", "fluid_steam", 0xFFBBBB3C, false},
            {"naphtha", "naphtha", "fluid_molten", 0xFFF2EDBE, false},
            {"sulfuric_acid", "sulfuric_acid", "fluid_steam", 0xFF65FF4C, false},
            {"silicon_wash", "silicon_wash", "fluid_steam", 0xFFB2FFB2, false},
            {"mineral_slurry", "mineral_slurry", "molten_metal", 0xFFA0D8FF, false},
            {"sheol_fire", "sheol_fire", "fluid_roiling_plasma", 0xFFFFB2B2, false},
            {"strange_matter", "strange_matter", "fluid_strange_mixture", 0xFFFFFFFF, false},
    };

    public static final Map<String, Fluid> FLUIDS = new LinkedHashMap<>();
    /** fluid blocks we own (empty for fluids another mod registered first) */
    public static final Map<String, Block> BLOCKS = new LinkedHashMap<>();

    /** Called before block registration (FluidRegistry must know the fluid before BlockFluidClassic is made). */
    public static void init() {
        for (Object[] d : DEFS) {
            String name = (String) d[0], id = (String) d[1];
            boolean gas = (Boolean) d[4];
            Fluid f;
            if (FluidRegistry.isFluidRegistered(name)) {
                f = FluidRegistry.getFluid(name);
            } else {
                ResourceLocation tex = new ResourceLocation(Oritech.MODID, "block/fluid/" + d[2]);
                f = new Fluid(name, tex, tex, (Integer) d[3]).setUnlocalizedName(Oritech.MODID + ".still_" + id);
                if (gas) f.setGaseous(true).setDensity(-1000).setViscosity(500).setTemperature(400);
                else if (name.contains("oil")) f.setDensity(900).setViscosity(name.equals("heavy_oil") ? 4000 : 2500);
                if (name.equals("sheol_fire")) f.setTemperature(1300).setLuminosity(10);
                FluidRegistry.registerFluid(f);
            }
            FluidRegistry.addBucketForFluid(f);
            FLUIDS.put(name, f);
        }
    }

    public static void registerBlocks() {
        for (Object[] d : DEFS) {
            Fluid f = FLUIDS.get((String) d[0]);
            if (f.getBlock() != null) continue;
            Block b = new BlockFluidClassic(f, Material.WATER).setQuantaPerBlock(d[0].equals("heavy_oil") ? 4 : 8);
            Oritech.block("still_" + d[1] + "_block", b);
            f.setBlock(b);
            BLOCKS.put((String) d[0], b);
        }
    }

    public static Fluid get(String name) { return FLUIDS.containsKey(name) ? FLUIDS.get(name) : FluidRegistry.getFluid(name); }
}
