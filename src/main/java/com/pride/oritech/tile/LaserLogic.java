package com.pride.oritech.tile;

import com.mojang.authlib.GameProfile;
import com.pride.oritech.MachineDef;
import com.pride.oritech.Recipes;
import com.pride.oritech.block.BlockCore;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.UUID;

/**
 * Oritech LaserArmBlockEntity + LaserArmBlockBehavior (block mode): a target designator sets a direction, the laser
 * ray-casts to the first solid block and either breaks it (drops go into its 3 slots) or, if the block holds energy
 * (any FE block, the deep drill, the atomic forge), pours its RF into it. Floor-mounted only in this port.
 */
public class LaserLogic {
    static final GameProfile PROFILE = new GameProfile(UUID.fromString("b6c2d3f0-1d6e-4c5b-9a9e-6f2a0c1d0a11"), "[oritech_laser]");
    public static final int RANGE = 128, BREAK_BASE = 1024;

    final TileMachine m;
    /** block being worked on (synced for the beam), ZERO = none */
    public BlockPos target = BlockPos.ORIGIN;
    BlockPos direction;
    int progress, needed = BREAK_BASE;
    public long lastFired = -100;
    public boolean redstone;
    // addons (Oritech LaserArmBlockEntity.gatherAddonStats)
    public int areaSize = 1, yield, hunter;
    public boolean silk, crop;
    /** hunter mode: 0 hostile only, 1 hostile + neutral animals, 2 everything (cycled with the designator) */
    public int hunterMode;
    java.util.ArrayDeque<BlockPos> pendingArea;
    net.minecraft.entity.EntityLivingBase living;
    final java.util.ArrayDeque<net.minecraft.entity.EntityLivingBase> pendingLiving = new java.util.ArrayDeque<>();

    LaserLogic(TileMachine m) { this.m = m; }

    World w() { return m.getWorld(); }

    /** Oritech getLaserHeadPosition: the block in front of the mounting face (above a floor laser, below a ceiling laser) */
    public Vec3d head() { return new Vec3d(m.getPos().add(m.offset(new int[]{0, 1, 0}))).addVector(0.5, 0.5, 0.5); }

    public boolean firing() { return w().getTotalWorldTime() - lastFired < 5; }

    /** RF used (and moved) per tick: Oritech energyRequiredToFire = 128 / speed */
    public int perTick() { return Math.round(m.def.rfPerTick / m.speed); }

    void tick() {
        redstone = w().isBlockPowered(m.getPos());
        if (redstone || m.energy.getEnergyStored() < perTick()) return;
        if (hunter > 0) fireAtLiving();
        else if (!BlockPos.ORIGIN.equals(target)) fire();
        else if (direction != null && (w().getTotalWorldTime() + m.getPos().getZ()) % 40 == 0) findNext();
    }

    private void fire() {
        IBlockState st = w().getBlockState(target);
        TileEntity te = w().getTileEntity(target);
        boolean ok;
        IEnergyStorage store = energyOf(te);
        if (st.getBlock() == Blocks.BEDROCK) ok = false;
        else if (crop && st.getBlock() instanceof net.minecraft.block.BlockCrops && !((net.minecraft.block.BlockCrops) st.getBlock()).isMaxAge(st)) ok = false;
        else if (store != null) ok = transfer(store, te);
        else if (passThrough(st)) ok = false;
        else if (st.getBlock() instanceof BlockCore || te instanceof TileMachine) {
            // a machine core / laser machine that is not assembled yet (or not powered by lasers): wait, never mine it
            // (showcase bug 12-05: lasers ate the deep drill's cores before it was assembled)
            return;
        }
        else {
            progress += perTick();
            if (progress >= needed) finishBreak(st);
            ok = true;
        }
        if (ok) {
            m.energy.set(m.energy.getEnergyStored() - perTick());
            boolean was = firing();
            lastFired = w().getTotalWorldTime();
            m.lastWorked = lastFired;
            if (!was) m.sync();
            m.markDirty();
        } else findNext();
    }

    /** energy storage of a block: exposed FE, or the deep drill / atomic forge buffer that only lasers can fill */
    static IEnergyStorage energyOf(TileEntity te) {
        if (te instanceof TileCore && ((TileCore) te).controller != null) te = te.getWorld().getTileEntity(((TileCore) te).controller);
        if (te instanceof TileMachine && ((TileMachine) te).laserPowered()) return ((TileMachine) te).energy;
        if (te != null && te.hasCapability(CapabilityEnergy.ENERGY, null)) return te.getCapability(CapabilityEnergy.ENERGY, null);
        return null;
    }

    private boolean transfer(IEnergyStorage s, TileEntity te) {
        int space = s.getMaxEnergyStored() - s.getEnergyStored();
        if (space <= 0 || s.getMaxEnergyStored() <= 1) return false;
        int amount = Math.min(space, perTick());
        if (te instanceof TileCore) te = te.getWorld().getTileEntity(((TileCore) te).controller);
        if (te instanceof TileMachine && ((TileMachine) te).laserPowered()) { // insertIgnoringLimit
            TileMachine t = (TileMachine) te;
            t.energy.set(t.energy.getEnergyStored() + amount);
            t.lastWorked = w().getTotalWorldTime();
            t.markDirty();
            return true;
        }
        return s.canReceive() && s.receiveEnergy(amount, false) > 0;
    }

    private void finishBreak(IBlockState st) {
        progress -= needed;
        WorldServer ws = (WorldServer) w();
        FakePlayer fp = FakePlayerFactory.get(ws, PROFILE);
        Vec3d hp = head();
        fp.setPosition(hp.x, hp.y - 0.5, hp.z);
        NonNullList<ItemStack> drops = NonNullList.create();
        boolean silkDrop = silk && st.getBlock().canSilkHarvest(ws, target, st, fp);
        if (silkDrop) {
            net.minecraft.item.Item it = net.minecraft.item.Item.getItemFromBlock(st.getBlock());
            if (it != net.minecraft.init.Items.AIR) drops.add(new ItemStack(it, 1, it.getHasSubtypes() ? st.getBlock().getMetaFromState(st) : 0));
        } else st.getBlock().getDrops(drops, ws, target, st, yield); // yield addons act as fortune (Oritech getLootDrops)
        float chance = net.minecraftforge.event.ForgeEventFactory.fireBlockHarvesting(drops, ws, target, st, yield, 1f, silkDrop, fp);
        // laser recipes (Oritech: uranium crystal -> plutonium dust)
        Recipes.MachineRecipe r = null;
        ItemStack self = new ItemStack(st.getBlock(), 1, st.getBlock().damageDropped(st));
        for (Recipes.MachineRecipe x : Recipes.of("laser")) if (!x.inputs.isEmpty() && x.inputs.get(0).test(self)) r = x;
        if (r != null) {
            drops.clear();
            drops.add(r.outputs.get(0).copy());
            ws.spawnParticle(EnumParticleTypes.EXPLOSION_LARGE, target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5, 1, 0, 0, 0, 0.0);
        }
        for (ItemStack d : drops) if (ws.rand.nextFloat() <= chance) insert(d); // Oritech: discards what does not fit
        ws.playEvent(2001, target, Block.getStateId(st));
        ws.setBlockToAir(target);
        findNext();
    }

    private void insert(ItemStack s) {
        for (int i = 0; i < m.inv.size() && !s.isEmpty(); i++) {
            ItemStack cur = m.inv.get(i);
            if (cur.isEmpty()) { m.inv.set(i, s.copy()); return; }
            if (ItemHandlerHelper.canItemStacksStack(cur, s)) {
                int n = Math.min(s.getCount(), cur.getMaxStackSize() - cur.getCount());
                cur.grow(n);
                s.shrink(n);
            }
        }
    }

    static boolean passThrough(IBlockState s) {
        Material mat = s.getMaterial();
        return mat == Material.AIR || mat.isLiquid() || mat == Material.GLASS || s.getBlock() == Blocks.AIR;
    }

    /** Oritech basicRaycast: first non-passable block along the direction, with a small side search */
    private BlockPos raycast(Vec3d from, Vec3d dir, int range, float off) {
        for (float i = 0; i < range; i += 0.3f) {
            Vec3d to = from.add(dir.scale(i));
            Vec3d[] probes = {to.addVector(0, off, 0), to.addVector(0, -off, 0), to.addVector(-off, 0, 0), to.addVector(off, 0, 0),
                    to.addVector(0, 0, off), to.addVector(0, 0, -off)};
            for (Vec3d p : probes) {
                BlockPos b = new BlockPos(p);
                if (!w().isBlockLoaded(b)) return null;
                IBlockState s = w().getBlockState(b);
                if (s.getBlock() == Blocks.BARRIER) return null; // Oritech's terminator is the target block
                if (!passThrough(s)) return b;
            }
        }
        return null;
    }

    void findNext() {
        while (pendingArea != null && !pendingArea.isEmpty()) {
            if (trySet(pendingArea.pop(), false)) { if (pendingArea.isEmpty()) pendingArea = null; return; }
        }
        if (direction == null) { setTarget(BlockPos.ORIGIN); return; }
        Vec3d h = head();
        Vec3d dir = new Vec3d(direction).addVector(0.5, 0.5, 0.5).subtract(h).normalize();
        Vec3d from = h.add(dir.scale(1.5));
        BlockPos next = raycast(from, dir, RANGE, 0.45f);
        if (next == null) { setTarget(BlockPos.ORIGIN); return; }
        // quarry addons: an area around the hit block, from the outside in (Oritech findNextAreaBlockTarget)
        int scan = Math.min(areaSize, (int) from.distanceTo(new Vec3d(next).addVector(0.5, 0.5, 0.5)) - 1);
        if (scan > 1) {
            java.util.List<BlockPos> area = new java.util.ArrayList<>();
            for (int x = -scan; x < scan; x++)
                for (int y = -scan; y < scan; y++)
                    for (int z = -scan; z < scan; z++) {
                        BlockPos p = next.add(x, y, z);
                        if (!p.equals(next) && !passThrough(w().getBlockState(p))) area.add(p);
                    }
            BlockPos me = m.getPos();
            area.sort(java.util.Comparator.comparingInt(p -> Math.abs(p.getX() - me.getX()) + Math.abs(p.getY() - me.getY()) + Math.abs(p.getZ() - me.getZ())));
            pendingArea = new java.util.ArrayDeque<>(area);
        }
        if (!trySet(next, false)) setTarget(BlockPos.ORIGIN);
    }

    /** Oritech trySetNewTarget: cores point at their machine, unbreakable / out of range blocks are refused */
    boolean trySet(BlockPos p, boolean alsoDirection) {
        IBlockState st = w().getBlockState(p);
        if (st.getBlock() instanceof BlockCore && st.getValue(BlockCore.USED)) {
            TileMachine c = BlockCore.controller(w(), p);
            if (c != null) { p = c.getPos(); st = w().getBlockState(p); }
        }
        float hardness = st.getBlockHardness(w(), p);
        int dist = Math.abs(p.getX() - m.getPos().getX()) + Math.abs(p.getY() - m.getPos().getY()) + Math.abs(p.getZ() - m.getPos().getZ());
        if (dist > RANGE || hardness < 0 || st.getBlock() == Blocks.AIR) return false;
        needed = (int) (BREAK_BASE * Math.pow(hardness, 0.5) * m.efficiency);
        if (alsoDirection) { direction = p; pendingArea = null; }
        setTarget(p);
        return true;
    }

    private void setTarget(BlockPos p) {
        boolean changed = !p.equals(target);
        target = p;
        if (changed) { progress = 0; m.markDirty(); m.sync(); }
    }

    // ---------------------------------------------------------------- hunter addon (Oritech fireAtLivingEntities)
    double hunterRange() { return Math.pow(4, Math.min(hunter, 3)) + 0.5; }

    boolean hunted(net.minecraft.entity.EntityLivingBase e) {
        // Oritech: players are always "targeted", but only to charge an energy chestplate (no damage)
        if (e instanceof net.minecraft.entity.player.EntityPlayer) return !((net.minecraft.entity.player.EntityPlayer) e).isSpectator();
        if (hunterMode == 2) return true;
        if (e instanceof net.minecraft.entity.monster.IMob) return true;
        if (hunterMode == 1) return e instanceof net.minecraft.entity.passive.EntityAnimal && !(e instanceof net.minecraft.entity.passive.EntityTameable && ((net.minecraft.entity.passive.EntityTameable) e).isTamed())
                || e instanceof net.minecraft.entity.passive.EntityWaterMob;
        return false;
    }

    boolean valid(net.minecraft.entity.EntityLivingBase e) {
        if (!e.isEntityAlive() || e.isInvisible() || e.world != w() || !hunted(e)) return false;
        Vec3d h = head(), eye = e.getPositionEyes(1);
        if (eye.distanceTo(h) > hunterRange()) return false;
        Vec3d dir = eye.subtract(h).normalize();
        return raycastSolid(h.add(dir.scale(1.5)), dir, (int) (h.distanceTo(eye) - 1));
    }

    /** canSee: nothing solid (glass, air, fluids, non-full blocks pass) between the head and the eyes */
    private boolean raycastSolid(Vec3d from, Vec3d dir, int range) {
        for (float i = 0; i < range; i += 0.3f) {
            BlockPos b = new BlockPos(from.add(dir.scale(i)));
            IBlockState st = w().getBlockState(b);
            if (!passThrough(st) && st.isNormalCube()) return false;
        }
        return true;
    }

    private void fireAtLiving() {
        if (living != null && valid(living)) {
            if (!behave(living)) { pendingLiving.remove(living); living = null; target = BlockPos.ORIGIN; return; }
            m.energy.set(m.energy.getEnergyStored() - perTick());
            boolean was = firing();
            lastFired = w().getTotalWorldTime();
            m.lastWorked = lastFired;
            BlockPos np = new BlockPos(living);
            if (!np.equals(target) || !was) { target = np; m.sync(); }
            return;
        }
        living = null;
        if (pendingLiving.isEmpty() && (w().getTotalWorldTime() + m.getPos().toLong()) % 10 == 0) {
            double r = hunterRange();
            Vec3d h = head();
            java.util.List<net.minecraft.entity.EntityLivingBase> l = w().getEntitiesWithinAABB(net.minecraft.entity.EntityLivingBase.class,
                    new net.minecraft.util.math.AxisAlignedBB(h.x - r, h.y - r, h.z - r, h.x + r, h.y + r, h.z + r));
            l.sort(java.util.Comparator.comparingDouble(e -> e.getDistanceSq(h.x, h.y, h.z)));
            pendingLiving.addAll(l);
        }
        while (!pendingLiving.isEmpty()) {
            net.minecraft.entity.EntityLivingBase c = pendingLiving.pop();
            if (valid(c)) { living = c; target = new BlockPos(c); m.sync(); return; }
        }
        if (!BlockPos.ORIGIN.equals(target)) setTarget(BlockPos.ORIGIN);
    }

    /** Oritech LaserArmEntityBehavior: players get their chestplate charged, creepers get powered, the rest is hurt twice a second */
    private boolean behave(net.minecraft.entity.EntityLivingBase e) {
        if (e instanceof net.minecraft.entity.player.EntityPlayer) {
            ItemStack chest = e.getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.CHEST);
            if (!chest.hasCapability(CapabilityEnergy.ENERGY, null)) return false;
            IEnergyStorage st = chest.getCapability(CapabilityEnergy.ENERGY, null);
            return st != null && st.receiveEnergy(perTick(), false) > 0;
        }
        if (crop && e instanceof net.minecraft.entity.passive.EntityAnimal && e.isChild()) return false;
        if (e instanceof net.minecraft.entity.monster.EntityCreeper && CREEPER_POWERED != null) e.getDataManager().set(CREEPER_POWERED, true);
        if (w().getTotalWorldTime() % 10 != 0) return true;
        FakePlayer fp = FakePlayerFactory.get((WorldServer) w(), PROFILE);
        if (yield > 0) { // hunter + yield addons: looting (Oritech gives the laser player a looting sword)
            ItemStack sword = new ItemStack(net.minecraft.init.Items.DIAMOND_SWORD);
            sword.addEnchantment(net.minecraft.init.Enchantments.LOOTING, Math.min(yield, 3));
            fp.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, sword);
        } else fp.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, ItemStack.EMPTY);
        e.attackEntityFrom(net.minecraft.util.DamageSource.causePlayerDamage(fp).setDamageBypassesArmor(), 2f / m.speed);
        return true;
    }

    static final net.minecraft.network.datasync.DataParameter<Boolean> CREEPER_POWERED = creeperPowered();

    static net.minecraft.network.datasync.DataParameter<Boolean> creeperPowered() {
        try {
            return net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(net.minecraft.entity.monster.EntityCreeper.class, null, "POWERED", "field_184714_b");
        } catch (RuntimeException e) { return null; }
    }

    /** target designator used on the laser */
    public boolean designate(BlockPos p) {
        boolean ok = trySet(p, true);
        findNext();
        return ok;
    }

    void write(NBTTagCompound t) {
        t.setLong("laserTarget", target.toLong());
        if (direction != null) t.setLong("laserDir", direction.toLong());
        t.setInteger("laserProgress", progress);
        t.setInteger("laserNeeded", needed);
        t.setLong("laserFired", lastFired);
        t.setInteger("laserArea", areaSize); t.setInteger("laserYield", yield); t.setInteger("laserHunter", hunter);
        t.setBoolean("laserSilk", silk); t.setBoolean("laserCrop", crop); t.setInteger("hunterMode", hunterMode);
    }

    void read(NBTTagCompound t) {
        target = BlockPos.fromLong(t.getLong("laserTarget"));
        direction = t.hasKey("laserDir") ? BlockPos.fromLong(t.getLong("laserDir")) : null;
        progress = t.getInteger("laserProgress");
        needed = t.hasKey("laserNeeded") ? t.getInteger("laserNeeded") : BREAK_BASE;
        lastFired = t.getLong("laserFired");
        areaSize = Math.max(1, t.getInteger("laserArea")); yield = t.getInteger("laserYield"); hunter = t.getInteger("laserHunter");
        silk = t.getBoolean("laserSilk"); crop = t.getBoolean("laserCrop"); hunterMode = t.getInteger("hunterMode");
    }

    /** client: beam ends on an energy block (no sparks) */
    public boolean targetIsEnergy() { return energyOf(w().getTileEntity(target)) != null; }

    /** used by the renderer: the deep drill and atomic forge are hit on their body, not their base block */
    public boolean targetIs(MachineDef d) {
        TileEntity te = w().getTileEntity(target);
        return te instanceof TileMachine && ((TileMachine) te).def == d;
    }
}
