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
 * in the network, up to 1M RF/t. This port keeps one 1M buffer per pole and draws from the whole (loaded) network.
 */
public class PoleLogic {
    public static final int CAPACITY = 1_000_000, MIN = 50, MAX = 1000;
    final TileMachine m;
    public final Set<BlockPos> links = new HashSet<>();

    PoleLogic(TileMachine m) { this.m = m; }

    public EnumFacing outputSide() { return m.facing().getOpposite().rotateYCCW(); }

    boolean connected() { return !links.isEmpty(); }

    TileMachine pole(BlockPos p) {
        if (!m.getWorld().isBlockLoaded(p)) return null;
        TileEntity t = m.getWorld().getTileEntity(p);
        return t instanceof TileMachine && ((TileMachine) t).pole != null ? (TileMachine) t : null;
    }

    /** all loaded poles of this network (BFS over links) */
    List<TileMachine> network() {
        List<TileMachine> l = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(m.getPos());
        while (!q.isEmpty() && l.size() < 256) {
            BlockPos p = q.poll();
            if (!seen.add(p)) continue;
            TileMachine t = pole(p);
            if (t == null) continue;
            l.add(t);
            q.addAll(t.pole.links);
        }
        return l;
    }

    void tick() {
        if (!connected() || !m.assembled) return;
        EnumFacing out = outputSide();
        TileEntity te = m.getWorld().getTileEntity(m.getPos().offset(out));
        if (te == null || te instanceof TileMachine && ((TileMachine) te).pole != null || !te.hasCapability(CapabilityEnergy.ENERGY, out.getOpposite())) return;
        IEnergyStorage dst = te.getCapability(CapabilityEnergy.ENERGY, out.getOpposite());
        if (dst == null || !dst.canReceive()) return;
        int want = dst.receiveEnergy(CAPACITY, true);
        for (TileMachine p : network()) {
            if (want <= 0) break;
            int take = Math.min(want, p.energy.getEnergyStored());
            if (take <= 0) continue;
            int got = dst.receiveEnergy(take, false);
            p.energy.set(p.energy.getEnergyStored() - got);
            p.markDirty();
            want -= got;
        }
        if (want < dst.receiveEnergy(CAPACITY, true) && m.getWorld().rand.nextFloat() > 0.95f)
            ((net.minecraft.world.WorldServer) m.getWorld()).spawnParticle(net.minecraft.util.EnumParticleTypes.FIREWORKS_SPARK,
                    m.getPos().getX() + 0.5, m.getPos().getY() + 2.5, m.getPos().getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0.05);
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
            p.sendMessage(new TextComponentTranslation("message.oritech.target_designator.removing_pole_connection"));
        } else {
            links.add(target);
            o.pole.links.add(m.getPos());
            p.sendMessage(new TextComponentTranslation("message.oritech.target_designator.connected_poles"));
        }
        m.markDirty(); m.sync();
        o.markDirty(); o.sync();
    }

    public void removed() {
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
