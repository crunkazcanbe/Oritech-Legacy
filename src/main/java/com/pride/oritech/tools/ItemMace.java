package com.pride.oritech.tools;

import com.google.common.collect.Multimap;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.*;

/**
 * Oritech ElectricMaceItem: 9 damage, -3.4 speed, +3 reach, 10 blocks safe fall while held, 500k RF, 2,048 RF a hit.
 * Smash attack (falling) adds the vanilla mace fall bonus; a hit then calls 6 lightning bolts (x8 RF, 2 s cooldown).
 */
public class ItemMace extends Item {
    public static final int CAPACITY = 500_000, USE = 2048, LIGHTNING_MULT = 8, DAMAGE = 8;
    static final UUID REACH = UUID.fromString("4b0f4e0e-7f43-4b55-9c1b-5d3d8c7b1a01");
    /** world time -> pending lightning hit (Oritech PENDING_LIGHTNING_HITS) */
    public static final Map<Long, List<Runnable>> PENDING = new HashMap<>();

    public ItemMace() { setMaxStackSize(1); setFull3D(); }

    @Override public EnumRarity getRarity(ItemStack s) { return EnumRarity.EPIC; }
    @Override public net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound nbt) { return ItemEnergy.provider(s, CAPACITY, CAPACITY / 10); }
    @Override public boolean showDurabilityBar(ItemStack s) { return true; }
    @Override public double getDurabilityForDisplay(ItemStack s) { return 1 - ItemEnergy.get(s) / (double) CAPACITY; }
    @Override public int getRGBDurabilityForDisplay(ItemStack s) { return 0xff7007; }
    @Override public boolean isEnchantable(ItemStack s) { return true; }
    @Override public int getItemEnchantability() { return 15; }
    @Override public boolean shouldCauseReequipAnimation(ItemStack a, ItemStack b, boolean slot) { return slot || a.getItem() != b.getItem(); }

    @Override
    public Multimap<String, AttributeModifier> getAttributeModifiers(EntityEquipmentSlot slot, ItemStack s) {
        Multimap<String, AttributeModifier> m = super.getAttributeModifiers(slot, s);
        if (slot == EntityEquipmentSlot.MAINHAND) {
            m.put(SharedMonsterAttributes.ATTACK_DAMAGE.getName(), new AttributeModifier(ATTACK_DAMAGE_MODIFIER, "Weapon modifier", DAMAGE, 0));
            m.put(SharedMonsterAttributes.ATTACK_SPEED.getName(), new AttributeModifier(ATTACK_SPEED_MODIFIER, "Weapon modifier", -3.4, 0));
            m.put(EntityPlayer.REACH_DISTANCE.getName(), new AttributeModifier(REACH, "Mace reach", 3, 0));
        }
        return m;
    }

    /** vanilla 1.21 MaceItem.getAttackDamageBonus */
    static float smashBonus(EntityLivingBase a) {
        float d = a.fallDistance;
        if (d <= 1.5f || a.isElytraFlying()) return 0;
        if (d <= 3) return DAMAGE * d;
        if (d <= 8) return DAMAGE * 4 + 4 * (d - 3);
        return DAMAGE * 6 + d - 8;
    }

    @Override
    public boolean hitEntity(ItemStack s, EntityLivingBase target, EntityLivingBase attacker) {
        if (attacker.world.isRemote) return true;
        EntityPlayer p = attacker instanceof EntityPlayer ? (EntityPlayer) attacker : null;
        float bonus = 0;
        if (ItemEnergy.use(s, USE, CAPACITY, p) && smashBonus(attacker) > 0) {
            bonus = smashBonus(attacker);
            target.hurtResistantTime = 0;
            target.attackEntityFrom(DamageSource.LIGHTNING_BOLT, bonus);
            attacker.fallDistance = 0;
            shock(attacker.world, target);
        }
        if (p != null && !p.getCooldownTracker().hasCooldown(this)) {
            p.getCooldownTracker().setCooldown(this, 40);
            lightning((WorldServer) attacker.world, p, target, s, (int) (DAMAGE / 2f + bonus / 2f));
        }
        return true;
    }

    static void shock(World w, EntityLivingBase t) {
        net.minecraft.util.SoundEvent e = net.minecraft.util.SoundEvent.REGISTRY.getObject(new net.minecraft.util.ResourceLocation("oritech", "electric_shock"));
        if (e != null) w.playSound(null, t.posX, t.posY, t.posZ, e, net.minecraft.util.SoundCategory.PLAYERS, 0.8f, 0.5f + w.rand.nextFloat() * 0.8f);
    }

    void lightning(WorldServer w, EntityPlayer p, EntityLivingBase target, ItemStack s, int damage) {
        if (!ItemEnergy.use(s, USE * LIGHTNING_MULT, CAPACITY, p)) return;
        Vec3d eye = p.getPositionEyes(1), tp = target.getPositionEyes(1);
        Vec3d cross = tp.subtract(eye).crossProduct(new Vec3d(0, 1, 0)).normalize();
        bolt(w, tp.add(cross.scale(14)).addVector(rnd(w, 3), 7 + rnd(w, 3), rnd(w, 3)), target.getPositionEyes(1), 10, 0.8, 2, 0);
        shock(w, target);
        for (int i = 1; i <= 5; i++) {
            double a = Math.toRadians(i * 90);
            Vec3d c = new Vec3d(cross.x * Math.cos(a) + cross.z * Math.sin(a), 0, -cross.x * Math.sin(a) + cross.z * Math.cos(a));
            final Vec3d from = tp.add(c.scale(14)).addVector(rnd(w, 5), 7 + rnd(w, 5), rnd(w, 5));
            PENDING.computeIfAbsent(w.getTotalWorldTime() + 10L * i, k -> new ArrayList<>()).add(() -> {
                if (!target.isEntityAlive()) return;
                bolt(w, from, target.getPositionEyes(1), 10, 0.8, 2, 0);
                shock(w, target);
                target.hurtResistantTime = 0;
                target.attackEntityFrom(DamageSource.causePlayerDamage(p).setDamageBypassesArmor(), damage);
            });
        }
    }

    static double rnd(World w, double r) { return (w.rand.nextDouble() - 0.5) * 2 * r; }

    /** Oritech createLightningBolt: jagged particle path with branches */
    static void bolt(WorldServer w, Vec3d a, Vec3d b, int segs, double jitter, int maxDepth, int depth) {
        Vec3d d = b.subtract(a);
        double len = d.lengthVector();
        if (len < 0.1) return;
        Vec3d step = d.scale(1.0 / segs), prev = a;
        for (int i = 0; i < segs; i++) {
            Vec3d next = i < segs - 1 ? a.add(step.scale(i + 1)).addVector(rnd(w, jitter), rnd(w, jitter), rnd(w, jitter)) : b;
            Vec3d sd = next.subtract(prev);
            int n = Math.max(1, (int) (sd.lengthVector() * 4));
            for (int k = 0; k <= n; k++) {
                Vec3d q = prev.add(sd.scale(k / (double) n));
                w.spawnParticle(EnumParticleTypes.CRIT_MAGIC, q.x, q.y, q.z, 1, 0d, 0d, 0d, 0d);
            }
            if (depth < maxDepth && w.rand.nextFloat() < 0.35f && i < segs - 1)
                bolt(w, next, next.addVector(rnd(w, len * 0.15), rnd(w, len * 0.15), rnd(w, len * 0.15)), Math.max(2, segs / 2), jitter * 0.6, maxDepth, depth + 1);
            prev = next;
        }
    }

    public static void tickPending(World w) {
        if (PENDING.isEmpty() || w.isRemote) return;
        Iterator<Map.Entry<Long, List<Runnable>>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, List<Runnable>> e = it.next();
            if (w.getTotalWorldTime() > e.getKey()) { it.remove(); e.getValue().forEach(Runnable::run); }
        }
    }

    @Override
    public void addInformation(ItemStack s, World w, List<String> tip, ITooltipFlag f) {
        tip.add(TextFormatting.GOLD + ItemEnergy.text(s, CAPACITY));
        tip.add(TextFormatting.GRAY + "" + TextFormatting.ITALIC + I18n.translateToLocal("tooltip.oritech.electric_mace"));
        tip.add(TextFormatting.GRAY + "" + TextFormatting.ITALIC + I18n.translateToLocal("tooltip.oritech.electric_mace.1"));
    }
}
