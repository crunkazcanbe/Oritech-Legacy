package com.pride.oritech.zipline;

import com.pride.oritech.Oritech;
import com.pride.oritech.tile.TileMachine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.init.SoundEvents;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Oritech ClientZiplineHandler + ClientCableFinder: right-click with the wrench near a power pole cable to hang on it.
 * W speeds up, S brakes / reverses, sneak drops, jump jumps off; slopes pull you down the sag (gravity), drag 0.97,
 * auto jump near the end at speed. Camera switches to third person while riding (like Oritech's default).
 */
public final class ZiplineClient {
    public static final float HANG = 1.65f, DRAG = 0.97f, GRAVITY = 0.1f, MAX_SPEED = 1.2f, ACCEL = 0.04f;
    static boolean active;
    static Vec3d start, end;
    static float progress, speed;
    static double length;
    static int prevCamera;

    /** Oritech CableMath.getAt: straight line with a parabolic sag of 5 % of the length (max 4) */
    public static Vec3d at(Vec3d a, Vec3d b, float t) {
        double sag = Math.min(a.distanceTo(b) * 0.05, 4);
        return a.add(b.subtract(a).scale(t)).addVector(0, -sag * 4 * t * (1 - t), 0);
    }

    /** the two cable ends between two linked poles, same as MachineRenderer.renderCables */
    public static Vec3d[][] cables(TileMachine te, BlockPos l) {
        Vec3d c = new Vec3d(te.getPos()).addVector(0.5, 0.85, 0.5);
        Vec3d arm = new Vec3d(te.facing().getOpposite().getDirectionVec());
        TileEntity o = te.getWorld().getTileEntity(l);
        Vec3d oc = new Vec3d(l).addVector(0.5, 0.85, 0.5);
        Vec3d oa = o instanceof TileMachine ? new Vec3d(((TileMachine) o).facing().getOpposite().getDirectionVec()) : arm;
        Vec3d a1 = c.add(arm), a2 = c.subtract(arm), b1 = oc.add(oa), b2 = oc.subtract(oa);
        if (a1.squareDistanceTo(b1) + a2.squareDistanceTo(b2) > a1.squareDistanceTo(b2) + a2.squareDistanceTo(b1)) { Vec3d t = b1; b1 = b2; b2 = t; }
        return new Vec3d[][]{{a1, b1}, {a2, b2}};
    }

    /** called from the wrench (client side, nothing targeted): grab the cable closest to the look ray within ~4 blocks */
    public static boolean tryStart(EntityPlayerSP p) {
        if (active) return true;
        Vec3d eye = p.getPositionEyes(1), look = p.getLookVec();
        double best = 1.5 * 1.5;
        Vec3d bs = null, be = null;
        float bt = 0;
        for (TileEntity t : p.world.loadedTileEntityList) {
            if (!(t instanceof TileMachine) || ((TileMachine) t).pole == null || !((TileMachine) t).assembled) continue;
            if (t.getDistanceSq(p.posX, p.posY, p.posZ) > 1100 * 1100) continue;
            for (BlockPos l : ((TileMachine) t).pole.links) {
                if (l.toLong() < t.getPos().toLong()) continue;
                for (Vec3d[] c : cables((TileMachine) t, l)) {
                    int steps = (int) c[0].distanceTo(c[1]) * 2 + 2;
                    for (int i = 0; i <= steps; i++) {
                        Vec3d q = at(c[0], c[1], i / (float) steps);
                        Vec3d d = q.subtract(eye);
                        double along = d.dotProduct(look);
                        if (along < 0 || along > 4.5) continue;
                        double off = d.subtract(look.scale(along)).lengthSquared();
                        if (off < best) { best = off; bs = c[0]; be = c[1]; bt = i / (float) steps; }
                    }
                }
            }
        }
        if (bs == null) return false;
        start = bs; end = be;
        length = start.distanceTo(end);
        progress = MathHelper.clamp(bt, 0.02f, 0.98f); // the point you looked at (Oritech: the point above you)
        Vec3d dir = end.subtract(start).normalize();
        double hs = Math.sqrt(p.motionX * p.motionX + p.motionZ * p.motionZ);
        speed = (float) Math.max(0.15, hs);
        if (dir.dotProduct(look) < 0) speed = -speed;
        active = true;
        prevCamera = Minecraft.getMinecraft().gameSettings.thirdPersonView;
        if (prevCamera == 0) Minecraft.getMinecraft().gameSettings.thirdPersonView = 1;
        Vec3d r = at(start, end, progress);
        p.setPosition(r.x, r.y - HANG, r.z);
        p.playSound(SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN, 0.6f, 1.4f);
        return true;
    }

    public static boolean riding() { return active; }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !active) return;
        EntityPlayerSP p = Minecraft.getMinecraft().player;
        if (p == null || p.isDead || p.getHeldItemMainhand().getItem() != Oritech.WRENCH) { dismount(p, false); return; }
        Oritech.NET.sendToServer(new ZiplineMessage());
        if (p.movementInput.sneak) { dismount(p, false); return; }
        if (p.movementInput.jump) { dismount(p, true); return; }
        int dirMul = end.subtract(start).normalize().dotProduct(p.getLookVec()) < 0 ? -1 : 1;
        if (p.movementInput.moveForward > 0) speed += ACCEL * dirMul;
        else if (p.movementInput.moveForward < 0) speed -= ACCEL * dirMul;
        Vec3d p1 = at(start, end, progress), p2 = at(start, end, MathHelper.clamp(progress + 0.01f, 0, 1.01f));
        speed -= (float) (p2.subtract(p1).normalize().y * GRAVITY);
        speed *= DRAG;
        speed = MathHelper.clamp(speed, -MAX_SPEED, MAX_SPEED);
        progress += speed / length;
        if (progress >= 1) { progress = 1; dismount(p, true); return; }
        if (progress <= 0) { progress = 0; speed = 0; dismount(p, true); return; }
        Vec3d next = at(start, end, progress).addVector(0, -HANG, 0);
        if (Math.abs(speed) > 0.6) {
            double left = (dirMul < 0 ? progress : 1 - progress) * length;
            if (left < 1.5 + Math.abs(speed) * 3) {
                dismount(p, false);
                p.setPosition(next.x, next.y + 1, next.z);
                p.motionX *= 1.2; p.motionY = (p.motionY > 0 ? p.motionY * 1.2 : 0) + 0.7; p.motionZ *= 1.2;
                p.playSound(SoundEvents.ENTITY_BAT_TAKEOFF, 2f, 2f);
                return;
            }
        }
        if (!p.world.getCollisionBoxes(p, p.getEntityBoundingBox().offset(next.x - p.posX, next.y - p.posY, next.z - p.posZ).shrink(0.1)).isEmpty()) {
            dismount(p, false);
            return;
        }
        p.motionX = next.x - p.posX; p.motionY = next.y - p.posY; p.motionZ = next.z - p.posZ;
        p.setPosition(next.x, next.y, next.z);
        p.fallDistance = 0;
        if (p.world.rand.nextFloat() < 0.3f)
            p.world.spawnParticle(EnumParticleTypes.CRIT, next.x, next.y + HANG + 0.2, next.z, 0, 0.05, 0);
    }

    static void dismount(EntityPlayerSP p, boolean jump) {
        active = false;
        Minecraft.getMinecraft().gameSettings.thirdPersonView = prevCamera;
        if (p == null) return;
        if (jump) {
            p.setPosition(p.posX, p.posY + 1, p.posZ);
            p.motionX *= 1.5; p.motionY = p.motionY * 1.2 + 0.6; p.motionZ *= 1.5;
            p.playSound(SoundEvents.ENTITY_BAT_TAKEOFF, 2f, 2f);
        } else p.playSound(SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, 0.5f, 1.5f);
        p.world.spawnParticle(EnumParticleTypes.CLOUD, p.posX, p.posY + 0.3, p.posZ, p.motionX, p.motionY, p.motionZ);
    }
}
