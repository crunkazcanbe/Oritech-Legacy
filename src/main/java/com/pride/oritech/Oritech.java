package com.pride.oritech;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.pride.oritech.block.BlockCore;
import com.pride.oritech.block.BlockMachine;
import com.pride.oritech.block.BlockPipe;
import com.pride.oritech.block.BlockStorage;
import com.pride.oritech.gui.GuiHandler;
import com.pride.oritech.tile.TileCore;
import com.pride.oritech.tile.TileMachine;
import com.pride.oritech.tile.TilePipe;
import com.pride.oritech.tile.TileStorage;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.oredict.OreDictionary;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Mod(modid = Oritech.MODID, name = "Oritech Legacy", version = "@VERSION@", dependencies = "required-after:geckolib3;after:jei")
@Mod.EventBusSubscriber(modid = Oritech.MODID)
public class Oritech {
    public static final String MODID = "oritech";
    public static final Logger LOG = LogManager.getLogger("Oritech");

    static { net.minecraftforge.fluids.FluidRegistry.enableUniversalBucket(); }

    @Mod.Instance(MODID)
    public static Oritech INSTANCE;

    @SidedProxy(clientSide = "com.pride.oritech.client.ClientProxy", serverSide = "com.pride.oritech.CommonProxy")
    public static CommonProxy PROXY;

    public static final List<Block> BLOCKS = new ArrayList<>();
    public static final List<Item> ITEMS = new ArrayList<>();
    public static final Map<String, BlockMachine> MACHINES = new LinkedHashMap<>();
    public static Item WRENCH;
    public static final net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper NET =
            net.minecraftforge.fml.common.network.NetworkRegistry.INSTANCE.newSimpleChannel(MODID);
    /** Oritech machine addons this port implements (others need machines that are not ported yet) */
    public static final String[] ADDONS = {"machine_speed_addon", "machine_efficiency_addon", "machine_ultimate_addon", "machine_processing_addon",
            "machine_capacitor_addon", "machine_acceptor_addon", "machine_fluid_addon", "machine_extender", "capacitor_addon_extender", "steam_boiler_addon",
            "quarry_addon", "machine_yield_addon", "machine_silk_touch_addon", "machine_hunter_addon", "crop_filter_addon", "machine_combi_addon", "machine_redstone_addon", "machine_inventory_proxy_addon"};

    public static final CreativeTabs TAB = new CreativeTabs("oritech") {
        @Override public ItemStack getTabIconItem() { return new ItemStack(Item.getByNameOrId(MODID + ":pulverizer_block")); }
    };

    static Object json(String path) {
        InputStream in = Oritech.class.getResourceAsStream("/assets/oritech/" + path);
        return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonElement.class);
    }

    public static <T extends Block> T block(String name, T b) {
        b.setRegistryName(MODID, name);
        b.setUnlocalizedName(MODID + "." + name);
        b.setCreativeTab(TAB);
        BLOCKS.add(b);
        return b;
    }

    static Item item(String name, Item i) {
        i.setRegistryName(MODID, name);
        i.setUnlocalizedName(MODID + "." + name);
        i.setCreativeTab(TAB);
        ITEMS.add(i);
        return i;
    }

    /** Ores drop their raw material like 1.21 Oritech (fortune adds more). */
    static final Map<String, String> ORE_DROPS = new HashMap<>();
    static {
        ORE_DROPS.put("nickel_ore", "raw_nickel");
        ORE_DROPS.put("deepslate_nickel_ore", "raw_nickel");
        ORE_DROPS.put("deepslate_platinum_ore", "raw_platinum");
        ORE_DROPS.put("endstone_platinum_ore", "raw_platinum");
        ORE_DROPS.put("deepslate_uranium_ore", "raw_uranium");
    }

    static class SimpleBlock extends Block {
        final String drop;
        SimpleBlock(String name) {
            super(Material.IRON);
            drop = ORE_DROPS.get(name);
            boolean ore = name.endsWith("_ore");
            setHardness(ore ? 3f : 4f);
            setResistance(ore ? 3f : 6f);
            setHarvestLevel("pickaxe", name.contains("platinum") || name.contains("uranium") ? 2 : 1);
            setSoundType(name.contains("biomass") ? SoundType.PLANT : ore ? SoundType.STONE : SoundType.METAL);
        }
        @Override public Item getItemDropped(IBlockState s, Random r, int fortune) {
            return drop != null ? Item.getByNameOrId(MODID + ":" + drop) : super.getItemDropped(s, r, fortune);
        }
        @Override public int quantityDroppedWithBonus(int fortune, Random r) {
            return drop == null || fortune <= 0 ? 1 : 1 + r.nextInt(fortune + 1);
        }
        @Override public int getExpDrop(IBlockState s, net.minecraft.world.IBlockAccess w, net.minecraft.util.math.BlockPos p, int fortune) {
            return drop != null ? 1 + RANDOM.nextInt(3) : 0;
        }
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> e) {
        OriFluids.init();
        OriFluids.registerBlocks();
        for (MachineDef d : MachineDef.ALL.values()) MACHINES.put(d.name, block(d.name, new BlockMachine(d)));
        for (String a : ADDONS) block(a, a.equals("machine_redstone_addon") ? new com.pride.oritech.block.BlockAddon.Control(a) : new com.pride.oritech.block.BlockAddon(a));
        block("small_tank_block", new com.pride.oritech.block.BlockTank());
        block("metal_beam_block", new com.pride.oritech.block.BlockBeam());
        block("pump_trunk_block", new com.pride.oritech.block.BlockTrunk());
        for (int i = 1; i <= 7; i++) block("machine_core_" + i, new BlockCore(i));
        block("small_storage_block", new BlockStorage());
        // frame machines
        block("machine_frame_block", new com.pride.oritech.block.BlockFrame());
        for (String h : new String[]{"block_destroyer_head", "block_placer_head", "block_fertilizer_head", "frame_gantry_arm", "quarry_beam_ring", "black_hole_inner", "black_hole_middle", "black_hole_outer"})
            block(h, new com.pride.oritech.block.BlockFrame.ModelOnly()).setCreativeTab(null);
        // arcane
        block("spawner_cage_block", new com.pride.oritech.block.BlockFrame(true)).setHardness(2f);
        block("spawner_controller_block", new Block(Material.IRON) {
            @Override public boolean hasTileEntity(IBlockState s) { return true; }
            @Override public net.minecraft.tileentity.TileEntity createTileEntity(net.minecraft.world.World w, IBlockState s) { return new com.pride.oritech.tile.TileSpawner(); }
            @Override public void onEntityWalk(net.minecraft.world.World w, net.minecraft.util.math.BlockPos p, net.minecraft.entity.Entity e) {
                if (!w.isRemote && w.getTileEntity(p) instanceof com.pride.oritech.tile.TileSpawner) ((com.pride.oritech.tile.TileSpawner) w.getTileEntity(p)).steppedOn(e);
            }
            @Override public boolean onBlockActivated(net.minecraft.world.World w, net.minecraft.util.math.BlockPos p, IBlockState s, net.minecraft.entity.player.EntityPlayer pl,
                                                      net.minecraft.util.EnumHand h, net.minecraft.util.EnumFacing f, float x, float y, float z) {
                if (!w.isRemote && w.getTileEntity(p) instanceof com.pride.oritech.tile.TileSpawner) ((com.pride.oritech.tile.TileSpawner) w.getTileEntity(p)).interacted(pl);
                return true;
            }
            @Override public boolean canProvidePower(IBlockState s) { return true; }
            @Override public boolean hasComparatorInputOverride(IBlockState s) { return true; }
            @Override public int getComparatorInputOverride(IBlockState s, net.minecraft.world.World w, net.minecraft.util.math.BlockPos p) {
                return w.getTileEntity(p) instanceof com.pride.oritech.tile.TileSpawner ? ((com.pride.oritech.tile.TileSpawner) w.getTileEntity(p)).comparator() : 0;
            }
            @Override public boolean isOpaqueCube(IBlockState s) { return false; }
            @Override public boolean isFullCube(IBlockState s) { return false; }
            @Override public net.minecraft.util.BlockRenderLayer getBlockLayer() { return net.minecraft.util.BlockRenderLayer.CUTOUT; }
        }.setHardness(3f));
        // reactor
        for (String[] r : new String[][]{{"reactor_wall", "WALL"}, {"reactor_vent", "VENT"}, {"reactor_reflector", "REFLECTOR"}, {"reactor_heat_pipe", "HEAT_PIPE"},
                {"reactor_condenser", "CONDENSER"}, {"reactor_fuel_port", "FUEL_PORT"}, {"reactor_absorber_port", "ABSORBER_PORT"}})
            block(r[0], new com.pride.oritech.block.BlockReactor(r[0], com.pride.oritech.block.BlockReactor.Part.valueOf(r[1])));
        for (String[] r : new String[][]{{"reactor_rod", "ROD"}, {"reactor_double_rod", "DOUBLE_ROD"}, {"reactor_quad_rod", "QUAD_ROD"}})
            block(r[0], new com.pride.oritech.block.BlockReactor.Rod(r[0], com.pride.oritech.block.BlockReactor.Part.valueOf(r[1])));
        block("reactor_energy_port", new com.pride.oritech.block.BlockFacing.All(null).tip("tooltip.oritech.reactor_energy_port")).setHardness(3f);
        block("reactor_redstone_port", new com.pride.oritech.block.BlockReactor.RedstonePort()).setHardness(3f);
        block("reactor_controller", new com.pride.oritech.block.BlockFacing(com.pride.oritech.tile.TileReactor::new) {
            @Override public boolean onBlockActivated(net.minecraft.world.World w, net.minecraft.util.math.BlockPos p, IBlockState s, net.minecraft.entity.player.EntityPlayer pl,
                                                      net.minecraft.util.EnumHand h, net.minecraft.util.EnumFacing f, float x, float y, float z) {
                if (w.isRemote) return true;
                net.minecraft.tileentity.TileEntity t = w.getTileEntity(p);
                if (!(t instanceof com.pride.oritech.tile.TileReactor)) return true;
                ((com.pride.oritech.tile.TileReactor) t).init(pl);
                if (((com.pride.oritech.tile.TileReactor) t).active) {
                    w.notifyBlockUpdate(p, s, s, 3);
                    pl.openGui(Oritech.INSTANCE, 0, w, p.getX(), p.getY(), p.getZ());
                }
                return true;
            }
        }.tip("tooltip.oritech.reactor_controller")).setHardness(5f).setLightLevel(5 / 15f);
        // particle accelerator (Oritech accelerator package)
        block("accelerator_controller", new com.pride.oritech.block.BlockFacing(com.pride.oritech.tile.TileAccelerator::new).gui(0).notFull().tip("tooltip.oritech.accelerator"));
        block("accelerator_ring", new com.pride.oritech.block.BlockRing());
        block("accelerator_motor", new com.pride.oritech.block.BlockFacing(com.pride.oritech.tile.TileEnergyCell::new).box(0, 0, 0, 16, 11, 16).tip("tooltip.oritech.accelerator_motor")).setLightLevel(5 / 15f);
        block("accelerator_sensor", new com.pride.oritech.block.BlockFacing(com.pride.oritech.tile.TileSensor::new) {
            @Override public boolean hasComparatorInputOverride(IBlockState s) { return true; }
            @Override public int getComparatorInputOverride(IBlockState s, net.minecraft.world.World w, net.minecraft.util.math.BlockPos p) {
                net.minecraft.tileentity.TileEntity t = w.getTileEntity(p);
                return t instanceof com.pride.oritech.tile.TileSensor ? ((com.pride.oritech.tile.TileSensor) t).signal() : 0;
            }
        }.notFull().tip("tooltip.oritech.accelerator_sensor"));
        block("particle_collector_block", new com.pride.oritech.block.BlockFacing.All(() -> new com.pride.oritech.tile.TileEnergyCell(true)).notFull().tip("tooltip.oritech.particle_collector"));
        block("black_hole_block", new Block(Material.PORTAL) {
            final net.minecraft.util.math.AxisAlignedBB box = new net.minecraft.util.math.AxisAlignedBB(3 / 16d, 3 / 16d, 3 / 16d, 13 / 16d, 13 / 16d, 13 / 16d);
            @Override public boolean hasTileEntity(IBlockState s) { return true; }
            @Override public net.minecraft.tileentity.TileEntity createTileEntity(net.minecraft.world.World w, IBlockState s) { return new com.pride.oritech.tile.TileBlackHole(); }
            @Override public boolean isOpaqueCube(IBlockState s) { return false; }
            @Override public boolean isFullCube(IBlockState s) { return false; }
            @Override public net.minecraft.util.EnumBlockRenderType getRenderType(IBlockState s) { return net.minecraft.util.EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }
            @Override public net.minecraft.util.math.AxisAlignedBB getBoundingBox(IBlockState s, net.minecraft.world.IBlockAccess w, net.minecraft.util.math.BlockPos p) { return box; }
        }.setBlockUnbreakable().setResistance(6_000_000f).setLightLevel(12 / 15f));
        block("item_pipe", new BlockPipe(BlockPipe.Kind.ITEM));
        block("fluid_pipe", new BlockPipe(BlockPipe.Kind.FLUID));
        block("energy_pipe", new BlockPipe(BlockPipe.Kind.ENERGY));
        block("superconductor", new BlockPipe(BlockPipe.Kind.ENERGY));
        block("item_pipe_duct_block", new BlockPipe.Duct(BlockPipe.Kind.ITEM));
        block("fluid_pipe_duct_block", new BlockPipe.Duct(BlockPipe.Kind.FLUID));
        block("energy_pipe_duct_block", new BlockPipe.Duct(BlockPipe.Kind.ENERGY));
        block("superconductor_duct_block", new BlockPipe.Duct(BlockPipe.Kind.ENERGY));
        block("ceiling_light", new com.pride.oritech.block.BlockMisc.Light());
        block("ceiling_light_hanging", new com.pride.oritech.block.BlockMisc.Light());
        block("low_yield_nuke", new com.pride.oritech.block.BlockMisc.Nuke(true));
        block("nuke", new com.pride.oritech.block.BlockMisc.Nuke(false));
        block("creative_storage_block", new com.pride.oritech.block.BlockMisc.CreativeStorage());
        block("creative_tank_block", new com.pride.oritech.block.BlockMisc.CreativeTank());
        block("industrial_glass_block", new net.minecraft.block.BlockGlass(Material.GLASS, false) {
            @Override public int quantityDropped(Random r) { return 1; }
            @Override protected boolean canSilkHarvest() { return true; }
        }.setHardness(1.5f).setResistance(6f));
        for (JsonElement n : (JsonArray) json("legacy/blocks.json")) block(n.getAsString(), new SimpleBlock(n.getAsString()));
        for (JsonElement n : (JsonArray) json("legacy/nodes.json")) block(n.getAsString(), new com.pride.oritech.block.BlockNode());
        e.getRegistry().registerAll(BLOCKS.toArray(new Block[0]));
        GameRegistry.registerTileEntity(TileMachine.class, new ResourceLocation(MODID, "machine"));
        GameRegistry.registerTileEntity(TileCore.class, new ResourceLocation(MODID, "machine_core"));
        GameRegistry.registerTileEntity(TileStorage.class, new ResourceLocation(MODID, "small_storage"));
        GameRegistry.registerTileEntity(TilePipe.class, new ResourceLocation(MODID, "pipe"));
        GameRegistry.registerTileEntity(com.pride.oritech.tile.TileAddon.class, new ResourceLocation(MODID, "addon"));
        GameRegistry.registerTileEntity(com.pride.oritech.tile.TileTank.class, new ResourceLocation(MODID, "small_tank"));
        GameRegistry.registerTileEntity(com.pride.oritech.tile.TileAccelerator.class, new ResourceLocation(MODID, "accelerator_controller"));
        GameRegistry.registerTileEntity(com.pride.oritech.block.BlockRing.Tile.class, new ResourceLocation(MODID, "accelerator_ring"));
        GameRegistry.registerTileEntity(com.pride.oritech.tile.TileEnergyCell.class, new ResourceLocation(MODID, "energy_cell"));
        GameRegistry.registerTileEntity(com.pride.oritech.tile.TileSensor.class, new ResourceLocation(MODID, "accelerator_sensor"));
        GameRegistry.registerTileEntity(com.pride.oritech.tile.TileReactor.class, new ResourceLocation(MODID, "reactor_controller"));
        GameRegistry.registerTileEntity(com.pride.oritech.tile.TileReactorPort.class, new ResourceLocation(MODID, "reactor_port"));
        GameRegistry.registerTileEntity(com.pride.oritech.tile.TileReactorPort.Redstone.class, new ResourceLocation(MODID, "reactor_redstone_port"));
        GameRegistry.registerTileEntity(com.pride.oritech.tile.TileSpawner.class, new ResourceLocation(MODID, "spawner_controller"));
        GameRegistry.registerTileEntity(com.pride.oritech.tile.TileBlackHole.class, new ResourceLocation(MODID, "black_hole"));
        GameRegistry.registerTileEntity(com.pride.oritech.tile.TileAddon.Control.class, new ResourceLocation(MODID, "redstone_addon"));
        GameRegistry.registerTileEntity(com.pride.oritech.block.BlockMisc.CreativeStorageTile.class, new ResourceLocation(MODID, "creative_storage"));
        GameRegistry.registerTileEntity(com.pride.oritech.block.BlockMisc.CreativeTankTile.class, new ResourceLocation(MODID, "creative_tank"));
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> e) {
        for (Block b : BLOCKS) {
            if (b instanceof net.minecraftforge.fluids.BlockFluidBase || b instanceof com.pride.oritech.block.BlockTrunk || b instanceof com.pride.oritech.block.BlockFrame.ModelOnly) continue;
            ItemBlock ib = new ItemBlock(b);
            ib.setRegistryName(b.getRegistryName());
            ITEMS.add(ib);
        }
        WRENCH = item("wrench", new ItemWrench());
        item("target_designator", new ItemDesignator());
        item("chainsaw", new ItemElectricTool(true));
        item("hand_drill", new ItemElectricTool(false));
        net.minecraft.inventory.EntityEquipmentSlot[] slots = {net.minecraft.inventory.EntityEquipmentSlot.HEAD, net.minecraft.inventory.EntityEquipmentSlot.CHEST,
                net.minecraft.inventory.EntityEquipmentSlot.LEGS, net.minecraft.inventory.EntityEquipmentSlot.FEET};
        String[] exo = {"exo_helmet", "exo_chestplate", "exo_leggings", "exo_boots"};
        for (int i = 0; i < 4; i++) item(exo[i], new com.pride.oritech.armor.ItemExoArmor(slots[i]));
        item("jetpack", new com.pride.oritech.armor.ItemJetpack(false));
        item("exo_jetpack", new com.pride.oritech.armor.ItemExoJetpack());
        item("jetpack_elytra", new com.pride.oritech.armor.ItemJetpack(false, true));
        item("jetpack_exo_elytra", new com.pride.oritech.armor.ItemExoJetpack(true));
        item("electric_mace", new com.pride.oritech.tools.ItemMace());
        item("portable_laser", new com.pride.oritech.tools.ItemPortableLaser());
        item("promethium_pickaxe", new com.pride.oritech.tools.ItemPromethium(false));
        item("promethium_axe", new com.pride.oritech.tools.ItemPromethium(true));
        java.util.List<String> colors = java.util.Arrays.asList(com.pride.oritech.tile.TileMachine.COLORS);
        for (JsonElement n : (JsonArray) json("legacy/items.json")) {
            String name = n.getAsString();
            String col = name.endsWith("_paint") ? name.substring(0, name.length() - 6) : null;
            item(name, col != null && colors.contains(col) ? new ItemPaint(colors.indexOf(col)) : new Item());
        }
        e.getRegistry().registerAll(ITEMS.toArray(new Item[0]));
        PROXY.onItemsRegistered();
    }

    @SubscribeEvent
    public static void registerSounds(RegistryEvent.Register<SoundEvent> e) {
        JsonObject o = (JsonObject) json("sounds.json");
        for (Map.Entry<String, JsonElement> en0 : o.entrySet()) { String k = en0.getKey();
            ResourceLocation id = new ResourceLocation(MODID, k);
            e.getRegistry().register(new SoundEvent(id).setRegistryName(id));
        }
    }

    @SubscribeEvent
    public static void worldTick(net.minecraftforge.fml.common.gameevent.TickEvent.WorldTickEvent e) {
        if (e.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END || e.world.isRemote) return;
        com.pride.oritech.tools.ItemMace.tickPending(e.world);
        com.pride.oritech.tools.ItemPromethium.tick(e.world);
    }

    /** Oritech BaseSoulCollectionEntity: souls of dying living things fly to catalysts / spawner controllers */
    @SubscribeEvent
    public static void onDeath(net.minecraftforge.event.entity.living.LivingDeathEvent e) {
        if (!e.getEntity().world.isRemote) com.pride.oritech.tile.ArcaneLogic.onDeath(e.getEntity().world, e.getEntity().getPositionVector());
    }

    @SubscribeEvent
    public static void playerTick(net.minecraftforge.fml.common.gameevent.TickEvent.PlayerTickEvent e) {
        if (e.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END) return;
        if (e.player instanceof net.minecraft.entity.player.EntityPlayerMP) com.pride.oritech.augment.Augments.serverTick((net.minecraft.entity.player.EntityPlayerMP) e.player);
        else PROXY.augmentClientTick(e.player);
    }

    @SubscribeEvent
    public static void breakSpeed(net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed e) {
        e.setNewSpeed(com.pride.oritech.augment.Augments.breakSpeed(e.getEntityPlayer(), e.getNewSpeed()));
    }

    @SubscribeEvent
    public static void onBreak(net.minecraftforge.event.world.BlockEvent.BreakEvent e) { com.pride.oritech.tools.ItemPromethium.onBreak(e); }

    /** Oritech electric mace: 10 blocks of safe fall while held */
    @SubscribeEvent
    public static void maceFall(net.minecraftforge.event.entity.living.LivingFallEvent e) {
        if (e.getEntityLiving().getHeldItemMainhand().getItem() instanceof com.pride.oritech.tools.ItemMace) e.setDistance(Math.max(0, e.getDistance() - 10));
    }

    /** Oritech exo boots: no fall damage */
    @SubscribeEvent
    public static void onFall(net.minecraftforge.event.entity.living.LivingFallEvent e) {
        if (e.getEntityLiving().getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.FEET).getItem() == Item.getByNameOrId(MODID + ":exo_boots"))
            e.setCanceled(true);
    }

    @SubscribeEvent
    public static void serverTick(net.minecraftforge.fml.common.gameevent.TickEvent.ServerTickEvent e) {
        if (e.phase == net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END) com.pride.oritech.tile.TileAccelerator.onTickEnd();
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent e) {
        software.bernie.geckolib3.GeckoLib.initialize();
        NET.registerMessage(com.pride.oritech.armor.JetpackMessage.Handler.class, com.pride.oritech.armor.JetpackMessage.class, 0, net.minecraftforge.fml.relauncher.Side.SERVER);
        NET.registerMessage(AccelMessage.Handler.class, AccelMessage.class, 1, net.minecraftforge.fml.relauncher.Side.CLIENT);
        NET.registerMessage(com.pride.oritech.augment.AugmentMessage.Handler.class, com.pride.oritech.augment.AugmentMessage.class, 3, net.minecraftforge.fml.relauncher.Side.CLIENT);
        NET.registerMessage(com.pride.oritech.tools.LaserUseMessage.Handler.class, com.pride.oritech.tools.LaserUseMessage.class, 2, net.minecraftforge.fml.relauncher.Side.SERVER);
        NET.registerMessage(com.pride.oritech.zipline.ZiplineMessage.Handler.class, com.pride.oritech.zipline.ZiplineMessage.class, 4, net.minecraftforge.fml.relauncher.Side.SERVER);
        NET.registerMessage(com.pride.oritech.gui.ButtonMessage.Handler.class, com.pride.oritech.gui.ButtonMessage.class, 5, net.minecraftforge.fml.relauncher.Side.SERVER);
        PROXY.preInit();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        JsonObject ores = (JsonObject) json("legacy/oredict.json");
        for (Map.Entry<String, JsonElement> en : ores.entrySet())
            for (JsonElement m : en.getValue().getAsJsonArray()) {
                Item i = Item.getByNameOrId(m.getAsJsonArray().get(0).getAsString());
                if (i != null) OreDictionary.registerOre(en.getKey(), new ItemStack(i, 1, m.getAsJsonArray().get(1).getAsInt()));
            }
        for (JsonElement el : (JsonArray) json("legacy/smelting.json")) {
            JsonObject s = el.getAsJsonObject();
            JsonObject out = s.getAsJsonObject("output");
            Item oi = Item.getByNameOrId(out.get("item").getAsString());
            if (oi == null) continue;
            ItemStack res = new ItemStack(oi, out.get("count").getAsInt(), out.get("data").getAsInt());
            Recipes.Ing in = Recipes.ing(s.getAsJsonObject("input"), new Recipes.Ing());
            for (ItemStack st : in.stacks) GameRegistry.addSmelting(st, res, s.get("xp").getAsFloat());
            for (String ore : in.ores) for (ItemStack st : OreDictionary.getOres(ore, false))
                if (st.getItem().getRegistryName().getResourceDomain().equals(MODID)) GameRegistry.addSmelting(st, res, s.get("xp").getAsFloat());
        }
        GameRegistry.addSmelting(Item.getByNameOrId(MODID + ":copper_ore"), new ItemStack(Item.getByNameOrId(MODID + ":copper_ingot")), 0.7f);
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new GuiHandler());
        GameRegistry.registerWorldGenerator(new WorldGen(), 5);
        PROXY.init();
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent e) {
        Recipes.load();
        com.pride.oritech.augment.Augments.load();
    }
}
