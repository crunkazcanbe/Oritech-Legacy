package com.pride.oritech.block;

import com.pride.oritech.tile.TileAddon;
import com.pride.oritech.tile.TileCore;
import com.pride.oritech.tile.TileMachine;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.List;

/**
 * Oritech MachineAddonBlock: attaches to a machine's addon slot (floor/wall/ceiling like a lever), or chains through extenders.
 * Stats (AddonSettings + OritechStartupConfig defaults) are summed by {@link TileMachine#initAddons}.
 */
public class BlockAddon extends Block implements ITileEntityProvider {
    public enum Face implements IStringSerializable {
        FLOOR, WALL, CEILING;
        @Override public String getName() { return name().toLowerCase(); }
    }

    public enum Special { NONE, FLUID, BOILER, QUARRY, YIELD, SILK, HUNTER, CROP, COMBI, REDSTONE, PROXY }

    public static class Def {
        public float speed = 1, efficiency = 1;
        public int capacity, insert, chambers;
        public boolean extender;
        public Special special = Special.NONE;
        Def speed(float s, float e) { speed = s; efficiency = e; return this; }
        Def energy(int c, int i) { capacity = c; insert = i; return this; }
    }

    public static Def def(String name) {
        Def d = new Def();
        switch (name) {
            case "machine_speed_addon": return d.speed(0.5f, 1.2f);
            case "machine_efficiency_addon": return d.speed(1f, 0.8f);
            case "machine_ultimate_addon": return d.speed(0.25f, 1.1f);
            case "machine_processing_addon": d.chambers = 1; return d.speed(1f, 1.5f);
            case "machine_capacitor_addon": return d.energy(2_000_000, 2_000);
            case "machine_acceptor_addon": return d.energy(500_000, 5_000);
            case "machine_fluid_addon": d.special = Special.FLUID; return d;
            case "steam_boiler_addon": d.special = Special.BOILER; return d;
            case "capacitor_addon_extender": d.extender = true; return d.energy(2_500_000, 1_000);
            case "machine_extender": d.extender = true; return d;
            // enderic laser addons (Oritech AddonSettings defaults: no stat change, read by LaserArmBlockEntity.getAdditionalStatFromAddon)
            case "quarry_addon": d.special = Special.QUARRY; return d;
            case "machine_yield_addon": d.special = Special.YIELD; return d;
            case "machine_silk_touch_addon": d.special = Special.SILK; return d;
            case "machine_hunter_addon": d.special = Special.HUNTER; return d;
            case "crop_filter_addon": d.special = Special.CROP; return d;
            case "machine_redstone_addon": d.special = Special.REDSTONE; return d;
            case "machine_inventory_proxy_addon": d.special = Special.PROXY; return d;
            case "machine_combi_addon": d.special = Special.COMBI; return d; // stats come from the shrinker (item / tile NBT "combi")
            default: return d;
        }
    }

    public static final PropertyBool USED = PropertyBool.create("addon_used");
    public static final PropertyDirection FACING = BlockHorizontal.FACING;
    public static final PropertyEnum<Face> FACE = PropertyEnum.create("face", Face.class);
    public final Def addon;
    /** extenders are plain blocks without face/facing */
    final boolean attached;

    public BlockAddon(String name) {
        super(Material.IRON);
        this.addon = def(name);
        this.attached = !addon.extender;
        setHardness(2f);
        setResistance(6f);
        setHarvestLevel("pickaxe", 0);
        IBlockState s = blockState.getBaseState().withProperty(USED, false);
        if (attached) s = s.withProperty(FACING, EnumFacing.NORTH).withProperty(FACE, Face.FLOOR);
        setDefaultState(s);
    }

    @Override protected BlockStateContainer createBlockState() {
        // the extender check must not use the instance field (called from the super constructor)
        return new BlockStateContainer(this, USED, FACING, FACE);
    }

    @Override public IBlockState getStateFromMeta(int m) {
        IBlockState s = getDefaultState();
        if (!attached) return s;
        return s.withProperty(FACING, EnumFacing.getHorizontal(m & 3)).withProperty(FACE, Face.values()[Math.min(2, m >> 2)]);
    }

    /** USED is not stored in meta (24 states > 16): it comes from the tile's controller (synced to the client) */
    @Override public int getMetaFromState(IBlockState s) {
        if (!attached) return 0;
        return s.getValue(FACING).getHorizontalIndex() | s.getValue(FACE).ordinal() << 2;
    }

    @Override public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
        TileEntity t = w.getTileEntity(p);
        return s.withProperty(USED, t instanceof TileAddon && ((TileAddon) t).controller != null);
    }

    public static boolean used(IBlockAccess w, BlockPos p) {
        TileEntity t = w.getTileEntity(p);
        return t instanceof TileAddon && ((TileAddon) t).controller != null;
    }

    /** lever rules: clicked side of a wall -> wall facing out; top/bottom -> floor/ceiling turned to the player */
    @Override
    public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer) {
        IBlockState s = getDefaultState();
        if (!attached) return s;
        if (side == EnumFacing.UP) return s.withProperty(FACE, Face.FLOOR).withProperty(FACING, placer.getHorizontalFacing());
        if (side == EnumFacing.DOWN) return s.withProperty(FACE, Face.CEILING).withProperty(FACING, placer.getHorizontalFacing());
        return s.withProperty(FACE, Face.WALL).withProperty(FACING, side);
    }

    /** Oritech MachineAddonBlock.setPlacedBy: find the machine (directly, through a core or a used addon/extender) and re-init it */
    @Override
    public void onBlockPlacedBy(World w, BlockPos p, IBlockState s, EntityLivingBase placer, ItemStack stack) {
        TileEntity te = w.getTileEntity(p);
        if (addon.special == Special.COMBI && te instanceof TileAddon && stack.hasTagCompound()) ((TileAddon) te).combi = stack.getTagCompound().getCompoundTag("combi");
        if (w.isRemote) return;
        for (EnumFacing f : EnumFacing.VALUES) {
            TileMachine m = machineAt(w, p.offset(f));
            if (m != null) { m.initAddons(null); return; }
        }
    }

    static TileMachine machineAt(World w, BlockPos c) {
        TileEntity t = w.getTileEntity(c);
        if (t instanceof TileMachine) return (TileMachine) t;
        if (t instanceof TileCore) return BlockCore.controller(w, c);
        if (t instanceof TileAddon && used(w, c)) return ((TileAddon) t).machine();
        return null;
    }

    @Override
    public void breakBlock(World w, BlockPos p, IBlockState s) {
        TileEntity t = w.getTileEntity(p);
        if (!w.isRemote && t instanceof TileAddon && used(w, p)) {
            TileMachine m = ((TileAddon) t).machine();
            if (m != null) m.initAddons(p);
        }
        super.breakBlock(w, p, s);
    }

    @Override public TileEntity createNewTileEntity(World w, int meta) { return addon.special == Special.REDSTONE ? new TileAddon.Control() : new TileAddon(); }

    /** Oritech RedstoneAddon (Control Unit): right-click cycles the mode, sneak + right-click the watched slot.
     *  Inventory Proxy Addon: right-click cycles the slot it exposes to pipes / hoppers. */
    @Override
    public boolean onBlockActivated(World w, BlockPos p, IBlockState s, net.minecraft.entity.player.EntityPlayer pl, net.minecraft.util.EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (addon.special != Special.REDSTONE && addon.special != Special.PROXY) return false;
        if (pl.getHeldItem(hand).getItem() == com.pride.oritech.Oritech.WRENCH) return false;
        TileEntity t = w.getTileEntity(p);
        if (w.isRemote || !(t instanceof TileAddon)) return true;
        TileAddon a = (TileAddon) t;
        TileMachine m = a.machine();
        int slots = m == null ? 1 : Math.max(1, m.inv.size());
        if (addon.special == Special.PROXY || pl.isSneaking()) {
            a.slot = (a.slot + 1) % slots;
            pl.sendStatusMessage(new net.minecraft.util.text.TextComponentString(net.minecraft.util.text.translation.I18n.translateToLocal("title.oritech.inventory_proxy") + ": slot " + (a.slot + 1) + " / " + slots), true);
        } else {
            a.mode = (a.mode + 1) % TileAddon.MODES.length;
            pl.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation("title.oritech.redstone_" + TileAddon.MODES[a.mode]), true);
            if (m != null) m.redstoneOff = false;
        }
        a.markDirty();
        w.notifyBlockUpdate(p, s, s, 3);
        return true;
    }

    @Override
    public void neighborChanged(IBlockState s, World w, BlockPos p, Block b, BlockPos from) {
        if (addon.special != Special.REDSTONE || w.isRemote) return;
        TileEntity t = w.getTileEntity(p);
        if (t instanceof TileAddon.Control) ((TileAddon.Control) t).powered(w.isBlockPowered(p));
    }

    @Override public boolean hasComparatorInputOverride(IBlockState s) { return addon.special == Special.REDSTONE; }
    @Override public int getComparatorInputOverride(IBlockState s, World w, BlockPos p) {
        TileEntity t = w.getTileEntity(p);
        return t instanceof TileAddon.Control ? ((TileAddon.Control) t).output : 0;
    }

    /** the Control Unit's blockstate also has "powered" (Oritech's lit lamp) */
    public static class Control extends BlockAddon {
        public static final PropertyBool POWERED = PropertyBool.create("powered");
        public Control(String name) { super(name); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, USED, FACING, FACE, POWERED); }
        @Override public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
            TileEntity t = w.getTileEntity(p);
            return super.getActualState(s, w, p).withProperty(POWERED, t instanceof TileAddon.Control && ((TileAddon.Control) t).isPowered);
        }
    }

    /** the combi addon keeps its shrunk stats when broken */
    @Override
    public void getDrops(net.minecraft.util.NonNullList<ItemStack> drops, IBlockAccess w, BlockPos p, IBlockState s, int fortune) {
        ItemStack st = new ItemStack(this);
        TileEntity t = w.getTileEntity(p);
        if (addon.special == Special.COMBI && t instanceof TileAddon && ((TileAddon) t).combi != null) {
            st.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
            st.getTagCompound().setTag("combi", ((TileAddon) t).combi);
        }
        drops.add(st);
    }
    @Override public boolean removedByPlayer(IBlockState s, World w, BlockPos p, net.minecraft.entity.player.EntityPlayer pl, boolean harvest) {
        return harvest || super.removedByPlayer(s, w, p, pl, false);
    }
    @Override public void harvestBlock(World w, net.minecraft.entity.player.EntityPlayer pl, BlockPos p, IBlockState s, TileEntity te, ItemStack tool) {
        super.harvestBlock(w, pl, p, s, te, tool);
        w.setBlockToAir(p);
    }
    @Override public boolean isOpaqueCube(IBlockState s) { return false; }
    @Override public boolean isFullCube(IBlockState s) { return false; }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    @Override public boolean doesSideBlockRendering(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing f) { return false; }

    @Override
    public void addInformation(ItemStack st, World w, List<String> tip, ITooltipFlag flag) {
        if (addon.special == Special.COMBI) {
            net.minecraft.nbt.NBTTagCompound c = st.hasTagCompound() ? st.getTagCompound().getCompoundTag("combi") : new net.minecraft.nbt.NBTTagCompound();
            comboTip(c, tip);
            tip.add(TextFormatting.DARK_GRAY + net.minecraft.client.resources.I18n.format("tooltip.oritech.combi_addon_desc"));
            return;
        }
        if (addon.speed != 1) tip.add(TextFormatting.GRAY + String.format("Speed: %+d%%", Math.round((1 / addon.speed - 1) * 100)));
        if (addon.efficiency != 1) tip.add(TextFormatting.GRAY + String.format("Energy use: %+d%%", Math.round((addon.efficiency - 1) * 100)));
        if (addon.chambers > 0) tip.add(TextFormatting.GRAY + "+" + addon.chambers + " processing chamber (more items per cycle)");
        if (addon.capacity > 0) tip.add(TextFormatting.GRAY + String.format("+%,d RF capacity, +%,d RF/t", addon.capacity, addon.insert));
        if (addon.extender) tip.add(TextFormatting.GRAY + "Extender: more addons can attach to it (count = machine core tier)");
        if (addon.special == Special.FLUID) tip.add(TextFormatting.GRAY + "Centrifuge: adds fluid tanks and fluid recipes");
        if (addon.special == Special.BOILER) tip.add(TextFormatting.GRAY + "Generators: make steam from water instead of RF");
        String laser = addon.special == Special.QUARRY ? "quarry" : addon.special == Special.YIELD ? "yield" : addon.special == Special.SILK ? "silk_touch"
                : addon.special == Special.HUNTER ? "hunter" : addon.special == Special.CROP ? "crop" : null;
        if (addon.special == Special.REDSTONE) { tip.add(TextFormatting.GRAY + net.minecraft.client.resources.I18n.format("tooltip.oritech.addon_redstone_desc")); tip.add(TextFormatting.DARK_GRAY + "Right-click: mode, sneak + right-click: slot"); }
        if (addon.special == Special.PROXY) { tip.add(TextFormatting.GRAY + net.minecraft.client.resources.I18n.format("tooltip.oritech.addon_proxy_desc")); tip.add(TextFormatting.DARK_GRAY + "Right-click: slot"); }
        if (laser != null) tip.add(TextFormatting.GRAY + net.minecraft.client.resources.I18n.format("tooltip.oritech.addon_" + laser + "_desc"));
        tip.add(TextFormatting.DARK_GRAY + "Place on a machine's addon slot");
    }

    /** shrinker / combi addon stat lines */
    public static void comboTip(net.minecraft.nbt.NBTTagCompound c, List<String> tip) {
        if (c.hasNoTags()) return;
        float sp = c.getFloat("speed"), ef = c.getFloat("efficiency");
        tip.add(TextFormatting.GRAY + String.format("Speed: %+d%%", Math.round((1 / sp - 1) * 100)));
        tip.add(TextFormatting.GRAY + String.format("Energy use: %+d%%", Math.round((ef - 1) * 100)));
        if (c.getInteger("capacity") > 0) tip.add(TextFormatting.GRAY + String.format("+%,d RF capacity, +%,d RF/t", c.getInteger("capacity"), c.getInteger("insert")));
        if (c.getInteger("chambers") > 0) tip.add(TextFormatting.GRAY + "+" + c.getInteger("chambers") + " chambers");
        if (c.getBoolean("fluid")) tip.add(TextFormatting.GRAY + net.minecraft.client.resources.I18n.format("tooltip.oritech.addon_combi_fluid"));
        if (c.getInteger("quarry") > 0) tip.add(TextFormatting.GRAY + net.minecraft.client.resources.I18n.format("tooltip.oritech.addon_combi_quarry", c.getInteger("quarry")));
        if (c.getInteger("yield") > 0) tip.add(TextFormatting.GRAY + net.minecraft.client.resources.I18n.format("tooltip.oritech.addon_combi_yield", c.getInteger("yield")));
        if (c.getBoolean("crop")) tip.add(TextFormatting.GRAY + net.minecraft.client.resources.I18n.format("tooltip.oritech.addon_combi_crop"));
        if (c.getBoolean("silk")) tip.add(TextFormatting.GRAY + net.minecraft.client.resources.I18n.format("tooltip.oritech.addon_combi_silk"));
    }
}
