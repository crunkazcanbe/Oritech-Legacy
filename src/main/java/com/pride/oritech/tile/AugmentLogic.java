package com.pride.oritech.tile;

import com.pride.oritech.MachineDef;
import com.pride.oritech.augment.Augments;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;

import java.util.HashSet;
import java.util.Set;

/**
 * Oritech AugmentApplicationEntity: up to 3 research stations on its station slots (0,0,-2), (1,0,2), (2,0,-1); researching costs
 * items (machine slots first, then the player's inventory), RF and time at the matching station kind; researched augments can be
 * installed into (and removed from) the player using the screen.
 */
public class AugmentLogic {
    static final int[][] SLOTS = {{0, 0, -2}, {1, 0, 2}, {2, 0, -1}};
    final TileMachine m;
    public final Set<String> researched = new HashSet<>();
    /** per station slot: kind (block name or ""), research running, augment, start, duration */
    public final String[] station = {"", "", ""};
    public final String[] selected = {"", "", ""};
    public final long[] start = new long[3], time = new long[3];

    AugmentLogic(TileMachine m) { this.m = m; }

    public void findStations() {
        for (int i = 0; i < 3; i++) {
            BlockPos p = m.getPos().add(TileMachine.rotate(SLOTS[i], m.facing()));
            TileEntity t = m.getWorld().getTileEntity(p);
            String kind = t instanceof TileMachine && ((TileMachine) t).def.kind == MachineDef.Kind.STATION && ((TileMachine) t).assembled ? ((TileMachine) t).def.name : "";
            if (!kind.equals(station[i]) && selected[i].isEmpty()) station[i] = kind;
        }
    }

    void tick() {
        long now = m.getWorld().getTotalWorldTime();
        if (now % 40 == 0) findStations();
        for (int i = 0; i < 3; i++) {
            if (selected[i].isEmpty() || now <= start[i] + time[i]) continue;
            researched.add(selected[i]);
            selected[i] = "";
            m.markDirty();
            m.sync();
        }
        boolean busy = false;
        for (String s : selected) busy |= !s.isEmpty();
        m.working = busy;
        if (busy) m.lastWorked = now;
    }

    public boolean busy(String name) { for (String s : selected) if (s.equals(name)) return true; return false; }

    public boolean requirementsMet(Augments.Augment a) {
        for (String r : a.requirements) if (!researched.contains(r)) return false;
        return true;
    }

    int freeStation(Augments.Augment a) {
        for (int i = 0; i < 3; i++) if (station[i].equals(a.station) && selected[i].isEmpty()) return i;
        return -1;
    }

    /** op: 0 research, 1 install, 2 remove, 3 toggle */
    public void operate(EntityPlayer p, int index, int op) {
        if (index < 0 || index >= Augments.ALL.size()) return;
        Augments.Augment a = Augments.ALL.get(index);
        findStations();
        switch (op) {
            case 0: {
                if (researched.contains(a.name) || busy(a.name) || !requirementsMet(a)) return;
                int st = freeStation(a);
                if (st < 0) return;
                boolean creative = p.capabilities.isCreativeMode;
                if (!creative && m.energy.getEnergyStored() < a.rf) return;
                if (!Augments.pay(a.research, m.inv, p, false)) return;
                Augments.pay(a.research, m.inv, p, true);
                if (!creative) m.energy.set((int) (m.energy.getEnergyStored() - a.rf));
                selected[st] = a.name;
                start[st] = m.getWorld().getTotalWorldTime();
                time[st] = creative ? 5 : a.time;
                break;
            }
            case 1:
                if (!researched.contains(a.name) || Augments.installed(p, a) || !Augments.pay(a.apply, m.inv, p, false)) return;
                Augments.pay(a.apply, m.inv, p, true);
                Augments.install(p, a);
                net.minecraft.util.SoundEvent e = net.minecraft.util.SoundEvent.REGISTRY.getObject(new net.minecraft.util.ResourceLocation("oritech", "short_servo"));
                if (e != null) m.getWorld().playSound(null, p.getPosition(), e, net.minecraft.util.SoundCategory.BLOCKS, 1, 1);
                break;
            case 2: Augments.remove(p, a); break;
            case 3: Augments.toggle(p, a); break;
            default:
        }
        load(p);
    }

    /** Oritech loadResearchesFromPlayer: augments the player already has count as researched here */
    public int load(EntityPlayer p) {
        int n = 0;
        for (Augments.Augment o : Augments.ALL) if (Augments.installed(p, o) && researched.add(o.name)) n++;
        m.markDirty();
        m.sync();
        return n;
    }

    void write(NBTTagCompound t) {
        NBTTagList l = new NBTTagList();
        for (String r : researched) l.appendTag(new NBTTagString(r));
        t.setTag("researched", l);
        for (int i = 0; i < 3; i++) {
            t.setString("st" + i, station[i]); t.setString("sel" + i, selected[i]); t.setLong("start" + i, start[i]); t.setLong("time" + i, time[i]);
        }
    }

    void read(NBTTagCompound t) {
        researched.clear();
        NBTTagList l = t.getTagList("researched", 8);
        for (int i = 0; i < l.tagCount(); i++) researched.add(l.getStringTagAt(i));
        for (int i = 0; i < 3; i++) {
            station[i] = t.getString("st" + i); selected[i] = t.getString("sel" + i); start[i] = t.getLong("start" + i); time[i] = t.getLong("time" + i);
        }
    }
}
