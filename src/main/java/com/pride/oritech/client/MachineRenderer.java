package com.pride.oritech.client;

import com.pride.oritech.MachineDef;
import com.pride.oritech.tile.TileMachine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import software.bernie.geckolib3.core.processor.IBone;
import software.bernie.geckolib3.core.snapshot.BoneSnapshot;
import software.bernie.geckolib3.geo.render.built.GeoModel;
import software.bernie.geckolib3.model.AnimatedGeoModel;
import software.bernie.geckolib3.renderers.geo.GeoBlockRenderer;

import java.util.HashMap;
import java.util.Map;

/** GeckoLib renderer for every Oritech machine, using Oritech's own geo/animation/texture files. */
public class MachineRenderer extends GeoBlockRenderer<TileMachine> {
    /** pole cables, laser beams and frame gantries reach outside their own chunk: draw them even when that chunk is off screen */
    @Override public boolean isGlobalRenderer(TileMachine te) { return te.pole != null || te.laser != null || te.frame != null; }

    public static final MachineRenderer INSTANCE = new MachineRenderer();

    public static class Model extends AnimatedGeoModel<TileMachine> {
        static ResourceLocation rl(String p) { return new ResourceLocation("oritech", p); }
        @Override public ResourceLocation getModelLocation(TileMachine t) { return rl("geo/block/models/" + t.def.name + ".geo.json"); }
        @Override public ResourceLocation getTextureLocation(TileMachine t) {
            // Oritech MachineModel: painted machines use textures/block/models/colored/<name>_<colour>.png
            if (t.colorable() && t.color > 0 && t.color < TileMachine.COLORS.length)
                return rl("textures/block/models/colored/" + t.def.name + "_" + TileMachine.COLORS[t.color] + ".png");
            return rl("textures/block/models/" + t.def.name + ".png");
        }

        /** Oritech SolarPanelModel: the panel (bone pivotZ) tilts up to 45 degrees after the sun */
        @Override
        public void setLivingAnimations(TileMachine t, Integer id, software.bernie.geckolib3.core.event.predicate.AnimationEvent e) {
            super.setLivingAnimations(t, id, e);
            if (t.def == MachineDef.LASER_ARM && t.getWorld() != null) { aimLaser(t, id); return; }
            if (t.def != MachineDef.BIG_SOLAR || t.getWorld() == null || !t.assembled) return;
            IBone pivot = getAnimationProcessor().getBone("pivotZ");
            if (pivot == null) return;
            long time = t.solarTime();
            float angle = time > 13000 || !t.sunUp() ? 0 : (time - 6000) / 6000f * 45 * (float) Math.PI / 180;
            pivot.setRotationZ(angle);
        }
        @Override public ResourceLocation getAnimationFileLocation(TileMachine t) { return rl("animations/block/models/" + t.def.name + ".animation.json"); }

        private final java.util.Set<GeoModel> cleaned = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

        /** GeckoLib 4 geo files may leave cube faces out of per-face UVs; GeckoLib 3 then holds null quads and crashes. */
        @Override
        public GeoModel getModel(ResourceLocation loc) {
            GeoModel m = super.getModel(loc);
            if (cleaned.add(m)) for (software.bernie.geckolib3.geo.render.built.GeoBone b : m.topLevelBones) clean(b);
            return m;
        }

        static void clean(software.bernie.geckolib3.geo.render.built.GeoBone b) {
            for (software.bernie.geckolib3.geo.render.built.GeoCube c : b.childCubes) {
                int n = 0;
                for (Object q : c.quads) if (q != null) n++;
                if (n == c.quads.length) continue;
                software.bernie.geckolib3.geo.render.built.GeoQuad[] qs = new software.bernie.geckolib3.geo.render.built.GeoQuad[n];
                n = 0;
                for (software.bernie.geckolib3.geo.render.built.GeoQuad q : c.quads) if (q != null) qs[n++] = q;
                c.quads = qs;
            }
            for (software.bernie.geckolib3.geo.render.built.GeoBone ch : b.childBones) clean(ch);
        }
    }

    public MachineRenderer() { super(new Model()); }

    /** per laser: last yaw/pitch, lerped like Oritech LaserArmModel */
    static final Map<Integer, float[]> AIM = new HashMap<>();
    static net.minecraft.util.math.Vec3d idleTarget = net.minecraft.util.math.Vec3d.ZERO;

    /** Oritech LaserArmModel.setCustomAnimations for a floor laser (facing UP): bone pivotY turns, pivotX tilts */
    static void aimLaser(TileMachine t, Integer id) {
        AnimatedGeoModel<TileMachine> model = INSTANCE.getGeoModelProvider();
        IBone by = model.getAnimationProcessor().getBone("pivotY"), bx = model.getAnimationProcessor().getBone("pivotX");
        if (by == null || bx == null || !t.assembled) return;
        net.minecraft.util.math.Vec3d head = t.laser.head(), target;
        if (net.minecraft.util.math.BlockPos.ORIGIN.equals(t.laser.target)) {
            long gt = t.getWorld().getTotalWorldTime();
            if (t.getWorld().rand.nextFloat() > 0.9f) idleTarget = Minecraft.getMinecraft().player.getPositionEyes(1);
            if (idleTarget == net.minecraft.util.math.Vec3d.ZERO) return;
            target = idleTarget.addVector(Math.pow(Math.sin(gt / 40f + 1.3f), 3), Math.pow(Math.sin(gt / 40f), 3), 0);
        } else target = beamEnd(t);
        // Geometry.worldToOffsetPosition(FACING = mount)
        double rx = target.x - head.x, ry = target.y - head.y, rz = target.z - head.z, ox, oy, oz;
        switch (t.mount) {
            case NORTH: ox = -rx; oy = ry; oz = -rz; break;
            case SOUTH: ox = rx; oy = ry; oz = rz; break;
            case WEST: ox = rz; oy = ry; oz = -rx; break;
            case EAST: ox = -rz; oy = ry; oz = rx; break;
            case DOWN: ox = rx; oy = rz; oz = -ry; break;
            default: ox = rx; oy = -rz; oz = ry;
        }
        // JOML Vector2f.angle(forward): atan2(det, dot); forward (0, -1), north (0, 1), west (1, 0), east (-1, 0)
        double fx = 0, fy = -1;
        if (t.mount == net.minecraft.util.EnumFacing.NORTH) fy = 1;
        if (t.mount == net.minecraft.util.EnumFacing.WEST) { fx = 1; fy = 0; }
        if (t.mount == net.minecraft.util.EnumFacing.EAST) { fx = -1; fy = 0; }
        float angleY = (float) -Math.atan2(ox * fy - oy * fx, ox * fx + oy * fy);
        double lengthY = Math.sqrt(ox * ox + oy * oy);
        double angleX = Math.atan2(lengthY * 1 - oz * 0, lengthY * 0 + oz * 1) - Math.toRadians(47.5);
        float[] a = AIM.computeIfAbsent(id, k -> new float[2]);
        a[0] = lerp(a[0], angleY, 0.06f);
        a[1] = lerp(a[1], (float) angleX, 0.06f);
        by.setRotationY(a[0]);
        bx.setRotationX(a[1]);
    }

    static float lerp(float a, float b, float f) { return Math.abs(b - a) > Math.toRadians(350) ? b : a + f * (b - a); }

    /** where the beam ends: block centre; atomic forge = a corner pillar, deep drill = the drill body (Oritech LaserArmRenderer) */
    static net.minecraft.util.math.Vec3d beamEnd(TileMachine t) {
        net.minecraft.util.math.BlockPos p = t.laser.target;
        net.minecraft.util.math.Vec3d c = new net.minecraft.util.math.Vec3d(p).addVector(0.5, 0.5, 0.5), head = t.laser.head();
        net.minecraft.tileentity.TileEntity te = t.getWorld().getTileEntity(p);
        if (te instanceof TileMachine && ((TileMachine) te).def == MachineDef.ATOMIC_FORGE)
            return c.addVector(head.x < c.x ? -0.5 : 0.5, 0.2, head.z < c.z ? -0.5 : 0.5);
        if (te instanceof TileMachine && ((TileMachine) te).def == MachineDef.DEEP_DRILL) {
            net.minecraft.util.math.BlockPos o = TileMachine.rotate(new int[]{1, 1, 0}, ((TileMachine) te).facing());
            java.util.Random r = new java.util.Random(t.getPos().toLong());
            return c.addVector(o.getX() + (r.nextFloat() * 2 - 1) * 0.5, o.getY() + 0.4 + (r.nextFloat() * 2 - 1) * 0.5, o.getZ() + (r.nextFloat() * 2 - 1) * 0.5);
        }
        return c;
    }

    private TileMachine rendering;

    @Override
    protected void rotateBlock(net.minecraft.util.EnumFacing facing) {
        if (rendering != null && rendering.def == MachineDef.LASER_ARM) { mountTransform(rendering.mount); return; }
        super.rotateBlock(facing);
    }

    /** Oritech LaserArmRenderer.rotateBlock: the model stands on the face it was placed on */
    static final double[][] MOUNT_SHIFT = {{0, 1, 0}, {0, 0, 0}, {0, 0.5, 0.5}, {0, 0.5, -0.5}, {0.5, 0.5, 0}, {-0.5, 0.5, 0}}; // D U N S W E

    static void mountTransform(net.minecraft.util.EnumFacing m) {
        double[] t = MOUNT_SHIFT[m.getIndex()];
        GlStateManager.translate(t[0], t[1], t[2]);
        switch (m) {
            case DOWN: GlStateManager.rotate(180, 1, 0, 0); break;
            case WEST: GlStateManager.rotate(90, 0, 0, 1); break;
            case EAST: GlStateManager.rotate(270, 0, 0, 1); break;
            case SOUTH: GlStateManager.rotate(90, 1, 0, 0); break;
            case NORTH: GlStateManager.rotate(-90, 1, 0, 0); break;
            default:
        }
    }

    /** a point in laser model space -> offset from the block's bottom centre */
    static net.minecraft.util.math.Vec3d mountPoint(net.minecraft.util.EnumFacing m, double x, double y, double z) {
        double[] r = TileMachine.mountRot(m, x, y, z), t = MOUNT_SHIFT[m.getIndex()];
        return new net.minecraft.util.math.Vec3d(r[0] + t[0], r[1] + t[1], r[2] + t[2]);
    }

    /** Oritech LaserArmRenderer: glowing core + outer beam from the head to the target */
    void renderBeam(TileMachine t, double x, double y, double z, float pt) {
        if (!t.working || net.minecraft.util.math.BlockPos.ORIGIN.equals(t.laser.target)) return;
        net.minecraft.util.math.Vec3d end = beamEnd(t).subtract(new net.minecraft.util.math.Vec3d(t.getPos()).addVector(0.5, 0, 0.5));
        net.minecraft.util.math.Vec3d start = mountPoint(t.mount, 0, 1.65, 0);
        float thick = (float) (0.03f + Math.sin((t.getWorld().getTotalWorldTime() + pt) * 0.3) * 0.015f);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5, y, z + 0.5);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        GlStateManager.depthMask(false);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        beam(start, end, thick * 0.2f, 200, 220, 255, 100); // glowing core (additive)
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        beam(start, end, thick, 0x8A, 0xF2, 0xDF, 0x99);     // teal outer glow (Oritech GLOW_COLOR_START)
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
        if (t.getWorld().rand.nextFloat() > 0.7f && !t.laser.targetIsEnergy()) {
            net.minecraft.util.math.Vec3d p = beamEnd(t);
            t.getWorld().spawnParticle(net.minecraft.util.EnumParticleTypes.FLAME, p.x + (t.getWorld().rand.nextDouble() - 0.5) * 0.8,
                    p.y + (t.getWorld().rand.nextDouble() - 0.5) * 0.6, p.z + (t.getWorld().rand.nextDouble() - 0.5) * 0.8, 0, 0, 0);
        }
    }

    /** square tube from a to b */
    static void beam(net.minecraft.util.math.Vec3d a, net.minecraft.util.math.Vec3d b, float r, int cr, int cg, int cb, int ca) {
        net.minecraft.util.math.Vec3d d = b.subtract(a).normalize();
        net.minecraft.util.math.Vec3d up = Math.abs(d.y) > 0.9 ? new net.minecraft.util.math.Vec3d(1, 0, 0) : new net.minecraft.util.math.Vec3d(0, 1, 0);
        net.minecraft.util.math.Vec3d u = d.crossProduct(up).normalize().scale(r), v = d.crossProduct(u).normalize().scale(r);
        net.minecraft.util.math.Vec3d[] c = {u.add(v), u.subtract(v), u.scale(-1).subtract(v), u.scale(-1).add(v)};
        net.minecraft.client.renderer.BufferBuilder bb = net.minecraft.client.renderer.Tessellator.getInstance().getBuffer();
        bb.begin(org.lwjgl.opengl.GL11.GL_QUADS, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < 4; i++) {
            net.minecraft.util.math.Vec3d p = c[i], q = c[(i + 1) % 4];
            bb.pos(a.x + p.x, a.y + p.y, a.z + p.z).color(cr, cg, cb, ca).endVertex();
            bb.pos(b.x + p.x, b.y + p.y, b.z + p.z).color(cr, cg, cb, ca).endVertex();
            bb.pos(b.x + q.x, b.y + q.y, b.z + q.z).color(cr, cg, cb, ca).endVertex();
            bb.pos(a.x + q.x, a.y + q.y, a.z + q.z).color(cr, cg, cb, ca).endVertex();
        }
        GlStateManager.disableCull();
        net.minecraft.client.renderer.Tessellator.getInstance().draw();
        GlStateManager.enableCull();
    }

    @Override
    public void render(TileMachine te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        if (te.def == null) return;
        rendering = te;
        if (te.def.geo) super.render(te, x, y, z, pt, destroyStage, alpha);
        rendering = null;
        if (te.def == MachineDef.LASER_ARM && te.laser != null) renderBeam(te, x, y, z, pt);
        if (te.def == MachineDef.CHARGER) renderChargerItem(te, x, y, z);
        if (te.frame != null) renderFrame(te, x, y, z, pt);
        if (te.pole != null && te.assembled) renderCables(te, x, y, z);
        if (te.def == MachineDef.REFINERY) renderRefineryFluids(te, x, y, z);
    }

    static net.minecraft.block.state.IBlockState state(String n) {
        net.minecraft.block.Block b = net.minecraft.block.Block.getBlockFromName("oritech:" + n);
        return b == null ? null : b.getDefaultState();
    }

    static void drawBlock(net.minecraft.block.state.IBlockState s, float bright) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.pushMatrix();
        GlStateManager.rotate(-90, 0, 1, 0); // undo the 90 degree turn inside BlockModelRenderer.renderModelBrightness
        Minecraft.getMinecraft().getBlockRendererDispatcher().renderBlockBrightness(s, bright);
        GlStateManager.popMatrix();
    }

    /** Oritech MachineGantryRenderer: tool head on a gantry arm across the frame, slides between positions, quarry beam */
    void renderFrame(TileMachine te, double x, double y, double z, float pt) {
        com.pride.oritech.tile.FrameLogic f = te.frame;
        if (!f.hasFrame || f.areaMin == null || f.current == null || f.last == null) return;
        net.minecraft.util.math.Vec3d cur = new net.minecraft.util.math.Vec3d(f.current), pos = cur;
        if (f.moving) {
            float prog = Math.min(1, (te.getWorld().getTotalWorldTime() + pt - f.clientStamp) / Math.max(1, f.moveTime()));
            net.minecraft.util.math.Vec3d l = new net.minecraft.util.math.Vec3d(f.last);
            pos = l.add(cur.subtract(l).scale(Math.max(0, prog)));
        }
        if (f.lastRendered == null) f.lastRendered = pos;
        net.minecraft.util.math.Vec3d r = f.lastRendered;
        pos = new net.minecraft.util.math.Vec3d(r.x + (pos.x - r.x) * 0.1, r.y + (pos.y - r.y) * 0.1, r.z + (pos.z - r.z) * 0.1);
        f.lastRendered = pos;
        double shake = f.moving ? 0 : te.getWorld().rand.nextFloat() * 0.012 - 0.004;
        net.minecraft.util.math.Vec3d off = pos.subtract(new net.minecraft.util.math.Vec3d(te.getPos())).addVector(0, shake, 0);
        String head = te.def == MachineDef.DESTROYER ? "block_destroyer_head" : te.def == MachineDef.PLACER ? "block_placer_head" : "block_fertilizer_head";
        float bright = te.getWorld().getLightBrightness(f.current);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + off.x, y + off.y, z + off.z);
        drawBlock(state(head), bright);
        GlStateManager.popMatrix();
        float depth = 3 / 16f;
        double len = f.areaMax.getX() - f.areaMin.getX() + 2 - depth * 2;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + f.areaMin.getX() - 0.5 + depth - te.getPos().getX(), y + off.y, z + off.z);
        GlStateManager.scale(len, 1, 1);
        drawBlock(state("frame_gantry_arm"), bright);
        GlStateManager.popMatrix();
        if (te.def == MachineDef.PLACER) {
            ItemStack st = te.inv.get(0);
            if (!st.isEmpty()) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(x + off.x + 0.5, y + off.y + 0.3, z + off.z + 0.5);
                GlStateManager.rotate(30, 0, 1, 0);
                GlStateManager.scale(0.4, 0.4, 0.4);
                RenderHelper.enableStandardItemLighting();
                Minecraft.getMinecraft().getRenderItem().renderItem(st, net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.FIXED);
                RenderHelper.disableStandardItemLighting();
                GlStateManager.popMatrix();
            }
        }
        if (te.def == MachineDef.DESTROYER && f.range > 1 && !net.minecraft.util.math.BlockPos.ORIGIN.equals(f.quarryTarget)) {
            double h = f.current.getY() - f.quarryTarget.getY() - 1.3;
            net.minecraft.util.math.Vec3d a = off.addVector(0.5, 0, 0.5), b = a.addVector(0, -h - 1, 0);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.depthMask(false);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            beam(a, b, 0.035f, 200, 220, 255, 100);
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            beam(a, b, (float) (0.07 + Math.sin((te.getWorld().getTotalWorldTime() + pt) * 0.54) * 0.02), 0x8A, 0xF2, 0xDF, 0x99);
            GlStateManager.depthMask(true);
            GlStateManager.disableBlend();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
            double ring = h * 0.5 * Math.sin((te.getWorld().getTotalWorldTime() + pt) / 4f) + h * 0.5;
            GlStateManager.translate(off.x, off.y - ring, off.z);
            drawBlock(state("quarry_beam_ring"), 1);
            GlStateManager.popMatrix();
        }
    }

    /** Oritech PowerPoleCableRenderer: two hanging cables (sag 5% of the length, max 4) from the arm ends to the linked pole's arms */
    void renderCables(TileMachine te, double x, double y, double z) {
        net.minecraft.util.math.BlockPos own = te.getPos();
        net.minecraft.util.math.Vec3d c = new net.minecraft.util.math.Vec3d(own).addVector(0.5, 0.85, 0.5);
        net.minecraft.util.math.Vec3d arm = new net.minecraft.util.math.Vec3d(te.facing().getOpposite().getDirectionVec());
        GlStateManager.pushMatrix();
        GlStateManager.translate(x - own.getX(), y - own.getY(), z - own.getZ());
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        for (net.minecraft.util.math.BlockPos l : te.pole.links) {
            if (l.toLong() < own.toLong()) continue; // drawn once, by one of the two poles
            net.minecraft.tileentity.TileEntity o = te.getWorld().getTileEntity(l);
            net.minecraft.util.math.Vec3d oc = new net.minecraft.util.math.Vec3d(l).addVector(0.5, 0.85, 0.5);
            net.minecraft.util.math.Vec3d oa = o instanceof TileMachine ? new net.minecraft.util.math.Vec3d(((TileMachine) o).facing().getOpposite().getDirectionVec()) : arm;
            net.minecraft.util.math.Vec3d a1 = c.add(arm), a2 = c.subtract(arm), b1 = oc.add(oa), b2 = oc.subtract(oa);
            if (a1.squareDistanceTo(b1) + a2.squareDistanceTo(b2) > a1.squareDistanceTo(b2) + a2.squareDistanceTo(b1)) { net.minecraft.util.math.Vec3d t = b1; b1 = b2; b2 = t; }
            cable(a1, b1);
            cable(a2, b2);
        }
        GlStateManager.enableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }

    static void cable(net.minecraft.util.math.Vec3d a, net.minecraft.util.math.Vec3d b) {
        double sag = Math.min(a.distanceTo(b) * 0.05, 4);
        net.minecraft.util.math.Vec3d prev = a;
        for (int i = 1; i <= 24; i++) {
            double t = i / 24.0;
            net.minecraft.util.math.Vec3d n = a.add(b.subtract(a).scale(t)).addVector(0, -sag * 4 * t * (1 - t), 0);
            beam(prev, n, 0.05f, 40, 40, 46, 255);
            prev = n;
        }
    }

    /** Oritech ChargerBlockRenderer: the item being charged sits in the middle */
    void renderChargerItem(TileMachine te, double x, double y, double z) {
        ItemStack s = te.inv.get(0);
        if (s.isEmpty()) return;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5, y + 8 / 16.0, z + 0.5);
        GlStateManager.rotate((te.getWorld().getTotalWorldTime() % 360) * 2, 0, 1, 0);
        GlStateManager.scale(0.5, 0.5, 0.5);
        RenderHelper.enableStandardItemLighting();
        Minecraft.getMinecraft().getRenderItem().renderItem(s, net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.FIXED);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
    }

    /** Oritech RefineryRenderer: fluid levels behind the refinery's (and its modules') glass, in model space */
    static final float[][] REFINERY_TANKS = {
            {-24 / 16f, 3 / 16f, 11 / 16f, 12 / 16f, 25 / 16f, 28 / 16f},   // input
            {-22 / 16f, 9 / 16f, -5 / 16f, 7 / 16f, 15 / 16f, 10 / 16f},    // own output
            {-21 / 16f, 2, -5 / 16f, 26 / 16f, 14 / 16f, 26 / 16f},         // module 1
            {-21 / 16f, 3, -5 / 16f, 26 / 16f, 14 / 16f, 26 / 16f}};        // module 2
    final Map<Long, float[]> shown = new HashMap<>();

    void renderRefineryFluids(TileMachine te, double x, double y, double z) {
        float[] last = shown.computeIfAbsent(te.getPos().toLong(), k -> new float[4]);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.translate(0, 0.01f, 0);
        GlStateManager.translate(0.5, 0, 0.5);
        rotateBlock(te.facing());
        bindTexture(net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableLighting();
        int n = Math.min(te.tanks.length, 2 + te.modules);
        for (int i = 0; i < n; i++) {
            net.minecraftforge.fluids.FluidStack f = te.tanks[i].getFluid();
            float fill = f == null ? 0 : f.amount / (float) te.tanks[i].getCapacity();
            last[i] += (fill - last[i]) * 0.05f; // Oritech lerps the shown level
            if (f == null || last[i] < 0.005f) continue;
            float[] b = REFINERY_TANKS[i];
            TankRenderer.cube(f, b[0] + 0.01f, b[1] + 0.01f, b[2] + 0.01f, b[3] - 0.02f, b[4] * last[i] - 0.03f, b[5] - 0.02f);
        }
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    /** Machine items: the same geo model in its modelled (rest) pose. */
    static final Map<String, Float> ITEM_SCALE = new HashMap<>();
    static {
        for (String n : new String[]{"refinery_block", "refinery_module_block", "fuel_generator_block", "atomic_forge_block"}) ITEM_SCALE.put(n, 0.3f);
        ITEM_SCALE.put("laser_arm_block", 0.5f);
        ITEM_SCALE.put("deep_drill_block", 0.25f);
    }

    public static class Item extends TileEntityItemStackRenderer {
        final Map<MachineDef, TileMachine> dummies = new HashMap<>();
        final TileEntityItemStackRenderer fallback;

        public Item(TileEntityItemStackRenderer fallback) { this.fallback = fallback; }

        @Override
        public void renderByItem(ItemStack s, float pt) {
            net.minecraft.block.Block b = net.minecraft.block.Block.getBlockFromItem(s.getItem());
            if (!(b instanceof com.pride.oritech.block.BlockMachine) || !((com.pride.oritech.block.BlockMachine) b).def.geo) { fallback.renderByItem(s, pt); return; }
            MachineDef d = ((com.pride.oritech.block.BlockMachine) b).def;
            TileMachine t = dummies.computeIfAbsent(d, TileMachine::new);
            AnimatedGeoModel<TileMachine> m = INSTANCE.getGeoModelProvider();
            GeoModel model = m.getModel(m.getModelLocation(t));
            for (Object o : m.getAnimationProcessor().getModelRendererList()) { IBone bone = (IBone) o; {
                BoneSnapshot i = bone.getInitialSnapshot();
                if (i == null) continue;
                bone.setRotationX(i.rotationValueX); bone.setRotationY(i.rotationValueY); bone.setRotationZ(i.rotationValueZ);
                bone.setPositionX(i.positionOffsetX); bone.setPositionY(i.positionOffsetY); bone.setPositionZ(i.positionOffsetZ);
                bone.setScaleX(i.scaleValueX); bone.setScaleY(i.scaleValueY); bone.setScaleZ(i.scaleValueZ);}
            }
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.5, 0.01, 0.5);
            // Oritech @UseGeoBlockItem scale: 0.7 for most machines (our display json is tuned for those), 0.3 for the big ones
            float sc = ITEM_SCALE.getOrDefault(d.name, 0.7f) / 0.7f;
            GlStateManager.scale(sc, sc, sc);
            Minecraft.getMinecraft().renderEngine.bindTexture(m.getTextureLocation(t));
            INSTANCE.render(model, t, pt, 1, 1, 1, 1);
            GlStateManager.popMatrix();
        }
    }
}
