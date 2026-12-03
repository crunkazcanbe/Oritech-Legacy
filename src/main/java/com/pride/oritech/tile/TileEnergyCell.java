package com.pride.oritech.tile;

import com.pride.oritech.block.BlockFacing;
import com.pride.oritech.util.Energy;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;

/**
 * Plain FE buffer. Accelerator motor (Oritech AcceleratorMotorBlockEntity: 5M RF, in/out 5M) and Tachyon Absorber
 * (ParticleCollectorBlockEntity: 1M RF, filled by tachyons, pushes everything into the block behind it).
 */
public class TileEnergyCell extends TileEntity implements ITickable {
    public Energy energy;
    boolean collector;

    public TileEnergyCell() { this(false); }
    public TileEnergyCell(boolean collector) {
        this.collector = collector;
        energy = collector ? new Energy(1_000_000, 0, 1_000_000, this::markDirty) : new Energy(5_000_000, 5_000_000, 5_000_000, this::markDirty);
    }

    public void tachyon(int amount) {
        energy.set(energy.getEnergyStored() + amount);
        markDirty();
        if (world instanceof net.minecraft.world.WorldServer) {
            EnumFacing f = facing();
            ((net.minecraft.world.WorldServer) world).spawnParticle(net.minecraft.util.EnumParticleTypes.SWEEP_ATTACK,
                    pos.getX() + 0.5 + f.getFrontOffsetX(), pos.getY() + 0.5 + f.getFrontOffsetY(), pos.getZ() + 0.5 + f.getFrontOffsetZ(), 2, 0.5, 0.5, 0.5, 0.15);
        }
    }

    EnumFacing facing() { return BlockFacing.facing(world.getBlockState(pos)); }

    @Override
    public void update() {
        if (world.isRemote || !collector || energy.getEnergyStored() <= 0) return;
        energy.pushTo(world, pos, facing().getOpposite(), Integer.MAX_VALUE);
    }

    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == CapabilityEnergy.ENERGY || super.hasCapability(c, f); }
    @Override @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> c, EnumFacing f) { return c == CapabilityEnergy.ENERGY ? (T) energy : super.getCapability(c, f); }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setBoolean("collector", collector); t.setInteger("energy", energy.getEnergyStored()); return t; }
    @Override public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t);
        if (t.getBoolean("collector") != collector) { collector = t.getBoolean("collector"); energy = new TileEnergyCell(collector).energy; }
        energy.set(t.getInteger("energy"));
    }
    @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
}
