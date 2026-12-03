package com.pride.oritech.tile;

import com.pride.oritech.Oritech;
import com.pride.oritech.Recipes;
import com.pride.oritech.block.BlockFacing;
import com.pride.oritech.block.BlockRing;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEndPortal;
import net.minecraft.block.BlockPortal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import java.util.*;

/**
 * Oritech AcceleratorControllerBlockEntity + AcceleratorParticleLogic: injects the item in slot 0 into the guide ring behind it,
 * motors speed it up (speed x 10 RF per pass), curves need enough straight run before them (sqrt(speed) / 2.5), gates can be up to
 * clamp(sqrt(speed) / 2, 2, 10) blocks apart. Two particles meeting = particle_collision recipe (speed >= recipe time), tachyons
 * for absorbers, end/nether portals from pearls / fire charges, a black hole when a fast particle hits a portal.
 */
public class TileAccelerator extends TileEntity implements ITickable {
    public static final int MAX_GATE_DIST = 10, RF_COST = 10, END_PORTAL_SPEED = 10_000, NETHER_PORTAL_SPEED = 5_000, BLACK_HOLE_SPEED = 15_000;
    public static final double BEND_FACTOR = 2.5, TACHYON_FACTOR = 1.0;
    public enum Event { IDLE, ERROR, ACCELERATING, COLLIDED, EXITED_FAST, EXITED_NO_GATE }

    public static class Particle {
        Vec3d pos;
        public long velocity;
        BlockPos nextGate, lastGate;
        float bend = 15000, bend2 = 15000;
        Particle(Vec3d pos, long v, BlockPos next, BlockPos last) { this.pos = pos; velocity = v; nextGate = next; lastGate = last; }
    }

    public final ItemStackHandler inv = new ItemStackHandler(2) {
        @Override protected void onContentsChanged(int slot) { markDirty(); }
    };
    /** pipes: insert into slot 0, extract from slot 1 (Oritech InventorySlotAssignment(0, 1, 1, 1)) */
    private final IItemHandler pipeInv = new IItemHandler() {
        public int getSlots() { return 2; }
        public ItemStack getStackInSlot(int s) { return inv.getStackInSlot(s); }
        public ItemStack insertItem(int s, ItemStack st, boolean sim) { return s == 0 ? inv.insertItem(0, st, sim) : st; }
        public ItemStack extractItem(int s, int n, boolean sim) { return s == 1 ? inv.extractItem(1, n, sim) : ItemStack.EMPTY; }
        public int getSlotLimit(int s) { return 64; }
    };

    private Particle particle, lastParticle;
    public ItemStack activeItem = ItemStack.EMPTY;

    // client view (AccelMessage)
    public List<Vec3d> trail;
    public long trailTime;
    public Event event = Event.IDLE;
    public long eventSpeed;
    public BlockPos eventPos = BlockPos.ORIGIN;
    public float eventBend;

    /** particle position -> controller, per world, cleared at the end of every server tick (collision detection) */
    private static final Map<World, Map<BlockPos, BlockPos>> ACTIVE = new WeakHashMap<>();

    public static void onTickEnd() { ACTIVE.clear(); }

    // ------------------------------------------------------------------ Oritech Geometry (x = back, z = side)
    static BlockPos dir(EnumFacing f, int x, int z) { return TileMachine.rotate(new int[]{x, 0, z}, f); }
    static BlockPos forward(EnumFacing f) { return dir(f, -1, 0); }
    static BlockPos backward(EnumFacing f) { return dir(f, 1, 0); }
    static BlockPos left(EnumFacing f) { return dir(f, 0, 1); }
    static BlockPos right(EnumFacing f) { return dir(f, 0, -1); }
    static BlockPos mul(BlockPos v, int n) { return new BlockPos(v.getX() * n, v.getY() * n, v.getZ() * n); }
    static Vec3d center(BlockPos p) { return new Vec3d(p).addVector(0.5, 0.5, 0.5); }
    static int clamp1(int v) { return Math.max(-1, Math.min(1, v)); }

    public static float maxGateDist(float speed) { return (float) MathHelper.clamp(Math.sqrt(speed) / 2, 2, MAX_GATE_DIST); }
    public static float requiredBendDist(float speed) { return (float) (Math.sqrt(speed) / BEND_FACTOR); }

    Block ring() { return Block.getBlockFromName(Oritech.MODID + ":accelerator_ring"); }
    Block motor() { return Block.getBlockFromName(Oritech.MODID + ":accelerator_motor"); }
    Block sensor() { return Block.getBlockFromName(Oritech.MODID + ":accelerator_sensor"); }

    // ------------------------------------------------------------------ tick
    @Override
    public void update() {
        if (world.isRemote) return;
        if (particle == null && !inv.getStackInSlot(0).isEmpty() && inv.getStackInSlot(1).isEmpty()) inject();
        if (particle != null) move(particle);
    }

    void inject() {
        EnumFacing f = BlockFacing.facing(world.getBlockState(pos));
        BlockPos start = pos.add(backward(f));
        if (world.getBlockState(start).getBlock() != ring()) return;
        BlockPos next = findNextGate(start, right(f), 1);
        particle = new Particle(center(start), 1, next, start);
        activeItem = inv.extractItem(0, 1, false);
        world.playSound(null, pos, net.minecraft.init.SoundEvents.BLOCK_WOODEN_TRAPDOOR_OPEN, net.minecraft.util.SoundCategory.BLOCKS, 1, 1);
        markDirty();
    }

    void move(Particle p) {
        List<Vec3d> rendered = new ArrayList<>();
        rendered.add(p.pos);
        Set<BlockPos> checked = new HashSet<>();
        List<BlockPos> collisions = new ArrayList<>();
        TileAccelerator collidedWith = null;
        double available = p.velocity / 20d;
        while (available > 0.001) {
            if (p.nextGate == null) { exit(p, Vec3d.ZERO, Event.ERROR); return; }
            Vec3d path = center(p.nextGate).subtract(p.pos);
            double len = path.lengthVector(), moved = Math.min(len, available);
            available -= moved;
            if (p.lastGate != null) { TileAccelerator c = collision(p.lastGate, collisions); if (c != null) collidedWith = c; }
            TileAccelerator c = collision(p.nextGate, collisions);
            if (c != null) collidedWith = c;
            p.pos = p.pos.add(path.normalize().scale(moved));
            rendered.add(p.pos);
            p.bend += moved;
            entityCollision(p, checked);
            if (moved >= len - 0.1f) {
                BlockPos reached = p.nextGate;
                BlockPos nextDir = exitDirection(p.lastGate, p.nextGate);
                BlockPos next = findNextGate(reached, nextDir, p.velocity);
                if (next == null) {
                    if (collidedWith != null) collide(p, collisions, collidedWith);
                    else exit(p, new Vec3d(nextDir), Event.EXITED_NO_GATE);
                    return;
                }
                BlockPos off = p.nextGate.subtract(p.lastGate);
                BlockPos lastDir = new BlockPos(clamp1(off.getX()), 0, clamp1(off.getZ()));
                if (!lastDir.equals(nextDir)) {
                    if (p.bend + p.bend2 <= requiredBendDist(p.velocity)) {
                        if (collidedWith != null) collide(p, collisions, collidedWith);
                        else exit(p, new Vec3d(p.nextGate.subtract(p.lastGate)), Event.EXITED_FAST);
                        return;
                    }
                    p.bend2 = p.bend;
                    p.bend = 0;
                }
                Block gate = world.getBlockState(reached).getBlock();
                if (gate == motor()) motorPass(reached, p);
                else if (gate == sensor()) {
                    TileEntity t = world.getTileEntity(reached);
                    if (t instanceof TileSensor) ((TileSensor) t).measure(p.velocity);
                }
                p.nextGate = next;
                p.lastGate = reached;
            }
        }
        if (collidedWith != null) { collide(p, collisions, collidedWith); return; }
        // Oritech onParticleMoved: trail without loops
        List<Vec3d> out = new ArrayList<>();
        Set<Vec3d> seen = new HashSet<>();
        for (Vec3d v : rendered) { if (!seen.add(v)) break; out.add(v); }
        if (out.size() > 1) send(Event.ACCELERATING, p.velocity, new BlockPos(p.pos), p.bend + p.bend2, out);
    }

    private TileAccelerator collision(BlockPos at, List<BlockPos> found) {
        Map<BlockPos, BlockPos> active = ACTIVE.computeIfAbsent(world, w -> new HashMap<>());
        boolean dup = !found.isEmpty() && found.get(found.size() - 1).equals(at);
        BlockPos other = active.get(at);
        if (other != null && !other.equals(pos) && !dup) {
            TileEntity t = world.getTileEntity(other);
            if (!(t instanceof TileAccelerator) || ((TileAccelerator) t).getParticle() == null) return null;
            found.add(at);
            return (TileAccelerator) t;
        }
        active.put(at, pos);
        return null;
    }

    Particle getParticle() { return particle == null && lastParticle != null ? lastParticle : particle; }

    /** Oritech getGateExitDirection: straight through motors/sensors, rings bend by BENT/facing */
    BlockPos exitDirection(BlockPos last, BlockPos next) {
        BlockPos in = next.subtract(last);
        boolean straight = in.getX() == 0 || in.getZ() == 0;
        BlockPos inDir = new BlockPos(clamp1(in.getX()), 0, clamp1(in.getZ()));
        IBlockState s = world.getBlockState(next);
        if (s.getBlock() != ring()) return inDir;
        EnumFacing f = s.getValue(BlockFacing.FACING);
        int bent = s.getValue(BlockRing.BENT), rs = BlockRing.redstone(world, next);
        if (rs == 0 && straight && backward(f).equals(inDir)) return backward(f);
        if (!straight) return backward(f);
        if (bent == 0) return inDir;
        return forward(f).add(bent == 1 ? left(f) : right(f));
    }

    /** Oritech findNextGate: first non-air block in direction, must be a motor/sensor or a ring whose back or (bent) front faces us */
    public BlockPos findNextGate(BlockPos from, BlockPos d, float speed) {
        float max = maxGateDist(speed);
        for (int i = 1; i <= max; i++) {
            BlockPos c = from.add(mul(d, i));
            IBlockState s = world.getBlockState(c);
            if (s.getBlock().isAir(s, world, c)) continue;
            if (s.getBlock() == motor() || s.getBlock() == sensor()) return c;
            if (s.getBlock() != ring()) return null;
            EnumFacing f = s.getValue(BlockFacing.FACING);
            int bent = s.getValue(BlockRing.BENT), rs = BlockRing.redstone(world, c);
            BlockPos back = c.add(mul(backward(f), i)), front = c.add(mul(forward(f), i));
            if (bent == 1) front = front.add(mul(left(f), i));
            if (bent == 2) front = front.add(mul(right(f), i));
            boolean ok = back.equals(from) || front.equals(from);
            if (!ok && rs != 3) {
                front = c.add(mul(forward(f), i));
                if (rs == 1) front = front.add(mul(left(f), i));
                else if (rs == 2) front = front.add(mul(right(f), i));
                ok = front.equals(from);
            }
            if (ok) return c;
        }
        return null;
    }

    void motorPass(BlockPos at, Particle p) {
        TileEntity t = world.getTileEntity(at);
        if (!(t instanceof TileEnergyCell)) return;
        TileEnergyCell m = (TileEnergyCell) t;
        long cost = p.velocity * RF_COST;
        if (m.energy.getEnergyStored() < cost) return;
        m.energy.extractEnergy((int) cost, false);
        p.velocity += 1;
    }

    void entityCollision(Particle p, Set<BlockPos> checked) {
        BlockPos bp = new BlockPos(p.pos);
        if (!checked.add(bp)) return;
        long rest = p.velocity;
        for (EntityLivingBase mob : world.getEntitiesWithinAABB(EntityLivingBase.class, new AxisAlignedBB(bp), e -> e.isEntityAlive() && !(e instanceof net.minecraft.entity.player.EntityPlayer && ((net.minecraft.entity.player.EntityPlayer) e).isSpectator()))) {
            rest -= hitEntity(p, rest, mob);
            if (rest <= 0.1f) break;
        }
        p.velocity = Math.max(rest, 0);
    }

    float hitEntity(Particle p, long momentum, EntityLivingBase mob) {
        float dealt = Math.min(momentum, mob.getHealth());
        mob.attackEntityFrom(DamageSource.MAGIC, momentum);
        ((WorldServer) world).spawnParticle(EnumParticleTypes.EXPLOSION_LARGE, mob.posX, p.pos.y, mob.posZ, 1, 0.3, 0.3, 0.3, 0);
        return dealt;
    }

    float hitBlock(BlockPos at, long momentum, IBlockState s) {
        float hard = s.getBlockHardness(world, at);
        Block b = s.getBlock();
        if (momentum > BLACK_HOLE_SPEED && (b instanceof BlockPortal || b instanceof BlockEndPortal)) {
            ((WorldServer) world).spawnParticle(EnumParticleTypes.LAVA, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 30, 1d, 1d, 1d, 0d);
            world.createExplosion(null, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 10, true);
            world.setBlockToAir(at);
            world.setBlockState(at, Block.getBlockFromName(Oritech.MODID + ":black_hole_block").getDefaultState());
            return momentum;
        }
        if (hard < 0) return momentum;
        if (momentum > hard) world.destroyBlock(at, true);
        return hard;
    }

    void exit(Particle p, Vec3d direction, Event why) {
        Vec3d from = p.pos;
        double dist = Math.max(Math.sqrt(p.velocity), 0.4) * 0.9;
        Vec3d to = direction.lengthSquared() == 0 ? from : from.add(direction.normalize().scale(dist));
        send(why, p.velocity, new BlockPos(p.pos), p.bend + p.bend2, Arrays.asList(from, to));
        lastParticle = particle;
        particle = null;
        markDirty();
        int search = (int) dist;
        BlockPos sd = new BlockPos((int) Math.round(direction.x), 0, (int) Math.round(direction.z));
        BlockPos start = p.nextGate != null ? p.nextGate : p.lastGate;
        long rest = p.velocity;
        for (int i = 1; i <= search && start != null; i++) {
            BlockPos c = start.add(mul(sd, i));
            for (EntityLivingBase mob : world.getEntitiesWithinAABB(EntityLivingBase.class, new AxisAlignedBB(c), EntityLivingBase::isEntityAlive)) {
                rest -= hitEntity(p, rest, mob);
                if (rest <= 0.1f) return;
            }
            IBlockState s = world.getBlockState(c);
            if (!s.getBlock().isAir(s, world, c) && !passthrough(s.getBlock())) {
                rest -= hitBlock(c, rest, s);
                if (rest <= 0.1f) return;
            }
        }
    }

    boolean passthrough(Block b) { return b == ring() || b == motor() || b == sensor(); }

    void collide(Particle p, List<BlockPos> found, TileAccelerator other) {
        Vec3d at = found.size() % 2 == 1 ? center(found.get(found.size() / 2))
                : center(found.get(found.size() / 2 - 1)).add(center(found.get(found.size() / 2))).scale(0.5);
        long speed = p.velocity + other.getParticle().velocity;
        BlockPos bp = new BlockPos(at);
        Item a = activeItem.getItem(), b = other.activeItem.getItem();
        if (speed > END_PORTAL_SPEED && a == Items.ENDER_PEARL && b == Items.ENDER_PEARL) endPortal(bp);
        else if (speed > NETHER_PORTAL_SPEED && a == Items.FIRE_CHARGE && b == Items.FIRE_CHARGE) netherPortal(bp);
        else craft(speed, activeItem, other.activeItem);
        send(Event.COLLIDED, speed, bp, p.bend + p.bend2, null);
        other.send(Event.COLLIDED, speed, bp, p.bend + p.bend2, null);
        clearParticle();
        other.clearParticle();
        tachyons((int) speed, at, (int) (Math.pow(speed, 0.5) / 2f + 1));
        ((WorldServer) world).spawnParticle(EnumParticleTypes.EXPLOSION_HUGE, at.x, at.y, at.z, 1, 0d, 0d, 0d, 0d);
        markDirty();
    }

    void clearParticle() { particle = null; activeItem = ItemStack.EMPTY; markDirty(); }

    void craft(long speed, ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty()) return;
        for (Recipes.MachineRecipe r : Recipes.of("particle_collision")) {
            if (r.inputs.size() < 2 || r.outputs.isEmpty()) continue;
            boolean m = r.inputs.get(0).test(a) && r.inputs.get(1).test(b) || r.inputs.get(0).test(b) && r.inputs.get(1).test(a);
            if (!m) continue;
            if (speed < r.time) return;
            ItemStack res = r.outputs.get(0).copy();
            ItemStack left = inv.insertItem(1, res, false);
            if (!left.isEmpty()) InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY() + 1, pos.getZ(), left);
            return;
        }
    }

    /** Oritech createCollisionParticles: (speed / 2)^2 x 4 x 10 RF split over sqrt(speed)/2 + 1 tachyon rays */
    void tachyons(int energy, Vec3d at, int shots) {
        int potential = (int) Math.min(Integer.MAX_VALUE, Math.pow(energy / 2f, 2) * 4 * TACHYON_FACTOR * RF_COST);
        int perRay = potential / Math.max(1, shots);
        int range = shots / 3;
        Random r = world.rand;
        for (int i = 0; i < shots; i++) {
            Vec3d off = at.addVector(r.nextFloat() * range * 2 - range, r.nextFloat() * range * 2 - range, r.nextFloat() * range * 2 - range);
            Vec3d d = off.subtract(at).normalize();
            BlockPos hit = raycast(world, at.add(d.scale(1.2)), d, range);
            emission(world, at, hit != null ? center(hit) : off);
            if (hit != null && world.getTileEntity(hit) instanceof TileEnergyCell) ((TileEnergyCell) world.getTileEntity(hit)).tachyon(perRay);
        }
    }

    /** Oritech BlackHoleBlockEntity.basicRaycast: first block that is not air / fluid / plant / accelerator part */
    public static BlockPos raycast(World w, Vec3d from, Vec3d d, int range) {
        Set<BlockPos> seen = new HashSet<>();
        for (float i = 0; i < range; i += 0.3f) {
            BlockPos p = new BlockPos(from.add(d.scale(i)));
            if (!seen.add(p)) continue;
            IBlockState s = w.getBlockState(p);
            Block b = s.getBlock();
            boolean pass = b.isAir(s, w, p) || s.getMaterial().isLiquid() || s.getMaterial().isReplaceable() || b instanceof net.minecraft.block.BlockBush
                    || b instanceof BlockRing || b == Block.getBlockFromName(Oritech.MODID + ":accelerator_motor") || b == Block.getBlockFromName(Oritech.MODID + ":accelerator_sensor");
            if (!pass) return p;
        }
        return null;
    }

    /** Oritech ParticleContent.BlackHoleEmission stand-in: a line of end rod sparks */
    public static void emission(World w, Vec3d a, Vec3d b) {
        Vec3d d = b.subtract(a);
        int n = (int) (d.lengthVector() * 3) + 1;
        for (int i = 0; i <= n; i++) {
            Vec3d p = a.add(d.scale(i / (double) n));
            ((WorldServer) w).spawnParticle(EnumParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0d, 0d, 0d, 0d);
        }
    }

    void endPortal(BlockPos c) {
        for (BlockPos q : BlockPos.getAllInBox(c.add(-8, -4, -8), c.add(8, 4, 8))) {
            if (Math.abs(q.getX() - c.getX()) + Math.abs(q.getY() - c.getY()) + Math.abs(q.getZ() - c.getZ()) > 8) continue;
            double dist = Math.sqrt(q.distanceSq(c));
            if (world.rand.nextFloat() < dist / 8) continue;
            IBlockState s = world.getBlockState(q);
            if (s.getBlock().isAir(s, world, q) || s.getMaterial().isReplaceable() || s.getBlockHardness(world, q) < 0) continue;
            if (world.getBlockState(q.down()).getBlock() != Blocks.CHORUS_PLANT) world.setBlockState(q, Blocks.END_STONE.getDefaultState());
            if (world.rand.nextFloat() > 0.8) for (int i = 1; i < 3 + world.rand.nextInt(4); i++) {
                BlockPos up = q.up(i);
                IBlockState a = world.getBlockState(up);
                if (a.getBlock().isAir(a, world, up) || a.getMaterial().isReplaceable()) world.setBlockState(up, Blocks.CHORUS_PLANT.getDefaultState(), 2);
            }
        }
        world.setBlockState(c, Blocks.END_PORTAL.getDefaultState());
        for (EnumFacing f : EnumFacing.HORIZONTALS) world.setBlockState(c.offset(f), Blocks.END_STONE.getDefaultState());
    }

    /** Oritech builds a 3x4 obsidian frame with 2 portal blocks; 1.12 portals need a 2-wide inside, so: 4x5 frame, 2x3 portal */
    void netherPortal(BlockPos c) {
        for (BlockPos q : BlockPos.getAllInBox(c.add(-12, -4, -12), c.add(12, 4, 12))) {
            double dist = Math.sqrt(q.distanceSq(c));
            if (world.rand.nextFloat() < dist / 12) continue;
            IBlockState s = world.getBlockState(q);
            if (s.getBlock().isAir(s, world, q) || s.getMaterial().isReplaceable() || s.getBlockHardness(world, q) < 0) continue;
            world.setBlockState(q, Blocks.NETHERRACK.getDefaultState());
            BlockPos up = q.up();
            IBlockState a = world.getBlockState(up);
            if (world.rand.nextFloat() > 0.8 && (a.getBlock().isAir(a, world, up) || a.getMaterial().isReplaceable())) world.setBlockState(up, Blocks.FIRE.getDefaultState());
        }
        for (int x = 0; x < 4; x++) for (int y = 0; y < 5; y++) {
            boolean inside = x > 0 && x < 3 && y > 0 && y < 4;
            world.setBlockState(c.add(x, y, 0), inside ? Blocks.PORTAL.getDefaultState().withProperty(BlockPortal.AXIS, EnumFacing.Axis.X)
                    : Blocks.OBSIDIAN.getDefaultState(), 2);
        }
    }

    // ------------------------------------------------------------------ network
    void send(Event e, long speed, BlockPos at, float bend, List<Vec3d> trail) {
        Oritech.NET.sendToAllAround(new com.pride.oritech.AccelMessage(pos, e.ordinal(), speed, at, bend, trail),
                new NetworkRegistry.TargetPoint(world.provider.getDimension(), pos.getX(), pos.getY(), pos.getZ(), 128));
    }

    // ------------------------------------------------------------------ save
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound t) {
        super.writeToNBT(t);
        t.setTag("inv", inv.serializeNBT());
        if (particle != null && !activeItem.isEmpty()) {
            NBTTagCompound d = new NBTTagCompound();
            d.setLong("speed", particle.velocity);
            d.setDouble("x", particle.pos.x);
            d.setDouble("y", particle.pos.y);
            d.setDouble("z", particle.pos.z);
            d.setLong("last", particle.lastGate.toLong());
            if (particle.nextGate != null) d.setLong("next", particle.nextGate.toLong());
            d.setTag("item", activeItem.writeToNBT(new NBTTagCompound()));
            t.setTag("particle", d);
        }
        return t;
    }

    @Override
    public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t);
        inv.deserializeNBT(t.getCompoundTag("inv"));
        if (t.hasKey("particle")) {
            NBTTagCompound d = t.getCompoundTag("particle");
            activeItem = new ItemStack(d.getCompoundTag("item"));
            particle = new Particle(new Vec3d(d.getDouble("x"), d.getDouble("y"), d.getDouble("z")), d.getLong("speed"),
                    d.hasKey("next") ? BlockPos.fromLong(d.getLong("next")) : null, BlockPos.fromLong(d.getLong("last")));
        }
    }

    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(c, f); }
    @Override @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> c, EnumFacing f) {
        if (c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return (T) (f == null ? inv : pipeInv);
        return super.getCapability(c, f);
    }
    @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
    @Override public double getMaxRenderDistanceSquared() { return 128 * 128; }
    @Override public AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }
}
