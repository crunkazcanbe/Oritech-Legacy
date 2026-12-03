package com.pride.oritech.client;

import com.pride.oritech.tile.TileSpawner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;

/** Oritech SpawnerControllerRenderer: the stored mob stands in its cage under the controller, glowing more as souls fill it. */
public class SpawnerRenderer extends TileEntitySpecialRenderer<TileSpawner> {
    @Override
    public void render(TileSpawner t, double x, double y, double z, float pt, int destroy, float alpha) {
        if (t.rendered == null || !t.hasCage) return;
        float p = t.maxSouls <= 0 ? 0 : Math.min(1, t.souls / (float) t.maxSouls);
        t.lastProgress += (p - t.lastProgress) * 0.03f;
        t.rendered.setWorld(t.getWorld());
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5, y - Math.round(t.rendered.height + 0.4f), z + 0.5);
        GlStateManager.rotate(45, 0, 1, 0);
        GlStateManager.scale(0.9, 0.9, 0.9);
        GlStateManager.enableBlend();
        GlStateManager.color(1 - t.lastProgress * 0.7f, 1, 1, 0.5f + 0.5f * t.lastProgress);
        Minecraft.getMinecraft().getRenderManager().renderEntity(t.rendered, 0, 0, 0, 0, pt, false);
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }
}
