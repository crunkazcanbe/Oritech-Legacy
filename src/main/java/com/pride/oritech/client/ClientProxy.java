package com.pride.oritech.client;

import com.pride.oritech.CommonProxy;
import com.pride.oritech.Oritech;
import com.pride.oritech.block.BlockMachine;
import com.pride.oritech.tile.TileMachine;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer;
import net.minecraft.item.Item;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

public class ClientProxy extends CommonProxy {
    @Override
    public void jetpackTick(net.minecraft.entity.player.EntityPlayer p, net.minecraft.item.ItemStack s, com.pride.oritech.armor.ItemJetpack j) {
        JetpackClient.tick(p, s, j);
    }

    @Override
    public void accelMessage(com.pride.oritech.AccelMessage m) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        mc.addScheduledTask(() -> {
            if (mc.world == null || mc.player == null) return;
            net.minecraft.tileentity.TileEntity te = mc.world.getTileEntity(m.pos);
            if (!(te instanceof com.pride.oritech.tile.TileAccelerator)) return;
            com.pride.oritech.tile.TileAccelerator t = (com.pride.oritech.tile.TileAccelerator) te;
            com.pride.oritech.tile.TileAccelerator.Event ev = com.pride.oritech.tile.TileAccelerator.Event.values()[m.event];
            t.event = ev; t.eventSpeed = m.speed; t.eventPos = m.eventPos; t.eventBend = m.bend;
            net.minecraft.util.math.BlockPos ep = m.eventPos;
            if (ev == com.pride.oritech.tile.TileAccelerator.Event.COLLIDED)
                mc.world.playSound(ep.getX() + 0.5, ep.getY() + 0.5, ep.getZ() + 0.5, net.minecraft.init.SoundEvents.ENTITY_GENERIC_EXPLODE, net.minecraft.util.SoundCategory.BLOCKS, 5, 1, true);
            else if (ev == com.pride.oritech.tile.TileAccelerator.Event.EXITED_FAST || ev == com.pride.oritech.tile.TileAccelerator.Event.EXITED_NO_GATE)
                mc.world.playSound(ep.getX() + 0.5, ep.getY() + 0.5, ep.getZ() + 0.5, net.minecraft.init.SoundEvents.ENTITY_FIREWORK_LARGE_BLAST, net.minecraft.util.SoundCategory.BLOCKS, 3, 1, true);
            if (m.trail == null || m.trail.size() < 2) return;
            t.trail = m.trail;
            t.trailTime = mc.world.getTotalWorldTime();
            net.minecraft.util.math.Vec3d me = mc.player.getPositionVector(), near = m.trail.get(0);
            for (net.minecraft.util.math.Vec3d v : m.trail) if (v.distanceTo(me) < near.distanceTo(me)) near = v;
            net.minecraft.util.math.Vec3d last = m.trail.get(m.trail.size() - 1);
            mc.world.spawnParticle(net.minecraft.util.EnumParticleTypes.PORTAL, last.x, last.y, last.z, 0, 0, 0);
            net.minecraft.util.SoundEvent snd = net.minecraft.util.SoundEvent.REGISTRY.getObject(new net.minecraft.util.ResourceLocation("oritech", "particle_moving"));
            if (snd != null && mc.world.getTotalWorldTime() % 4 == 0)
                mc.world.playSound(near.x, near.y, near.z, snd, net.minecraft.util.SoundCategory.BLOCKS, 2, (float) Math.pow(Math.max(1, m.speed), 0.1), true);
        });
    }

    @Override
    public void augmentClientTick(net.minecraft.entity.player.EntityPlayer p) {
        if (p != net.minecraft.client.Minecraft.getMinecraft().player) return;
        boolean[] on = com.pride.oritech.augment.AugmentMessage.clientEnabled();
        com.pride.oritech.augment.Augments.movementTick(p, on);
        com.pride.oritech.augment.Augments.Augment ore = com.pride.oritech.augment.Augments.byName("orefinder");
        if (ore != null && on[ore.index] && p.world.getTotalWorldTime() % 6 == 0) com.pride.oritech.augment.Augments.oreFinder(p);
    }

    @Override
    public void preInit() {
        software.bernie.geckolib3.renderers.geo.GeoArmorRenderer.registerArmorRenderer(com.pride.oritech.armor.ItemExoArmor.class,
                new com.pride.oritech.armor.ArmorRenderer("exo_armor", "exo_armor"));
        software.bernie.geckolib3.renderers.geo.GeoArmorRenderer.registerArmorRenderer(com.pride.oritech.armor.ItemJetpack.class,
                new com.pride.oritech.armor.ArmorRenderer("basic_jetpack", "basic_jetpack"));
        software.bernie.geckolib3.renderers.geo.GeoArmorRenderer.registerArmorRenderer(com.pride.oritech.armor.ItemExoJetpack.class,
                new com.pride.oritech.armor.ArmorRenderer("exo_armor_jetpack", "exo_armor"));
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new ToolRenderers());
        MinecraftForge.EVENT_BUS.register(new com.pride.oritech.zipline.ZiplineClient());
        ClientRegistry.bindTileEntitySpecialRenderer(TileMachine.class, MachineRenderer.INSTANCE);
        ClientRegistry.bindTileEntitySpecialRenderer(com.pride.oritech.tile.TileTank.class, new TankRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(com.pride.oritech.tile.TileAccelerator.class, new AccelRenderer.Controller());
        ClientRegistry.bindTileEntitySpecialRenderer(com.pride.oritech.tile.TileBlackHole.class, new AccelRenderer.BlackHole());
        ClientRegistry.bindTileEntitySpecialRenderer(com.pride.oritech.tile.TileSpawner.class, new SpawnerRenderer());
    }

    @SubscribeEvent
    public void stitch(net.minecraftforge.client.event.TextureStitchEvent.Pre e) {
        for (net.minecraftforge.fluids.Fluid f : com.pride.oritech.OriFluids.FLUIDS.values()) {
            e.getMap().registerSprite(f.getStill());
            e.getMap().registerSprite(f.getFlowing());
        }
    }

    @SubscribeEvent
    public void models(ModelRegistryEvent e) {
        MachineRenderer.Item teisr = new MachineRenderer.Item(TileEntityItemStackRenderer.instance);
        for (Item i : Oritech.ITEMS) {
            ModelLoader.setCustomModelResourceLocation(i, 0, new ModelResourceLocation(i.getRegistryName(), "inventory"));
            if (Block.getBlockFromItem(i) instanceof BlockMachine) i.setTileEntityItemStackRenderer(teisr);
        }
        ToolRenderers.register();
        for (java.util.Map.Entry<String, Block> en : com.pride.oritech.OriFluids.BLOCKS.entrySet()) {
            final ModelResourceLocation mrl = new ModelResourceLocation(com.pride.oritech.Oritech.MODID + ":fluids", en.getKey());
            ModelLoader.setCustomStateMapper(en.getValue(), new net.minecraft.client.renderer.block.statemap.StateMapperBase() {
                @Override protected ModelResourceLocation getModelResourceLocation(net.minecraft.block.state.IBlockState s) { return mrl; }
            });
        }
        for (Block b : com.pride.oritech.Oritech.BLOCKS)
            if (b instanceof com.pride.oritech.block.BlockAddon && ((com.pride.oritech.block.BlockAddon) b).addon.extender)
                ModelLoader.setCustomStateMapper(b, new net.minecraft.client.renderer.block.statemap.StateMap.Builder()
                        .ignore(com.pride.oritech.block.BlockAddon.FACE, com.pride.oritech.block.BlockAddon.FACING).build());
            else if (b.getRegistryName().getResourcePath().equals("machine_inventory_proxy_addon"))
                ModelLoader.setCustomStateMapper(b, new net.minecraft.client.renderer.block.statemap.StateMap.Builder().ignore(com.pride.oritech.block.BlockAddon.USED).build());
            else if (b instanceof com.pride.oritech.block.BlockPipe.Duct) {
                final ModelResourceLocation duct = new ModelResourceLocation(b.getRegistryName(), "normal");
                ModelLoader.setCustomStateMapper(b, new net.minecraft.client.renderer.block.statemap.StateMapperBase() {
                    @Override protected ModelResourceLocation getModelResourceLocation(net.minecraft.block.state.IBlockState s) { return duct; }
                });
            }
    }

    @Override
    public boolean zipline(net.minecraft.entity.player.EntityPlayer p) {
        return p == net.minecraft.client.Minecraft.getMinecraft().player && com.pride.oritech.zipline.ZiplineClient.tryStart((net.minecraft.client.entity.EntityPlayerSP) p);
    }

    /** dwarf / giant augments: draw the local player scaled (the hitbox is scaled in Augments.movementTick) */
    @SubscribeEvent
    public void renderPlayerPre(net.minecraftforge.client.event.RenderPlayerEvent.Pre e) {
        float sc = e.getEntityPlayer() == net.minecraft.client.Minecraft.getMinecraft().player
                ? com.pride.oritech.augment.Augments.scale(com.pride.oritech.augment.AugmentMessage.clientEnabled()) : 1f;
        scaled = sc != 1f;
        if (!scaled) return;
        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        net.minecraft.client.renderer.GlStateManager.translate(e.getX(), e.getY(), e.getZ());
        net.minecraft.client.renderer.GlStateManager.scale(sc, sc, sc);
        net.minecraft.client.renderer.GlStateManager.translate(-e.getX(), -e.getY(), -e.getZ());
    }
    boolean scaled;
    @SubscribeEvent
    public void renderPlayerPost(net.minecraftforge.client.event.RenderPlayerEvent.Post e) {
        if (scaled) { net.minecraft.client.renderer.GlStateManager.popMatrix(); scaled = false; }
    }
}
