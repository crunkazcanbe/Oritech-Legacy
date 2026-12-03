package com.pride.oritech.tile;

import com.pride.oritech.MachineDef;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.init.Items;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.*;

/**
 * Oritech EnchanterBlockEntity + EnchantmentCatalystBlockEntity + BaseSoulCollectionEntity.
 * Souls: a living thing dying within 23 blocks flies into the nearest catalyst / spawner controller with room.
 * Catalyst: 50 souls (+1 per 20 RF/t fed), book at max level + item = +1 level for anvilCost x level x 2 souls; past the max level
 * ("hyper") costs (cost x 2)^1.15 + 50 and eats the book; over-full catalysts turn unstable and explode after 3 s.
 * Enchanter: pick an enchantment, needs anvilCost + level catalysts with souls within 16, 512 RF + 1 soul per step every 5 ticks,
 * anvilCost x level x 5 + 1 steps.
 */
public class ArcaneLogic {
    public static final int BASE_SOULS = 50, RF_PER_SOUL = 20, SOUL_RANGE = 23, ENCHANTER_COST = 5, CATALYST_COST = 2, HYPER_MULT = 2;
    public static final double HYPER_EXP = 1.15;

    final TileMachine m;
    // catalyst
    public int souls, maxSouls = BASE_SOULS, unstable, progress;
    boolean hyper;
    // enchanter
    public int selected = -1, required = -1, available = -1;
    public String anim = "idle";

    ArcaneLogic(TileMachine m) { this.m = m; }

    boolean catalyst() { return m.def == MachineDef.CATALYST; }

    /** 1.21 Enchantment.getAnvilCost from 1.12 rarity (common 1, uncommon 2, rare 4, very rare 8) */
    public static int anvilCost(Enchantment e) {
        switch (e.getRarity()) {
            case COMMON: return 1;
            case UNCOMMON: return 2;
            case RARE: return 4;
            default: return 8;
        }
    }

    void setAnim(String a) {
        if (!a.equals(anim)) { anim = a; m.sync(); }
    }

    // ------------------------------------------------------------------ souls
    public boolean canAcceptSoul() { return catalyst() && souls < maxSouls; }

    public void soulIn(Vec3d from) {
        souls++;
        m.markDirty();
        m.sync();
        soulPath(m.getWorld(), from, new Vec3d(m.getPos()).addVector(0.5, 0.5, 0.5));
    }

    static void soulPath(World w, Vec3d a, Vec3d b) {
        Vec3d d = b.subtract(a);
        int n = (int) (d.lengthVector() * 2) + 2;
        for (int i = 0; i <= n; i++) {
            Vec3d p = a.add(d.scale(i / (double) n)).addVector(0, 0.7 * Math.sin(Math.PI * i / n), 0);
            ((WorldServer) w).spawnParticle(EnumParticleTypes.SPELL_WITCH, p.x, p.y, p.z, 1, 0d, 0d, 0d, 0d);
        }
    }

    /** Oritech DeathListener: the nearest soul collector with room gets the soul */
    public static void onDeath(World w, Vec3d at) {
        TileEntity best = null;
        double bd = SOUL_RANGE * SOUL_RANGE;
        for (TileEntity t : w.loadedTileEntityList) {
            boolean ok = t instanceof TileMachine && ((TileMachine) t).arcane != null && ((TileMachine) t).arcane.canAcceptSoul()
                    || t instanceof TileSpawner && ((TileSpawner) t).canAcceptSoul();
            if (!ok) continue;
            double d = at.squareDistanceTo(new Vec3d(t.getPos()).addVector(0.5, 0.5, 0.5));
            if (d < bd) { bd = d; best = t; }
        }
        if (best instanceof TileMachine) ((TileMachine) best).arcane.soulIn(at);
        else if (best instanceof TileSpawner) ((TileSpawner) best).soulIn(at);
    }

    // ------------------------------------------------------------------ tick
    void tick() { if (catalyst()) tickCatalyst(); else tickEnchanter(); }

    void tickCatalyst() {
        World w = m.getWorld();
        int e = m.energy.getEnergyStored();
        if (e > 0) {
            m.energy.set(0);
            adjust(BASE_SOULS + e / RF_PER_SOUL);
        } else if (maxSouls > BASE_SOULS) adjust(BASE_SOULS);
        if (souls > maxSouls) {
            unstable++;
            ((WorldServer) w).spawnParticle(EnumParticleTypes.LAVA, m.getPos().getX() + 0.5, m.getPos().getY() + 0.5, m.getPos().getZ() + 0.5, unstable / 4, 1d, 1d, 1d, 0d);
            setAnim("unstable");
            if (unstable > 60) {
                double strength = Math.sqrt(souls - BASE_SOULS);
                w.setBlockToAir(m.getPos());
                w.createExplosion(null, m.getPos().getX() + 0.5, m.getPos().getY() + 0.5, m.getPos().getZ() + 0.5, (float) strength, true);
            }
            return;
        }
        unstable = 0;
        if (canProceed()) {
            progress++;
            m.progress = progress; m.maxProgress = 20; m.working = true; m.lastWorked = w.getTotalWorldTime();
            ((WorldServer) w).spawnParticle(EnumParticleTypes.VILLAGER_HAPPY, m.getPos().getX() + 0.5, m.getPos().getY() + 0.8, m.getPos().getZ() + 0.5, hyper ? 15 : 3, 1.2, 1.2, 1.2, 0d);
            if (progress >= 20) {
                enchantInput();
                ((WorldServer) w).spawnParticle(EnumParticleTypes.CRIT_MAGIC, m.getPos().getX() + 0.5, m.getPos().getY() + 0.5, m.getPos().getZ() + 0.5, 30, 0.6, 0.6, 0.6, 0d);
                progress = 0;
                hyper = false;
                m.sync();
            }
        } else { progress = 0; m.progress = 0; }
        setAnim(souls <= 0 ? "empty" : maxSouls > BASE_SOULS ? "stabilized" : "idle");
    }

    void adjust(int target) {
        if (maxSouls > target) maxSouls--;
        else if (maxSouls < target) maxSouls++;
        m.markDirty();
    }

    /** the book's (only first) enchantment + level, or null */
    static Object[] bookEnchant(ItemStack book) {
        if (book.getItem() != Items.ENCHANTED_BOOK) return null;
        NBTTagList l = ItemEnchantedBook.getEnchantments(book);
        if (l.tagCount() == 0) return null;
        Enchantment e = Enchantment.getEnchantmentByID(l.getCompoundTagAt(0).getShort("id"));
        return e == null ? null : new Object[]{e, (int) l.getCompoundTagAt(0).getShort("lvl")};
    }

    int catalystCost(Enchantment e, int target, boolean hyper) {
        int c = anvilCost(e) * target * CATALYST_COST;
        return hyper ? (int) (Math.pow(c * HYPER_MULT, HYPER_EXP) + BASE_SOULS) : c;
    }

    boolean canProceed() {
        ItemStack book = m.inv.get(0), item = m.inv.get(1);
        if (book.isEmpty() || item.isEmpty()) return false;
        Object[] be = bookEnchant(book);
        if (be == null) return false;
        Enchantment e = (Enchantment) be[0];
        // Oritech: no canEnchant check on purpose (lets you skip the normal limits)
        int tool = EnchantmentHelper.getEnchantmentLevel(e, item);
        hyper = tool >= e.getMaxLevel();
        return (int) be[1] == e.getMaxLevel() && souls >= catalystCost(e, tool + 1, hyper);
    }

    void enchantInput() {
        Object[] be = bookEnchant(m.inv.get(0));
        if (be == null) return;
        Enchantment e = (Enchantment) be[0];
        ItemStack item = m.inv.get(1);
        int tool = EnchantmentHelper.getEnchantmentLevel(e, item);
        setLevel(item, e, tool + 1);
        souls -= catalystCost(e, tool + 1, hyper);
        if (hyper) m.inv.set(0, ItemStack.EMPTY);
        m.markDirty();
    }

    /** sets one enchantment's level on a stack (books use StoredEnchantments) */
    static void setLevel(ItemStack s, Enchantment e, int lvl) {
        Map<Enchantment, Integer> map = EnchantmentHelper.getEnchantments(s);
        map.put(e, lvl);
        if (s.getItem() == Items.BOOK) {
            ItemStack b = new ItemStack(Items.ENCHANTED_BOOK);
            for (Map.Entry<Enchantment, Integer> en : map.entrySet()) ItemEnchantedBook.addEnchantment(b, new net.minecraft.enchantment.EnchantmentData(en.getKey(), en.getValue()));
            s.setTagCompound(b.getTagCompound());
            return;
        }
        EnchantmentHelper.setEnchantments(map, s);
    }

    public int displayedCost() {
        Object[] be = bookEnchant(m.inv.get(0));
        if (be == null || m.inv.get(1).isEmpty()) return 0;
        Enchantment e = (Enchantment) be[0];
        if ((int) be[1] != e.getMaxLevel()) return 0;
        int tool = EnchantmentHelper.getEnchantmentLevel(e, m.inv.get(1));
        return catalystCost(e, tool + 1, tool >= e.getMaxLevel());
    }

    // ------------------------------------------------------------------ enchanter
    public Enchantment selectedEnchantment() { return selected < 0 ? null : Enchantment.getEnchantmentByID(selected); }

    public void select(int id) { selected = id; progress = 0; m.markDirty(); m.sync(); }

    final List<TileMachine> catalysts = new ArrayList<>();

    void tickEnchanter() {
        World w = m.getWorld();
        if (w.getTotalWorldTime() % 80 == 0 && !"working".equals(anim)) setAnim("idle");
        ItemStack in = m.inv.get(0);
        Enchantment e = selectedEnchantment();
        int oldReq = required, oldAv = available;
        required = available = -1;
        if (in.isEmpty() || !m.inv.get(1).isEmpty() || e == null || !(in.getItem().isEnchantable(in) || in.isItemEnchanted() || in.getItem() == Items.BOOK) || !e.canApply(in)) {
            progress = 0; m.progress = 0;
            if (oldReq != required) m.sync();
            return;
        }
        int lvl = EnchantmentHelper.getEnchantmentLevel(e, in);
        if (lvl >= e.getMaxLevel()) return;
        int max = anvilCost(e) * (lvl + 1) * ENCHANTER_COST + 1;
        m.maxProgress = max;
        if (w.getTotalWorldTime() % 5 == 0 && canProgress(lvl + 1)) {
            m.energy.set(m.energy.getEnergyStored() - 512);
            progress++;
            m.progress = progress; m.working = true; m.lastWorked = w.getTotalWorldTime();
            setAnim("working");
            Vec3d c = new Vec3d(m.getPos()).addVector(0.5, 0.5, 0.5);
            soulPath(w, c, c.addVector(w.rand.nextFloat() * 8 - 4, w.rand.nextFloat() * 8 - 4, w.rand.nextFloat() * 8 - 4));
            if (progress >= max) {
                progress = 0;
                setLevel(in, e, lvl + 1);
                m.inv.set(1, in.getItem() == Items.BOOK ? enchantedBookOf(in) : in);
                m.inv.set(0, ItemStack.EMPTY);
                ((WorldServer) w).spawnParticle(EnumParticleTypes.CRIT_MAGIC, c.x, c.y, c.z, max + 10, 0.6, 0.6, 0.6, 0d);
                setAnim("idle");
                m.markDirty();
            }
        }
        if (oldReq != required || oldAv != available) m.sync();
    }

    static ItemStack enchantedBookOf(ItemStack b) {
        ItemStack r = new ItemStack(Items.ENCHANTED_BOOK);
        r.setTagCompound(b.getTagCompound());
        return r;
    }

    boolean canProgress(int target) {
        if (m.energy.getEnergyStored() <= 512) { setAnim("unpowered"); return false; }
        World w = m.getWorld();
        if (w.getTotalWorldTime() % 15 == 0 || catalysts.isEmpty()) {
            catalysts.clear();
            for (TileEntity t : w.loadedTileEntityList)
                if (t instanceof TileMachine && ((TileMachine) t).def == MachineDef.CATALYST && ((TileMachine) t).arcane.souls > 0
                        && manhattan(t.getPos(), m.getPos()) < 16) catalysts.add((TileMachine) t);
        }
        required = anvilCost(selectedEnchantment()) + target;
        available = catalysts.size();
        Vec3d top = new Vec3d(m.getPos().up()).addVector(0.5, 0.5, 0.5);
        if (w.getTotalWorldTime() % 5 == 0) for (TileMachine c : catalysts) soulPath(w, new Vec3d(c.getPos()).addVector(0.5, 0.5, 0.5), top);
        if (catalysts.size() < required) return false;
        Collections.shuffle(catalysts);
        for (TileMachine c : catalysts) if (c.arcane.souls > 0) { c.arcane.souls--; c.markDirty(); c.sync(); return true; }
        return false;
    }

    static int manhattan(BlockPos a, BlockPos b) { return Math.abs(a.getX() - b.getX()) + Math.abs(a.getY() - b.getY()) + Math.abs(a.getZ() - b.getZ()); }

    // ------------------------------------------------------------------ save
    void write(NBTTagCompound t) {
        t.setInteger("souls", souls); t.setInteger("maxSouls", maxSouls); t.setInteger("sel", selected);
        t.setInteger("req", required); t.setInteger("avail", available); t.setString("anim", anim);
    }

    void read(NBTTagCompound t) {
        souls = t.getInteger("souls"); maxSouls = t.hasKey("maxSouls") ? t.getInteger("maxSouls") : BASE_SOULS;
        selected = t.hasKey("sel") ? t.getInteger("sel") : -1; required = t.getInteger("req"); available = t.getInteger("avail");
        if (t.hasKey("anim")) anim = t.getString("anim");
    }
}
