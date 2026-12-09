package com.pride.oritech.tile;

import com.pride.oritech.MachineDef;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

import java.util.*;

/**
 * Oritech PowerPoleEntity: poles 50-1000 blocks apart are linked (and unlinked) with a target designator; linked poles form a network.
 * Energy goes in on any side (Oritech: the green marker) and leaves on the red side (counter-clockwise of the facing) of any pole
 * in the network. Like Oritech the whole network shares ONE 1M buffer (PoleNets, saved per dimension), so it works across unloaded chunks.
 * Holding a wrench, right-click near a cable to ride it (zipline, ZiplineClient).
 */
public class PoleLogic {
    public static final int CAPACITY = 1_000_000, MIN = 50, MAX = 1000;
    final TileMachine m;
    public final Set<BlockPos> links = new HashSet<>();

    PoleLogic(TileMachine m) { this.m = m; }

    PoleNets nets() { return m.getWorld() != null && !m.getWorld().isRemote ? PoleNets.get(m.getWorld()) : null; }

    /** the pole's energy view: the shared network buffer on the server (empty while not linked), the synced value on the client */
    public class NetEnergy extends com.pride.oritech.util.Energy {
        NetEnergy() { super(CAPACITY, CAPACITY, CAPACITY, m::markDirty); }
        boolean live() { PoleNets n = nets(); return n != null && n.has(m.getPos()); }
        public int shown; // client: last synced network energy
        @Override public int getEnergyStored() { return live() ? (int) nets().energyOf(m.getPos()) : nets() != null ? 0 : shown; }
        @Override public void set(int e) {
            if (live()) nets().setEnergy(m.getPos(), Math.max(0, Math.min(CAPACITY, e)));
            else if (nets() == null) shown = e;
        }
        /** old 0.4 per-pole buffer from NBT (moved into the network on the next tick) */
        int superStored() { return energy; }
        void clearLocal() { energy = 0; m.markDirty(); }
        public void load(int local) { energy = local; }
        @Override public int space() { return CAPACITY - getEnergyStored(); }
        @Override public int receiveEnergy(int max, boolean sim) {
            if (!live()) return 0;
            int r = Math.min(max, space());
            if (!sim && r > 0) set(getEnergyStored() + r);
            return r;
        }
        @Override public int extractEnergy(int max, boolean sim) {
            if (!live()) return 0;
            int r = Math.min(max, getEnergyStored());
            if (!sim && r > 0) set(getEnergyStored() - r);
            return r;
        }
        @Override public boolean canReceive() { return true; }
    }

    public EnumFacing outputSide() { return m.facing().getOpposite().rotateYCCW(); }

    boolean connected() { return !links.isEmpty(); }

    TileMachine pole(BlockPos p) {
        if (!m.getWorld().isBlockLoaded(p)) return null;
        TileEntity t = m.getWorld().getTileEntity(p);
        return t instanceof TileMachine && ((TileMachine) t).pole != null ? (TileMachine) t : null;
    }

    void tick() {
        PoleNets n = nets();
        if (n == null) return;
        // poles linked before 0.5.0 (per-pole buffers): put the link graph + old buffer into the saved network once
        if (!links.isEmpty() && !n.has(m.getPos())) for (BlockPos l : links) n.link(m.getPos(), l);
        if (m.energy instanceof NetEnergy && ((NetEnergy) m.energy).superStored() > 0 && n.has(m.getPos())) {
            n.setEnergy(m.getPos(), Math.min(CAPACITY, n.energyOf(m.getPos()) + ((NetEnergy) m.energy).superStored()));
            ((NetEnergy) m.energy).clearLocal();
        }
        if (!connected() || !m.assembled) return;
        EnumFacing out = outputSide();
        TileEntity te = m.getWorld().getTileEntity(m.getPos().offset(out));
        if (te == null || te instanceof TileMachine && ((TileMachine) te).pole != null || !te.hasCapability(CapabilityEnergy.ENERGY, out.getOpposite())) return;
        IEnergyStorage dst = te.getCapability(CapabilityEnergy.ENERGY, out.getOpposite());
        if (dst == null || !dst.canReceive()) return;
        int have = m.energy.getEnergyStored();
        if (have <= 0) return;
        int got = dst.receiveEnergy(have, false);
        if (got > 0) {
            m.energy.set(have - got);
            if (m.getWorld().rand.nextFloat() > 0.95f)
                ((net.minecraft.world.WorldServer) m.getWorld()).spawnParticle(net.minecraft.util.EnumParticleTypes.FIREWORKS_SPARK,
                        m.getPos().getX() + 0.5, m.getPos().getY() + 2.5, m.getPos().getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0.05);
        }
    }

    /** designator used on this pole while holding another pole's position: link / unlink (Oritech assignNewTarget) */
    public void link(BlockPos target, EntityPlayer p) {
        TileEntity te = m.getWorld().getTileEntity(target);
        if (te instanceof TileCore && ((TileCore) te).ctrl() != null) { te = ((TileCore) te).ctrl(); target = te.getPos(); }
        net.minecraft.util.SoundEvent e = net.minecraft.util.SoundEvent.REGISTRY.getObject(new net.minecraft.util.ResourceLocation("oritech", "electric_shock"));
        if (e != null) m.getWorld().playSound(null, m.getPos(), e, net.minecraft.util.SoundCategory.PLAYERS, 0.7f, 0.85f + m.getWorld().rand.nextFloat() * 0.3f);
        int dist = ArcaneLogic.manhattan(target, m.getPos());
        if (dist < MIN || dist > MAX) { p.sendMessage(new TextComponentTranslation("message.oritech.target_designator.pole_dist_invalid", MIN, MAX, dist)); return; }
        if (!(te instanceof TileMachine) || ((TileMachine) te).def != MachineDef.POWER_POLE || target.equals(m.getPos())) {
            p.sendMessage(new TextComponentTranslation("message.oritech.target_designator.pole_position_invalid"));
            return;
        }
        TileMachine o = (TileMachine) te;
        if (links.contains(target)) {
            links.remove(target);
            o.pole.links.remove(m.getPos());
            nets().unlink(m.getPos(), target);
            p.sendMessage(new TextComponentTranslation("message.oritech.target_designator.removing_pole_connection"));
        } else {
            links.add(target);
            o.pole.links.add(m.getPos());
            nets().link(m.getPos(), target);
            p.sendMessage(new TextComponentTranslation("message.oritech.target_designator.connected_poles"));
        }
        m.markDirty(); m.sync();
        o.markDirty(); o.sync();
    }

    public void removed() {
        if (nets() != null) nets().remove(m.getPos());
        for (BlockPos l : links) {
            TileMachine o = pole(l);
            if (o != null) { o.pole.links.remove(m.getPos()); o.markDirty(); o.sync(); }
        }
    }

    void write(NBTTagCompound t) {
        NBTTagList l = new NBTTagList();
        for (BlockPos p : links) { NBTTagCompound c = new NBTTagCompound(); c.setLong("p", p.toLong()); l.appendTag(c); }
        t.setTag("poles", l);
    }

    void read(NBTTagCompound t) {
        links.clear();
        NBTTagList l = t.getTagList("poles", 10);
        for (int i = 0; i < l.tagCount(); i++) links.add(BlockPos.fromLong(l.getCompoundTagAt(i).getLong("p")));
    }
}
