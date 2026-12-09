package com.pride.oritech;

import net.minecraft.block.Block;
import net.minecraft.block.state.pattern.BlockMatcher;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.feature.WorldGenMinable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.common.IWorldGenerator;

import java.util.Random;
import net.minecraft.block.state.IBlockState;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.fluids.Fluid;

/** Oritech ores (1.21 placed_feature values, squeezed into 1.12 heights; "deepslate" ores sit in deep stone). */
public class WorldGen implements IWorldGenerator {
    static Block b(String n) { return Block.getBlockFromName(Oritech.MODID + ":" + n); }

    @Override
    public void generate(Random r, int cx, int cz, World w, IChunkGenerator g, IChunkProvider p) {
        int dim = w.provider.getDimension();
        if (dim == 0) {
            ore(w, r, cx, cz, b("nickel_ore"), 9, OriConfig.world.nickelVeins, 8, 64, Blocks.STONE);
            ore(w, r, cx, cz, b("deepslate_nickel_ore"), 7, OriConfig.world.nickelVeins / 2, 2, 16, Blocks.STONE);
            ore(w, r, cx, cz, b("deepslate_platinum_ore"), 6, OriConfig.world.platinumVeins, 2, 20, Blocks.STONE);
            ore(w, r, cx, cz, b("deepslate_uranium_ore"), 5, OriConfig.world.uraniumVeins, 2, 24, Blocks.STONE);
            ore(w, r, cx, cz, b("copper_ore"), 9, OriConfig.world.copperVeins, 16, 80, Blocks.STONE);
            int n = OriConfig.world.oilSpringChance;
            if (n > 0 && (r.nextInt(n) == 0 || BiomeDictionary.hasType(w.getBiome(new BlockPos(cx * 16 + 16, 64, cz * 16 + 16)), BiomeDictionary.Type.SANDY) && r.nextInt(350) == 0))
                oilSpring(w, r, cx, cz);
            if (OriConfig.world.nodeCommonChance > 0 && r.nextInt(OriConfig.world.nodeCommonChance) == 0) resourceNode(w, r, cx, cz, COMMON, "oil");
            if (OriConfig.world.nodeOtherChance > 0 && r.nextInt(OriConfig.world.nodeOtherChance) == 0) resourceNode(w, r, cx, cz, OTHER, "heavy_oil");
            if (OriConfig.world.nodeRareChance > 0 && r.nextInt(OriConfig.world.nodeRareChance) == 0) resourceNode(w, r, cx, cz, RARE, "turbofuel");
        } else if (dim == 1) {
            ore(w, r, cx, cz, b("endstone_platinum_ore"), 6, OriConfig.world.platinumVeins * 2, 10, 70, Blocks.END_STONE);
        }
    }

    /**
     * Oritech OilSpringFeature: a noisy ball of oil deep under the surface, a column down to it and (optionally) a fountain.
     * Centred on the 2x2 chunk area being populated and capped at radius 12 so it never spills into ungenerated chunks.
     */
    static void oilSpring(World w, Random r, int cx, int cz) {
        Fluid oil = OriFluids.get("oil");
        if (oil == null || oil.getBlock() == null) return;
        IBlockState state = oil.getBlock().getDefaultState();
        int x = cx * 16 + 16, z = cz * 16 + 16;
        BlockPos surface = null;
        for (int y = w.getHeight(x, z) + 1; y > 20; y--) {
            Block b = w.getBlockState(new BlockPos(x, y, z)).getBlock();
            if ((b == Blocks.DIRT || b == Blocks.GRASS || b == Blocks.SAND || b == Blocks.GRAVEL) && w.isAirBlock(new BlockPos(x, y + 1, z))) {
                surface = new BlockPos(x, y, z);
                break;
            }
        }
        if (surface == null) return;
        int number = 7, height = Math.min(12, Math.max(number + r.nextInt(number + number / 2 + 1) - number / 2, 9));
        int depth = height * 2;
        if (surface.getY() - depth - height < 4) return;
        BlockPos bottom = surface.down(depth);
        BlockPos center = bottom.add(r.nextInt(5) - 2, r.nextInt(7) - 3, r.nextInt(height / 2 + 1));
        net.minecraft.world.gen.NoiseGeneratorPerlin noise = new net.minecraft.world.gen.NoiseGeneratorPerlin(r, 1);
        for (int dx = -height; dx <= height; dx++)
            for (int dy = -height; dy <= height; dy++)
                for (int dz = -height; dz <= height; dz++) {
                    BlockPos p = bottom.add(dx, dy, dz);
                    double d = Math.sqrt(p.distanceSq(center)) + noise.getValue(dx * 0.3 + dz * 0.17, dy * 0.3) * 0.5;
                    if (d <= height - 2) w.setBlockState(p, state, 2 | 16);
                    else if (d <= height && w.getBlockState(p).getMaterial().isSolid()) w.setBlockState(p, Blocks.STONE.getDefaultState(), 2 | 16);
                }
        if (OriConfig.world.oilFountains) for (int i = 0; i < Math.min(height, 6); i++) w.setBlockState(surface.up(i), state, 2 | 16);
        for (int i = 1; i < depth + 5 && surface.getY() - i > 2; i++) w.setBlockState(surface.down(i), state, 2 | 16);
    }

    // Oritech worldgen/configured_feature/resource_node_*.json: {node ores, node ore chance, boulder ores (deepslate -> stone)}
    static final Object[] COMMON = {new String[]{"copper", "copper", "copper", "iron", "iron", "nickel", "nickel", "coal", "coal"}, 0.4,
            new String[]{"minecraft:iron_ore", "oritech:copper_ore", "oritech:copper_ore", "oritech:copper_ore", "minecraft:iron_ore", "minecraft:coal_ore",
                    "minecraft:coal_ore", "oritech:deepslate_nickel_ore", "oritech:deepslate_nickel_ore"}};
    static final Object[] OTHER = {new String[]{"gold", "nickel", "lapis", "lapis", "redstone", "redstone", "redstone"}, 0.3,
            new String[]{"minecraft:gold_ore", "oritech:nickel_ore", "minecraft:lapis_ore", "minecraft:lapis_ore", "minecraft:redstone_ore", "minecraft:redstone_ore"}};
    static final Object[] RARE = {new String[]{"diamond", "diamond", "gold", "emerald", "uranium", "platinum"}, 0.2,
            new String[]{"minecraft:diamond_ore", "minecraft:gold_ore", "minecraft:gold_ore", "minecraft:emerald_ore", "oritech:deepslate_platinum_ore", "oritech:deepslate_uranium_ore"}};

    /** Oritech ResourceNodeFeature: a bowl of nodes in the top bedrock layer under 5 blocks of fluid, and an ore boulder on the surface. */
    static void resourceNode(World w, Random r, int cx, int cz, Object[] cfg, String overlayFluid) {
        int x = cx * 16 + 16, z = cz * 16 + 16; // centre of the populated 2x2 chunks, radius 6 stays inside
        BlockPos boulder = null, deep = null;
        for (int y = w.getHeight(x, z); y > 0; y--) {
            BlockPos p = new BlockPos(x, y, z);
            IBlockState s = w.getBlockState(p.down());
            if (s.getBlock() == Blocks.BEDROCK) { deep = p; break; }
            if (boulder == null && s.isNormalCube()) boulder = p.down();
        }
        if (boulder == null || deep == null || boulder.getY() < deep.getY() + 10) return;
        String[] nodes = (String[]) cfg[0];
        double chance = (Double) cfg[1];
        String[] ores = (String[]) cfg[2];
        // boulder: radius 3, 1 in 5 blocks an ore, rest stone (Oritech pads its list with deepslate)
        BlockPos bc = boulder.offset(EnumFacing.Axis.values()[r.nextInt(3)] == EnumFacing.Axis.Y ? EnumFacing.UP : EnumFacing.HORIZONTALS[r.nextInt(4)], r.nextInt(3));
        for (int dx = -3; dx <= 3; dx++)
            for (int dy = -3; dy <= 3; dy++)
                for (int dz = -3; dz <= 3; dz++) {
                    if (Math.sqrt(dx * dx + dy * dy + dz * dz) > 3 + (r.nextDouble() - 0.5)) continue;
                    Block b = r.nextInt(3) == 0 ? Block.getBlockFromName(ores[r.nextInt(ores.length)]) : Blocks.STONE;
                    if (b != null) w.setBlockState(bc.add(dx, dy, dz), b.getDefaultState(), 2 | 16);
                }
        Fluid f = OriFluids.get(overlayFluid);
        IBlockState overlay = f != null && f.getBlock() != null ? f.getBlock().getDefaultState() : Blocks.LAVA.getDefaultState();
        int radius = 6, overlayHeight = 5;
        BlockPos center = deep.up(radius - 2);
        for (int dx = -radius; dx <= radius; dx++)
            for (int dy = -radius; dy <= radius; dy++)
                for (int dz = -radius; dz <= radius; dz++) {
                    BlockPos p = center.add(dx, dy, dz);
                    if (p.getY() < 1 || Math.sqrt(p.distanceSq(center)) + (r.nextDouble() - 0.5) > radius
                            || p.getY() >= deep.getY() + overlayHeight + 3) continue;
                    if (p.getY() <= deep.getY() + 1) {
                        if (r.nextDouble() <= chance) w.setBlockState(p, Block.getBlockFromName(Oritech.MODID + ":resource_node_" + nodes[r.nextInt(nodes.length)]).getDefaultState(), 2 | 16);
                    } else if (p.getY() <= deep.getY() + overlayHeight + 1) w.setBlockState(p, overlay, 2 | 16);
                    else w.setBlockState(p, Blocks.AIR.getDefaultState(), 2 | 16);
                }
    }

    static void ore(World w, Random r, int cx, int cz, Block ore, int size, int veins, int minY, int maxY, Block in) {
        if (ore == null || veins <= 0) return;
        WorldGenMinable gen = new WorldGenMinable(ore.getDefaultState(), size, BlockMatcher.forBlock(in));
        for (int i = 0; i < veins; i++)
            gen.generate(w, r, new BlockPos(cx * 16 + r.nextInt(16), minY + r.nextInt(maxY - minY), cz * 16 + r.nextInt(16))); // WorldGenMinable adds +8 itself
    }
}
