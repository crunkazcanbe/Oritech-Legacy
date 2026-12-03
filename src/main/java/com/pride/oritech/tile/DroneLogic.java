package com.pride.oritech.tile;

import com.pride.oritech.ItemDesignator;
import com.pride.oritech.MachineDef;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Oritech DronePortEntity: a target designator (card slot) picks another drone port 50+ blocks away; every second, if the port
 * holds cargo and has 1024 + sqrt(distance) x 50 RF, the drone takes off (13.5 s) and the cargo (15 slots, + 128 B of fluid with
 * a fluid addon) lands at the target 28 s after takeoff - if the target is empty and not busy.
 */
public class DroneLogic {
    public static final int CARGO = 15, TAKEOFF = 300, LAND = 260, BASE_RF = 1024, MIN_DIST = 50;
    final TileMachine m;
    public BlockPos target;
    long lastSent = -10000;
    public String status = "";
    // incoming package
    List<ItemStack> incoming;
    FluidStack incomingFluid;
    long arrivesAt;
    /** client animation */
    public String anim = "idle";
    public long animAt;

    DroneLogic(TileMachine m) { this.m = m; }

    int cost() { return target == null ? BASE_RF : (int) Math.sqrt(dist(target)) * 50 + BASE_RF; }
    int dist(BlockPos t) { return ArcaneLogic.manhattan(t, m.getPos()); }

    void tick() {
        checkCard();
        long now = m.getWorld().getTotalWorldTime();
        if (incoming != null && now == arrivesAt - LAND) animate("landing");
        if (now % 20 != 0) return;
        if (incoming != null) receive();
        else if (canSend()) send();
    }

    void animate(String a) { anim = a; animAt = m.getWorld().getTotalWorldTime(); m.sync(); }

    void checkCard() {
        ItemStack card = m.inv.get(CARGO);
        BlockPos p = card.isEmpty() ? null : ItemDesignator.stored(card);
        if (p == null || p.equals(target)) return;
        TileEntity te = m.getWorld().getTileEntity(p);
        if (te instanceof TileCore && ((TileCore) te).ctrl() != null) { p = ((TileCore) te).ctrl().getPos(); te = ((TileCore) te).ctrl(); }
        if (p.equals(target)) return;
        if (dist(p) < MIN_DIST) status = "message.oritech.drone.invalid_distance";
        else if (te instanceof TileMachine && ((TileMachine) te).def == MachineDef.DRONE_PORT) { target = p; status = "message.oritech.drone.target_set"; }
        else status = "message.oritech.drone.target_invalid";
        m.markDirty();
        m.sync();
    }

    boolean cargoEmpty() {
        for (int i = 0; i < CARGO; i++) if (!m.inv.get(i).isEmpty()) return false;
        return true;
    }

    TileMachine targetPort() {
        if (target == null || !m.getWorld().isBlockLoaded(target)) return null;
        TileEntity te = m.getWorld().getTileEntity(target);
        return te instanceof TileMachine && ((TileMachine) te).drone != null && ((TileMachine) te).assembled ? (TileMachine) te : null;
    }

    boolean redstone() { return m.getWorld().isBlockPowered(m.getPos()); }

    boolean canSend() {
        boolean fluid = m.fluidAddon && m.tank.getFluidAmount() > 0;
        if (!m.assembled || redstone() || target == null || (cargoEmpty() && !fluid) || m.energy.getEnergyStored() < cost() || incoming != null) return false;
        TileMachine t = targetPort();
        if (t == null || t.drone.redstone() || t.drone.incoming != null) return false;
        if (!cargoEmpty() && !t.drone.cargoEmpty()) return false;
        if (fluid && (!t.fluidAddon || t.tank.fill(m.tank.getFluid(), false) != m.tank.getFluidAmount())) return false;
        return m.getWorld().getTotalWorldTime() - lastSent >= TAKEOFF;
    }

    void send() {
        TileMachine t = targetPort();
        List<ItemStack> cargo = new ArrayList<>();
        for (int i = 0; i < CARGO; i++) if (!m.inv.get(i).isEmpty()) { cargo.add(m.inv.get(i)); m.inv.set(i, ItemStack.EMPTY); }
        t.drone.incoming = cargo;
        t.drone.incomingFluid = m.fluidAddon && m.tank.getFluidAmount() > 0 ? m.tank.drainInternal(m.tank.getFluidAmount(), true) : null;
        t.drone.arrivesAt = m.getWorld().getTotalWorldTime() + TAKEOFF + LAND;
        t.markDirty();
        m.energy.set(m.energy.getEnergyStored() - cost());
        lastSent = m.getWorld().getTotalWorldTime();
        animate("takeoff");
        m.markDirty();
    }

    void receive() {
        if (m.getWorld().getTotalWorldTime() < arrivesAt) return;
        int slot = 0;
        for (ItemStack s : incoming) if (slot < CARGO) m.inv.set(slot++, s);
        if (incomingFluid != null) m.tank.fill(incomingFluid, true);
        incoming = null;
        incomingFluid = null;
        m.markDirty();
    }

    void write(NBTTagCompound t) {
        if (target != null) t.setLong("droneTarget", target.toLong());
        t.setString("droneStatus", status);
        t.setString("droneAnim", anim);
        t.setLong("lastSent", lastSent);
        if (incoming != null) {
            NBTTagList l = new NBTTagList();
            for (ItemStack s : incoming) l.appendTag(s.writeToNBT(new NBTTagCompound()));
            t.setTag("incoming", l);
            t.setLong("arrives", arrivesAt);
            if (incomingFluid != null) t.setTag("incomingFluid", incomingFluid.writeToNBT(new NBTTagCompound()));
        }
    }

    void read(NBTTagCompound t, boolean client) {
        target = t.hasKey("droneTarget") ? BlockPos.fromLong(t.getLong("droneTarget")) : null;
        status = t.getString("droneStatus");
        lastSent = t.getLong("lastSent");
        String a = t.getString("droneAnim");
        if (client && m.getWorld() != null && !a.isEmpty() && (!a.equals(anim) || t.getLong("now") - animAt > 20)) { anim = a; animAt = m.getWorld().getTotalWorldTime(); }
        if (t.hasKey("incoming")) {
            incoming = new ArrayList<>();
            NBTTagList l = t.getTagList("incoming", 10);
            for (int i = 0; i < l.tagCount(); i++) incoming.add(new ItemStack(l.getCompoundTagAt(i)));
            arrivesAt = t.getLong("arrives");
            incomingFluid = t.hasKey("incomingFluid") ? FluidStack.loadFluidStackFromNBT(t.getCompoundTag("incomingFluid")) : null;
        } else incoming = null;
    }
}
