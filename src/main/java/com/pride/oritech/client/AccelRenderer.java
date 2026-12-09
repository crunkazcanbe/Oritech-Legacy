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
        static final net.minecraft.util.ResourceLocation END_SKY = new net.minecraft.util.ResourceLocation("textures/environment/end_sky.png");
        static final net.minecraft.util.ResourceLocation END_PORTAL = new net.minecraft.util.ResourceLocation("textures/entity/end_portal.png");
        static final java.util.Random RANDOM = new java.util.Random();
        static final java.nio.FloatBuffer MODELVIEW = net.minecraft.client.renderer.GLAllocation.createDirectFloatBuffer(16);
        static final java.nio.FloatBuffer PROJECTION = net.minecraft.client.renderer.GLAllocation.createDirectFloatBuffer(16);
        static final java.nio.FloatBuffer BUF = net.minecraft.client.renderer.GLAllocation.createDirectFloatBuffer(16);

        @Override
        public void render(TileBlackHole t, double x, double y, double z, float pt, int destroy, float alpha) {
            if (t.pullFrom != null && t.pulling != null && t.pullTime > 0) {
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
            renderHole(t, x, y, z, pt);
        }

        /** Oritech BlackHoleRenderer.renderBlackHole: inner core with the end-portal starfield + middle ring spin at 1.2 deg/tick,
         *  the outer disc at 1.1 deg/tick, both wobbling +-5 deg on X. */
        void renderHole(TileBlackHole t, double x, double y, double z, float pt) {
            float time = t.getWorld().getTotalWorldTime() + pt;
            float rotY = (time * 1.2f) % 360, rotX = (float) (Math.sin(time * 0.02) * 5);
            float lx = OpenGlHelper.lastBrightnessX, ly = OpenGlHelper.lastBrightnessY;
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            GlStateManager.rotate(rotY, 0, 1, 0);
            GlStateManager.rotate(rotX, 1, 0, 0);
            starfield(5 / 16f - 0.5f, 11 / 16f - 0.5f, x * x + y * y + z * z);
            GlStateManager.translate(-0.5, -0.5, -0.5);
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            MachineRenderer.drawBlock(MachineRenderer.state("black_hole_middle"), 1);
            GlStateManager.popMatrix();
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            GlStateManager.rotate((time * 1.1f) % 360, 0, 1, 0);
            GlStateManager.rotate(rotX, 1, 0, 0);
            GlStateManager.translate(-0.5, -0.5, -0.5);
            GlStateManager.disableCull();
            MachineRenderer.drawBlock(MachineRenderer.state("black_hole_outer"), 1);
            GlStateManager.enableCull();
            GlStateManager.disableBlend();
            GlStateManager.popMatrix();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lx, ly);
        }

        static java.nio.FloatBuffer buf(float a, float b, float c, float d) {
            BUF.clear(); BUF.put(a).put(b).put(c).put(d); BUF.flip(); return BUF;
        }

        /** vanilla TileEntityEndPortalRenderer's layered texgen starfield (RenderType.endPortal in 1.21) on a cube from lo to hi */
        void starfield(float lo, float hi, double distSq) {
            GlStateManager.disableLighting();
            RANDOM.setSeed(31100L);
            GlStateManager.getFloat(2982, MODELVIEW);
            GlStateManager.getFloat(2983, PROJECTION);
            int passes = distSq > 36864 ? 1 : distSq > 25600 ? 3 : distSq > 16384 ? 5 : distSq > 9216 ? 7 : distSq > 4096 ? 9 : distSq > 1024 ? 11 : distSq > 576 ? 13 : distSq > 256 ? 14 : 15;
            boolean fog = false;
            GlStateManager.disableCull();
            for (int j = 0; j < passes; ++j) {
                GlStateManager.pushMatrix();
                float f1 = 2.0F / (18 - j);
                if (j == 0) {
                    bindTexture(END_SKY);
                    f1 = 0.15F;
                    GlStateManager.enableBlend();
                    GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                }
                if (j >= 1) { bindTexture(END_PORTAL); fog = true; Minecraft.getMinecraft().entityRenderer.setupFogColor(true); }
                if (j == 1) { GlStateManager.enableBlend(); GlStateManager.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE); }
                GlStateManager.texGen(GlStateManager.TexGen.S, 9216);
                GlStateManager.texGen(GlStateManager.TexGen.T, 9216);
                GlStateManager.texGen(GlStateManager.TexGen.R, 9216);
                GlStateManager.texGen(GlStateManager.TexGen.S, 9474, buf(1, 0, 0, 0));
                GlStateManager.texGen(GlStateManager.TexGen.T, 9474, buf(0, 1, 0, 0));
                GlStateManager.texGen(GlStateManager.TexGen.R, 9474, buf(0, 0, 1, 0));
                GlStateManager.enableTexGenCoord(GlStateManager.TexGen.S);
                GlStateManager.enableTexGenCoord(GlStateManager.TexGen.T);
                GlStateManager.enableTexGenCoord(GlStateManager.TexGen.R);
                GlStateManager.popMatrix();
                GlStateManager.matrixMode(5890);
                GlStateManager.pushMatrix();
                GlStateManager.loadIdentity();
                GlStateManager.translate(0.5F, 0.5F, 0.0F);
                GlStateManager.scale(0.5F, 0.5F, 1.0F);
                float f2 = j + 1;
                GlStateManager.translate(17.0F / f2, (2.0F + f2 / 1.5F) * (Minecraft.getSystemTime() % 800000L / 800000.0F), 0.0F);
                GlStateManager.rotate((f2 * f2 * 4321.0F + f2 * 9.0F) * 2.0F, 0.0F, 0.0F, 1.0F);
                GlStateManager.scale(4.5F - f2 / 4.0F, 4.5F - f2 / 4.0F, 1.0F);
                GlStateManager.multMatrix(PROJECTION);
                GlStateManager.multMatrix(MODELVIEW);
                net.minecraft.client.renderer.Tessellator tes = net.minecraft.client.renderer.Tessellator.getInstance();
                net.minecraft.client.renderer.BufferBuilder b = tes.getBuffer();
                b.begin(7, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);
                float r = (RANDOM.nextFloat() * 0.5F + 0.1F) * f1, g = (RANDOM.nextFloat() * 0.5F + 0.4F) * f1, bl = (RANDOM.nextFloat() * 0.5F + 0.5F) * f1;
                cube(b, lo, hi, r, g, bl);
                tes.draw();
                GlStateManager.popMatrix();
                GlStateManager.matrixMode(5888);
                bindTexture(END_SKY);
            }
            GlStateManager.disableBlend();
            GlStateManager.disableTexGenCoord(GlStateManager.TexGen.S);
            GlStateManager.disableTexGenCoord(GlStateManager.TexGen.T);
            GlStateManager.disableTexGenCoord(GlStateManager.TexGen.R);
            GlStateManager.enableCull();
            GlStateManager.enableLighting();
            if (fog) Minecraft.getMinecraft().entityRenderer.setupFogColor(false);
        }

        static void cube(net.minecraft.client.renderer.BufferBuilder b, float l, float h, float r, float g, float bl) {
            float[][] q = {
                {l, l, h, h, l, h, h, h, h, l, h, h}, // south
                {l, l, l, l, h, l, h, h, l, h, l, l}, // north
                {h, l, l, h, h, l, h, h, h, h, l, h}, // east
                {l, l, l, l, l, h, l, h, h, l, h, l}, // west
                {l, l, l, h, l, l, h, l, h, l, l, h}, // down
                {l, h, h, h, h, h, h, h, l, l, h, l}, // up
            };
            for (float[] f : q)
                for (int i = 0; i < 4; i++) b.pos(f[i * 3], f[i * 3 + 1], f[i * 3 + 2]).color(r, g, bl, 1.0F).endVertex();
        }

        @Override public boolean isGlobalRenderer(TileBlackHole t) { return true; }
    }
}
