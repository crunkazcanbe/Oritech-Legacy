package com.pride.oritech.client;

import com.pride.oritech.Oritech;
import com.pride.oritech.armor.Energy;
import com.pride.oritech.armor.ItemJetpack;
import com.pride.oritech.armor.JetpackMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.Vec3d;

/** Oritech BaseJetpackItem.tickJetpack, client side (player motion is client-authoritative in 1.12 too). */
public final class JetpackClient {
    static long lastGround = Long.MAX_VALUE;
    static boolean pressedSpace;

    private JetpackClient() {}

    static void tick(EntityPlayer p, ItemStack s, ItemJetpack j) {
        if (p != Minecraft.getMinecraft().player || p.getItemStackFromSlot(EntityEquipmentSlot.CHEST) != s) return;
        GameSettings o = Minecraft.getMinecraft().gameSettings;
        boolean up = o.keyBindJump.isKeyDown(), fwd = o.keyBindForward.isKeyDown(), back = o.keyBindBack.isKeyDown(),
                left = o.keyBindLeft.isKeyDown(), right = o.keyBindRight.isKeyDown();
        boolean upOnly = up && !(fwd || back || left || right);
        long now = p.world.getTotalWorldTime();
        if (j.elytra) { // Oritech elytra jetpacks: no takeoff wait, thrust (jump held) only while gliding
            if (!p.isElytraFlying() || !up || p.isInWater()) return;
        } else {
        // isJetpackStarted: needs 5 ticks off the ground and a fresh jump press
        if (p.onGround || p.isInWater()) { lastGround = now; pressedSpace = false; return; }
        if (now - lastGround < 5) return;
        if (up) pressedSpace = true;
        if (!pressedSpace || !up || p.capabilities.isFlying) return; // basic + exo jetpacks require upward thrust
        }
        float power = j.speed;
        if (ItemJetpack.fuel(s) >= j.fuelUse) { ItemJetpack.setFuel(s, ItemJetpack.fuel(s) - j.fuelUse); power *= 2.5f; }
        else if (Energy.get(s) >= j.rfUse) Energy.set(s, Energy.get(s) - j.rfUse);
        else return;
        // processUpwardsMotion
        float vertical = (float) (power + 0.6 * (1 - power));
        float pw = 0.13f * vertical * (upOnly ? 1 : 0.7f);
        double speedY = Math.max(p.motionY, 0.8);
        p.motionY += pw / Math.pow(speedY, 1.7);
        Vec3d look = p.getLookVec();
        Vec3d forward = new Vec3d(look.x, 0, look.z).normalize(), rightV = new Vec3d(-forward.z, 0, forward.x);
        if (fwd || back) { double m = (fwd ? 1 : -0.4) * 0.06 * power; p.motionX += forward.x * m; p.motionZ += forward.z * m; }
        if (left || right) { double m = (right ? 1 : -1) * 0.04 * power; p.motionX += rightV.x * m; p.motionZ += rightV.z * m; }
        // smoke from the two nozzles
        Vec3d c = p.getPositionEyes(1).addVector(0, -1.1, 0).subtract(forward.scale(0.2));
        for (int side = -1; side <= 1; side += 2) {
            Vec3d n = c.add(rightV.scale(0.4 * side));
            p.world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, n.x + (p.world.rand.nextDouble() - 0.5) * 0.2, n.y, n.z + (p.world.rand.nextDouble() - 0.5) * 0.2, 0, -0.3, 0);
        }
        Oritech.NET.sendToServer(new JetpackMessage(Energy.get(s), ItemJetpack.fuel(s)));
    }
}
