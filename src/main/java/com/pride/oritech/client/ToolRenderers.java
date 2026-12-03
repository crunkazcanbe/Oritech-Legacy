package com.pride.oritech.client;

import com.pride.oritech.Oritech;
import com.pride.oritech.tools.ItemPortableLaser;
import com.pride.oritech.tools.ItemPromethium;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import software.bernie.geckolib3.model.AnimatedGeoModel;
import software.bernie.geckolib3.renderers.geo.GeoItemRenderer;

/** GeckoLib item renderers (portable laser, promethium tools), the laser's use ticks and its beam (Oritech PortableLaserRenderer). */
public class ToolRenderers {
    static <T extends Item & software.bernie.geckolib3.core.IAnimatable> GeoItemRenderer<T> geo(String name) {
        return new GeoItemRenderer<T>(new AnimatedGeoModel<T>() {
            @Override public ResourceLocation getModelLocation(T o) { return new ResourceLocation("oritech", "geo/item/models/" + name + ".geo.json"); }
            @Override public ResourceLocation getTextureLocation(T o) { return new ResourceLocation("oritech", "textures/item/models/" + name + ".png"); }
            @Override public ResourceLocation getAnimationFileLocation(T o) { return new ResourceLocation("oritech", "animations/item/models/" + name + ".animation.json"); }
        }) {};
    }

    public static void register() {
        for (String n : new String[]{"portable_laser", "promethium_pickaxe", "promethium_axe"}) {
            Item i = Item.getByNameOrId(Oritech.MODID + ":" + n);
            if (i != null) i.setTileEntityItemStackRenderer(geo(n));
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer p = mc.player;
        boolean firing = p != null && mc.currentScreen == null && p.getHeldItemMainhand().getItem() instanceof ItemPortableLaser
                && ItemPortableLaser.mining(p.getHeldItemMainhand()) && mc.gameSettings.keyBindAttack.isKeyDown()
                && (p.capabilities.isCreativeMode || com.pride.oritech.tools.ItemEnergy.get(p.getHeldItemMainhand()) >= ItemPortableLaser.PER_TICK);
        ItemPortableLaser.clientFiring = firing;
        if (firing) Oritech.NET.sendToServer(new com.pride.oritech.tools.LaserUseMessage());
    }

    @SubscribeEvent
    public void beam(RenderWorldLastEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer p = mc.player;
        if (p == null || !(p.getHeldItemMainhand().getItem() instanceof ItemPortableLaser)) return;
        boolean single = mc.world.getTotalWorldTime() - ItemPortableLaser.lastSingleShot <= 10;
        if (!ItemPortableLaser.clientFiring && !single) return;
        float pt = e.getPartialTicks();
        Vec3d eye = p.getPositionEyes(pt), look = p.getLook(pt);
        RayTraceResult hit = ItemPortableLaser.ray(p);
        Vec3d end = hit != null ? hit.hitVec : eye.add(look.scale(128));
        float yaw = (p.rotationYaw + 90) * (float) Math.PI / 180;
        Vec3d right = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3d start = eye.add(look.scale(0.6)).addVector(0, -0.25, 0).add(right.scale(0.3)); // the barrel, right hand
        Vec3d cam = new Vec3d(p.lastTickPosX + (p.posX - p.lastTickPosX) * pt, p.lastTickPosY + (p.posY - p.lastTickPosY) * pt, p.lastTickPosZ + (p.posZ - p.lastTickPosZ) * pt);
        float thick = (float) (0.03f + Math.sin((mc.world.getTotalWorldTime() + pt) * 1.1f) * 0.01f);
        GlStateManager.pushMatrix();
        GlStateManager.translate(-cam.x, -cam.y, -cam.z);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.depthMask(false);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        MachineRenderer.beam(start, end, thick * 0.3f, 200, 220, 255, 100);
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        MachineRenderer.beam(start, end, thick, 0x8A, 0xF2, 0xDF, 0x99);
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }
}
