package com.pride.oritech.augment;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.pride.oritech.Recipes;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.oredict.OreDictionary;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Oritech player augments (AugmentDataRecipe + PlayerAugments + Modifier/Effect/Custom augments) from machine_recipes/augment_data.json.
 * Installed / disabled augments live in the player's persisted NBT, so they survive death like Oritech's attachment.
 * generic.scale (dwarf / giant): 1.12 has no scale attribute, so the player's hitbox, eye height and model are scaled here
 * (base x (1 + sum of the amounts), Oritech's ADD_MULTIPLIED_BASE). Other players see you scaled only on your own client.
 */
public final class Augments {
    private Augments() {}

    public static class Cost { public Recipes.Ing ing; public int count; }

    public static class Augment {
        public String name, station;
        public final List<Cost> research = new ArrayList<>(), apply = new ArrayList<>();
        public final List<String> requirements = new ArrayList<>();
        public long rf;
        public int time;
        public boolean toggleable;
        // effect
        public String attribute, potion, custom;
        public double amount;
        public int op, index;
        /** position in Oritech's augment tree (PlayerModifierScreen) */
        public int uiX, uiY;

        public String key() { return "oritech.text.augment." + name; }
        public UUID uuid() { return UUID.nameUUIDFromBytes(("oritech:augment/" + name).getBytes(StandardCharsets.UTF_8)); }
        public boolean scale() { return "minecraft:generic.scale".equals(attribute); }
    }

    public static final List<Augment> ALL = new ArrayList<>();

    public static Augment byName(String n) { for (Augment a : ALL) if (a.name.equals(n)) return a; return null; }

    public static void load() {
        ALL.clear();
        JsonArray arr = new Gson().fromJson(new InputStreamReader(Augments.class.getResourceAsStream("/assets/oritech/machine_recipes/augment_data.json"), StandardCharsets.UTF_8), JsonArray.class);
        for (JsonElement e : arr) {
            JsonObject o = e.getAsJsonObject();
            Augment a = new Augment();
            a.name = o.get("name").getAsString();
            a.station = o.get("station").getAsString();
            a.rf = o.get("rf").getAsLong();
            a.time = o.get("time").getAsInt();
            a.toggleable = o.get("toggleable").getAsBoolean();
            if (o.has("uiX")) { a.uiX = o.get("uiX").getAsInt(); a.uiY = o.get("uiY").getAsInt(); }
            for (JsonElement r : o.getAsJsonArray("requirements")) a.requirements.add(r.getAsString());
            costs(o.getAsJsonArray("researchCost"), a.research);
            costs(o.getAsJsonArray("applyCost"), a.apply);
            JsonObject ef = o.getAsJsonObject("effect");
            if (ef.has("entityAttributeId")) { a.attribute = ef.get("entityAttributeId").getAsString(); a.amount = ef.get("amount").getAsDouble(); a.op = ef.get("attributeOperationType").getAsInt(); }
            else if (ef.has("potionEffectId")) a.potion = ef.get("potionEffectId").getAsString();
            else if (ef.has("customAugmentId")) a.custom = ef.get("customAugmentId").getAsString().replace("oritech:augment/", "");
            a.index = ALL.size();
            ALL.add(a);
        }
    }

    static void costs(JsonArray a, List<Cost> into) {
        for (JsonElement e : a) {
            Cost c = new Cost();
            c.count = e.getAsJsonObject().get("count").getAsInt();
            c.ing = Recipes.ingredient(e.getAsJsonObject());
            into.add(c);
        }
    }

    // ------------------------------------------------------------------ player data
    static NBTTagCompound data(EntityPlayer p) {
        NBTTagCompound per = p.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        if (!p.getEntityData().hasKey(EntityPlayer.PERSISTED_NBT_TAG)) p.getEntityData().setTag(EntityPlayer.PERSISTED_NBT_TAG, per);
        if (!per.hasKey("oritech_augments")) per.setTag("oritech_augments", new NBTTagCompound());
        return per.getCompoundTag("oritech_augments");
    }

    static Set<String> set(EntityPlayer p, String k) {
        Set<String> s = new HashSet<>();
        NBTTagList l = data(p).getTagList(k, 8);
        for (int i = 0; i < l.tagCount(); i++) s.add(l.getStringTagAt(i));
        return s;
    }

    static void put(EntityPlayer p, String k, Set<String> s) {
        NBTTagList l = new NBTTagList();
        for (String n : s) l.appendTag(new NBTTagString(n));
        data(p).setTag(k, l);
    }

    public static boolean installed(EntityPlayer p, Augment a) { return set(p, "installed").contains(a.name); }
    public static boolean enabled(EntityPlayer p, Augment a) { return installed(p, a) && !set(p, "disabled").contains(a.name); }

    public static int mask(EntityPlayer p, String k) {
        Set<String> s = set(p, k);
        int m = 0;
        for (Augment a : ALL) if (s.contains(a.name)) m |= 1 << a.index;
        return m;
    }

    public static void install(EntityPlayer p, Augment a) {
        Set<String> s = set(p, "installed");
        s.add(a.name);
        put(p, "installed", s);
        activate(p, a);
    }

    public static void remove(EntityPlayer p, Augment a) {
        Set<String> s = set(p, "installed");
        s.remove(a.name);
        put(p, "installed", s);
        Set<String> d = set(p, "disabled");
        d.remove(a.name);
        put(p, "disabled", d);
        deactivate(p, a);
    }

    public static void toggle(EntityPlayer p, Augment a) {
        if (!installed(p, a)) return;
        if ("portal".equals(a.custom)) { portal(p); return; }
        if (!a.toggleable) return;
        Set<String> d = set(p, "disabled");
        if (d.remove(a.name)) activate(p, a); else { d.add(a.name); deactivate(p, a); }
        put(p, "disabled", d);
    }

    // ------------------------------------------------------------------ effects
    static IAttribute attribute(String id) {
        switch (id) {
            case "minecraft:generic.armor": return SharedMonsterAttributes.ARMOR;
            case "minecraft:generic.attack_damage": return SharedMonsterAttributes.ATTACK_DAMAGE;
            case "minecraft:generic.max_health": return SharedMonsterAttributes.MAX_HEALTH;
            case "minecraft:generic.movement_speed": return SharedMonsterAttributes.MOVEMENT_SPEED;
            case "minecraft:generic.luck": return SharedMonsterAttributes.LUCK;
            case "minecraft:player.block_interaction_range":
            case "minecraft:player.entity_interaction_range": return EntityPlayer.REACH_DISTANCE;
            default: return null; // block_break_speed, step_height, gravity: handled in tick / events; scale: impossible in 1.12
        }
    }

    static void activate(EntityPlayer p, Augment a) {
        if (a.attribute != null) {
            IAttribute at = attribute(a.attribute);
            IAttributeInstance in = at == null ? null : p.getEntityAttribute(at);
            if (in != null && in.getModifier(a.uuid()) == null) in.applyModifier(new AttributeModifier(a.uuid(), "oritech augment " + a.name, a.amount, a.op));
        }
        if ("flight".equals(a.custom)) { p.capabilities.allowFlying = true; p.sendPlayerAbilities(); }
        if ("portal".equals(a.custom)) {
            NBTTagCompound t = new NBTTagCompound();
            t.setInteger("dim", p.dimension); t.setLong("pos", p.getPosition().toLong());
            data(p).setTag("portal", t);
        }
    }

    static void deactivate(EntityPlayer p, Augment a) {
        if (a.attribute != null) {
            IAttribute at = attribute(a.attribute);
            IAttributeInstance in = at == null ? null : p.getEntityAttribute(at);
            if (in != null) in.removeModifier(a.uuid());
            if (at == SharedMonsterAttributes.MAX_HEALTH && p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
            if ("minecraft:generic.step_height".equals(a.attribute)) p.stepHeight = 0.6f;
        }
        if (a.potion != null) { Potion po = Potion.getPotionFromResourceLocation(a.potion); if (po != null) p.removePotionEffect(po); }
        if ("flight".equals(a.custom) && !p.capabilities.isCreativeMode && !p.isSpectator()) {
            p.capabilities.allowFlying = false; p.capabilities.isFlying = false; p.sendPlayerAbilities();
        }
    }

    /** Oritech spawns a portal entity back to where the augment was installed; this port teleports there directly */
    static void portal(EntityPlayer p) {
        NBTTagCompound t = data(p).getCompoundTag("portal");
        if (!t.hasKey("pos") || t.getInteger("dim") != p.dimension) return;
        BlockPos b = BlockPos.fromLong(t.getLong("pos"));
        p.world.playSound(null, p.getPosition(), net.minecraft.init.SoundEvents.ENTITY_ENDERMEN_TELEPORT, net.minecraft.util.SoundCategory.PLAYERS, 1, 1.2f);
        p.setPositionAndUpdate(b.getX() + 0.5, b.getY(), b.getZ() + 0.5);
    }

    /** server, every tick (Oritech serverTickAugments with each augment's refresh interval) */
    public static void serverTick(EntityPlayerMP p) {
        if (ALL.isEmpty()) return;
        long t = p.world.getTotalWorldTime();
        if (t % 20 == 0) com.pride.oritech.Oritech.NET.sendTo(new AugmentMessage(mask(p, "installed"), mask(p, "disabled")), p);
        boolean[] on = new boolean[32];
        for (Augment a : ALL) on[a.index] = enabled(p, a);
        movementTick(p, on);
        for (Augment a : ALL) {
            if (!enabled(p, a)) continue;
            if (a.attribute != null && t % 80 == 0) activate(p, a); // re-apply after death / respawn
            if (a.potion != null && t % 80 == 0) {
                Potion po = Potion.getPotionFromResourceLocation(a.potion);
                if (po != null) p.addPotionEffect(new PotionEffect(po, 400, 0, true, false));
            }
            if (a.custom == null) continue;
            switch (a.custom) {
                case "flight": if (t % 80 == 0 && !p.capabilities.allowFlying) { p.capabilities.allowFlying = true; p.sendPlayerAbilities(); } break;
                case "autofeeder": if (t % 10 == 0) feed(p); break;
                case "magnet": if (t % 4 == 0) magnet(p); break;
                default:
            }
        }
    }

    static void feed(EntityPlayer p) {
        int room = 20 - p.getFoodStats().getFoodLevel();
        if (room < 2) return;
        ItemStack best = ItemStack.EMPTY;
        int bestN = -1;
        for (ItemStack s : p.inventory.mainInventory) {
            if (!(s.getItem() instanceof ItemFood) || s.getItem() == net.minecraft.init.Items.ROTTEN_FLESH || s.getItem() == net.minecraft.init.Items.SPIDER_EYE
                    || s.getItem() == net.minecraft.init.Items.POISONOUS_POTATO || s.getItem() == net.minecraft.init.Items.CHORUS_FRUIT) continue;
            int n = ((ItemFood) s.getItem()).getHealAmount(s);
            if (n <= room && n > bestN) { bestN = n; best = s; }
        }
        if (!best.isEmpty()) best.getItem().onItemUseFinish(best, p.world, p);
    }

    static void magnet(EntityPlayer p) {
        Vec3d eye = p.getPositionEyes(1);
        for (EntityItem i : p.world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(eye.x - 8, eye.y - 8, eye.z - 8, eye.x + 8, eye.y + 8, eye.z + 8), i -> !i.cannotPickup())) {
            Vec3d d = eye.subtract(i.getPositionVector()).normalize().scale(0.3);
            i.motionX += d.x; i.motionY += d.y; i.motionZ += d.z;
        }
    }

    /** both sides for the local player: step assist, reduced gravity (1.12 player movement is client-side) */
    public static void movementTick(EntityPlayer p, boolean[] enabledByIndex) {
        applyScale(p, scale(enabledByIndex));
        for (Augment a : ALL) {
            if (a.index >= enabledByIndex.length || !enabledByIndex[a.index] || a.attribute == null) continue;
            if (a.attribute.equals("minecraft:generic.step_height")) p.stepHeight = Math.max(p.stepHeight, 0.6f + (float) a.amount);
            if (a.attribute.equals("minecraft:generic.gravity") && !p.onGround && !p.capabilities.isFlying && !p.isInWater() && p.motionY < 0)
                p.motionY += 0.08 * -a.amount * 0.98; // gravity 0.08 / tick, -50 %
        }
    }

    /** dwarf (-0.5) / giant (+1.0) generic.scale, op 1 (x base) */
    public static float scale(boolean[] on) {
        float s = 1;
        for (Augment a : ALL) if (a.scale() && a.index < on.length && on[a.index]) s += (float) a.amount;
        return Math.max(0.25f, s);
    }

    static void applyScale(EntityPlayer p, float s) {
        if (s == 1f) { if (p.eyeHeight != p.getDefaultEyeHeight()) p.eyeHeight = p.getDefaultEyeHeight(); return; }
        float w = 0.6f * s, h = (p.isElytraFlying() ? 0.6f : p.isPlayerSleeping() ? 0.2f : 1.8f) * s;
        p.width = w;
        p.height = h;
        p.setEntityBoundingBox(new AxisAlignedBB(p.posX - w / 2, p.posY, p.posZ - w / 2, p.posX + w / 2, p.posY + h, p.posZ + w / 2));
        p.eyeHeight = p.getDefaultEyeHeight() * s;
    }

    /** mining speed augments: block_break_speed (op 2 = x(1 + amount)) */
    public static float breakSpeed(EntityPlayer p, float speed) {
        for (Augment a : ALL)
            if ("minecraft:player.block_break_speed".equals(a.attribute) && enabled(p, a)) speed *= a.op == 2 || a.op == 1 ? 1 + a.amount : 1;
        return speed;
    }

    /** client: highlight ores within 16 blocks (Oritech OreFinderRenderer draws outlines; here end rod sparks) */
    public static void oreFinder(EntityPlayer p) {
        BlockPos c = new BlockPos(p.getPositionEyes(1));
        int n = 0;
        for (BlockPos q : BlockPos.getAllInBoxMutable(c.add(-16, -16, -16), c.add(16, 16, 16))) {
            net.minecraft.block.state.IBlockState s = p.world.getBlockState(q);
            if (s.getBlock() == Blocks.AIR || !isOre(s)) continue;
            p.world.spawnParticle(net.minecraft.util.EnumParticleTypes.END_ROD, q.getX() + 0.5, q.getY() + 0.5, q.getZ() + 0.5, 0, 0, 0);
            if (++n > 200) return;
        }
    }

    static boolean isOre(net.minecraft.block.state.IBlockState s) {
        net.minecraft.item.Item i = net.minecraft.item.Item.getItemFromBlock(s.getBlock());
        if (i == net.minecraft.init.Items.AIR) return false;
        ItemStack st = new ItemStack(i, 1, s.getBlock().damageDropped(s));
        for (int id : OreDictionary.getOreIDs(st)) if (OreDictionary.getOreName(id).startsWith("ore")) return true;
        return false;
    }

    // ------------------------------------------------------------------ costs
    /** counts what the machine inventory + player inventory hold of a cost list; take = remove it */
    public static boolean pay(List<Cost> costs, List<ItemStack> machine, EntityPlayer p, boolean take) {
        if (p.capabilities.isCreativeMode) return true;
        List<ItemStack> pool = new ArrayList<>(machine);
        pool.addAll(p.inventory.mainInventory);
        Map<ItemStack, Integer> used = new IdentityHashMap<>();
        for (Cost c : costs) {
            int need = c.count;
            for (ItemStack s : pool) {
                if (need <= 0) break;
                if (s.isEmpty() || !c.ing.test(s)) continue;
                int avail = s.getCount() - used.getOrDefault(s, 0);
                int n = Math.min(avail, need);
                if (n <= 0) continue;
                used.merge(s, n, Integer::sum);
                need -= n;
            }
            if (need > 0) return false;
        }
        if (take) for (Map.Entry<ItemStack, Integer> e : used.entrySet()) e.getKey().shrink(e.getValue());
        return true;
    }
}
