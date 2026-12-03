package com.pride.oritech;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One row per Oritech machine (values from Oritech 1.21 OritechConfig + *BlockEntity classes).
 * Core offsets use Oritech's own rotation (x = backwards, z = sideways, see Geometry.rotatePosition).
 */
public class MachineDef {
    public enum Kind { PROCESS, SMELT, GEN_BURN, GEN_RECIPE, GEN_FLUID, GEN_STEAM, GEN_SOLAR, MODULE, CHARGER, STORAGE, PUMP, LASER, DEEP_DRILL, ATOMIC, TREEFELLER, FRAME, ENCHANTER, CATALYST, DRONE, POLE, SHRINKER, AUGMENTER, STATION }

    public static final Map<String, MachineDef> ALL = new LinkedHashMap<>();

    public final String name;
    public final Kind kind;
    public final String recipeType;
    public final int in, out;
    public final int rfPerTick;
    public final int capacity, maxInsert, maxExtract;
    public final int[][] cores;
    public final int[][] slots; // gui x,y; inputs first then outputs
    public final int animTicks;
    /** tank capacities in mB: [0] = input tank, the rest are output tanks (refinery: own output, module A, module B) */
    public int[] tanks = new int[0];
    /** Oritech getAddonSlots(): offsets (x = back, y = up, z = side) where addon blocks connect */
    public int[][] addons = NONE;
    /** gui x,y of the input tank bar and of each output tank bar */
    public int[][] tankGui = NONE;

    /** false = plain JSON block model (charger, large storage) instead of a GeckoLib model */
    public boolean geo = true;
    /** Oritech getFacingForMultiblock() fixed to NORTH (big solar panel) */
    public boolean fixedFacing;

    MachineDef json() { geo = false; return this; }
    MachineDef north() { fixedFacing = true; return this; }
    MachineDef tanks(int... t) { tanks = t; return this; }
    MachineDef addons(int... v) { addons = c(v); return this; }
    MachineDef tankGui(int... v) { tankGui = s(v); return this; }
    public boolean hasInputTank() { return tanks.length > 0; }

    MachineDef(String name, Kind kind, String recipeType, int in, int out, int rf, int cap, int ins, int ext, int[][] cores, int[][] slots, int animTicks) {
        this.name = name; this.kind = kind; this.recipeType = recipeType; this.in = in; this.out = out; this.rfPerTick = rf;
        this.capacity = cap; this.maxInsert = ins; this.maxExtract = ext; this.cores = cores; this.slots = slots; this.animTicks = animTicks;
        ALL.put(name, this);
    }

    public boolean isGenerator() { return kind == Kind.GEN_BURN || kind == Kind.GEN_RECIPE || kind == Kind.GEN_FLUID || kind == Kind.GEN_STEAM || kind == Kind.GEN_SOLAR; }
    public boolean isMultiblock() { return cores.length > 0; }

    static int[][] c(int... v) {
        List<int[]> l = new ArrayList<>();
        for (int i = 0; i < v.length; i += 3) l.add(new int[]{v[i], v[i + 1], v[i + 2]});
        return l.toArray(new int[0][]);
    }

    static int[][] s(int... v) {
        List<int[]> l = new ArrayList<>();
        for (int i = 0; i < v.length; i += 2) l.add(new int[]{v[i], v[i + 1]});
        return l.toArray(new int[0][]);
    }

    static final int[][] NONE = new int[0][];

    /** cores of machines whose Oritech getFacingForMultiblock() is facing.getOpposite(): same offsets turned 180 degrees */
    static int[][] opp(int... v) {
        int[][] r = c(v);
        for (int[] o : r) { o[0] = -o[0]; o[2] = -o[2]; }
        return r;
    }

    // values: Oritech 1.21 OritechConfig (capacity, insert/extract, RF/t) + the *BlockEntity classes (cores, addon slots, tanks)
    public static final MachineDef PULVERIZER = new MachineDef("pulverizer_block", Kind.PROCESS, "pulverizer", 1, 2, 32, 25_000, 256, 0,
            NONE, s(56, 38, 117, 38, 135, 38), 60).addons(1, 0, 0);
    public static final MachineDef POWERED_FURNACE = new MachineDef("powered_furnace_block", Kind.SMELT, "smelting", 1, 1, 16, 10_000, 256, 0,
            c(0, 1, 0), s(56, 38, 117, 38), 60).addons(0, -1, 0);
    public static final MachineDef ASSEMBLER = new MachineDef("assembler_block", Kind.PROCESS, "assembler", 4, 1, 128, 50_000, 1024, 0,
            c(0, 0, 1, 0, 1, 0, 0, 1, 1), s(38, 26, 56, 26, 38, 44, 56, 44, 117, 36), 60).addons(0, 0, -1, 0, 0, 2, 1, 0, 0);
    public static final MachineDef FOUNDRY = new MachineDef("foundry_block", Kind.PROCESS, "foundry", 2, 1, 128, 50_000, 1024, 0,
            c(0, 0, 1, 0, 1, 0, 0, 1, 1), s(56, 26, 56, 44, 117, 36), 60).addons(0, 0, -1, 0, 0, 2);
    /** tanks only work with a Fluid Addon attached (then it runs centrifuge_fluid recipes) */
    public static final MachineDef CENTRIFUGE = new MachineDef("centrifuge_block", Kind.PROCESS, "centrifuge", 1, 2, 64, 10_000, 512, 0,
            c(0, 1, 0), s(56, 38, 113, 38, 113, 56), 180).addons(0, 0, -1, 0, 0, 1).tanks(8000, 8000).tankGui(32, 24, 140, 24);
    public static final MachineDef FRAGMENT_FORGE = new MachineDef("fragment_forge_block", Kind.PROCESS, "grinder", 1, 3, 256, 50_000, 2048, 0,
            c(0, 1, 0, 0, 0, 1, 0, 1, 1, 1, 0, 1, 1, 1, 1, 1, 0, 0, 1, 1, 0), s(56, 38, 117, 20, 117, 38, 117, 56), 60)
            .addons(0, 0, 2, 1, 0, 2, 2, 0, 0, 1, 0, -1, -1, 0, 1);
    public static final MachineDef BASIC_GENERATOR = new MachineDef("basic_generator_block", Kind.GEN_BURN, null, 1, 0, 32, 50_000, 0, 256,
            NONE, s(80, 21), 43);
    public static final MachineDef BIO_GENERATOR = new MachineDef("bio_generator_block", Kind.GEN_RECIPE, "bio_generator", 1, 0, 64, 100_000, 0, 512,
            c(0, 1, 0), s(80, 21), 60).addons(1, 0, 0, 1, 1, 0);
    public static final MachineDef LAVA_GENERATOR = new MachineDef("lava_generator_block", Kind.GEN_FLUID, "lava_generator", 0, 0, 64, 100_000, 0, 512,
            c(0, 1, 0), NONE, 60).addons(1, 0, 0, 1, 1, 0).tanks(4000).tankGui(147, 6);
    /** refinery: oil -> up to 3 fluids. 0 modules = 2x output A, 1 module = A + 2x B, 2 modules = A + B + C */
    public static final MachineDef REFINERY = new MachineDef("refinery_block", Kind.PROCESS, "refinery", 1, 1, 64, 50_000, 512, 0,
            c(0, 1, 0, 0, 0, -1, 0, 1, -1, 1, 0, -1, 1, 1, -1, 1, 0, 0, 1, 1, 0, 2, 0, -1, 2, 1, -1), s(56, 26, 110, 52), 60)
            .tanks(8000, 8000, 4000, 4000).tankGui(32, 24, 130, 24, 144, 24, 158, 24);
    /** sits 1-2 blocks on top of a refinery; drains through its own cores */
    public static final MachineDef REFINERY_MODULE = new MachineDef("refinery_module_block", Kind.MODULE, null, 0, 0, 0, 0, 0, 0,
            c(0, 0, -1, 1, 0, -1, 1, 0, 0, 2, 0, -1, 2, 0, 0), NONE, 40);
    public static final MachineDef FUEL_GENERATOR = new MachineDef("fuel_generator_block", Kind.GEN_FLUID, "fuel_generator", 0, 0, 256, 250_000, 0, 2048,
            c(0, 0, 1, 0, 0, -1, -1, 0, 1, -1, 0, 0, -1, 0, -1, -2, 0, 1, -2, 0, 0, -2, 0, -1, 0, 1, 1, 0, 1, 0, 0, 1, -1,
                    -1, 1, 1, -1, 1, 0, -1, 1, -1, -2, 1, 1, -2, 1, 0, -2, 1, -1), NONE, 61)
            .addons(1, 0, 0, -3, 0, 0).tanks(4000).tankGui(147, 6);
    public static final MachineDef COOLER = new MachineDef("cooler_block", Kind.PROCESS, "cooler", 0, 1, 32, 50_000, 256, 0,
            c(0, 0, -1), s(117, 36), 60).addons(0, 0, -2).tanks(4000).tankGui(32, 24);
    /** steam in, water out; chains with neighbours in a row (Oritech SteamEngineEntity) */
    public static final MachineDef STEAM_ENGINE = new MachineDef("steam_engine_block", Kind.GEN_STEAM, "steam_engine", 0, 0, 1, 100_000, 0, 50_000,
            c(0, 1, 0, 0, 0, -1, 0, 1, -1), NONE, 40).tanks(8000, 8000).tankGui(32, 24, 140, 24);

    /** Oritech BigSolarPanelEntity: 32 RF/t x core quality while the sun is up, always faces north */
    public static final MachineDef BIG_SOLAR = new MachineDef("big_solar_panel_block", Kind.GEN_SOLAR, null, 0, 0, 32, 100_000, 0, 256,
            c(1, 1, 1, 0, 1, 1, -1, 1, 1, 1, 1, 0, 0, 1, 0, -1, 1, 0, 1, 1, -1, 0, 1, -1, -1, 1, -1,
                    1, 0, 1, 0, 0, 1, -1, 0, 1, 1, 0, -1, 0, 0, -1, -1, 0, -1), NONE, 10).north();
    /** Oritech ChargerBlockEntity: charges FE items and fills fluid containers (16 B tank), slot 0 -> slot 1 when done */
    public static final MachineDef CHARGER = new MachineDef("charger_block", Kind.CHARGER, null, 1, 1, 0, 500_000, 10_000, 5_000,
            NONE, s(56, 38, 117, 38), 20).tanks(16_000).tankGui(32, 24).json();
    /** Oritech LargeStorageBlockEntity: 20M RF, 10k in/out, output = front face, capacitor addons on the sides */
    public static final MachineDef LARGE_STORAGE = new MachineDef("large_storage_block", Kind.STORAGE, null, 1, 0, 0, 20_000_000, 10_000, 10_000,
            c(0, 1, 0, 1, 0, 0, 1, 1, 0), s(80, 38), 20).addons(0, 0, -1, 0, 0, 1, 0, 1, -1, 0, 1, 1, 1, 0, -1, 1, 0, 1, 1, 1, -1, 1, 1, 1).json();
    /** Oritech PumpBlockEntity: lowers a trunk, flood-fills the fluid lake, pumps 1 B per 5 ticks for 512 RF (water = infinite) */
    public static final MachineDef PUMP = new MachineDef("pump_block", Kind.PUMP, null, 0, 0, 512, 1_000, 1_000, 0,
            NONE, NONE, 20).tanks(16_000).tankGui(147, 6);
    /** Oritech LaserArmBlockEntity (floor-mounted): 20k RF, 1024 RF/t in, 128 RF/t while firing; core = the head block above */
    public static final MachineDef LASER_ARM = new MachineDef("laser_arm_block", Kind.LASER, "laser", 0, 3, 128, 20_000, 1024, 0,
            c(0, 1, 0), s(117, 20, 117, 38, 117, 56), 60).addons(0, -1, 0);
    /** Oritech DeepDrillEntity: mines the resource nodes under it, powered only by an enderic laser (1024 RF x 20 steps per ore) */
    public static final MachineDef DEEP_DRILL = new MachineDef("deep_drill_block", Kind.DEEP_DRILL, "deep_drill", 0, 1, 1024, 20_000, 0, 0,
            opp(0, 0, 1, 0, 0, -1, -1, 0, 1, -1, 0, 0, -1, 0, -1, -2, 0, 1, -2, 0, 0, -2, 0, -1,
                    0, 1, 1, 0, 1, 0, 0, 1, -1, -1, 1, 1, -1, 1, 0, -1, 1, -1, -2, 1, 1, -2, 1, 0, -2, 1, -1,
                    0, 2, 1, 0, 2, 0, 0, 2, -1, -1, 2, 1, -1, 2, 0, -1, 2, -1, -2, 2, 1, -2, 2, 0, -2, 2, -1), s(117, 38), 60);
    /** Oritech AtomicForgeBlockEntity: 1-tick recipes, but the laser must first fill 1024 RF x recipe time */
    public static final MachineDef ATOMIC_FORGE = new MachineDef("atomic_forge_block", Kind.ATOMIC, "atomic_forge", 3, 1, 1024, 1, 0, 0,
            c(1, 0, 1, 1, 0, 0, 1, 0, -1, 0, 0, 1, 0, 0, -1, -1, 0, 1, -1, 0, 0, -1, 0, -1), s(50, 36, 74, 17, 74, 55, 117, 36), 60);
    /** Oritech TreefellerBlockEntity: cuts the tree in front (behind its back panel), 100 RF per log, 10 per leaf, 6 slots */
    public static final MachineDef TREEFELLER = new MachineDef("treefeller_block", Kind.TREEFELLER, null, 0, 6, 100, 50_000, 4_000, 0,
            NONE, s(99, 26, 117, 26, 135, 26, 99, 44, 117, 44, 135, 44), 20);

    /** Oritech DestroyerBlockEntity: frame machine with 2 cores, 4 output slots, 100k RF / 5k in (ItemEnergyFrameInteractionBlockEntity) */
    public static final MachineDef DESTROYER = new MachineDef("destroyer_block", Kind.FRAME, null, 0, 4, 128, 100_000, 5_000, 0,
            c(0, 0, -1, 0, 0, 1), s(117, 20, 117, 38, 135, 20, 135, 38), 20).addons(0, 0, -2, -1, 0, -1, 0, 0, 2, -1, 0, 1).json();
    /** Oritech PlacerBlockEntity: places the first block item below the head */
    public static final MachineDef PLACER = new MachineDef("placer_block", Kind.FRAME, null, 1, 0, 64, 100_000, 5_000, 0,
            NONE, s(56, 38), 20).addons(0, -1, 0).json();
    /** Oritech FertilizerBlockEntity: 4 B water / mineral slurry, bone meal doubles */
    public static final MachineDef FERTILIZER = new MachineDef("fertilizer_block", Kind.FRAME, null, 1, 0, 128, 100_000, 5_000, 0,
            NONE, s(56, 38), 20).addons(0, -1, 0).tanks(4000).tankGui(32, 24).json();

    /** Oritech EnchanterBlockEntity: 50k RF, 1k in, 512 RF + 1 catalyst soul per step */
    public static final MachineDef ENCHANTER = new MachineDef("enchanter_block", Kind.ENCHANTER, null, 1, 1, 512, 50_000, 1_000, 0,
            NONE, s(52, 58, 108, 58), 20);
    /** Oritech EnchantmentCatalystBlockEntity: book + item, 10k RF/t in (stabilises up to +1 soul capacity per 20 RF) */
    public static final MachineDef CATALYST = new MachineDef("enchantment_catalyst_block", Kind.CATALYST, null, 2, 0, 0, 50_000, 10_000, 0,
            NONE, s(56, 35, 75, 35), 20);

    /** Oritech DronePortEntity: 3x3x2 multiblock, 15 cargo slots + designator card, 32k RF, 512 in, fluid addon = 128 B tank */
    public static final MachineDef DRONE_PORT = new MachineDef("drone_port_block", Kind.DRONE, null, 16, 0, 1024, 32_768, 512, 0,
            opp(0, 0, 1, 0, 0, -1, -1, 0, 1, -1, 0, 0, -1, 0, -1, -2, 0, 1, -2, 0, 0, -2, 0, -1, 0, 1, 0, 0, 1, 1, -1, 1, -1),
            s(46, 18, 64, 18, 82, 18, 100, 18, 118, 18, 46, 36, 64, 36, 82, 36, 100, 36, 118, 36, 46, 54, 64, 54, 82, 54, 100, 54, 118, 54, 152, 36), 20).addons(-3, 0, 1, -2, 0, 2).tanks(128_000).tankGui(32, 24);

    /** Oritech PowerPoleEntity: 3-wide multiblock (cores left / right), 1M RF in / out, linked with a target designator */
    public static final MachineDef POWER_POLE = new MachineDef("power_pole_block", Kind.POLE, null, 0, 0, 0, 1_000_000, 1_000_000, 1_000_000,
            opp(1, 0, 0, -1, 0, 0), NONE, 20).json();

    /** Oritech ShrinkerBlockEntity (addon splicer): 50M RF (charges at 1/60 per tick), output slot, addon slot behind it */
    public static final MachineDef SHRINKER = new MachineDef("shrinker_block", Kind.SHRINKER, null, 0, 1, 0, 50_000_000, 833_333, 0,
            c(1, 0, -1, 0, 0, -1, 1, 0, 1, 0, 0, 1), s(40, 40), 20).addons(1, 0, 0);

    /** Oritech AugmentApplicationEntity: 3x2x2 multiblock, 5 slots for research / apply materials, 500M RF (50M/t in) */
    public static final MachineDef AUGMENTER = new MachineDef("augment_application_block", Kind.AUGMENTER, null, 5, 0, 0, 500_000_000, 50_000_000, 0,
            opp(0, 0, 1, 0, 0, -1, -1, 0, 0, -1, 0, 1, -1, 0, -1, 0, 1, 1, 0, 1, -1, -1, 1, 0, -1, 1, 1, -1, 1, -1),
            s(8, 62, 26, 62, 44, 62, 62, 62, 80, 62), 20);
    /** Oritech AugmentResearchStationBlockEntity: built on a station slot of the augmentation center */
    public static final MachineDef SIMPLE_STATION = station("simple_augment_station");
    public static final MachineDef ADVANCED_STATION = station("advanced_augment_station");
    public static final MachineDef ARCANE_STATION = station("arcane_augment_station");

    static MachineDef station(String n) { return new MachineDef(n, Kind.STATION, null, 0, 0, 0, 0, 0, 0, opp(0, 0, 1, 0, 1, 1, 0, 1, 0), NONE, 20).json(); }
}
