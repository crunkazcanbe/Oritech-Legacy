package com.pride.oritech.block;

import com.pride.oritech.Oritech;
import com.pride.oritech.tile.TileReactorPort;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.List;

/**
 * Oritech reactor parts (BaseReactorBlock family). Walls / ports / vents may sit in the shell, rods / pipes / condensers / reflectors
 * / vents form identical columns inside; rods need a fuel port on top, condensers an absorber port.
 */
public class BlockReactor extends Block {
    public enum Part {
        WALL(true), VENT(true), REFLECTOR(false), HEAT_PIPE(false), CONDENSER(false), FUEL_PORT(true), ABSORBER_PORT(true),
        ROD(false), DOUBLE_ROD(false), QUAD_ROD(false);
        public final boolean wall;
        Part(boolean wall) { this.wall = wall; }
        public boolean rod() { return this == ROD || this == DOUBLE_ROD || this == QUAD_ROD; }
        /** Oritech ReactorRodBlock(rodCount, internalPulseCount): 1/1, 2/4, 4/12 */
        public int rods() { return this == ROD ? 1 : this == DOUBLE_ROD ? 2 : this == QUAD_ROD ? 4 : 0; }
        public int internalPulses() { return this == ROD ? 1 : this == DOUBLE_ROD ? 4 : this == QUAD_ROD ? 12 : 0; }
    }

    public final Part part;
    final String name;

    public BlockReactor(String name, Part part) {
        super(Material.IRON);
        this.part = part;
        this.name = name;
        if (part == Part.WALL) { setHardness(10f); setResistance(1800f); } else { setHardness(3f); setResistance(10f); }
        setHarvestLevel("pickaxe", 1);
        if (part == Part.REFLECTOR) setLightLevel(1f);
    }

    @Override public boolean isOpaqueCube(IBlockState s) { return part == null || part.wall || part == Part.CONDENSER; }
    @Override public boolean isFullCube(IBlockState s) { return part == null || part.wall || part == Part.CONDENSER; }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    @Override public boolean hasTileEntity(IBlockState s) { return part == Part.FUEL_PORT || part == Part.ABSORBER_PORT; }
    @Override public TileEntity createTileEntity(World w, IBlockState s) { return hasTileEntity(s) ? new TileReactorPort() : null; }

    @Override
    public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (!hasTileEntity(s)) return false;
        if (!w.isRemote) pl.openGui(Oritech.INSTANCE, 0, w, p.getX(), p.getY(), p.getZ());
        return true;
    }

    @Override
    public void breakBlock(World w, BlockPos p, IBlockState s) {
        TileEntity t = w.getTileEntity(p);
        if (t instanceof TileReactorPort)
            net.minecraft.inventory.InventoryHelper.spawnItemStack(w, p.getX(), p.getY(), p.getZ(), ((TileReactorPort) t).inv.getStackInSlot(0));
        super.breakBlock(w, p, s);
    }

    @Override
    public void addInformation(ItemStack st, World w, List<String> tip, ITooltipFlag f) {
        String k = "tooltip.oritech." + name;
        if (I18n.canTranslate(k)) tip.add(TextFormatting.GRAY + I18n.translateToLocal(k));
        for (int i = 0; i < 6 && I18n.canTranslate(k + "." + i); i++) tip.add(TextFormatting.GRAY + I18n.translateToLocal(k + "." + i));
    }

    /** rods glow while fuelled (LIT) */
    public static class Rod extends BlockReactor {
        public static final PropertyBool LIT = PropertyBool.create("lit");
        public Rod(String name, Part part) { super(name, part); setDefaultState(blockState.getBaseState().withProperty(LIT, false)); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, LIT); }
        @Override public IBlockState getStateFromMeta(int m) { return getDefaultState().withProperty(LIT, m == 1); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(LIT) ? 1 : 0; }
        @Override public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return s.getBlock() == this && s.getValue(LIT) ? 15 : 3; }
    }

    /** Oritech ReactorRedstonePortBlock: right click cycles temperature / fuelled rods / energy output; a signal into it pauses the reactor */
    public static class RedstonePort extends BlockFacing.All {
        public static final PropertyInteger MODE = PropertyInteger.create("port_mode", 0, 2);
        public RedstonePort() {
            super(TileReactorPort.Redstone::new);
            setDefaultState(getDefaultState().withProperty(MODE, 0));
            tip("tooltip.oritech.reactor_redstone_port");
        }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, ALL, MODE); }
        @Override public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
            TileEntity t = w.getTileEntity(p);
            return s.withProperty(MODE, t instanceof TileReactorPort.Redstone ? ((TileReactorPort.Redstone) t).mode : 0);
        }
        @Override public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity t = w.getTileEntity(p);
            if (w.isRemote || !(t instanceof TileReactorPort.Redstone)) return true;
            TileReactorPort.Redstone r = (TileReactorPort.Redstone) t;
            r.mode = (r.mode + 1) % 3;
            r.markDirty();
            w.notifyBlockUpdate(p, s, s, 3);
            pl.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation("tooltip.oritech.reactor_port_mode." + r.mode), true);
            return true;
        }
        // Oritech ReactorRedstonePortBlock only has an analog (comparator) output. It used to be a weak power source here, so dust
        // next to it bent into the port and powered it back = reactor paused by its own gauge (showcase bug 12-05).
        @Override public boolean hasComparatorInputOverride(IBlockState s) { return true; }
        @Override public int getComparatorInputOverride(IBlockState s, World w, BlockPos p) {
            TileEntity t = w.getTileEntity(p);
            return t instanceof TileReactorPort.Redstone ? ((TileReactorPort.Redstone) t).power : 0;
        }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
    }
}
