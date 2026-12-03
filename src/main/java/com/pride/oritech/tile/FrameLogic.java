package com.pride.oritech.tile;

import com.mojang.authlib.GameProfile;
import com.pride.oritech.MachineDef;
import com.pride.oritech.Oritech;
import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockFarmland;
import net.minecraft.block.BlockNetherWart;
import net.minecraft.block.IGrowable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.IShearable;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fluids.FluidRegistry;

import java.util.*;

/**
 * Oritech FrameInteractionBlockEntity + Destroyer/Placer/Fertilizer: the machine sits in front of an empty rectangle of
 * machine frames (one frame block directly behind it), a tool head runs row by row over the inside (move time, then work time),
 * using move/work RF per tick. Destroyer: breaks the block below the head (quarry addons: x8 depth each, yield = fortune, silk,
 * crop filter); placer: places the first block item below; fertilizer: water / mineral slurry + optional bone meal grows crops.
 */
public class FrameLogic {
    static final GameProfile PROFILE = new GameProfile(UUID.fromString("b6c2d3f0-1d6e-4c5b-9a9e-6f2a0c1d0a12"), "[oritech_frame]");
    public static final int MAX_LENGTH = 64;
    /** frame area (by areaMin) -> machine -> tool position (Oritech occupiedAreas) */
    static final Map<BlockPos, Map<BlockPos, BlockPos>> OCCUPIED = new HashMap<>();

    final TileMachine m;
    public BlockPos areaMin, areaMax, current, last;
    public boolean moving, hasFrame;
    public float progress;
    BlockPos dir = new BlockPos(1, 0, 0);
    // destroyer addons
    public int range = 1, yield;
    public boolean silk, crop;
    public BlockPos quarryTarget = BlockPos.ORIGIN;
    float hardness = 1;
    /** client: when the last state change arrived (for smooth head movement) */
    public long clientStamp;
    public net.minecraft.util.math.Vec3d lastRendered;

    FrameLogic(TileMachine m) { this.m = m; }

    boolean destroyer() { return m.def == MachineDef.DESTROYER; }
    boolean placer() { return m.def == MachineDef.PLACER; }

    // ------------------------------------------------------------------ Oritech config defaults (destroyer 15/40/8/128, placer 10/5/8/64, fertilizer 10/20/8/128)
    public float moveTime() {
        int base = destroyer() ? 15 : 10;
        return base * m.speed * (destroyer() && range > 1 ? 0.15f : 1f);
    }
    public float workTime() {
        if (destroyer()) return (float) (40 * m.speed * Math.pow(hardness, 0.5) * (range > 1 ? 0.15f : 1f));
        return (placer() ? 5 : 20) * m.speed;
    }
    int moveCost() { return 8; }
    int workCost() { return destroyer() ? 128 * (range > 1 ? 4 : 1) : placer() ? 64 : 128; }
    int cost(boolean mv) { return (int) ((mv ? moveCost() : workCost()) * m.efficiency / m.speed); }

    // ------------------------------------------------------------------ frame search
    static Block frameBlock() { return Block.getBlockFromName(Oritech.MODID + ":machine_frame_block"); }
    boolean isFrame(BlockPos p) { return m.getWorld().getBlockState(p).getBlock() == frameBlock(); }

    /** returns the bad position (for the red highlight) or null when a frame was found */
    public BlockPos tryFindFrame() {
        BlockPos start = m.getPos().add(TileMachine.rotate(new int[]{1, 0, 0}, m.facing()));
        if (!isFrame(start)) return start;
        Set<BlockPos> frame = new HashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        frame.add(start);
        open.add(start);
        int minX = start.getX(), maxX = minX, minZ = start.getZ(), maxZ = minZ;
        while (!open.isEmpty()) {
            BlockPos c = open.removeFirst();
            minX = Math.min(minX, c.getX()); maxX = Math.max(maxX, c.getX());
            minZ = Math.min(minZ, c.getZ()); maxZ = Math.max(maxZ, c.getZ());
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                BlockPos n = c.offset(f);
                if (frame.contains(n) || !isFrame(n)) continue;
                frame.add(n);
                open.add(n);
                if (frame.size() > MAX_LENGTH * 4) return n;
            }
        }
        int w = maxX - minX + 1, d = maxZ - minZ + 1;
        if (w < 3 || d < 3 || w > MAX_LENGTH || d > MAX_LENGTH) return start;
        for (int x = minX; x <= maxX; x++)
            for (int z = minZ; z <= maxZ; z++) {
                BlockPos c = new BlockPos(x, start.getY(), z);
                boolean edge = x == minX || x == maxX || z == minZ || z == maxZ;
                if (edge && !isFrame(c)) return c;
                if (!edge && !m.getWorld().isAirBlock(c)) return c;
            }
        areaMin = new BlockPos(minX + 1, m.getPos().getY(), minZ + 1);
        areaMax = new BlockPos(maxX - 1, m.getPos().getY(), maxZ - 1);
        if (current == null || !inBounds(current)) { current = areaMin; last = areaMin; }
        hasFrame = true;
        m.markDirty();
        m.sync();
        return null;
    }

    boolean inBounds(BlockPos p) {
        return p.getX() >= areaMin.getX() && p.getX() <= areaMax.getX() && p.getZ() >= areaMin.getZ() && p.getZ() <= areaMax.getZ();
    }

    /** the frame or the area may have changed: re-validate now and then (Oritech re-checks on right click only) */
    boolean frameStillThere() {
        if (m.getWorld().getTotalWorldTime() % 100 != 0) return true;
        BlockPos start = m.getPos().add(TileMachine.rotate(new int[]{1, 0, 0}, m.facing()));
        return isFrame(start);
    }

    // ------------------------------------------------------------------ tick (Oritech FrameInteractionBlockEntity.serverTick)
    void tick() {
        if (!hasFrame || areaMin == null || !m.active()) return;
        if (!frameStillThere()) { hasFrame = false; cleanup(); m.sync(); return; }
        if (m.getWorld().isBlockPowered(m.getPos())) return; // Oritech redstone addon / signal: disabled
        if (!canProgress()) return;
        boolean changed = false;
        while (progress > 0.01) {
            if (!moving && progress >= workTime()) {
                m.markDirty();
                if (startMove()) {
                    progress -= workTime();
                    finishWork(last);
                    occupy();
                    moving = true;
                    changed = true;
                } else break;
            } else if (moving && progress >= moveTime()) {
                m.markDirty();
                if (hasWork(current)) {
                    moving = false;
                    progress -= moveTime();
                    changed = true;
                } else if (startMove()) {
                    occupy();
                    progress -= moveTime();
                    changed = true;
                } else break;
            } else break;
        }
        doProgress();
        progress++;
        m.progress = (int) progress;
        m.maxProgress = (int) Math.max(1, moving ? moveTime() : workTime());
        m.lastWorked = m.getWorld().getTotalWorldTime();
        m.working = true;
        if (changed) m.sync();
    }

    boolean canProgress() {
        if (m.def == MachineDef.FERTILIZER && (m.tank.getFluidAmount() < waterPerTick())) return false;
        int e = m.energy.getEnergyStored();
        return e >= cost(true) && e >= cost(false);
    }

    void doProgress() {
        m.energy.set(m.energy.getEnergyStored() - cost(moving));
        m.markDirty();
        if (moving) return;
        WorldServer ws = (WorldServer) m.getWorld();
        if (destroyer()) {
            if (range > 1 && !quarryTarget.equals(BlockPos.ORIGIN))
                ws.spawnParticle(EnumParticleTypes.FLAME, quarryTarget.getX() + 0.5, quarryTarget.getY() + 1.0, quarryTarget.getZ() + 0.5, 3, 0.4, 0.4, 0.4, 0d);
            else if (hasWork(current)) {
                BlockPos b = current.down();
                ws.spawnParticle(EnumParticleTypes.FLAME, b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 4, 0.6, 0.6, 0.6, 0d);
            }
        } else if (m.def == MachineDef.FERTILIZER && hasWork(current)) {
            m.tank.drainInternal(waterPerTick(), true);
            BlockPos b = current.down();
            ws.spawnParticle(EnumParticleTypes.DRIP_WATER, b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 2, 0.6, 0.6, 0.6, 0d);
        }
    }

    int waterPerTick() { return (int) (250 / workTime()); }

    boolean available(BlockPos target) {
        Map<BlockPos, BlockPos> e = OCCUPIED.computeIfAbsent(areaMin, k -> new HashMap<>());
        return !e.containsValue(target) || target.equals(e.get(m.getPos()));
    }
    void occupy() { OCCUPIED.computeIfAbsent(areaMin, k -> new HashMap<>()).put(m.getPos(), current); }
    public void cleanup() { if (areaMin != null && OCCUPIED.containsKey(areaMin)) OCCUPIED.get(areaMin).remove(m.getPos()); }

    boolean startMove() {
        BlockPos next = current.add(dir), nd = dir;
        if (!inBounds(next)) {
            next = current.add(0, 0, 1);
            nd = new BlockPos(-dir.getX(), 0, -dir.getZ());
            if (!inBounds(next)) { next = areaMin; nd = new BlockPos(1, 0, 0); }
        }
        if (!available(next) && progress <= workTime() * m.speed * 2 + 4) return false;
        last = current;
        current = next;
        dir = nd;
        return true;
    }

    // ------------------------------------------------------------------ work
    FakePlayer player() {
        FakePlayer fp = FakePlayerFactory.get((WorldServer) m.getWorld(), PROFILE);
        fp.setPosition(current.getX() + 0.5, current.getY(), current.getZ() + 0.5);
        return fp;
    }

    public static boolean immatureCrop(IBlockState s, net.minecraft.world.World w, BlockPos p) {
        Block b = s.getBlock();
        if (b instanceof BlockNetherWart) return s.getValue(BlockNetherWart.AGE) < 3;
        return b instanceof IGrowable && ((IGrowable) b).canGrow(w, p, s, false);
    }

    boolean hasWork(BlockPos tool) {
        net.minecraft.world.World w = m.getWorld();
        if (destroyer()) {
            if (range > 1) return quarryDown(tool) != null;
            BlockPos t = tool.down();
            IBlockState s = w.getBlockState(t);
            if (crop && immatureCrop(s, w, t)) return false;
            return !s.getBlock().isAir(s, w, t);
        }
        if (placer()) {
            ItemStack st = firstBlock();
            if (st == null) return false;
            BlockPos t = tool.down();
            return w.isAirBlock(t) && ((ItemBlock) st.getItem()).getBlock().canPlaceBlockAt(w, t);
        }
        // fertilizer
        IBlockState farm = w.getBlockState(tool.down(2));
        if (farm.getBlock() instanceof BlockFarmland && farm.getValue(BlockFarmland.MOISTURE) != 7) return true;
        BlockPos t = tool.down();
        IBlockState s = w.getBlockState(t);
        return s.getBlock() instanceof IGrowable && ((IGrowable) s.getBlock()).canGrow(w, t, s, false);
    }

    BlockPos quarryDown(BlockPos tool) {
        net.minecraft.world.World w = m.getWorld();
        for (int i = 1; i <= range; i++) {
            BlockPos c = tool.down(i);
            if (c.getY() < 0) break;
            IBlockState s = w.getBlockState(c);
            if (!s.getBlock().isAir(s, w, c) && !s.getMaterial().isLiquid()) {
                quarryTarget = c;
                hardness = Math.max(0, Math.min(100, s.getBlockHardness(w, c)));
                return c;
            }
        }
        quarryTarget = BlockPos.ORIGIN;
        return null;
    }

    ItemStack firstBlock() {
        for (int i = 0; i < m.def.in; i++) {
            ItemStack s = m.inv.get(i);
            if (!s.isEmpty() && s.getItem() instanceof ItemBlock) return s;
        }
        return null;
    }

    void finishWork(BlockPos at) {
        if (destroyer()) breakBelow(at);
        else if (placer()) placeBelow(at);
        else fertilize(at);
    }

    void breakBelow(BlockPos at) {
        WorldServer w = (WorldServer) m.getWorld();
        BlockPos t = at.down();
        IBlockState s = w.getBlockState(t);
        if (range > 1) {
            BlockPos q = !quarryTarget.equals(BlockPos.ORIGIN) ? quarryTarget : quarryDown(at);
            if (q == null) return;
            t = q;
            s = w.getBlockState(t);
        }
        if (s.getMaterial().isLiquid()) w.setBlockToAir(t);
        if (s.getBlockHardness(w, t) < 0) return;
        if (range == 1 && crop && immatureCrop(s, w, t)) return;
        if (s.getBlock().isAir(s, w, t)) return;
        FakePlayer fp = player();
        NonNullList<ItemStack> drops = NonNullList.create();
        if (silk && s.getBlock().canSilkHarvest(w, t, s, fp)) {
            net.minecraft.item.Item it = net.minecraft.item.Item.getItemFromBlock(s.getBlock());
            if (it != Items.AIR) drops.add(new ItemStack(it, 1, it.getHasSubtypes() ? s.getBlock().getMetaFromState(s) : 0));
        } else s.getBlock().getDrops(drops, w, t, s, yield);
        if (drops.isEmpty() && s.getBlock() instanceof IShearable && ((IShearable) s.getBlock()).isShearable(new ItemStack(Items.SHEARS), w, t))
            drops.addAll(((IShearable) s.getBlock()).onSheared(new ItemStack(Items.SHEARS), w, t, 0));
        if (!fits(drops)) return;
        for (ItemStack d : drops) store(d);
        w.playSound(null, t, s.getBlock().getSoundType(s, w, t, null).getBreakSound(), SoundCategory.BLOCKS, 1, 1);
        w.playEvent(2001, t, Block.getStateId(s));
        w.setBlockToAir(t);
    }

    boolean fits(List<ItemStack> drops) {
        NonNullList<ItemStack> copy = NonNullList.withSize(m.def.out, ItemStack.EMPTY);
        for (int i = 0; i < m.def.out; i++) copy.set(i, m.inv.get(m.def.in + i).copy());
        for (ItemStack d : drops) {
            ItemStack r = d.copy();
            for (int i = 0; i < copy.size() && !r.isEmpty(); i++) {
                ItemStack c = copy.get(i);
                if (c.isEmpty()) { copy.set(i, r); r = ItemStack.EMPTY; }
                else if (ItemStack.areItemsEqual(c, r) && ItemStack.areItemStackTagsEqual(c, r)) {
                    int n = Math.min(r.getCount(), c.getMaxStackSize() - c.getCount());
                    c.grow(n); r.shrink(n);
                }
            }
            if (!r.isEmpty()) return false;
        }
        return true;
    }

    void store(ItemStack d) {
        for (int i = m.def.in; i < m.def.in + m.def.out && !d.isEmpty(); i++) {
            ItemStack c = m.inv.get(i);
            if (c.isEmpty()) { m.inv.set(i, d.copy()); d.setCount(0); }
            else if (ItemStack.areItemsEqual(c, d) && ItemStack.areItemStackTagsEqual(c, d)) {
                int n = Math.min(d.getCount(), c.getMaxStackSize() - c.getCount());
                c.grow(n); d.shrink(n);
            }
        }
    }

    void placeBelow(BlockPos at) {
        ItemStack st = firstBlock();
        if (st == null) return;
        net.minecraft.world.World w = m.getWorld();
        BlockPos t = at.down();
        Block b = ((ItemBlock) st.getItem()).getBlock();
        if (!w.isAirBlock(t) || !b.canPlaceBlockAt(w, t)) return;
        FakePlayer fp = player();
        fp.setHeldItem(EnumHand.MAIN_HAND, st);
        IBlockState s = b.getStateForPlacement(w, t, EnumFacing.DOWN, 0.5f, 1f, 0.5f, st.getItem().getMetadata(st.getMetadata()), fp, EnumHand.MAIN_HAND);
        fp.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
        if (!w.setBlockState(t, s, 3)) return;
        b.onBlockPlacedBy(w, t, s, fp, st);
        st.shrink(1);
        w.playSound(null, t, b.getSoundType(s, w, t, null).getPlaceSound(), SoundCategory.BLOCKS, 1, 1);
    }

    void fertilize(BlockPos at) {
        net.minecraft.world.World w = m.getWorld();
        ItemStack inSlot = m.inv.get(0);
        boolean meal = !inSlot.isEmpty() && inSlot.getItem() == Items.DYE && inSlot.getMetadata() == 15;
        boolean slurry = m.tank.getFluid() != null && m.tank.getFluid().getFluid().getName().equals("mineral_slurry");
        int strength = (meal ? 2 : 1) * (slurry ? 2 : 1);
        boolean done = false;
        BlockPos t = at.down();
        IBlockState s = w.getBlockState(t);
        if (!hasWork(at)) return;
        if (s.getBlock() instanceof BlockCrops) {
            BlockCrops c = (BlockCrops) s.getBlock();
            int age = Math.min(c.getMaxAge(), s.getValue((net.minecraft.block.properties.PropertyInteger) cropAge(c)) + strength);
            w.setBlockState(t, c.withAge(age), 2);
            done = true;
        } else if (s.getBlock() instanceof IGrowable && ((IGrowable) s.getBlock()).canGrow(w, t, s, false)) {
            ((IGrowable) s.getBlock()).grow(w, w.rand, t, s);
            if (meal && w.getBlockState(t).getBlock() instanceof IGrowable && ((IGrowable) w.getBlockState(t).getBlock()).canGrow(w, t, w.getBlockState(t), false)) {
                ((IGrowable) w.getBlockState(t).getBlock()).grow(w, w.rand, t, w.getBlockState(t));
                done = true;
            }
        }
        IBlockState farm = w.getBlockState(at.down(2));
        if (farm.getBlock() instanceof BlockFarmland && farm.getValue(BlockFarmland.MOISTURE) != 7)
            w.setBlockState(at.down(2), farm.withProperty(BlockFarmland.MOISTURE, 7), 2);
        if (done) {
            if (meal) inSlot.shrink(1);
            ((WorldServer) w).spawnParticle(EnumParticleTypes.VILLAGER_HAPPY, t.getX() + 0.5, t.getY() + 0.5, t.getZ() + 0.5, strength * 3 + 2, 0.5, 0.5, 0.5, 0d);
            w.playSound(null, t, SoundEvents.ITEM_HOE_TILL, SoundCategory.BLOCKS, 1, 1.5f);
        }
    }

    /** BlockCrops.getAgeProperty is protected; every crop exposes its age property in the state */
    static net.minecraft.block.properties.IProperty<?> cropAge(BlockCrops c) {
        for (net.minecraft.block.properties.IProperty<?> p : c.getDefaultState().getPropertyKeys()) if (p.getName().equals("age")) return p;
        return BlockCrops.AGE;
    }

    public boolean acceptsFluid(net.minecraftforge.fluids.Fluid f) {
        return f == FluidRegistry.WATER || f != null && f.getName().equals("mineral_slurry");
    }

    // ------------------------------------------------------------------ save / sync
    void write(NBTTagCompound t) {
        t.setBoolean("hasFrame", hasFrame);
        if (areaMin == null) return;
        t.setLong("areaMin", areaMin.toLong());
        t.setLong("areaMax", areaMax.toLong());
        t.setLong("cur", current.toLong());
        t.setLong("last", last.toLong());
        t.setLong("dir", dir.toLong());
        t.setFloat("fprog", progress);
        t.setBoolean("moving", moving);
        t.setInteger("range", range);
        t.setLong("quarry", quarryTarget.toLong());
    }

    void read(NBTTagCompound t, boolean client) {
        hasFrame = t.getBoolean("hasFrame");
        if (!t.hasKey("areaMin")) return;
        BlockPos oldCur = current;
        areaMin = BlockPos.fromLong(t.getLong("areaMin"));
        areaMax = BlockPos.fromLong(t.getLong("areaMax"));
        current = BlockPos.fromLong(t.getLong("cur"));
        last = BlockPos.fromLong(t.getLong("last"));
        dir = BlockPos.fromLong(t.getLong("dir"));
        progress = t.getFloat("fprog");
        moving = t.getBoolean("moving");
        range = Math.max(1, t.getInteger("range"));
        quarryTarget = BlockPos.fromLong(t.getLong("quarry"));
        if (client && m.getWorld() != null && !current.equals(oldCur)) clientStamp = m.getWorld().getTotalWorldTime() - (long) progress;
    }
}
