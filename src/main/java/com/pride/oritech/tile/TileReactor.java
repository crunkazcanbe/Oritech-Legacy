package com.pride.oritech.tile;

import com.pride.oritech.block.BlockFacing;
import com.pride.oritech.block.BlockReactor;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

import java.util.*;

/**
 * Oritech ReactorControllerBlockEntity: a box of reactor walls (any size up to 64) with identical component columns inside.
 * Rods make 64 RF per pulse per layer (pulses = internal + neighbouring rods + reflectors), heat = pulses/2 x pulses + 4 per tick;
 * heat pipes even out, condensers take 16/t from all neighbours (absorber port coolant), vents take 4 + heat/100 from the hottest.
 * Over 2,000 heat for 30 s with fuel = explosion. Energy (50M) leaves through energy ports (25k RF/t each).
 */
public class TileReactor extends TileEntity implements ITickable {
    public static final int MAX_SIZE = 64, RF_PER_PULSE = 64, ABSORBER_RATE = 16, VENT_BASE = 4, VENT_REL = 100, MAX_HEAT = 2000,
            MAX_UNSTABLE = 600, MAX_ENERGY = 50_000_000, MAX_OUT = 25_000;

    static class Component {
        final int x, z;
        final BlockReactor.Part part;
        Component[] neighbors = new Component[0];
        TileReactorPort port;
        BlockPos portPos;
        int heat, pulses;
        // display
        int changed;
        Component(int x, int z, BlockReactor.Part part) { this.x = x; this.z = z; this.part = part; }
    }

    final Map<Long, Component> components = new LinkedHashMap<>();
    final List<BlockPos[]> energyPorts = new ArrayList<>(); // {target, side of target}
    final List<BlockPos> redstonePorts = new ArrayList<>();
    public long energy;
    public boolean active;
    public BlockPos areaMin, areaMax;
    int height, unstable;
    boolean autoInit, redstoneOff;
    public int warning = (int) (MAX_HEAT * 0.8f);
    /** client copy for the GUI: x, z, part, heat, pulses, changed, fuel, capacity per component */
    public int[] view = new int[0];
    public int viewW, viewD, hottest, activeRods, viewH = 1;

    static long key(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }

    Block block(BlockPos p) { return world.getBlockState(p).getBlock(); }

    boolean isWall(BlockPos p) { Block b = block(p); return b instanceof BlockReactor && ((BlockReactor) b).part == BlockReactor.Part.WALL; }

    boolean isReactorBlock(Block b) {
        String n = b.getRegistryName() == null ? "" : b.getRegistryName().getResourcePath();
        return b instanceof BlockReactor || n.startsWith("reactor_");
    }

    /** a shell block: walls, ports, vents, controller, energy / redstone ports */
    boolean validForWall(Block b) {
        if (b instanceof BlockReactor) return ((BlockReactor) b).part.wall;
        String n = b.getRegistryName() == null ? "" : b.getRegistryName().getResourcePath();
        return n.equals("reactor_controller") || n.equals("reactor_energy_port") || n.equals("reactor_redstone_port");
    }

    BlockPos expand(BlockPos from, int dx, int dy, int dz, boolean any) {
        BlockPos r = from;
        for (int i = 1; i < MAX_SIZE; i++) {
            BlockPos c = from.add(dx * i, dy * i, dz * i);
            Block b = block(c);
            if (any ? !isReactorBlock(b) : !isWall(c)) return r;
            r = c;
        }
        return r;
    }

    static boolean sameAxis(BlockPos a, BlockPos b) { return a.getX() == b.getX() || a.getY() == b.getY() || a.getZ() == b.getZ(); }

    /** Oritech init(): find the box from the controller, check the shell, build the component grid */
    public void init(EntityPlayer p) {
        active = false;
        BlockPos a = expand(pos, 0, -1, 0, true);
        a = expand(a, 0, 0, -1, false);
        a = expand(a, -1, 0, 0, false);
        a = expand(a, 0, 0, -1, false);
        BlockPos b = expand(a, 0, 1, 0, false);
        b = expand(b, 0, 0, 1, false);
        b = expand(b, 1, 0, 0, false);
        if (a.equals(pos) || b.equals(pos) || a.equals(b) || sameAxis(a, b)) { msg(p, "message.oritech.reactor_edge_invalid"); return; }
        energyPorts.clear();
        redstonePorts.clear();
        for (BlockPos q : BlockPos.getAllInBox(a, b)) {
            int planes = (q.getX() == a.getX() || q.getX() == b.getX() ? 1 : 0) + (q.getY() == a.getY() || q.getY() == b.getY() ? 1 : 0) + (q.getZ() == a.getZ() || q.getZ() == b.getZ() ? 1 : 0);
            if (planes >= 2) { if (!isWall(q)) { msg(p, "message.oritech.reactor_wall_invalid"); return; } continue; }
            if (planes == 1) {
                IBlockState st = world.getBlockState(q);
                Block bl = st.getBlock();
                String n = bl.getRegistryName().getResourcePath();
                if (n.equals("reactor_energy_port")) {
                    EnumFacing f = BlockFacing.facing(st);
                    energyPorts.add(new BlockPos[]{q.offset(f), new BlockPos(f.getOpposite().getIndex(), 0, 0)});
                } else if (n.equals("reactor_redstone_port")) redstonePorts.add(q.toImmutable());
                if (isReactorBlock(bl) && !validForWall(bl)) { msg(p, "message.oritech.reactor_wall_invalid"); return; }
            }
        }
        int interior = b.getY() - a.getY() - 1;
        height = interior;
        Map<Long, Component> old = new HashMap<>(components);
        components.clear();
        for (int x = a.getX() + 1; x < b.getX(); x++)
            for (int z = a.getZ() + 1; z < b.getZ(); z++) {
                BlockPos base = new BlockPos(x, a.getY() + 1, z);
                Block bl = block(base);
                if (!(bl instanceof BlockReactor)) continue;
                BlockReactor.Part part = ((BlockReactor) bl).part;
                for (int i = 1; i < interior; i++) if (block(base.up(i)) != bl) { msg(p, "message.oritech.reactor_interior_issues"); return; }
                int lx = x - a.getX() - 1, lz = z - a.getZ() - 1;
                Component c = new Component(lx, lz, part);
                if (part.rod() || part == BlockReactor.Part.CONDENSER) {
                    BlockPos top = base.up(interior);
                    Block need = Block.getBlockFromName(part.rod() ? "oritech:reactor_fuel_port" : "oritech:reactor_absorber_port");
                    if (block(top) != need) { msg(p, "message.oritech.reactor_interior_issues"); return; }
                    TileEntity te = world.getTileEntity(top);
                    c.port = te instanceof TileReactorPort ? (TileReactorPort) te : null;
                    c.portPos = top;
                }
                Component prev = old.get(key(lx, lz));
                if (prev != null) c.heat = prev.heat;
                components.put(key(lx, lz), c);
            }
        for (Component c : components.values()) {
            List<Component> n = new ArrayList<>();
            for (int[] d : new int[][]{{-1, 0}, {0, 1}, {1, 0}, {0, -1}}) { Component o = components.get(key(c.x + d[0], c.z + d[1])); if (o != null) n.add(o); }
            c.neighbors = n.toArray(new Component[0]);
            c.pulses = 0;
            if (c.part.rod()) {
                c.pulses = c.part.internalPulses();
                for (Component o : c.neighbors) {
                    if (o.part.rod()) c.pulses += o.part.rods();
                    else if (o.part == BlockReactor.Part.REFLECTOR) c.pulses += c.part.rods();
                }
            }
        }
        areaMin = a;
        areaMax = b;
        viewW = b.getX() - a.getX() - 1;
        viewD = b.getZ() - a.getZ() - 1;
        active = true;
        markDirty();
        if (p != null) msg(p, components.isEmpty() ? "message.oritech.reactor_interior_issues" : "");
    }

    static void msg(EntityPlayer p, String k) { if (p != null && !k.isEmpty()) p.sendMessage(new TextComponentTranslation(k)); }

    @Override
    public void update() {
        if (world.isRemote) return;
        if (!active && autoInit) { autoInit = false; init(null); }
        if (!active || components.isEmpty()) return;
        int rods = 0, hot = 0;
        for (Component c : components.values()) {
            int heat = c.heat;
            switch (c.part) {
                case ROD: case DOUBLE_ROD: case QUAD_ROD: {
                    if (c.port == null || c.port.isInvalid()) continue;
                    boolean fuel = c.port.tryConsumeFuel(c.part.rods() * height, redstoneOff);
                    setLit(c.portPos, fuel);
                    int made = 0;
                    if (fuel) {
                        rods++;
                        energy = Math.min(MAX_ENERGY, energy + (long) RF_PER_PULSE * c.pulses * height);
                        made = c.pulses / 2 * c.pulses + 4;
                        heat += made;
                        if (heat > MAX_HEAT * 0.85) ((WorldServer) world).spawnParticle(EnumParticleTypes.LAVA, c.portPos.getX() + 0.5, c.portPos.getY() + 0.8, c.portPos.getZ() + 0.5, 5, 1d, 1d, 1d, 0d);
                    }
                    c.changed = made;
                    break;
                }
                case HEAT_PIPE: {
                    int sum = 0;
                    for (Component n : c.neighbors) {
                        if (n.heat <= heat) continue;
                        int diff = n.heat - heat, gain = Math.min(diff / 4 + 10, diff);
                        n.heat -= gain;
                        heat += gain;
                        sum += gain;
                    }
                    c.changed = sum;
                    break;
                }
                case CONDENSER: {
                    if (c.port == null || c.port.isInvalid()) continue;
                    int removed = 0, avail = c.port.availableCoolant();
                    if (avail >= height) {
                        for (Component n : c.neighbors) { if (n.heat <= 0) continue; n.heat -= ABSORBER_RATE; removed += ABSORBER_RATE; }
                    } else if (avail > 0) c.port.consumeCoolant(avail);
                    if (removed > 0) c.port.consumeCoolant(height);
                    c.changed = removed;
                    heat = 0;
                    break;
                }
                case VENT: {
                    Component h = c;
                    int max = 0;
                    for (Component n : c.neighbors) if (n.heat > max) { h = n; max = n.heat; }
                    int removed = 0;
                    if (max != 0) { removed = Math.min(max / VENT_REL + VENT_BASE, max); h.heat = max - removed; }
                    c.changed = removed;
                    heat = 0;
                    break;
                }
                default:
            }
            c.heat = heat;
            if (heat > hot) hot = heat;
        }
        hottest = hot;
        activeRods = rods;
        outputEnergy();
        updateRedstone(hot, rods);
        if (rods > 0 && world.getTotalWorldTime() % 250 == 0) sound("reactor", 0.7f);
        if (rods > 0 && hot > warning && world.getTotalWorldTime() % 50 == 0) sound("reactor_warning", 4f);
        if (hot > MAX_HEAT && rods > 0) {
            if (++unstable > MAX_UNSTABLE) explode(rods * height);
        } else unstable = 0;
        if (world.getTotalWorldTime() % 10 == 0) { markDirty(); IBlockState s = world.getBlockState(pos); world.notifyBlockUpdate(pos, s, s, 2); }
    }

    void sound(String n, float vol) {
        SoundEvent e = SoundEvent.REGISTRY.getObject(new net.minecraft.util.ResourceLocation("oritech", n));
        if (e != null) world.playSound(null, pos, e, SoundCategory.BLOCKS, vol, 0.8f);
    }

    void setLit(BlockPos top, boolean on) {
        if (world.getTotalWorldTime() % 10 != 0) return;
        for (int i = 1; i <= height; i++) {
            BlockPos c = top.down(i);
            IBlockState s = world.getBlockState(c);
            if (s.getBlock() instanceof BlockReactor.Rod && s.getValue(BlockReactor.Rod.LIT) != on) world.setBlockState(c, s.withProperty(BlockReactor.Rod.LIT, on), 2);
        }
    }

    void outputEnergy() {
        List<BlockPos[]> l = new ArrayList<>(energyPorts);
        Collections.shuffle(l);
        for (BlockPos[] t : l) {
            if (energy <= 0) return;
            TileEntity te = world.getTileEntity(t[0]);
            EnumFacing side = EnumFacing.getFront(t[1].getX());
            if (te == null || !te.hasCapability(CapabilityEnergy.ENERGY, side)) continue;
            IEnergyStorage s = te.getCapability(CapabilityEnergy.ENERGY, side);
            if (s == null || !s.canReceive()) continue;
            energy -= s.receiveEnergy((int) Math.min(energy, MAX_OUT), false);
        }
    }

    void updateRedstone(int hot, int rods) {
        redstoneOff = false;
        for (BlockPos p : redstonePorts) {
            TileEntity te = world.getTileEntity(p);
            if (!(te instanceof TileReactorPort.Redstone)) continue;
            TileReactorPort.Redstone r = (TileReactorPort.Redstone) te;
            int out = 0;
            if (r.mode == 0 && hot > 0) out = Math.max(1, (int) (hot / (float) MAX_HEAT * 15));
            else if (r.mode == 1) out = Math.min(rods, 15);
            else if (r.mode == 2 && energy > 0) out = (int) (1 + energy / (float) MAX_ENERGY * 14);
            out = Math.min(out, 15);
            if (out != r.power) { r.power = out; r.markDirty(); world.updateComparatorOutputLevel(p, world.getBlockState(p).getBlock()); }
            if (world.isBlockPowered(p)) redstoneOff = true;
        }
    }

    /** Oritech spawns a NuclearExplosion block (radius 9 / 14 / 20 by strength); here a vanilla explosion of that radius */
    void explode(int strength) {
        float r = strength > 25 ? 20 : strength > 8 ? 14 : 9;
        active = false;
        world.setBlockToAir(pos);
        world.newExplosion(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, r, true, true);
    }

    // ------------------------------------------------------------------ save / client view
    @Override public NBTTagCompound writeToNBT(NBTTagCompound t) {
        super.writeToNBT(t);
        t.setLong("energy", energy);
        t.setBoolean("active", active);
        t.setBoolean("redstoneOff", redstoneOff);
        t.setInteger("warning", warning);
        return t;
    }
    @Override public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t);
        energy = t.getLong("energy");
        autoInit = t.getBoolean("active");
        if (t.hasKey("warning")) warning = t.getInteger("warning");
        if (t.hasKey("view")) {
            view = t.getIntArray("view");
            viewW = t.getInteger("vw"); viewD = t.getInteger("vd"); viewH = Math.max(1, t.getInteger("vh")); hottest = t.getInteger("hot"); activeRods = t.getInteger("rods");
            active = t.getBoolean("active");
        }
    }
    @Override public NBTTagCompound getUpdateTag() {
        NBTTagCompound t = writeToNBT(new NBTTagCompound());
        List<Integer> v = new ArrayList<>();
        for (Component c : components.values()) {
            v.add(c.x); v.add(c.z); v.add(c.part.ordinal()); v.add(c.heat); v.add(c.pulses); v.add(c.changed);
            v.add(c.port != null ? c.port.available : -1); v.add(c.port != null ? c.port.capacity : -1);
        }
        int[] a = new int[v.size()];
        for (int i = 0; i < a.length; i++) a[i] = v.get(i);
        t.setTag("view", new NBTTagIntArray(a));
        t.setInteger("vw", viewW); t.setInteger("vd", viewD); if (areaMin != null && areaMax != null) t.setInteger("vh", areaMax.getY() - areaMin.getY() - 1); t.setInteger("hot", hottest); t.setInteger("rods", activeRods);
        return t;
    }
    @Override public net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() { return new net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }
    @Override public void onDataPacket(net.minecraft.network.NetworkManager n, net.minecraft.network.play.server.SPacketUpdateTileEntity p) { readFromNBT(p.getNbtCompound()); }

    final IEnergyStorage out = new IEnergyStorage() {
        public int receiveEnergy(int m, boolean s) { return 0; }
        public int extractEnergy(int m, boolean s) { int n = (int) Math.min(energy, Math.min(m, MAX_OUT)); if (!s) energy -= n; return n; }
        public int getEnergyStored() { return (int) Math.min(Integer.MAX_VALUE, energy); }
        public int getMaxEnergyStored() { return MAX_ENERGY; }
        public boolean canExtract() { return true; }
        public boolean canReceive() { return false; }
    };
    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == CapabilityEnergy.ENERGY || super.hasCapability(c, f); }
    @Override @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> c, EnumFacing f) { return c == CapabilityEnergy.ENERGY ? (T) out : super.getCapability(c, f); }
    @Override public boolean shouldRefresh(net.minecraft.world.World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
}
