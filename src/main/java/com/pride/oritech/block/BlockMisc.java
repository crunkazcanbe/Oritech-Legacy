package com.pride.oritech.block;

import com.pride.oritech.tile.TileStorage;
import com.pride.oritech.tile.TileTank;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

import java.util.List;
import java.util.Random;

/** Small Oritech blocks: industrial lights, nukes, creative energy storage / tank. */
public final class BlockMisc {
    private BlockMisc() {}

    /** Oritech WallMountedLight (ceiling_light / ceiling_light_hanging): floor / wall / ceiling like a lever, light 15 */
    public static class Light extends Block {
        public static final PropertyDirection FACING = BlockHorizontal.FACING;
        public static final PropertyEnum<BlockAddon.Face> FACE = BlockAddon.FACE;
        public Light() {
            super(Material.GLASS);
            setHardness(0.5f);
            setLightLevel(1f);
            setSoundType(SoundType.METAL);
            setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(FACE, BlockAddon.Face.CEILING));
        }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, FACE); }
        @Override public IBlockState getStateFromMeta(int m) {
            return getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(m & 3)).withProperty(FACE, BlockAddon.Face.values()[Math.min(2, m >> 2)]);
        }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex() | s.getValue(FACE).ordinal() << 2; }
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer) {
            IBlockState s = getDefaultState();
            if (side == EnumFacing.UP) return s.withProperty(FACE, BlockAddon.Face.FLOOR).withProperty(FACING, placer.getHorizontalFacing());
            if (side == EnumFacing.DOWN) return s.withProperty(FACE, BlockAddon.Face.CEILING).withProperty(FACING, placer.getHorizontalFacing());
            return s.withProperty(FACE, BlockAddon.Face.WALL).withProperty(FACING, side);
        }
        static final AxisAlignedBB FLOOR = new AxisAlignedBB(0.125, 0, 0.125, 0.875, 0.4, 0.875), CEIL = new AxisAlignedBB(0.125, 0.6, 0.125, 0.875, 1, 0.875);
        @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            switch (s.getValue(FACE)) {
                case FLOOR: return FLOOR;
                case CEILING: return CEIL;
                default:
                    EnumFacing f = s.getValue(FACING);
                    return new AxisAlignedBB(0.125, 0.125, 0.125, 0.875, 0.875, 0.875).offset(-f.getFrontOffsetX() * 0.3, 0, -f.getFrontOffsetZ() * 0.3);
            }
        }
        @Override public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return NULL_AABB; }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
        @Override public net.minecraft.block.state.BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return net.minecraft.block.state.BlockFaceShape.UNDEFINED; }
    }

    /**
     * Oritech NukeBlock: redstone, flint and steel / fire charge, a burning arrow or another explosion sets it off.
     * Oritech then spawns its NuclearExplosion (radius 14 low-yield / 20 big); here, like the reactor meltdown, a vanilla
     * explosion of that radius after a 2 s fuse.
     */
    public static class Nuke extends Block {
        final boolean small;
        public Nuke(boolean small) {
            super(Material.TNT);
            this.small = small;
            setHardness(3f);
            setSoundType(SoundType.METAL);
        }
        void prime(World w, BlockPos p) {
            if (w.isRemote) return;
            if (!w.isUpdateScheduled(p, this)) {
                w.scheduleUpdate(p, this, 40);
                w.playSound(null, p, SoundEvents.ENTITY_TNT_PRIMED, SoundCategory.BLOCKS, 1f, 0.6f);
            }
        }
        @Override public void updateTick(World w, BlockPos p, IBlockState s, Random r) {
            if (w.getBlockState(p).getBlock() != this) return;
            w.setBlockToAir(p);
            w.newExplosion(null, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, small ? 14 : 20, true, true);
        }
        @Override public void onBlockAdded(World w, BlockPos p, IBlockState s) { if (w.isBlockPowered(p)) prime(w, p); }
        @Override public void neighborChanged(IBlockState s, World w, BlockPos p, Block b, BlockPos from) { if (w.isBlockPowered(p)) prime(w, p); }
        @Override public void onBlockExploded(World w, BlockPos p, Explosion e) {
            // keep the block so the chain reaction still happens (vanilla would just remove it)
            if (!w.isRemote) { w.scheduleUpdate(p, this, 5 + w.rand.nextInt(10)); }
        }
        @Override public boolean canDropFromExplosion(Explosion e) { return false; }
        @Override public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            ItemStack st = pl.getHeldItem(hand);
            if (st.getItem() != Items.FLINT_AND_STEEL && st.getItem() != Items.FIRE_CHARGE) return false;
            prime(w, p);
            if (st.getItem() == Items.FLINT_AND_STEEL) st.damageItem(1, pl);
            else if (!pl.capabilities.isCreativeMode) st.shrink(1);
            return true;
        }
        @Override public void onEntityCollidedWithBlock(World w, BlockPos p, IBlockState s, net.minecraft.entity.Entity e) {
            if (e instanceof EntityArrow && e.isBurning()) prime(w, p);
        }
        @Override public void addInformation(ItemStack st, World w, List<String> tip, ITooltipFlag f) {
            String k = small ? "block.oritech.low_yield_nuke.tooltip" : "block.oritech.nuke.tooltip";
            tip.add(TextFormatting.GOLD + "" + TextFormatting.ITALIC + net.minecraft.client.resources.I18n.format(k));
            tip.add(TextFormatting.GOLD + "" + TextFormatting.ITALIC + net.minecraft.client.resources.I18n.format(k + ".2"));
        }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }

    /** Oritech CreativeStorageBlockEntity: always full, pushes out of its target face, swallows anything put in */
    public static class CreativeStorage extends BlockStorage {
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new CreativeStorageTile(); }
    }
    public static class CreativeStorageTile extends TileStorage {
        @Override public void update() {
            if (world.isRemote) return;
            energy.set(CAPACITY);
            energy.pushTo(world, pos, target(), CAPACITY);
            energy.set(CAPACITY);
        }
    }

    /** Oritech creative tank: the fluid set by a bucket never runs out; sneak + empty hand clears it */
    public static class CreativeTank extends BlockTank {
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new CreativeTankTile(); }
        @Override public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity t = w.getTileEntity(p);
            if (pl.isSneaking() && pl.getHeldItem(hand).isEmpty() && t instanceof TileTank) {
                if (!w.isRemote) { ((TileTank) t).tank.setFluid(null); t.markDirty(); w.notifyBlockUpdate(p, s, s, 3); }
                return true;
            }
            return super.onBlockActivated(w, p, s, pl, hand, side, hx, hy, hz);
        }
    }
    public static class CreativeTankTile extends TileTank {
        @Override public void update() {
            FluidStack f = tank.getFluid();
            if (f != null && f.amount < CAPACITY) { f.amount = CAPACITY; markDirty(); }
            if (world.isRemote) return;
            if (world.getTotalWorldTime() % 20 == 0) world.updateComparatorOutputLevel(pos, getBlockType());
        }
    }
}
