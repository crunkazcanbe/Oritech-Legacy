package com.pride.oritech.block;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;

/** Oritech resource node: copies bedrock (unbreakable); the deep drill mines it forever. */
public class BlockNode extends Block {
    public BlockNode() {
        super(Material.ROCK);
        setBlockUnbreakable();
        setResistance(6_000_000f);
        setSoundType(SoundType.STONE);
        disableStats();
    }
}
