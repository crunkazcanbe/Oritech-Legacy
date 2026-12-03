package com.pride.oritech.client;

import com.pride.oritech.tile.TileTank;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fluids.FluidStack;
import org.lwjgl.opengl.GL11;

/** Fluid level inside the small tank's glass (model glass = 1..15 x 2..14 y). */
public class TankRenderer extends TileEntitySpecialRenderer<TileTank> {
    @Override
    public void render(TileTank t, double x, double y, double z, float pt, int destroy, float alpha) {
        FluidStack f = t.tank.getFluid();
        if (f == null || f.amount <= 0) return;
        TextureAtlasSprite s = Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(f.getFluid().getStill(f).toString());
        int c = f.getFluid().getColor(f);
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f, a = Math.max(0.6f, (c >>> 24) / 255f);
        double x0 = 1.05 / 16, x1 = 14.95 / 16, y0 = 2.05 / 16, y1 = y0 + (11.9 / 16) * Math.min(1, f.amount / (double) TileTank.CAPACITY);
        if (f.getFluid().isGaseous(f)) { y1 = 13.95 / 16; a *= 0.4f + 0.6f * f.amount / TileTank.CAPACITY; }
        bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        BufferBuilder bb = Tessellator.getInstance().getBuffer();
        bb.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        float u0 = s.getMinU(), u1 = s.getInterpolatedU(14), v0 = s.getMinV(), vTop = s.getInterpolatedV(14), vSide = s.getInterpolatedV(Math.max(0.5, (y1 - y0) * 16));
        // top
        q(bb, x0, y1, x0, x0, y1, x1, x1, y1, x1, x1, y1, x0, u0, v0, u1, vTop, r, g, b, a);
        // sides
        q(bb, x0, y0, x0, x0, y1, x0, x1, y1, x0, x1, y0, x0, u0, v0, u1, vSide, r, g, b, a);
        q(bb, x1, y0, x1, x1, y1, x1, x0, y1, x1, x0, y0, x1, u0, v0, u1, vSide, r, g, b, a);
        q(bb, x0, y0, x1, x0, y1, x1, x0, y1, x0, x0, y0, x0, u0, v0, u1, vSide, r, g, b, a);
        q(bb, x1, y0, x0, x1, y1, x0, x1, y1, x1, x1, y0, x1, u0, v0, u1, vSide, r, g, b, a);
        Tessellator.getInstance().draw();
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }


    /** fluid box from (x0,y0,z0) with size (sx,sy,sz), no bottom face; texture atlas must be bound */
    public static void cube(FluidStack f, float x0, float y0, float z0, float sx, float sy, float sz) {
        if (sy <= 0) return;
        TextureAtlasSprite s = Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(f.getFluid().getStill(f).toString());
        int c = f.getFluid().getColor(f);
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f, a = 1f;
        double x1 = x0 + sx, y1 = y0 + sy, z1 = z0 + sz;
        BufferBuilder bb = Tessellator.getInstance().getBuffer();
        bb.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        float u0 = s.getMinU(), u1 = s.getMaxU(), v0 = s.getMinV(), v1 = s.getMaxV();
        q(bb, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, u0, v0, u1, v1, r, g, b, a);
        q(bb, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, u0, v0, u1, v1, r, g, b, a);
        q(bb, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, u0, v0, u1, v1, r, g, b, a);
        q(bb, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, u0, v0, u1, v1, r, g, b, a);
        q(bb, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, u0, v0, u1, v1, r, g, b, a);
        GlStateManager.disableCull();
        Tessellator.getInstance().draw();
        GlStateManager.enableCull();
    }

    private static void q(BufferBuilder bb, double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz,
                          double dx, double dy, double dz, float u0, float v0, float u1, float v1, float r, float g, float b, float a) {
        bb.pos(ax, ay, az).tex(u0, v1).color(r, g, b, a).endVertex();
        bb.pos(bx, by, bz).tex(u0, v0).color(r, g, b, a).endVertex();
        bb.pos(cx, cy, cz).tex(u1, v0).color(r, g, b, a).endVertex();
        bb.pos(dx, dy, dz).tex(u1, v1).color(r, g, b, a).endVertex();
    }
}
