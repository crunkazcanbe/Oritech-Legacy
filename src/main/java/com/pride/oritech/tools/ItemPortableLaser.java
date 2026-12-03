package com.pride.oritech.tools;

import com.pride.oritech.tile.TileAccelerator;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Enchantments;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.PlayState;
import software.bernie.geckolib3.core.builder.AnimationBuilder;
import software.bernie.geckolib3.core.controller.AnimationController;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Oritech PortableLaserItem: 5M RF. Right click = explosive shot (100k RF, power 6, 24 tick cooldown). Sneak + right click toggles
 * mining mode; then holding attack fires the beam (4,096 RF/t): breaks blocks (sqrt(hardness) x 1024 / 0.125 RF), charges FE blocks,
 * hurts mobs (4 x sqrt(sharpness+1)), powers creepers.
 */
public class ItemPortableLaser extends Item implements IAnimatable {
    public static final int CAPACITY = 5_000_000, PER_TICK = 4096, PER_BOOM = 100_000, DAMAGE = 4, EXPLOSION = 6, COOLDOWN = 24;
    public static final double BREAK_SPEED = 0.125;
    static final Map<EntityPlayer, Object[]> BREAK = new WeakHashMap<>();
    public static long lastSingleShot;
    /** client: beam is firing (attack held in mining mode) */
    public static boolean clientFiring;
    private final AnimationFactory factory = new AnimationFactory(this);

    public ItemPortableLaser() { setMaxStackSize(1); setFull3D(); }

    @Override public EnumRarity getRarity(ItemStack s) { return EnumRarity.EPIC; }
    @Override public net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound nbt) { return ItemEnergy.provider(s, CAPACITY, CAPACITY / 80); }
    @Override public boolean showDurabilityBar(ItemStack s) { return true; }
    @Override public double getDurabilityForDisplay(ItemStack s) { return 1 - ItemEnergy.get(s) / (double) CAPACITY; }
    @Override public int getRGBDurabilityForDisplay(ItemStack s) { return 0xff7007; }
    @Override public boolean isEnchantable(ItemStack s) { return true; }
    @Override public int getItemEnchantability() { return 10; }
    @Override public boolean shouldCauseReequipAnimation(ItemStack a, ItemStack b, boolean slot) { return slot || a.getItem() != b.getItem(); }
    @Override public float getDestroySpeed(ItemStack s, IBlockState st) { return mining(s) ? 0 : 1; }
    @Override public boolean onBlockStartBreak(ItemStack s, BlockPos p, EntityPlayer pl) { return mining(s); }

    public static boolean mining(ItemStack s) { return s.hasTagCompound() && s.getTagCompound().getBoolean("aoe"); }
    static void setMining(ItemStack s, boolean b) { if (!s.hasTagCompound()) s.setTagCompound(new NBTTagCompound()); s.getTagCompound().setBoolean("aoe", b); }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World w, EntityPlayer p, EnumHand hand) {
        ItemStack s = p.getHeldItem(hand);
        if (w.isRemote) {
            if (ItemEnergy.get(s) > PER_BOOM && !p.isSneaking() && !mining(s) && !p.getCooldownTracker().hasCooldown(this)) lastSingleShot = w.getTotalWorldTime();
            return new ActionResult<>(EnumActionResult.SUCCESS, s);
        }
        if (p.isSneaking()) {
            setMining(s, !mining(s));
            p.sendMessage(new TextComponentTranslation("tooltip.oritech.portable_laser.status.begin").appendSibling(new TextComponentString(String.valueOf(mining(s)))));
            return new ActionResult<>(EnumActionResult.SUCCESS, s);
        }
        if (mining(s)) {
            p.sendMessage(new TextComponentTranslation("tooltip.oritech.portable_laser.status.shot_mining_error"));
            return new ActionResult<>(EnumActionResult.PASS, s);
        }
        if (p.getCooldownTracker().hasCooldown(this) || !ItemEnergy.use(s, PER_BOOM, CAPACITY, p)) return new ActionResult<>(EnumActionResult.PASS, s);
        p.getCooldownTracker().setCooldown(this, COOLDOWN);
        RayTraceResult hit = ray(p);
        Vec3d eye = p.getPositionEyes(1), end;
        if (hit != null) {
            end = hit.hitVec;
            if (w.isBlockModifiable(p, new BlockPos(end)))
                w.newExplosion(p, end.x, end.y, end.z, EXPLOSION, false, w.getGameRules().getBoolean("mobGriefing"));
            if (hit.entityHit instanceof EntityLivingBase) hurt(p, (EntityLivingBase) hit.entityHit, 20, s);
        } else end = eye.add(p.getLookVec().scale(128));
        w.playSound(null, p.posX, p.posY, p.posZ, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.8f, 1.4f);
        float yaw = (p.rotationYaw + 90) * (float) Math.PI / 180;
        Vec3d right = new Vec3d(-MathHelper.sin(yaw), 0, MathHelper.cos(yaw));
        Vec3d start = eye.add(end.subtract(eye).scale(0.4)).addVector(0, -0.5, 0).add(right.scale(0.3));
        TileAccelerator.emission(w, start, end);
        ((WorldServer) w).spawnParticle(EnumParticleTypes.LAVA, end.x, end.y, end.z, 6, 1d, 1d, 1d, 0d);
        return new ActionResult<>(EnumActionResult.SUCCESS, s);
    }

    /** nearest block or entity hit within 128 blocks (Oritech getPlayerTargetRay) */
    public static RayTraceResult ray(EntityPlayer p) {
        Vec3d eye = p.getPositionEyes(1), look = p.getLookVec(), end = eye.add(look.scale(128));
        RayTraceResult block = p.world.rayTraceBlocks(eye, end, false, true, false);
        double bd = block != null && block.typeOfHit == RayTraceResult.Type.BLOCK ? eye.squareDistanceTo(block.hitVec) : Double.MAX_VALUE;
        Entity best = null;
        Vec3d bestHit = null;
        double ed = Double.MAX_VALUE;
        for (Entity e : p.world.getEntitiesInAABBexcluding(p, new AxisAlignedBB(eye, end).grow(1), e -> e instanceof EntityLivingBase && e.isEntityAlive())) {
            RayTraceResult r = e.getEntityBoundingBox().grow(0.3).calculateIntercept(eye, end);
            if (r == null) continue;
            double d = eye.squareDistanceTo(r.hitVec);
            if (d < ed) { ed = d; best = e; bestHit = r.hitVec; }
        }
        if (bd < ed) return block;
        return best != null ? new RayTraceResult(best, bestHit) : null;
    }

    static void hurt(EntityPlayer p, EntityLivingBase t, int damage, ItemStack tool) {
        if (t instanceof EntityCreeper && !((EntityCreeper) t).getPowered()) { t.onStruckByLightning(null); t.extinguish(); return; }
        int sharp = EnchantmentHelper.getEnchantmentLevel(Enchantments.SHARPNESS, tool);
        t.attackEntityFrom(DamageSource.causePlayerDamage(p), (int) (damage * Math.sqrt(sharp + 1)));
    }

    /** server, once per tick while the client holds attack in mining mode (Oritech LaserPlayerUsePacket) */
    public static void onUseTick(EntityPlayerMP p) {
        ItemStack s = p.getHeldItemMainhand();
        if (!(s.getItem() instanceof ItemPortableLaser) || p.interactionManager.getGameType() == GameType.ADVENTURE) return;
        if (!ItemEnergy.use(s, PER_TICK, CAPACITY, p)) return;
        RayTraceResult hit = ray(p);
        World w = p.world;
        if (hit == null) return;
        if (hit.typeOfHit == RayTraceResult.Type.BLOCK && mining(s)) {
            BlockPos bp = hit.getBlockPos();
            IBlockState st = w.getBlockState(bp);
            if (st.getBlock().isAir(st, w, bp) || !w.isBlockModifiable(p, bp)) return;
            mine(bp, st, w, p, s);
            ((WorldServer) w).spawnParticle(EnumParticleTypes.FLAME, hit.hitVec.x, hit.hitVec.y, hit.hitVec.z, 1, 0.4, 0.3, 0.4, 0d);
        } else if (hit.entityHit instanceof EntityLivingBase) hurt(p, (EntityLivingBase) hit.entityHit, DAMAGE, s);
    }

    static void mine(BlockPos bp, IBlockState st, World w, EntityPlayerMP p, ItemStack tool) {
        float hard = st.getBlockHardness(w, bp);
        if (hard < 0) return;
        Object[] stat = BREAK.get(p);
        int invested = stat != null && bp.equals(stat[0]) ? (Integer) stat[1] + PER_TICK : PER_TICK;
        net.minecraft.tileentity.TileEntity te = w.getTileEntity(bp);
        if (te instanceof com.pride.oritech.tile.TileCore) te = ((com.pride.oritech.tile.TileCore) te).ctrl();
        if (te != null && te.hasCapability(net.minecraftforge.energy.CapabilityEnergy.ENERGY, null)) { // charges energy blocks instead
            net.minecraftforge.energy.IEnergyStorage e = te.getCapability(net.minecraftforge.energy.CapabilityEnergy.ENERGY, null);
            if (e != null && e.canReceive()) { e.receiveEnergy(PER_TICK, false); return; }
            if (te instanceof com.pride.oritech.tile.TileMachine) { com.pride.oritech.tile.TileMachine m = (com.pride.oritech.tile.TileMachine) te; m.energy.set(m.energy.getEnergyStored() + PER_TICK); m.markDirty(); return; }
        }
        int needed = (int) (Math.sqrt(hard) * 1024 / BREAK_SPEED);
        int eff = EnchantmentHelper.getEnchantmentLevel(Enchantments.EFFICIENCY, tool);
        if (eff > 0) needed /= eff + 1;
        w.sendBlockBreakProgress(p.getEntityId(), bp, (int) (invested / (float) Math.max(1, needed) * 10));
        if (invested > needed) {
            invested = 0;
            NonNullList<ItemStack> drops = NonNullList.create();
            st.getBlock().getDrops(drops, w, bp, st, EnchantmentHelper.getEnchantmentLevel(Enchantments.FORTUNE, tool));
            for (ItemStack d : drops) if (!p.inventory.addItemStackToInventory(d)) w.spawnEntity(new EntityItem(w, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, d));
            w.playEvent(2001, bp, net.minecraft.block.Block.getStateId(st));
            w.setBlockToAir(bp);
            w.sendBlockBreakProgress(p.getEntityId(), bp, -1);
        }
        BREAK.put(p, new Object[]{bp, invested});
    }

    // ------------------------------------------------------------------ GeckoLib (idle loop, shooting, singleshot)
    @Override
    public void registerControllers(AnimationData data) {
        data.addAnimationController(new AnimationController<>(this, "laser", 0, this::predicate));
    }

    private <E extends IAnimatable> PlayState predicate(AnimationEvent<E> e) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        long age = mc.world == null ? 999 : mc.world.getTotalWorldTime() - lastSingleShot;
        if (clientFiring) e.getController().setAnimation(new AnimationBuilder().addAnimation("shooting", true));
        else if (age < 15) e.getController().setAnimation(new AnimationBuilder().addAnimation("singleshot", false));
        else e.getController().setAnimation(new AnimationBuilder().addAnimation("idle", true));
        return PlayState.CONTINUE;
    }

    @Override public AnimationFactory getFactory() { return factory; }

    @Override
    public void addInformation(ItemStack s, World w, List<String> tip, ITooltipFlag f) {
        tip.add(TextFormatting.GOLD + ItemEnergy.text(s, CAPACITY));
        tip.add(TextFormatting.GRAY + I18n.translateToLocal("tooltip.oritech.portable_laser.status.begin") + TextFormatting.GOLD + mining(s)
                + TextFormatting.GRAY + "" + TextFormatting.ITALIC + I18n.translateToLocal("tooltip.oritech.portable_laser.status.hint"));
        for (int i = 1; i <= 5; i++) tip.add(TextFormatting.GRAY + I18n.translateToLocal("tooltip.oritech.portable_laser." + i));
    }
}
