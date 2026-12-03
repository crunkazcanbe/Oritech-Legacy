package com.pride.oritech.block;

import com.pride.oritech.MachineDef;
import com.pride.oritech.Oritech;
import com.pride.oritech.tile.TileMachine;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidUtil;

public class BlockMachine extends Block implements ITileEntityProvider {
    public static final PropertyDirection FACING = BlockHorizontal.FACING;
    public static final PropertyBool ASSEMBLED = PropertyBool.create("assembled");
    public final MachineDef def;

    public BlockMachine(MachineDef def) {
        super(Material.IRON);
        this.def = def;
        setHardness(2.5f);
        setResistance(10f);
        setHarvestLevel("pickaxe", 0);
        setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(ASSEMBLED, !def.isMultiblock()));
    }

    @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, ASSEMBLED); }
    @Override public IBlockState getStateFromMeta(int m) {
        return getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(m & 3)).withProperty(ASSEMBLED, (m & 4) != 0 || !def.isMultiblock());
    }
    @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex() | (s.getValue(ASSEMBLED) ? 4 : 0); }

    @Override
    public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int meta, EntityLivingBase placer) {
        // Oritech: machine front faces the player
        if (def == MachineDef.REFINERY_MODULE) // modules line up with the refinery under them, wherever the player stands
            for (int dy = 2; dy <= 3; dy++) {
                IBlockState r = w.getBlockState(p.down(dy));
                if (r.getBlock() instanceof BlockMachine && ((BlockMachine) r.getBlock()).def == MachineDef.REFINERY)
                    return getDefaultState().withProperty(FACING, r.getValue(FACING));
            }
        if (def.fixedFacing) return getDefaultState().withProperty(FACING, EnumFacing.NORTH);
        if (def.kind == MachineDef.Kind.LASER) CLICKED.set(f);
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    /** clicked face between getStateForPlacement and onBlockPlacedBy (laser wall / ceiling mounting) */
    static final ThreadLocal<EnumFacing> CLICKED = new ThreadLocal<>();

    @Override
    public void onBlockPlacedBy(World w, BlockPos p, IBlockState s, EntityLivingBase placer, ItemStack stack) {
        TileEntity t = w.getTileEntity(p);
        if (t instanceof TileMachine && def.kind == MachineDef.Kind.LASER && CLICKED.get() != null) {
            ((TileMachine) t).mount = CLICKED.get();
            CLICKED.remove();
            t.markDirty();
            if (!w.isRemote) w.notifyBlockUpdate(p, s, s, 3);
        }
        if (t instanceof TileMachine && !def.isMultiblock()) {
            ((TileMachine) t).deployAt = w.getTotalWorldTime();
            if (!w.isRemote) ((TileMachine) t).initAddons(null);
        }
    }

    @Override public TileEntity createNewTileEntity(World w, int meta) { return new TileMachine(def); }
    @Override public EnumBlockRenderType getRenderType(IBlockState s) { return def.geo ? EnumBlockRenderType.ENTITYBLOCK_ANIMATED : EnumBlockRenderType.MODEL; }
    @Override public boolean isOpaqueCube(IBlockState s) { return false; }
    @Override public boolean isFullCube(IBlockState s) { return false; }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (w.isRemote) return true;
        TileEntity t = w.getTileEntity(p);
        if (!(t instanceof TileMachine)) return false;
        TileMachine m = (TileMachine) t;
        ItemStack held = pl.getHeldItem(hand);
        if (def.isMultiblock() && !m.assembled) return m.tryAssemble(pl, held);
        if (held.getItem() instanceof com.pride.oritech.ItemDesignator) {
            BlockPos target = com.pride.oritech.ItemDesignator.stored(held);
            if (m.laser != null && m.laser.hunter > 0) { // Oritech: the designator cycles the hunter target mode
                m.laser.hunterMode = (m.laser.hunterMode + 1) % 3;
                m.markDirty();
                String[] modes = {"hunter_hostile", "hunter_neutral", "hunter_all"};
                pl.sendMessage(new net.minecraft.util.text.TextComponentTranslation("message.oritech.target_designator.hunter_target",
                        new net.minecraft.util.text.TextComponentTranslation("message.oritech.target_designator." + modes[m.laser.hunterMode])));
                return true;
            }
            if (m.pole != null && target != null && !target.equals(p)) {
                m.pole.link(target, pl);
                held.setTagCompound(null); // Oritech: designator cleared
                return true;
            }
            if (m.laser != null && target != null) {
                if (m.laser.designate(target)) pl.sendMessage(new net.minecraft.util.text.TextComponentTranslation("message.oritech.target_designator.position_saved"));
                return true;
            }
            return false; // let the designator store this machine as its target
        }
        if (m.hasFluids() && FluidUtil.interactWithFluidHandler(pl, hand, m.fluids)) return true;
        if (m.frame != null) { // Oritech FrameInteractionBlock: right click looks for the frame behind the machine
            BlockPos bad = m.frame.tryFindFrame();
            if (bad != null) {
                ((net.minecraft.world.WorldServer) w).spawnParticle(net.minecraft.util.EnumParticleTypes.REDSTONE, bad.getX() + 0.5, bad.getY() + 0.5, bad.getZ() + 0.5, 30, 0.4, 0.4, 0.4, 0d);
                pl.sendMessage(new net.minecraft.util.text.TextComponentTranslation("message.oritech.machine_frame.missing_frame"));
                return true;
            }
        }
        if (def.kind == MachineDef.Kind.PUMP) {
            pl.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation("message.oritech.pump." + m.pumpMessage()), true);
            return true;
        }
        if (def.kind == MachineDef.Kind.MODULE) {
            // modules have no screen of their own: show the refinery below
            TileMachine r = m.refinery();
            if (r == null) {
                pl.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation("message.oritech.refinery_module.no_refinery"), true);
                return true;
            }
            m = r;
        }
        if (def.kind == MachineDef.Kind.STATION) return true; // research stations have no screen
        if (m.augment != null) m.augment.findStations();
        m.initAddons(null);
        BlockPos g = m.getPos();
        pl.openGui(Oritech.INSTANCE, 0, w, g.getX(), g.getY(), g.getZ());
        return true;
    }

    @Override
    public void breakBlock(World w, BlockPos p, IBlockState s) {
        TileEntity t = w.getTileEntity(p);
        if (t instanceof TileMachine) {
            TileMachine m = (TileMachine) t;
            for (ItemStack st : m.inv) InventoryHelper.spawnItemStack(w, p.getX(), p.getY(), p.getZ(), st);
            m.disassemble();
            m.resetAddons();
            if (m.frame != null) m.frame.cleanup();
            if (m.pole != null) m.pole.removed();
        }
        super.breakBlock(w, p, s);
    }

    @Override public boolean hasComparatorInputOverride(IBlockState s) { return true; }
    @Override public int getComparatorInputOverride(IBlockState s, World w, BlockPos p) {
        TileEntity t = w.getTileEntity(p);
        if (!(t instanceof TileMachine)) return 0;
        TileMachine m = (TileMachine) t;
        return m.energy.getMaxEnergyStored() == 0 ? 0 : m.energy.getEnergyStored() * 15 / m.energy.getMaxEnergyStored();
    }

    @Override public boolean shouldSideBeRendered(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing f) { return !def.geo && super.shouldSideBeRendered(s, w, p, f); }
}
