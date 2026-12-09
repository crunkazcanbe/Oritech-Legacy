package com.pride.oritech.tile;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldSavedData;

import java.util.*;

/**
 * Oritech PoleNetworkData (saved per dimension): the pole link graph plus ONE shared energy buffer per connected network,
 * so a network keeps its energy and moves it even when the poles in between are in unloaded chunks.
 * Topology changes rebuild the components; every old network hands its energy to the new ones in proportion to their poles.
 */
public class PoleNets extends WorldSavedData {
    public static final String NAME = "oritech_pole_networks";
    final Map<BlockPos, Set<BlockPos>> graph = new HashMap<>();
    final Map<BlockPos, Integer> netOf = new HashMap<>();
    final Map<Integer, Long> energy = new HashMap<>();
    int nextId = 1;

    public PoleNets() { super(NAME); }
    public PoleNets(String n) { super(n); }

    public static PoleNets get(World w) {
        PoleNets d = (PoleNets) w.getPerWorldStorage().getOrLoadData(PoleNets.class, NAME);
        if (d == null) { d = new PoleNets(); w.getPerWorldStorage().setData(NAME, d); }
        return d;
    }

    public boolean has(BlockPos p) { return graph.containsKey(p) && !graph.get(p).isEmpty(); }

    public long energyOf(BlockPos p) { Integer n = netOf.get(p); return n == null ? 0 : energy.getOrDefault(n, 0L); }

    public void setEnergy(BlockPos p, long e) {
        Integer n = netOf.get(p);
        if (n == null) return;
        energy.put(n, Math.max(0, e));
        markDirty();
    }

    public int size(BlockPos p) { Integer n = netOf.get(p); return n == null ? 0 : (int) netOf.values().stream().filter(n::equals).count(); }

    public void link(BlockPos a, BlockPos b) {
        graph.computeIfAbsent(a, k -> new HashSet<>()).add(b);
        graph.computeIfAbsent(b, k -> new HashSet<>()).add(a);
        rebuild();
    }

    public void unlink(BlockPos a, BlockPos b) {
        if (graph.containsKey(a)) graph.get(a).remove(b);
        if (graph.containsKey(b)) graph.get(b).remove(a);
        rebuild();
    }

    public void remove(BlockPos a) {
        Set<BlockPos> l = graph.remove(a);
        if (l != null) for (BlockPos o : l) if (graph.containsKey(o)) graph.get(o).remove(a);
        rebuild();
    }

    void rebuild() {
        graph.values().removeIf(Set::isEmpty);
        graph.keySet().removeIf(k -> graph.get(k).isEmpty());
        // energy share per pole from the old networks
        Map<Integer, Integer> oldSize = new HashMap<>();
        for (Integer n : netOf.values()) oldSize.merge(n, 1, Integer::sum);
        Map<BlockPos, Double> share = new HashMap<>();
        for (Map.Entry<BlockPos, Integer> e : netOf.entrySet())
            share.put(e.getKey(), energy.getOrDefault(e.getValue(), 0L) / (double) oldSize.get(e.getValue()));
        netOf.clear();
        energy.clear();
        for (BlockPos start : graph.keySet()) {
            if (netOf.containsKey(start)) continue;
            int id = nextId++;
            double sum = 0;
            ArrayDeque<BlockPos> q = new ArrayDeque<>();
            q.add(start);
            while (!q.isEmpty()) {
                BlockPos p = q.poll();
                if (netOf.containsKey(p)) continue;
                netOf.put(p, id);
                sum += share.getOrDefault(p, 0d);
                for (BlockPos o : graph.getOrDefault(p, Collections.emptySet())) if (!netOf.containsKey(o)) q.add(o);
            }
            energy.put(id, Math.min(PoleLogic.CAPACITY, Math.round(sum)));
        }
        markDirty();
    }

    @Override
    public void readFromNBT(NBTTagCompound t) {
        graph.clear(); netOf.clear(); energy.clear();
        NBTTagList l = t.getTagList("poles", 10);
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound c = l.getCompoundTagAt(i);
            BlockPos p = BlockPos.fromLong(c.getLong("p"));
            Set<BlockPos> s = new HashSet<>();
            NBTTagList ll = c.getTagList("links", 4);
            for (int j = 0; j < ll.tagCount(); j++) s.add(BlockPos.fromLong(((net.minecraft.nbt.NBTTagLong) ll.get(j)).getLong()));
            graph.put(p, s);
            netOf.put(p, c.getInteger("net"));
        }
        NBTTagList n = t.getTagList("nets", 10);
        for (int i = 0; i < n.tagCount(); i++) energy.put(n.getCompoundTagAt(i).getInteger("id"), n.getCompoundTagAt(i).getLong("e"));
        nextId = Math.max(1, t.getInteger("next"));
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound t) {
        NBTTagList l = new NBTTagList();
        for (Map.Entry<BlockPos, Set<BlockPos>> e : graph.entrySet()) {
            NBTTagCompound c = new NBTTagCompound();
            c.setLong("p", e.getKey().toLong());
            NBTTagList ll = new NBTTagList();
            for (BlockPos o : e.getValue()) ll.appendTag(new net.minecraft.nbt.NBTTagLong(o.toLong()));
            c.setTag("links", ll);
            c.setInteger("net", netOf.getOrDefault(e.getKey(), 0));
            l.appendTag(c);
        }
        t.setTag("poles", l);
        NBTTagList n = new NBTTagList();
        for (Map.Entry<Integer, Long> e : energy.entrySet()) {
            NBTTagCompound c = new NBTTagCompound();
            c.setInteger("id", e.getKey());
            c.setLong("e", e.getValue());
            n.appendTag(c);
        }
        t.setTag("nets", n);
        t.setInteger("next", nextId);
        return t;
    }
}
