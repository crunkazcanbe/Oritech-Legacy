package com.pride.oritech.tile;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;

import java.util.UUID;

/**
 * Oritech SpawnerControllerBlockEntity: the first mob that walks onto the controller is stored (cost = sqrt(max HP) souls),
 * a cage of spawner cage blocks the mob's size must sit under it; souls from deaths nearby fill it, every full charge
 * spawns a copy (without its gear) next to it. Redstone pauses it; comparator = charge.
 */
public class TileSpawner extends net.minecraft.tileentity.TileEntity implements ITickable {
    static final String[] STRIP = {"ArmorDropChances", "ArmorItems", "HandDropChances", "HandItems", "CanPickUpLoot", "ChestedHorse", "DecorItem",
            "Inventory", "Item", "Items", "Leash", "Passengers", "SaddleItem", "Leashed"};
    public int maxSouls = 100_000, souls;
    public NBTTagCompound mob = new NBTTagCompound();
    public boolean hasCage;
    boolean dirty;
    /** client */
    public Entity rendered;
    public float lastProgress;

    public boolean canAcceptSoul() { return !mob.hasNoTags() && souls < maxSouls; }

    public void soulIn(Vec3d from) {
        souls++;
        ArcaneLogic.soulPath(world, from, new Vec3d(pos).addVector(0.5, 0.5, 0.5));
        changed();
        world.updateComparatorOutputLevel(pos, getBlockType());
    }

    void changed() { markDirty(); dirty = true; }

    @Override
    public void update() {
        if (world.isRemote) return;
        if (dirty) { dirty = false; net.minecraft.block.state.IBlockState s = world.getBlockState(pos); world.notifyBlockUpdate(pos, s, s, 3); }
        if (mob.hasNoTags() || !hasCage || world.isBlockPowered(pos)) return;
        if (souls >= maxSouls && world.getTotalWorldTime() % 4 == 0) { spawn(); world.updateComparatorOutputLevel(pos, getBlockType()); }
    }

    Entity create() {
        Entity e = EntityList.createEntityFromNBT(mob, world);
        if (e != null) e.setUniqueId(UUID.randomUUID());
        return e;
    }

    void spawn() {
        Entity e = create();
        if (e == null) return;
        int h = Math.round(e.height + 0.5f);
        BlockPos at = null;
        for (int i = 0; i < 10 && at == null; i++) {
            BlockPos c = pos.add(world.rand.nextInt(9) - 4, 3, world.rand.nextInt(9) - 4);
            int free = 0;
            for (int j = 0; j < 9; j++) {
                if (world.isAirBlock(c.down(j))) free++;
                else if (free >= h) { at = c.down(j - 1); break; }
                else free = 0;
            }
        }
        if (at == null) return;
        e.setLocationAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, world.rand.nextFloat() * 360, 0);
        if (e instanceof EntityLiving) for (EntityEquipmentSlot s : EntityEquipmentSlot.values()) ((EntityLiving) e).setItemStackToSlot(s, ItemStack.EMPTY);
        ((WorldServer) world).spawnParticle(EnumParticleTypes.VILLAGER_HAPPY, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, Math.min(maxSouls, 40), 1.2, 1.2, 1.2, 0d);
        world.spawnEntity(e);
        souls -= maxSouls;
        changed();
    }

    public void steppedOn(Entity e) {
        if (!mob.hasNoTags() || !(e instanceof EntityLiving) || e instanceof EntityWither || e instanceof EntityDragon || !e.isNonBoss()) return;
        NBTTagCompound n = new NBTTagCompound();
        if (!e.writeToNBTOptional(n)) return;
        for (String k : STRIP) n.removeTag(k);
        mob = n;
        maxSouls = (int) (Math.sqrt(((EntityLiving) e).getMaxHealth()) + 0.5f);
        e.setDead();
        reloadCage(null);
        changed();
    }

    public void interacted(EntityPlayer p) {
        if (mob.hasNoTags()) { p.sendMessage(new TextComponentTranslation("message.oritech.spawner.no_mob")); return; }
        reloadCage(p);
        if (hasCage) p.sendMessage(new TextComponentTranslation("tooltip.oritech.spawner.collected_souls", souls, maxSouls));
    }

    void reloadCage(EntityPlayer p) {
        Entity e = create();
        if (e == null) return;
        int w = Math.round(e.width * 2 + 0.5f), h = Math.round(e.height + 0.5f), off = w / 2;
        Block cage = Block.getBlockFromName("oritech:spawner_cage_block");
        hasCage = true;
        for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) for (int z = 0; z < w; z++) {
            BlockPos c = pos.add(-off + x, -y - 1, -off + z);
            if (world.getBlockState(c).getBlock() != cage) {
                hasCage = false;
                ((WorldServer) world).spawnParticle(EnumParticleTypes.REDSTONE, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0d);
            }
        }
        if (!hasCage && p != null) p.sendMessage(new TextComponentTranslation("message.oritech.spawner.no_cage"));
        changed();
    }

    public int comparator() { return mob.hasNoTags() || maxSouls == 0 ? 0 : (int) (souls / (float) maxSouls * 15); }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound t) {
        super.writeToNBT(t);
        t.setInteger("souls", souls); t.setInteger("maxSouls", maxSouls); t.setBoolean("cage", hasCage); t.setTag("mob", mob);
        return t;
    }
    @Override public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t);
        souls = t.getInteger("souls"); maxSouls = t.getInteger("maxSouls"); hasCage = t.getBoolean("cage"); mob = t.getCompoundTag("mob");
        if (world != null && world.isRemote && !mob.hasNoTags() && (rendered == null || !EntityList.getKey(rendered).toString().equals(mob.getString("id")))) rendered = create();
    }
    @Override public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }
    @Override public net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() { return new net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }
    @Override public void onDataPacket(net.minecraft.network.NetworkManager n, net.minecraft.network.play.server.SPacketUpdateTileEntity p) { readFromNBT(p.getNbtCompound()); }
    @Override public net.minecraft.util.math.AxisAlignedBB getRenderBoundingBox() { return new net.minecraft.util.math.AxisAlignedBB(pos).grow(3); }
}
