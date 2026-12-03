package com.pride.oritech.client;

import com.pride.oritech.tile.TileAccelerator;
import com.pride.oritech.tile.TileBlackHole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/** Oritech AcceleratorControllerRenderer (particle trail as a glowing beam, 60 ticks) + BlackHoleRenderer (the block being pulled in). */
public class AccelRenderer {
    public static class Controller extends TileEntitySpecialRenderer<TileAccelerator> {
        @Override
        public void render(TileAccelerator t, double x, double y, double z, float pt, int destroy, float alpha) {
            List<Vec3d> line = t.trail;
            if (line == null || line.size() < 2) return;
            if (t.getWorld().getTotalWorldTime() - t.trailTime >= 60) { t.trail = null; return; }
            Vec3d base = new Vec3d(t.getPos());
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.depthMask(false);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            for (int i = 0; i < line.size() - 1; i++) {
                Vec3d a = line.get(i).subtract(base), b = line.get(i + 1).subtract(base);
                if (a.squareDistanceTo(b) < 1e-6) continue;
                GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                MachineRenderer.beam(a, b, 0.07f * 0.3f, 200, 220, 255, 100);
                GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                MachineRenderer.beam(a, b, 0.07f, 0x8A, 0xF2, 0xDF, 0x99);
            }
            GlStateManager.depthMask(true);
            GlStateManager.disableBlend();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
            GlStateManager.popMatrix();
        }
        @Override public boolean isGlobalRenderer(TileAccelerator t) { return true; }
    }

    public static class BlackHole extends TileEntitySpecialRenderer<TileBlackHole> {
        @Override
        public void render(TileBlackHole t, double x, double y, double z, float pt, int destroy, float alpha) {
            if (t.pullFrom == null || t.pulling == null || t.pullTime <= 0) return;
            float f = Math.min(1, (t.getWorld().getTotalWorldTime() + pt - t.pullStart) / (float) t.pullTime);
            BlockPos d = t.pullFrom.subtract(t.getPos());
            float k = 1 - f * f; // accelerates into the hole
            float s = Math.max(0.05f, 1 - f);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5 + d.getX() * k, y + 0.5 + d.getY() * k, z + 0.5 + d.getZ() * k);
            GlStateManager.rotate(f * 720, 0.3f, 1, 0.2f);
            GlStateManager.scale(s, s, s);
            GlStateManager.translate(-0.5, -0.5, -0.5);
            GlStateManager.rotate(-90, 0, 1, 0); // undo renderModelBrightness' own 90 degree turn
            bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            Minecraft.getMinecraft().getBlockRendererDispatcher().renderBlockBrightness(t.pulling, 1);
            GlStateManager.popMatrix();
        }
        @Override public boolean isGlobalRenderer(TileBlackHole t) { return true; }
    }
}
