package com.pride.oritech.tile;

import com.pride.oritech.MachineDef;
import com.pride.oritech.OriConfig;
import com.pride.oritech.Oritech;
import com.pride.oritech.Recipes;
import com.pride.oritech.block.BlockCore;
import com.pride.oritech.block.BlockMachine;
import com.pride.oritech.util.Energy;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;
import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.PlayState;
import software.bernie.geckolib3.core.builder.AnimationBuilder;
import software.bernie.geckolib3.core.controller.AnimationController;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;

import java.util.ArrayList;
import java.util.List;

/** Every Oritech processing machine and generator: data from {@link MachineDef}. */
public class TileMachine extends TileEntity implements ITickable, IAnimatable {
    public MachineDef def;
    public NonNullList<ItemStack> inv = NonNullList.create();
    public Energy energy;
    /** def.tanks: [0] input, [1..] outputs; tank = tanks[0] or null */
    public FluidTank[] tanks = new FluidTank[0];
    public FluidTank tank;
    /** steam boiler addon on a generator: water in, steam out (Oritech UpgradableGeneratorBlockEntity.boilerStorage) */
    public FluidTank boilerIn, boilerOut;
    public int progress, maxProgress;
    // addon stats (Oritech MachineAddonController.BaseAddonData) - speed/efficiency < 1 = better
    public float speed = 1, efficiency = 1, coreQuality = 1;
    public int extraCapacity, extraInsert, chambers, modules;
    public boolean fluidAddon, boiler;
    public final List<BlockPos> addonPos = new ArrayList<>();
    /** addons found by the last initAddons (the shrinker packs them) */
    List<BlockPos> lastFound = new ArrayList<>();
    // steam engine chain (transient, like Oritech)
    private TileMachine master;
    private long masterBeat = -1000;
    private final List<TileMachine> slaves = new ArrayList<>();
    public long lastWorked = -100, deployAt = -10000;
    public boolean assembled, working;
    /** Control Unit addon in input mode with a redstone signal: the machine pauses (Oritech onRedstoneEvent) */
    public boolean redstoneOff;
    public final List<BlockPos> cores = new ArrayList<>();
    private final AnimationFactory factory = new AnimationFactory(this);
    private String recipeName = "";
    private int visualHash;
    /** enderic laser state (laser arm only) */
    public LaserLogic laser;
    /** frame machines (destroyer / placer / fertilizer) */
    public FrameLogic frame;
    /** enchanter / catalyst */
    public ArcaneLogic arcane;
    /** drone port */
    public DroneLogic drone;
    /** energy transmission pole */
    public PoleLogic pole;
    /** cybernetic augmentation center */
    public AugmentLogic augment;

    /** deep drill / atomic forge: energy only arrives through an enderic laser (not exposed to pipes) */
    public boolean laserPowered() { return def != null && (def.kind == MachineDef.Kind.DEEP_DRILL || def.kind == MachineDef.Kind.ATOMIC); }

    public TileMachine() {}

    public TileMachine(MachineDef def) { setDef(def); }

    void setDef(MachineDef d) {
        if (def == d) return;
        def = d;
        inv = NonNullList.withSize(d.in + d.out, ItemStack.EMPTY);
        energy = new Energy(d.capacity, d.isGenerator() ? 0 : d.maxInsert, d.maxExtract, this::markDirty);
        tanks = new FluidTank[d.tanks.length];
        for (int i = 0; i < tanks.length; i++) tanks[i] = newTank(d.tanks[i]);
        tank = tanks.length > 0 ? tanks[0] : null;
        color = defaultColor();
        laser = d.kind == MachineDef.Kind.LASER ? new LaserLogic(this) : null;
        frame = d.kind == MachineDef.Kind.FRAME ? new FrameLogic(this) : null;
        drone = d.kind == MachineDef.Kind.DRONE ? new DroneLogic(this) : null;
        pole = d.kind == MachineDef.Kind.POLE ? new PoleLogic(this) : null;
        if (pole != null) energy = pole.new NetEnergy();
        augment = d.kind == MachineDef.Kind.AUGMENTER ? new AugmentLogic(this) : null;
        arcane = d.kind == MachineDef.Kind.ENCHANTER || d.kind == MachineDef.Kind.CATALYST ? new ArcaneLogic(this) : null;
        if (d.kind == MachineDef.Kind.GEN_BURN || d.kind == MachineDef.Kind.GEN_RECIPE || d.kind == MachineDef.Kind.GEN_FLUID) { boilerIn = newTank(8000); boilerOut = newTank(8000); }
    }

    private FluidTank newTank(int cap) {
        return new FluidTank(cap) { @Override protected void onContentsChanged() { markDirty(); } };
    }

    /** recipe type the machine runs right now (centrifuge + fluid addon = centrifuge_fluid) */
    public String activeType() { return def == MachineDef.CENTRIFUGE && fluidAddon ? "centrifuge_fluid" : def.recipeType; }

    /** input tank usable? the centrifuge only has its tanks with a fluid addon */
    public boolean tanksActive() { return tank != null && (def != MachineDef.CENTRIFUGE && def != MachineDef.DRONE_PORT || fluidAddon); }

    public boolean acceptsFluid(net.minecraftforge.fluids.Fluid f) {
        if (!tanksActive() || f == null) return false;
        for (Recipes.MachineRecipe r : Recipes.of(activeType())) if (f.getName().equals(r.fluid)) return true;
        return false;
    }

    /** Oritech ColorableMachine.ColorVariant ordinal (0 = orange = the base texture) */
    public int color;
    public static final String[] COLORS = {"orange", "diamond", "camo", "fluxite", "white", "industrial", "netherite", "redstone", "sculk"};
    /** machines with Oritech colour textures (textures/block/models/colored) */
    static final java.util.Set<String> COLORABLE = new java.util.HashSet<>(java.util.Arrays.asList("assembler_block", "atomic_forge_block",
            "basic_generator_block", "bio_generator_block", "centrifuge_block", "cooler_block", "deep_drill_block", "drone_port_block",
            "foundry_block", "fragment_forge_block", "fuel_generator_block", "laser_arm_block", "lava_generator_block", "powered_furnace_block",
            "pulverizer_block", "pump_block", "refinery_block", "refinery_module_block", "steam_engine_block", "treefeller_block"));

    public boolean colorable() { return def != null && def.geo && COLORABLE.contains(def.name); }

    /** Oritech getDefaultColor: refineries are fluxite, everything else orange */
    int defaultColor() { return def == MachineDef.REFINERY || def == MachineDef.REFINERY_MODULE ? 3 : 0; }

    /** enderic laser: the face it was placed on (UP = floor, DOWN = ceiling, sides = walls; Oritech LaserArmBlock FACING = clicked face) */
    public EnumFacing mount = EnumFacing.UP;

    /** laser model space (floor laser, y = up) -> world, the same turn as Oritech LaserArmRenderer.rotateBlock */
    public static double[] mountRot(EnumFacing m, double x, double y, double z) {
        switch (m) {
            case DOWN: return new double[]{x, -y, -z};
            case WEST: return new double[]{-y, x, z};
            case EAST: return new double[]{y, -x, z};
            case SOUTH: return new double[]{x, -z, y};
            case NORTH: return new double[]{x, z, -y};
            default: return new double[]{x, y, z};
        }
    }

    /** a core / addon offset of this machine in world space (lasers turn with their mount) */
    public BlockPos offset(int[] o) {
        if (def.kind != MachineDef.Kind.LASER) return rotate(o, facing());
        double[] r = mountRot(mount, o[0], o[1], o[2]);
        return new BlockPos((int) Math.round(r[0]), (int) Math.round(r[1]), (int) Math.round(r[2]));
    }

    public EnumFacing facing() {
        IBlockState s = world.getBlockState(pos);
        return s.getBlock() instanceof BlockMachine ? s.getValue(BlockMachine.FACING) : EnumFacing.NORTH;
    }

    public boolean active() { return !def.isMultiblock() || assembled; }

    // ---------------------------------------------------------------- addons (Oritech MachineAddonController)
    /** Finds the addon blocks on this machine's addon slots (+ extenders), applies their stats. brokenAddon is skipped. */
    public void initAddons(BlockPos brokenAddon) {
        if (world == null || world.isRemote || def.addons.length == 0 && addonPos.isEmpty()) return;
        boolean hadFluid = fluidAddon, hadBoiler = boiler;
        List<BlockPos> found = new ArrayList<>();
        java.util.Set<BlockPos> searched = new java.util.HashSet<>();
        List<BlockPos> queue = new ArrayList<>();
        if (active()) for (int[] o : def.addons) queue.add(pos.add(offset(o)));
        int maxIter = (int) coreQuality + 1, extenders = 0;
        for (int it = 0; it < maxIter && !queue.isEmpty(); it++) {
            List<BlockPos> next = new ArrayList<>();
            for (BlockPos c : queue) {
                if (!searched.add(c) || c.equals(brokenAddon)) continue;
                IBlockState st = world.getBlockState(c);
                TileEntity te = world.getTileEntity(c);
                if (!(st.getBlock() instanceof com.pride.oritech.block.BlockAddon) || !(te instanceof TileAddon)) continue;
                BlockPos owner = ((TileAddon) te).controller;
                if (owner != null && !owner.equals(pos) && world.getTileEntity(owner) instanceof TileMachine) continue;
                com.pride.oritech.block.BlockAddon.Def a = ((com.pride.oritech.block.BlockAddon) st.getBlock()).addon;
                if (a.extender) { if (extenders < maxIter - 1) extenders++; else continue; }
                found.add(c);
                if (a.extender) for (EnumFacing f : EnumFacing.VALUES) if (!searched.contains(c.offset(f))) next.add(c.offset(f));
            }
            queue = next;
        }
        // stats, additive like Oritech's default (additiveAddons = true)
        redstoneOff = false;
        float sp = 1, ef = 1;
        int cap = 0, ins = 0, ch = 0;
        boolean fl = false, bo = false;
        int quarry = 0, yield = 0, hunter = 0;
        boolean silk = false, crop = false;
        for (BlockPos c : found) {
            com.pride.oritech.block.BlockAddon.Def a = ((com.pride.oritech.block.BlockAddon) world.getBlockState(c).getBlock()).addon;
            sp += 1 - a.speed;
            ef += 1 - a.efficiency;
            cap += a.capacity;
            ins += a.insert;
            ch += a.chambers;
            fl |= a.special == com.pride.oritech.block.BlockAddon.Special.FLUID;
            bo |= a.special == com.pride.oritech.block.BlockAddon.Special.BOILER;
            if (a.special == com.pride.oritech.block.BlockAddon.Special.QUARRY) quarry++;
            if (a.special == com.pride.oritech.block.BlockAddon.Special.YIELD) yield++;
            if (a.special == com.pride.oritech.block.BlockAddon.Special.HUNTER) hunter++;
            silk |= a.special == com.pride.oritech.block.BlockAddon.Special.SILK;
            crop |= a.special == com.pride.oritech.block.BlockAddon.Special.CROP;
        }
        speed = 1f / sp;
        float change = ef - 1;
        efficiency = change < 0 ? 1 + Math.abs(change) : 1f / ef;
        extraCapacity = cap; extraInsert = ins; chambers = ch;
        // Oritech gatherAddonStats: a combi addon only works as the first and only addon
        TileEntity combiTe = found.size() == 1 ? world.getTileEntity(found.get(0)) : null;
        if (combiTe instanceof TileAddon && ((TileAddon) combiTe).combi != null && !((TileAddon) combiTe).combi.hasNoTags()) {
            NBTTagCompound c = ((TileAddon) combiTe).combi;
            speed = c.getFloat("speed"); efficiency = c.getFloat("efficiency");
            extraCapacity = c.getInteger("capacity"); extraInsert = c.getInteger("insert"); chambers = c.getInteger("chambers");
            fl = c.getBoolean("fluid"); quarry = c.getInteger("quarry"); yield = c.getInteger("yield"); crop = c.getBoolean("crop"); silk = c.getBoolean("silk");
        }
        lastFound = found;
        if (frame != null) { frame.range = (int) Math.pow(8, Math.min(quarry, 3)); frame.yield = Math.min(yield, 3); frame.silk = silk; frame.crop = crop; }
        if (laser != null) { laser.areaSize = 1 + quarry; laser.yield = Math.min(yield, 3); laser.hunter = hunter; laser.silk = silk; laser.crop = crop; }
        fluidAddon = fl && (def == MachineDef.CENTRIFUGE || def == MachineDef.DRONE_PORT);
        boiler = bo && boilerIn != null;
        // mark found addons used, release the ones that are gone
        for (BlockPos c : addonPos) if (!found.contains(c)) setAddonUsed(c, null);
        for (BlockPos c : found) setAddonUsed(c, pos);
        addonPos.clear();
        addonPos.addAll(found);
        updateEnergyLimits();
        if (hadFluid != fluidAddon || hadBoiler != boiler) {
            world.notifyNeighborsOfStateChange(pos, getBlockType(), true);
            for (BlockPos c : cores) world.notifyNeighborsOfStateChange(c, world.getBlockState(c).getBlock(), true);
        }
        markDirty();
        sync();
    }

    private void setAddonUsed(BlockPos c, BlockPos controller) {
        IBlockState st = world.getBlockState(c);
        if (!(st.getBlock() instanceof com.pride.oritech.block.BlockAddon)) return;
        TileEntity te = world.getTileEntity(c);
        if (!(te instanceof TileAddon)) return;
        TileAddon a = (TileAddon) te;
        boolean changed = a.controller == null ? controller != null : !a.controller.equals(controller);
        a.controller = controller;
        if (changed) {
            a.markDirty();
            world.notifyBlockUpdate(c, st, st, 3); // client re-renders the on/off model
        }
    }

    /** machine broken: every addon goes back to unused */
    public void resetAddons() {
        for (BlockPos c : addonPos) setAddonUsed(c, null);
        addonPos.clear();
    }

    void updateEnergyLimits() {
        if (def.kind == MachineDef.Kind.ATOMIC) return; // sized per recipe by tickAtomic
        int cap = def.capacity + extraCapacity;
        if (def.kind == MachineDef.Kind.STORAGE) energy.setLimits(cap, def.maxInsert + extraInsert, def.maxExtract + extraInsert);
        else if (def.isGenerator()) energy.setLimits(cap, 0, def.maxExtract + def.maxInsert + extraInsert);
        else energy.setLimits(cap, def.maxInsert + extraInsert, def.maxExtract);
    }

    public TileMachine refinery() {
        for (int dy = 2; dy <= 3; dy++) {
            TileEntity t = world.getTileEntity(pos.down(dy));
            if (t instanceof TileMachine && ((TileMachine) t).def == MachineDef.REFINERY) return (TileMachine) t;
        }
        return null;
    }

    // ---------------------------------------------------------------- shrinker (Oritech ShrinkerBlockEntity)
    boolean wasRedstone;
    /** client: last time the shrink ("work") animation started */
    public long shrinkAt = -1000;

    /** rising redstone edge + full 50M RF: the attached addons become one Heart of the Machine (combi addon) */
    void tickShrinker() {
        boolean rs = world.isBlockPowered(pos);
        if (rs && !wasRedstone) shrink();
        wasRedstone = rs;
    }

    public NBTTagCompound shrinkCandidate() {
        NBTTagCompound c = new NBTTagCompound();
        if (lastFound.isEmpty()) return c;
        int quarry = 0, yield = 0;
        boolean fl = false, crop = false, silk = false;
        for (BlockPos p : lastFound) {
            IBlockState st = world.getBlockState(p);
            if (!(st.getBlock() instanceof com.pride.oritech.block.BlockAddon)) continue;
            com.pride.oritech.block.BlockAddon.Special sp = ((com.pride.oritech.block.BlockAddon) st.getBlock()).addon.special;
            if (sp == com.pride.oritech.block.BlockAddon.Special.FLUID) fl = true;
            if (sp == com.pride.oritech.block.BlockAddon.Special.QUARRY) quarry++;
            if (sp == com.pride.oritech.block.BlockAddon.Special.YIELD) yield++;
            if (sp == com.pride.oritech.block.BlockAddon.Special.CROP) crop = true;
            if (sp == com.pride.oritech.block.BlockAddon.Special.SILK) silk = true;
        }
        c.setFloat("speed", speed); c.setFloat("efficiency", efficiency); c.setInteger("capacity", extraCapacity); c.setInteger("insert", extraInsert);
        c.setInteger("chambers", chambers); c.setBoolean("fluid", fl); c.setInteger("quarry", quarry); c.setInteger("yield", yield);
        c.setBoolean("crop", crop); c.setBoolean("silk", silk);
        return c;
    }

    void shrink() {
        if (energy.getEnergyStored() < def.capacity || !assembled) return;
        initAddons(null);
        if (lastFound.isEmpty() || !inv.get(0).isEmpty()) return;
        energy.set(energy.getEnergyStored() - def.capacity);
        ItemStack st = new ItemStack(Item.getByNameOrId(Oritech.MODID + ":machine_combi_addon"));
        st.setTagCompound(new NBTTagCompound());
        st.getTagCompound().setTag("combi", shrinkCandidate());
        inv.set(0, st);
        List<BlockPos> rm = new ArrayList<>(lastFound);
        java.util.Collections.reverse(rm);
        for (BlockPos p : rm) {
            world.setBlockState(p, net.minecraft.init.Blocks.AIR.getDefaultState(), 2);
            ((net.minecraft.world.WorldServer) world).spawnParticle(net.minecraft.util.EnumParticleTypes.CLOUD, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 4, 0.1, 0.1, 0.1, 0.05);
        }
        world.playSound(null, pos, net.minecraft.init.SoundEvents.BLOCK_GLASS_PLACE, SoundCategory.BLOCKS, 2f, 0.5f);
        addonPos.clear();
        initAddons(null);
        shrinkAt = world.getTotalWorldTime();
        markDirty();
        sync();
    }

    // ---------------------------------------------------------------- multiblock
    /** Oritech Geometry.rotatePosition: offset (x = back, y = up, z = side) to world offset for this facing. */
    public static BlockPos rotate(int[] o, EnumFacing f) {
        switch (f) {
            case NORTH: return new BlockPos(o[2], o[1], o[0]);
            case WEST: return new BlockPos(o[0], o[1], -o[2]);
            case SOUTH: return new BlockPos(-o[2], o[1], -o[0]);
            default: return new BlockPos(-o[0], o[1], o[2]);
        }
    }

    public List<BlockPos> corePositions() {
        List<BlockPos> l = new ArrayList<>();
        for (int[] o : def.cores) l.add(pos.add(offset(o)));
        return l;
    }

    /** Right click: place held cores into the next free slot, else try to assemble. Returns true if handled. */
    public boolean tryAssemble(EntityPlayer p, ItemStack held) {
        if (assembled) return false;
        if (!held.isEmpty() && net.minecraft.block.Block.getBlockFromItem(held.getItem()) instanceof BlockCore) {
            for (BlockPos c : corePositions()) {
                if (world.getBlockState(c).getBlock().isReplaceable(world, c)) {
                    world.setBlockState(c, net.minecraft.block.Block.getBlockFromItem(held.getItem()).getDefaultState());
                    if (!p.capabilities.isCreativeMode) held.shrink(1);
                    return true;
                }
            }
        }
        List<BlockPos> missing = new ArrayList<>();
        for (BlockPos c : corePositions()) {
            IBlockState s = world.getBlockState(c);
            if (!(s.getBlock() instanceof BlockCore) || s.getValue(BlockCore.USED)) missing.add(c);
        }
        if (!missing.isEmpty()) {
            for (BlockPos m : missing)
                ((WorldServer) world).spawnParticle(EnumParticleTypes.REDSTONE, m.getX() + 0.5, m.getY() + 0.5, m.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0);
            p.sendStatusMessage(new TextComponentTranslation("message.oritech.machine.missing_core", missing.size()), true);
            return true;
        }
        cores.clear();
        float q = 0;
        for (BlockPos c : corePositions()) q += ((BlockCore) world.getBlockState(c).getBlock()).tier;
        coreQuality = q / corePositions().size();
        for (BlockPos c : corePositions()) {
            world.setBlockState(c, world.getBlockState(c).withProperty(BlockCore.USED, true));
            TileEntity t = world.getTileEntity(c);
            if (t instanceof TileCore) ((TileCore) t).controller = pos;
            cores.add(c);
        }
        assembled = true;
        deployAt = world.getTotalWorldTime();
        world.setBlockState(pos, world.getBlockState(pos).withProperty(BlockMachine.ASSEMBLED, true));
        world.playSound(null, pos, net.minecraft.init.SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.4f, 1.6f);
        initAddons(null);
        markDirty();
        sync();
        return true;
    }

    /** Machine broken: release the cores (they become visible blocks again). */
    public void disassemble() {
        for (BlockPos c : cores) {
            IBlockState s = world.getBlockState(c);
            if (s.getBlock() instanceof BlockCore) world.setBlockState(c, s.withProperty(BlockCore.USED, false));
        }
        cores.clear();
        assembled = false;
    }

    // ---------------------------------------------------------------- tick
    @Override
    public void update() {
        if (world.isRemote || def == null) return;
        if (!active()) return;
        boolean wasWorking = working;
        if (redstoneOff) { working = false; if (wasWorking) sync(); return; }
        switch (def.kind) {
            case PROCESS: tickProcess(); break;
            case SMELT: tickSmelt(); break;
            case MODULE: break;
            case GEN_STEAM: tickSteamEngine(); break;
            case GEN_SOLAR: tickSolar(); break;
            case CHARGER: tickCharger(); break;
            case STORAGE: tickStorage(); break;
            case PUMP: tickPump(); break;
            case LASER: laser.tick(); break;
            case DEEP_DRILL: tickDrill(); break;
            case ATOMIC: tickAtomic(); break;
            case TREEFELLER: tickTreefeller(); break;
            case FRAME: frame.tick(); break;
            case ENCHANTER: case CATALYST: arcane.tick(); break;
            case DRONE: drone.tick(); break;
            case POLE: pole.tick(); break;
            case SHRINKER: tickShrinker(); break;
            case AUGMENTER: augment.tick(); break;
            case STATION: break;
            default: tickGenerator(); break;
        }
        if (def == MachineDef.REFINERY && world.getTotalWorldTime() % 25 == 0) refreshModules();
        // client-side visuals: refinery glass levels, the item on the charger
        if (world.getTotalWorldTime() % 20 == 0 && (def == MachineDef.REFINERY || def.kind == MachineDef.Kind.CHARGER)) {
            int h = def == MachineDef.REFINERY ? java.util.Arrays.stream(tanks).mapToInt(FluidTank::getFluidAmount).sum() * 31 + modules
                    : inv.get(0).getItem().hashCode() * 31 + inv.get(0).getCount();
            if (h != visualHash) { visualHash = h; sync(); }
        }
        working = world.getTotalWorldTime() - lastWorked < 15;
        if (working != wasWorking || def.kind == MachineDef.Kind.GEN_STEAM && working && world.getTotalWorldTime() % 40 == 0) sync();
    }

    /** Oritech RefineryBlockEntity.refreshModules: assembled modules 2 and 3 blocks above. */
    private void refreshModules() {
        int n = 0;
        for (int dy = 2; dy <= 3; dy++) {
            TileEntity t = world.getTileEntity(pos.up(dy));
            if (!(t instanceof TileMachine) || ((TileMachine) t).def != MachineDef.REFINERY_MODULE || !((TileMachine) t).assembled) break;
            n++;
        }
        if (n != modules) { modules = n; markDirty(); }
    }

    /** Oritech calculateOutputFluids: refinery splits by module count, others give their first output. */
    private List<FluidStack> fluidOutputs(Recipes.MachineRecipe r) {
        List<FluidStack> l = new ArrayList<>();
        int n = r.fluidOut.size();
        if (n == 0) return l;
        if (def != MachineDef.REFINERY || n == 1) { l.add(r.out(0, 1)); return l; }
        if (modules == 0) l.add(r.out(0, 2));
        else if (modules == 1) { l.add(r.out(0, 1)); l.add(r.out(1, 2)); }
        else for (int i = 0; i < n && i < 3; i++) l.add(r.out(i, 1));
        return l;
    }

    private int itemMultiplier(Recipes.MachineRecipe r) {
        return def == MachineDef.REFINERY && r.fluidOut.size() > 1 && modules == 0 ? 2 : 1;
    }

    private List<ItemStack> itemOutputs(Recipes.MachineRecipe r) {
        int m = itemMultiplier(r);
        if (m == 1) return r.outputs;
        List<ItemStack> l = new ArrayList<>();
        for (ItemStack s : r.outputs) l.add(ItemHandlerHelper.copyStackWithSize(s, s.getCount() * m));
        return l;
    }

    private boolean fluidFits(List<FluidStack> outs) {
        for (int i = 0; i < outs.size(); i++) {
            FluidStack f = outs.get(i);
            if (f == null || f.amount <= 0) continue;
            if (1 + i >= tanks.length || tanks[1 + i].fill(f, false) != f.amount) return false;
        }
        return true;
    }

    private Recipes.MachineRecipe currentRecipe() {
        FluidStack tf = tanksActive() ? tank.getFluid() : null;
        Recipes.MachineRecipe r = Recipes.find(activeType(), inv, 0, def.in, tf);
        if (r == null && fluidAddon) r = Recipes.find(def.recipeType, inv, 0, def.in, null); // Oritech getNormalRecipe fallback
        return r;
    }

    private boolean canCraft(Recipes.MachineRecipe r) {
        return r != null && fits(itemOutputs(r)) && fluidFits(fluidOutputs(r));
    }

    private void craft(Recipes.MachineRecipe r) {
        Recipes.take(r, inv, 0, def.in, true);
        if (r.fluid != null && r.fluidAmount > 0 && tank != null) tank.drainInternal(r.fluidAmount, true);
        List<FluidStack> fo = fluidOutputs(r);
        for (int i = 0; i < fo.size(); i++) if (fo.get(i) != null) tanks[1 + i].fillInternal(fo.get(i), true);
        addOut(itemOutputs(r));
        if (def == MachineDef.PULVERIZER) combineSmallDust();
    }

    private boolean fits(List<ItemStack> outs) {
        for (int i = 0; i < outs.size() && i < def.out; i++) {
            ItemStack s = inv.get(def.in + i), r = outs.get(i);
            if (s.isEmpty()) continue;
            if (!ItemHandlerHelper.canItemStacksStack(s, r) || s.getCount() + r.getCount() > s.getMaxStackSize()) return false;
        }
        return true;
    }

    private void addOut(List<ItemStack> outs) {
        for (int i = 0; i < outs.size() && i < def.out; i++) {
            ItemStack s = inv.get(def.in + i);
            if (s.isEmpty()) inv.set(def.in + i, outs.get(i).copy());
            else s.grow(outs.get(i).getCount());
        }
    }

    /** energy per working tick: Oritech calculateEnergyUsage = energyPerTick * efficiency / speed */
    public int energyPerTick() { return Math.max(1, Math.round(def.rfPerTick * efficiency / speed)); }

    private void tickProcess() {
        Recipes.MachineRecipe r = currentRecipe();
        if (!canCraft(r)) { progress = 0; recipeName = ""; return; }
        if (!r.name.equals(recipeName)) { progress = 0; recipeName = r.name; }
        maxProgress = Math.max(1, Math.round(r.time * speed));
        int use = energyPerTick();
        if (energy.getEnergyStored() < use) return;
        energy.set(energy.getEnergyStored() - use);
        lastWorked = world.getTotalWorldTime();
        if (def == MachineDef.REFINERY && world.rand.nextFloat() < 0.2f)
            ((WorldServer) world).spawnParticle(EnumParticleTypes.SNOW_SHOVEL, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 1, 1.2, 1.2, 1.2, 0);
        if (++progress >= maxProgress) {
            // processing addon: extra chambers craft again in the same cycle (Oritech craftItem chamber loop)
            for (int i = 0; i <= chambers; i++) {
                if (i > 0 && (currentRecipe() != r || !canCraft(r))) break;
                craft(r);
            }
            progress = 0;
        }
        markDirty();
    }

    /** Oritech PulverizerBlockEntity.combineSmallDusts: 9 small dusts in slot 2 -> 1 dust into slot 1. */
    private void combineSmallDust() {
        ItemStack small = inv.get(2), main = inv.get(1);
        if (small.getCount() < 9) return;
        ResourceLocation id = small.getItem().getRegistryName();
        if (id == null || !id.getResourcePath().startsWith("small_")) return;
        Item dust = Item.getByNameOrId(id.getResourceDomain() + ":" + id.getResourcePath().substring(6));
        if (dust == null) return;
        if (main.isEmpty()) inv.set(1, new ItemStack(dust));
        else if (main.getItem() == dust && main.getCount() < main.getMaxStackSize()) main.grow(1);
        else return;
        small.shrink(9);
    }

    private void tickSmelt() {
        ItemStack res = Recipes.smelt(inv.get(0));
        maxProgress = Math.max(1, Math.round(200 * speed));
        if (res.isEmpty() || !fits(java.util.Collections.singletonList(res))) { progress = 0; return; }
        int use = energyPerTick();
        if (energy.getEnergyStored() < use) return;
        energy.set(energy.getEnergyStored() - use);
        lastWorked = world.getTotalWorldTime();
        if (world.rand.nextFloat() > 0.8f)
            ((WorldServer) world).spawnParticle(EnumParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0.6, 0.6, 0.6, 0);
        if (++progress >= maxProgress) {
            for (int i = 0; i <= chambers; i++) {
                ItemStack again = Recipes.smelt(inv.get(0));
                if (again.isEmpty() || !fits(java.util.Collections.singletonList(again))) break;
                inv.get(0).shrink(1);
                addOut(java.util.Collections.singletonList(again));
            }
            progress = 0;
        }
        markDirty();
    }

    /** generator output per tick: Oritech energyPerTick / speed (efficiency only stretches burn time) */
    public int producedPerTick() { return def.kind == MachineDef.Kind.GEN_STEAM ? steamRf : Math.max(1, Math.round(def.rfPerTick / speed)); }
    private int steamRf;

    private boolean canFitEnergy() { return boiler || energy.space() >= producedPerTick(); }

    private void tickGenerator() {
        boolean boilerBlocked = boiler && (boilerIn.getFluidAmount() == 0 || boilerOut.getFluidAmount() >= boilerOut.getCapacity());
        if (progress <= 0 && canFitEnergy() && !boilerBlocked) consumeFuel();
        if (progress > 0 && canFitEnergy()) {
            progress--;
            int rf = producedPerTick();
            if (boiler) {
                // Oritech: RF * rfToSteamRatio(2) * STEAM_AMOUNT_MULTIPLIER(0.05 on 1000 mB buckets) as steam, same amount of water used
                int steam = Math.max(1, Math.round(rf * 2 * 0.05f));
                FluidStack w = boilerIn.drainInternal(steam, true);
                net.minecraftforge.fluids.Fluid sf = com.pride.oritech.OriFluids.get("steam");
                if (w != null && sf != null) boilerOut.fillInternal(new FluidStack(sf, w.amount), true);
            } else energy.add(rf);
            lastWorked = world.getTotalWorldTime();
            markDirty();
        }
        pushEnergy();
    }

    // ---------------------------------------------------------------- big solar panel (Oritech BigSolarPanelEntity)
    /** Oritech getAdjustedTimeOfDay: neighbouring panels fold a few seconds apart */
    public long solarTime() {
        int base = pos.getX() + pos.getZ();
        return (world.getWorldTime() + (int) (Math.sin(base / 60.0) * 100)) % 24000;
    }

    public boolean sunUp() {
        long t = solarTime();
        return t > 0 && t < 12500 && world.getLightFor(net.minecraft.world.EnumSkyBlock.SKY, pos.up(2)) >= 12;
    }

    private void tickSolar() {
        if (sunUp() && !world.isRaining()) {
            int rf = Math.round(coreQuality * def.rfPerTick);
            if (energy.space() > 0) { energy.add(rf); lastWorked = world.getTotalWorldTime(); }
        }
        // Oritech: output only down, north and south
        int budget = energy.getMaxExtract();
        for (EnumFacing f : new EnumFacing[]{EnumFacing.DOWN, EnumFacing.NORTH, EnumFacing.SOUTH}) budget -= energy.pushTo(world, pos, f, budget);
    }

    // ---------------------------------------------------------------- charger (Oritech ChargerBlockEntity)
    private void tickCharger() {
        ItemStack s = inv.get(0);
        if (s.isEmpty() || s.getCount() > 1) return;
        int e0 = energy.getEnergyStored(), f0 = tank.getFluidAmount();
        boolean full = true;
        if (s.hasCapability(CapabilityEnergy.ENERGY, null)) {
            net.minecraftforge.energy.IEnergyStorage st = s.getCapability(CapabilityEnergy.ENERGY, null);
            if (st != null && st.canReceive()) {
                int moved = st.receiveEnergy(Math.min(energy.getEnergyStored(), def.maxExtract), false);
                energy.set(energy.getEnergyStored() - moved);
                full = st.getEnergyStored() >= st.getMaxEnergyStored();
            }
        }
        net.minecraftforge.fluids.capability.IFluidHandlerItem fh = net.minecraftforge.fluids.FluidUtil.getFluidHandler(s);
        if (fh != null) {
            boolean moved = false;
            if (tank.getFluid() != null) {
                FluidStack want = tank.drainInternal(100, false);
                int n = want == null ? 0 : fh.fill(want, true);
                if (n > 0) { tank.drainInternal(n, true); moved = true; }
                inv.set(0, fh.getContainer());
            }
            if (!(tank.getFluidAmount() > 0 && !moved)) full = false;
        }
        if (full && inv.get(1).isEmpty()) { inv.set(1, inv.get(0)); inv.set(0, ItemStack.EMPTY); }
        if (energy.getEnergyStored() != e0 || tank.getFluidAmount() != f0) {
            lastWorked = world.getTotalWorldTime();
            if (world.rand.nextInt(3) == 0)
                ((WorldServer) world).spawnParticle(EnumParticleTypes.CRIT_MAGIC, pos.getX() + 0.6, pos.getY() + 0.6, pos.getZ() + 0.5, 1, 0.3, 0.3, 0.3, 0);
        }
        markDirty();
    }

    // ---------------------------------------------------------------- large energy storage (Oritech ExpandableEnergyStorageBlockEntity)
    private void tickStorage() {
        ItemStack s = inv.get(0);
        if (!s.isEmpty() && s.getCount() == 1 && s.hasCapability(CapabilityEnergy.ENERGY, null)) {
            net.minecraftforge.energy.IEnergyStorage st = s.getCapability(CapabilityEnergy.ENERGY, null);
            if (st != null) energy.set(energy.getEnergyStored() - st.receiveEnergy(Math.min(energy.getEnergyStored(), energy.getMaxExtract()), false));
        }
        Item crystal = Item.getByNameOrId(Oritech.MODID + ":overcharged_crystal");
        if (!s.isEmpty() && s.getItem() == crystal) energy.set(energy.getEnergyStored() + 10); // overchargedCrystalChargeRate
        // output = the block in front (Oritech getOutputPosition: offset -1 back)
        energy.pushTo(world, pos, facing(), energy.getMaxExtract());
        markDirty();
    }

    public final net.minecraftforge.energy.IEnergyStorage storageIn = new net.minecraftforge.energy.IEnergyStorage() {
        public int receiveEnergy(int m, boolean sim) { return energy.receiveEnergy(m, sim); }
        public int extractEnergy(int m, boolean sim) { return 0; }
        public int getEnergyStored() { return energy.getEnergyStored(); }
        public int getMaxEnergyStored() { return energy.getMaxEnergyStored(); }
        public boolean canExtract() { return false; }
        public boolean canReceive() { return true; }
    };
    public final net.minecraftforge.energy.IEnergyStorage storageOut = new net.minecraftforge.energy.IEnergyStorage() {
        public int receiveEnergy(int m, boolean sim) { return 0; }
        public int extractEnergy(int m, boolean sim) { return energy.extractEnergy(m, sim); }
        public int getEnergyStored() { return energy.getEnergyStored(); }
        public int getMaxEnergyStored() { return energy.getMaxEnergyStored(); }
        public boolean canExtract() { return true; }
        public boolean canReceive() { return false; }
    };

    // ---------------------------------------------------------------- deep drill (Oritech DeepDrillEntity)
    public final List<net.minecraft.block.Block> drillOres = new ArrayList<>();
    private boolean drillInit;

    /** Oritech loadOreBlocks: the top-most uncovered resource node in each column of the 3x3 under the drill */
    public void drillScan() {
        drillInit = true;
        drillOres.clear();
        BlockPos center = pos.add(rotate(new int[]{1, -1, 0}, facing()));
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++)
                for (int y = 0; y >= -2; y--) {
                    BlockPos p = center.add(x, y, z);
                    IBlockState st = world.getBlockState(p);
                    ResourceLocation id = st.getBlock().getRegistryName();
                    if (id != null && id.getResourceDomain().equals(Oritech.MODID) && id.getResourcePath().startsWith("resource_node_")) {
                        drillOres.add(st.getBlock());
                        break;
                    } else if (!world.isAirBlock(p)) break;
                }
    }

    private void tickDrill() {
        long now = world.getTotalWorldTime();
        if (!drillInit && (now + pos.toLong()) % 60 == 0) drillScan();
        if (!drillInit || drillOres.isEmpty()) return;
        ItemStack out = inv.get(0);
        if (!out.isEmpty() && out.getCount() >= out.getMaxStackSize()) return;
        int steps = 20, per = def.rfPerTick;
        for (int i = 0; i <= steps && energy.getEnergyStored() >= per; i++) { // Oritech: one step, plus catch-up steps with spare energy
            progress++;
            energy.set(energy.getEnergyStored() - per);
            lastWorked = now;
        }
        if (lastWorked == now && world.rand.nextInt(4) == 0) {
            BlockPos c = pos.add(rotate(new int[]{1, 0, 0}, facing()));
            ((WorldServer) world).spawnParticle(EnumParticleTypes.LAVA, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 1, 0.6, 0.6, 0.6, 0);
        }
        maxProgress = steps;
        if (progress >= steps) {
            progress -= steps;
            net.minecraft.block.Block ore = drillOres.get(world.rand.nextInt(drillOres.size()));
            NonNullList<ItemStack> probe = NonNullList.withSize(1, new ItemStack(ore));
            Recipes.MachineRecipe r = Recipes.find("deep_drill", probe, 0, 1);
            if (r != null && fits(java.util.Collections.singletonList(r.outputs.get(0)))) addOut(java.util.Collections.singletonList(r.outputs.get(0)));
        }
        markDirty();
    }

    // ---------------------------------------------------------------- atomic forge (Oritech AtomicForgeBlockEntity)
    private void tickAtomic() {
        Recipes.MachineRecipe r = Recipes.find(def.recipeType, inv, 0, def.in);
        if (r == null) { energy.setLimits(1, 0, 0); energy.set(0); progress = 0; maxProgress = 0; return; }
        int need = def.rfPerTick * Math.max(1, r.time);
        if (energy.getMaxEnergyStored() != need) energy.setLimits(need, 0, 0);
        progress = energy.getEnergyStored();
        maxProgress = need;
        if (energy.getEnergyStored() >= need && fits(r.outputs)) {
            energy.set(0);
            Recipes.take(r, inv, 0, def.in, true);
            addOut(r.outputs);
            lastWorked = world.getTotalWorldTime();
            ((WorldServer) world).spawnParticle(EnumParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 12, 0.5, 0.5, 0.5, 0.05);
        }
        markDirty();
    }

    // ---------------------------------------------------------------- tree cutter (Oritech TreefellerBlockEntity)
    private final java.util.ArrayDeque<BlockPos> treeBlocks = new java.util.ArrayDeque<>();

    static boolean isLog(IBlockState s, World w, BlockPos p) { return s.getBlock().isWood(w, p) || s.getBlock() instanceof net.minecraft.block.BlockLog; }

    static boolean isLeaf(IBlockState s, World w, BlockPos p) {
        if (!s.getBlock().isLeaves(s, w, p)) return false;
        // player-placed leaves (decayable=false) are kept, like Oritech's PERSISTENT check
        return !s.getPropertyKeys().contains(net.minecraft.block.BlockLeaves.DECAYABLE) || s.getValue(net.minecraft.block.BlockLeaves.DECAYABLE);
    }

    private void tickTreefeller() {
        if (energy.getEnergyStored() < 100) return;
        if (treeBlocks.isEmpty() && world.getTotalWorldTime() % 20 == 0) treeBlocks.addAll(treeAt(pos.add(rotate(new int[]{1, 0, 0}, facing())), world));
        for (int i = 0; i < 6 && !treeBlocks.isEmpty(); i++) {
            BlockPos c = treeBlocks.peekLast();
            IBlockState st = world.getBlockState(c);
            boolean log = isLog(st, world, c);
            int cost = log ? 100 : 10;
            if (cost > energy.getEnergyStored()) break;
            if (!log && !isLeaf(st, world, c)) { treeBlocks.pollLast(); continue; }
            NonNullList<ItemStack> drops = NonNullList.create();
            st.getBlock().getDrops(drops, world, c, st, 0);
            boolean fits = true;
            for (ItemStack d : drops) if (!canStore(d)) fits = false;
            if (!fits) break;
            treeBlocks.pollLast();
            world.playEvent(2001, c, net.minecraft.block.Block.getStateId(st));
            world.setBlockToAir(c);
            for (ItemStack d : drops) store(d);
            lastWorked = world.getTotalWorldTime();
            energy.set(energy.getEnergyStored() - cost);
            markDirty();
            if (log) break; // one log per tick, several leaves
        }
    }

    private boolean canStore(ItemStack s) {
        if (s.isEmpty()) return true;
        for (ItemStack c : inv) if (c.isEmpty() || ItemHandlerHelper.canItemStacksStack(c, s) && c.getCount() + s.getCount() <= c.getMaxStackSize()) return true;
        return false;
    }

    private void store(ItemStack s) {
        for (int i = 0; i < inv.size() && !s.isEmpty(); i++) {
            ItemStack c = inv.get(i);
            if (c.isEmpty()) { inv.set(i, s.copy()); return; }
            if (ItemHandlerHelper.canItemStacksStack(c, s)) {
                int n = Math.min(s.getCount(), c.getMaxStackSize() - c.getCount());
                c.grow(n);
                s.shrink(n);
            }
        }
    }

    /** Oritech getTreeBlocks: logs within 3 of another log, leaves within 6; no leaves found = not a tree (spares buildings) */
    public static java.util.Deque<BlockPos> treeAt(BlockPos start, World w) {
        java.util.ArrayDeque<BlockPos> found = new java.util.ArrayDeque<>();
        if (!isLog(w.getBlockState(start), w, start)) return found;
        java.util.Set<BlockPos> checked = new java.util.HashSet<>(), logs = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> pending = new java.util.ArrayDeque<>();
        checked.add(start);
        found.add(start);
        logs.add(start);
        for (BlockPos n : BlockPos.getAllInBox(start.add(-1, -1, -1), start.add(1, 1, 1))) pending.add(n.toImmutable());
        while (!pending.isEmpty() && checked.size() < 8000) {
            BlockPos c = pending.pollFirst();
            if (c.getY() < start.getY() || !checked.add(c)) continue;
            IBlockState s = w.getBlockState(c);
            boolean log = isLog(s, w, c), leaf = !log && isLeaf(s, w, c);
            if (!log && !leaf) continue;
            int range = log ? 3 : 6;
            boolean near = false;
            for (BlockPos l : logs) if (Math.abs(l.getX() - c.getX()) + Math.abs(l.getY() - c.getY()) + Math.abs(l.getZ() - c.getZ()) <= range) { near = true; break; }
            if (!near) continue;
            if (log) logs.add(c);
            found.add(c);
            for (BlockPos n : BlockPos.getAllInBox(c.add(-1, -1, -1), c.add(1, 1, 1))) pending.add(n.toImmutable());
        }
        if (logs.size() == found.size()) found.clear();
        return found;
    }

    // ---------------------------------------------------------------- pump (Oritech PumpBlockEntity)
    private boolean pumpReady, trunkDown;
    private BlockPos trunk;
    private java.util.ArrayDeque<BlockPos> pumpTargets = new java.util.ArrayDeque<>();
    private java.util.Set<BlockPos> searchSeen;
    private java.util.List<BlockPos> searchFront;
    private net.minecraftforge.fluids.Fluid searchFluid;
    public String pumpStatus = "extending";

    private static FluidStack fluidAt(World w, BlockPos p, boolean drain) {
        IFluidHandler h = net.minecraftforge.fluids.FluidUtil.getFluidHandler(w, p, EnumFacing.UP);
        return h == null ? null : h.drain(1000, drain);
    }

    private void tickPump() {
        long now = world.getTotalWorldTime();
        if (now % 62 == 0 && (pumpReady && pumpTargets.isEmpty() || !pumpReady && trunkDown && searchFront == null)) {
            pumpReady = false; trunkDown = false; trunk = pos; // Oritech: reset and look again
        }
        if (!pumpReady) {
            if (trunk == null) trunk = pos;
            if (!trunkDown) {
                if (now % 10 != 0) pumpLowerTrunk();
                pumpStatus = "extending";
                return;
            }
            if (searchFront != null) {
                pumpStatus = "initializing";
                pumpSearchStep();
            } else pumpStatus = "no_fluids";
            return;
        }
        if (now % 5 != 0 || energy.getEnergyStored() < def.rfPerTick || world.isBlockPowered(pos)) return;
        if (pumpTargets.isEmpty() || tank.getFluidAmount() > tank.getCapacity() - 1000) return;
        BlockPos target = pumpTargets.peekLast();
        FluidStack fs = fluidAt(world, target, false);
        if (fs == null || fs.amount < 1000 || tank.fill(fs, false) < 1000) { pumpTargets.pollLast(); return; }
        if (fs.getFluid() != FluidRegistry.WATER) { // water counts as infinite (Oritech)
            fluidAt(world, target, true);
            world.setBlockToAir(target);
            pumpTargets.pollLast();
        }
        tank.fillInternal(new FluidStack(fs.getFluid(), 1000), true);
        energy.set(energy.getEnergyStored() - def.rfPerTick);
        lastWorked = now;
        ((WorldServer) world).spawnParticle(EnumParticleTypes.DRIP_WATER, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0.4, 0.4, 0.4, 0);
        markDirty();
    }

    private void pumpLowerTrunk() {
        BlockPos below = trunk.down();
        IBlockState st = world.getBlockState(below);
        net.minecraft.block.Block trunkBlock = net.minecraft.block.Block.getBlockFromName(Oritech.MODID + ":pump_trunk_block");
        boolean airOrTrunk = st.getBlock().isReplaceable(world, below) || st.getBlock() == trunkBlock;
        boolean fluid = st.getMaterial().isLiquid();
        if (fluid || !airOrTrunk || below.getY() < 1) {
            trunkDown = true;
            FluidStack fs = fluidAt(world, below, false);
            if (fs != null && fs.amount >= 1000) {
                searchFluid = fs.getFluid();
                searchSeen = new java.util.HashSet<>();
                searchFront = new ArrayList<>();
                searchFront.add(below);
                searchSeen.add(below);
                pumpTargets = new java.util.ArrayDeque<>();
            }
            return;
        }
        trunk = below;
        if (st.getBlock() != trunkBlock && trunkBlock != null) world.setBlockState(trunk, trunkBlock.getDefaultState());
    }

    /** Oritech FloodFillSearch: one generation per tick, max 100,000 blocks */
    private void pumpSearchStep() {
        List<BlockPos> next = new ArrayList<>();
        for (BlockPos p : searchFront) {
            FluidStack fs = fluidAt(world, p, false);
            if (fs != null && fs.getFluid() == searchFluid && fs.amount >= 1000) pumpTargets.add(p);
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = p.offset(f);
                if (!world.isBlockLoaded(n) || !searchSeen.add(n)) continue;
                if (world.getBlockState(n).getMaterial().isLiquid()) next.add(n);
            }
        }
        searchFront = next;
        if (next.isEmpty() || pumpTargets.size() > 100_000) {
            searchFront = null;
            searchSeen = null;
            pumpReady = !pumpTargets.isEmpty();
        }
    }

    public String pumpMessage() {
        if (!pumpReady) return pumpStatus;
        if (world.getTotalWorldTime() - lastWorked < 40) return "busy";
        if (energy.getEnergyStored() < def.rfPerTick) return "low_energy";
        if (pumpTargets.isEmpty()) return "pump_finished";
        if (tank.getFluidAmount() > tank.getCapacity() - 1000) return "full";
        return "starting";
    }

    // ---------------------------------------------------------------- steam engine (Oritech SteamEngineEntity, neo amounts)
    public float steamSpeed;

    private boolean slaved() { return master != null && !master.isInvalid() && world.getTotalWorldTime() - masterBeat <= 100; }

    private void tickSteamEngine() {
        FluidTank steam = tanks[0], water = tanks[1];
        boolean slave = slaved(), has = steam.getFluidAmount() > 0;
        if (!slave && has && world.getTotalWorldTime() % 80 == 0) setupMaster();
        if (slave) {
            if (master.working) lastWorked = world.getTotalWorldTime();
            steamSpeed = master.steamSpeed;
        } else if (has && water.getFluidAmount() < water.getCapacity()) {
            Recipes.MachineRecipe r = null;
            for (Recipes.MachineRecipe x : Recipes.of("steam_engine")) if (x.fluidOk(new FluidStack(steam.getFluid(), Integer.MAX_VALUE))) r = x;
            if (r != null) {
                float sp = steam.getFluidAmount() / (float) steam.getCapacity() * 10;
                int workers = slaves.size() + 1;
                float consumed = Math.max(1, r.fluidAmount * sp * workers * 0.05f), produced = Math.max(1, consumed * 0.9f);
                steam.drainInternal(Math.round(consumed), true);
                water.fillInternal(new FluidStack(FluidRegistry.WATER, Math.round(produced)), true);
                float eff = (float) (0.5f - 0.1966667f * sp + 0.09166667f * sp * sp - 0.0075f * sp * sp * sp) + 0.4f;
                steamRf = Math.round(consumed * eff * def.rfPerTick / 0.05f);
                energy.set(energy.getEnergyStored() + steamRf);
                steamSpeed = sp;
                lastWorked = world.getTotalWorldTime();
                if (world.rand.nextBoolean()) ((WorldServer) world).spawnParticle(EnumParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0.6, 0.6, 0.6, 0);
                markDirty();
            }
        }
        pushEnergy();
    }

    /** engines in a row behind/in front of a running one become its slaves (up to 20 each way) */
    private void setupMaster() {
        slaves.clear();
        for (int dir = -1; dir <= 1; dir += 2)
            for (int i = 1; i <= 20; i++) {
                BlockPos c = pos.add(rotate(new int[]{i * dir, 0, 0}, facing()));
                TileEntity t = world.getTileEntity(c);
                if (t instanceof TileCore && ((TileCore) t).controller != null) t = world.getTileEntity(((TileCore) t).controller);
                if (!(t instanceof TileMachine) || ((TileMachine) t).def != MachineDef.STEAM_ENGINE || !((TileMachine) t).assembled
                        || ((TileMachine) t).tanks[0].getFluidAmount() > 0) break;
                TileMachine s = (TileMachine) t;
                slaves.add(s);
                s.master = this;
                s.masterBeat = world.getTotalWorldTime();
            }
    }

    private void consumeFuel() {
        switch (def.kind) {
            case GEN_BURN: {
                ItemStack f = inv.get(0);
                int t = f.isEmpty() ? 0 : TileEntityFurnace.getItemBurnTime(f);
                if (t <= 0) return;
                ItemStack cont = f.getItem().getContainerItem(f);
                f.shrink(1);
                if (f.isEmpty() && !cont.isEmpty()) inv.set(0, cont);
                progress = maxProgress = burnTime(t);
                break;
            }
            case GEN_RECIPE: {
                Recipes.MachineRecipe r = Recipes.find(def.recipeType, inv, 0, def.in);
                if (r == null) return;
                Recipes.take(r, inv, 0, def.in, true);
                progress = maxProgress = burnTime(r.time);
                break;
            }
            case GEN_FLUID: {
                FluidStack fs = tank.getFluid();
                if (fs == null) return;
                for (Recipes.MachineRecipe r : Recipes.of(def.recipeType)) {
                    if (fs.getFluid().getName().equals(r.fluid) && fs.amount >= r.fluidAmount) {
                        tank.drainInternal(r.fluidAmount, true);
                        progress = maxProgress = burnTime(r.time);
                        return;
                    }
                }
                break;
            }
            default:
        }
        markDirty();
    }

    /** Oritech: recipeTime * speed / efficiency */
    private int burnTime(int t) { return Math.max(1, Math.round(t * speed / efficiency)); }

    /** Generators push to every neighbour of the controller and its cores (Oritech: fixed output faces). */
    private void pushEnergy() {
        int budget = energy.getMaxExtract();
        List<BlockPos> parts = new ArrayList<>(cores);
        parts.add(0, pos);
        for (BlockPos p : parts) {
            for (EnumFacing f : EnumFacing.VALUES) {
                if (budget <= 0 || energy.getEnergyStored() <= 0) return;
                BlockPos n = p.offset(f);
                if (n.equals(pos) || cores.contains(n)) continue;
                budget -= energy.pushTo(world, p, f, budget);
            }
        }
    }

    // ---------------------------------------------------------------- sync / nbt
    public void sync() {
        if (world != null && !world.isRemote) {
            IBlockState s = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, s, s, 3);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound t) {
        super.writeToNBT(t);
        t.setString("def", def.name);
        if (mount != EnumFacing.UP) t.setByte("mount", (byte) mount.getIndex());
        if (frame != null) frame.write(t);
        if (arcane != null) arcane.write(t);
        if (drone != null) drone.write(t);
        if (pole != null) pole.write(t);
        if (augment != null) augment.write(t);
        if (def.kind == MachineDef.Kind.SHRINKER) { t.setLong("shrinkAt", shrinkAt); t.setBoolean("wasRs", wasRedstone); }
        NBTTagList l = new NBTTagList();
        for (int i = 0; i < inv.size(); i++) {
            if (inv.get(i).isEmpty()) continue;
            NBTTagCompound s = inv.get(i).writeToNBT(new NBTTagCompound());
            s.setByte("Slot", (byte) i);
            l.appendTag(s);
        }
        t.setTag("Items", l);
        if (energy instanceof PoleLogic.NetEnergy) { t.setInteger("energy", ((PoleLogic.NetEnergy) energy).superStored()); t.setInteger("shownEnergy", energy.getEnergyStored()); }
        else t.setInteger("energy", energy.getEnergyStored());
        t.setInteger("cap", energy.getMaxEnergyStored());
        t.setInteger("progress", progress);
        t.setInteger("maxProgress", maxProgress);
        t.setBoolean("assembled", assembled);
        t.setLong("deployAt", deployAt);
        NBTTagList c = new NBTTagList();
        for (BlockPos p : cores) {
            NBTTagCompound o = new NBTTagCompound();
            o.setLong("p", p.subtract(pos).toLong());
            c.appendTag(o);
        }
        t.setTag("cores", c);
        for (int i = 0; i < tanks.length; i++) t.setTag("tank" + i, tanks[i].writeToNBT(new NBTTagCompound()));
        if (boilerIn != null) {
            t.setTag("boilerIn", boilerIn.writeToNBT(new NBTTagCompound()));
            t.setTag("boilerOut", boilerOut.writeToNBT(new NBTTagCompound()));
        }
        t.setFloat("speed", speed);
        t.setFloat("efficiency", efficiency);
        t.setFloat("coreQuality", coreQuality);
        t.setInteger("extraCapacity", extraCapacity);
        t.setInteger("extraInsert", extraInsert);
        t.setInteger("chambers", chambers);
        t.setInteger("modules", modules);
        t.setBoolean("fluidAddon", fluidAddon);
        t.setBoolean("boiler", boiler);
        t.setFloat("steamSpeed", steamSpeed);
        t.setInteger("color", color);
        if (laser != null) laser.write(t);
        if (def.kind == MachineDef.Kind.PUMP) {
            t.setBoolean("pumpReady", pumpReady);
            NBTTagList pl = new NBTTagList();
            for (BlockPos p : pumpTargets) pl.appendTag(new net.minecraft.nbt.NBTTagLong(p.toLong()));
            t.setTag("pumpTargets", pl);
        }
        NBTTagList a = new NBTTagList();
        for (BlockPos p : addonPos) {
            NBTTagCompound o = new NBTTagCompound();
            o.setLong("p", p.subtract(pos).toLong());
            a.appendTag(o);
        }
        t.setTag("addons", a);
        return t;
    }

    @Override
    public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t);
        MachineDef d = MachineDef.ALL.get(t.getString("def"));
        // /setblock ... {Items:[..]} (and structure tools) hand over NBT without "def": keep the block's own machine type
        if (d == null) d = def != null ? def : MachineDef.PULVERIZER;
        setDef(d);
        mount = t.hasKey("mount") ? EnumFacing.getFront(t.getByte("mount")) : EnumFacing.UP;
        if (frame != null) frame.read(t, world != null && world.isRemote);
        if (arcane != null) arcane.read(t);
        if (drone != null) drone.read(t, world != null && world.isRemote);
        if (pole != null) pole.read(t);
        if (augment != null) augment.read(t);
        if (def.kind == MachineDef.Kind.SHRINKER) { wasRedstone = t.getBoolean("wasRs"); if (world != null && world.isRemote && t.getLong("shrinkAt") > shrinkAt + 5 && t.hasKey("now")) shrinkAt = world.getTotalWorldTime(); }
        for (int i = 0; i < inv.size(); i++) inv.set(i, ItemStack.EMPTY);
        NBTTagList l = t.getTagList("Items", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound s = l.getCompoundTagAt(i);
            int slot = s.getByte("Slot");
            if (slot < inv.size()) inv.set(slot, new ItemStack(s));
        }
        speed = t.hasKey("speed") ? t.getFloat("speed") : 1;
        efficiency = t.hasKey("efficiency") ? t.getFloat("efficiency") : 1;
        coreQuality = t.hasKey("coreQuality") ? t.getFloat("coreQuality") : 1;
        extraCapacity = t.getInteger("extraCapacity");
        extraInsert = t.getInteger("extraInsert");
        chambers = t.getInteger("chambers");
        modules = t.getInteger("modules");
        fluidAddon = t.getBoolean("fluidAddon");
        boiler = t.getBoolean("boiler");
        steamSpeed = t.getFloat("steamSpeed");
        color = t.hasKey("color") ? t.getInteger("color") : defaultColor();
        if (laser != null) laser.read(t);
        if (def.kind == MachineDef.Kind.PUMP && t.hasKey("pumpTargets")) {
            pumpReady = t.getBoolean("pumpReady");
            pumpTargets = new java.util.ArrayDeque<>();
            NBTTagList pl = t.getTagList("pumpTargets", Constants.NBT.TAG_LONG);
            for (int i = 0; i < pl.tagCount(); i++) pumpTargets.add(BlockPos.fromLong(((net.minecraft.nbt.NBTTagLong) pl.get(i)).getLong()));
        }
        updateEnergyLimits();
        if (def.kind == MachineDef.Kind.ATOMIC && t.hasKey("cap")) energy.setLimits(t.getInteger("cap"), 0, 0);
        if (energy instanceof PoleLogic.NetEnergy) { ((PoleLogic.NetEnergy) energy).load(t.getInteger("energy")); ((PoleLogic.NetEnergy) energy).shown = t.getInteger("shownEnergy"); }
        else energy.set(t.getInteger("energy"));
        addonPos.clear();
        NBTTagList a = t.getTagList("addons", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < a.tagCount(); i++) addonPos.add(BlockPos.fromLong(a.getCompoundTagAt(i).getLong("p")).add(pos));
        progress = t.getInteger("progress");
        maxProgress = t.getInteger("maxProgress");
        assembled = t.getBoolean("assembled");
        deployAt = t.getLong("deployAt");
        cores.clear();
        NBTTagList c = t.getTagList("cores", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < c.tagCount(); i++) cores.add(BlockPos.fromLong(c.getCompoundTagAt(i).getLong("p")).add(pos));
        for (int i = 0; i < tanks.length; i++) {
            String k = t.hasKey("tank" + i) ? "tank" + i : i == 0 && t.hasKey("tank") ? "tank" : null; // "tank" = v0.1 saves
            tanks[i].setFluid(null);
            if (k != null) tanks[i].readFromNBT(t.getCompoundTag(k));
        }
        if (boilerIn != null) {
            boilerIn.setFluid(null); boilerOut.setFluid(null);
            if (t.hasKey("boilerIn")) boilerIn.readFromNBT(t.getCompoundTag("boilerIn"));
            if (t.hasKey("boilerOut")) boilerOut.readFromNBT(t.getCompoundTag("boilerOut"));
        }
        if (t.hasKey("working")) working = t.getBoolean("working");
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound t = writeToNBT(new NBTTagCompound());
        t.removeTag("pumpTargets"); // can be 100k positions, the client never needs them
        t.setBoolean("working", working);
        t.setLong("now", world.getTotalWorldTime());
        return t;
    }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { readFromNBT(pkt.getNbtCompound()); }

    @Override
    public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() { return laser != null || frame != null || pole != null ? INFINITE_EXTENT_AABB : new AxisAlignedBB(pos).grow(3); }

    @Override
    @SideOnly(Side.CLIENT)
    public double getMaxRenderDistanceSquared() { return pole != null ? 512 * 512 : laser != null ? 160 * 160 : 96 * 96; }

    // ---------------------------------------------------------------- capabilities
    public final IItemHandlerModifiable items = new IItemHandlerModifiable() {
        @Override public int getSlots() { return inv.size(); }
        @Override public ItemStack getStackInSlot(int s) { return inv.get(s); }
        @Override public void setStackInSlot(int s, ItemStack st) { inv.set(s, st); markDirty(); }
        @Override public int getSlotLimit(int s) { return 64; }

        @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) {
            if (s >= def.in || st.isEmpty() || !isItemValid(s, st)) return st;
            ItemStack cur = inv.get(s);
            if (!cur.isEmpty() && !ItemHandlerHelper.canItemStacksStack(cur, st)) return st;
            // Recipe machines with several input slots: one slot per ingredient, so a pipe full of coal dust can't fill
            // every slot of the foundry and starve the iron (bigcheck 12-06). Recipes.take draws duplicates from one stack.
            if (cur.isEmpty() && def.in > 1 && isRecipeKind())
                for (int o = 0; o < def.in; o++) if (o != s && ItemHandlerHelper.canItemStacksStack(inv.get(o), st)) return st;
            int room = Math.min(st.getMaxStackSize(), 64) - cur.getCount();
            if (room <= 0) return st;
            int n = Math.min(room, st.getCount());
            if (!sim) {
                if (cur.isEmpty()) inv.set(s, ItemHandlerHelper.copyStackWithSize(st, n));
                else cur.grow(n);
                markDirty();
            }
            return n == st.getCount() ? ItemStack.EMPTY : ItemHandlerHelper.copyStackWithSize(st, st.getCount() - n);
        }

        @Override public ItemStack extractItem(int s, int amount, boolean sim) {
            if (drone != null && s < DroneLogic.CARGO) return rawExtract(s, amount, sim); // landed cargo goes out through pipes
            if (s < def.in) return ItemStack.EMPTY;
            return rawExtract(s, amount, sim);
        }
    };

    public ItemStack rawExtract(int s, int amount, boolean sim) {
        ItemStack cur = inv.get(s);
        if (cur.isEmpty() || amount <= 0) return ItemStack.EMPTY;
        int n = Math.min(amount, cur.getCount());
        ItemStack out = ItemHandlerHelper.copyStackWithSize(cur, n);
        if (!sim) { cur.shrink(n); markDirty(); }
        return out;
    }

    private boolean isRecipeKind() { return def.kind == MachineDef.Kind.PROCESS || def.kind == MachineDef.Kind.ATOMIC; }

    public boolean isItemValid(int slot, ItemStack s) {
        if (slot >= def.in) return false;
        switch (def.kind) {
            case GEN_BURN: return TileEntityFurnace.getItemBurnTime(s) > 0;
            case SMELT: return !Recipes.smelt(s).isEmpty();
            case CHARGER: return s.hasCapability(CapabilityEnergy.ENERGY, null) || net.minecraftforge.fluids.FluidUtil.getFluidHandler(s) != null;
            case STORAGE: return s.hasCapability(CapabilityEnergy.ENERGY, null) || s.getItem() == Item.getByNameOrId(Oritech.MODID + ":overcharged_crystal");
            case ENCHANTER: case AUGMENTER: return true;
            case DRONE: return slot < DroneLogic.CARGO ? drone.incoming == null : s.getItem() instanceof com.pride.oritech.ItemDesignator;
            case CATALYST: return slot != 0 || s.getItem() == net.minecraft.init.Items.ENCHANTED_BOOK;
            case FRAME: return def == MachineDef.PLACER ? s.getItem() instanceof net.minecraft.item.ItemBlock : s.getItem() == net.minecraft.init.Items.DYE && s.getMetadata() == 15;
            default:
                for (Recipes.MachineRecipe r : Recipes.of(def.recipeType)) for (Recipes.Ing i : r.inputs) if (i.test(s)) return true;
                if (!activeType().equals(def.recipeType)) // centrifuge with fluid addon also takes the fluid recipes' items
                    for (Recipes.MachineRecipe r : Recipes.of(activeType())) for (Recipes.Ing i : r.inputs) if (i.test(s)) return true;
                return false;
        }
    }

    /** has fluid access right now (tanks, boiler addon, or a refinery module over a refinery) */
    public boolean hasFluids() {
        if (def == MachineDef.REFINERY_MODULE) return assembled && refinery() != null;
        return tanksActive() || boiler;
    }

    /** Fill goes to the input tank (or boiler water); drain takes from the outputs (or boiler steam), like Oritech InOut storages. */
    public final IFluidHandler fluids = new IFluidHandler() {
        List<FluidTank> outs() {
            List<FluidTank> l = new ArrayList<>();
            if (def == MachineDef.REFINERY_MODULE) {
                TileMachine r = refinery();
                if (r != null) l.add(r.tanks[r.pos.getY() + 2 == pos.getY() ? 2 : 3]);
                return l;
            }
            if (boiler) l.add(boilerOut);
            if (def.kind == MachineDef.Kind.PUMP || def.kind == MachineDef.Kind.CHARGER) { l.add(tank); return l; }
            if (tanksActive()) for (int i = 1; i < tanks.length && (def != MachineDef.REFINERY || i == 1); i++) l.add(tanks[i]);
            return l;
        }

        @Override public IFluidTankProperties[] getTankProperties() {
            List<IFluidTankProperties> p = new ArrayList<>();
            if (def.kind == MachineDef.Kind.PUMP || def.kind == MachineDef.Kind.CHARGER) {
                p.add(new FluidTankProperties(tank.getFluid(), tank.getCapacity(), def.kind == MachineDef.Kind.CHARGER, true));
                return p.toArray(new IFluidTankProperties[0]);
            }
            if (frame != null && tank != null) { p.add(new FluidTankProperties(tank.getFluid(), tank.getCapacity(), true, false)); return p.toArray(new IFluidTankProperties[0]); }
            if (tanksActive() && def != MachineDef.REFINERY_MODULE) p.add(new FluidTankProperties(tank.getFluid(), tank.getCapacity(), true, false));
            if (boiler) p.add(new FluidTankProperties(boilerIn.getFluid(), boilerIn.getCapacity(), true, false));
            for (FluidTank t : outs()) p.add(new FluidTankProperties(t.getFluid(), t.getCapacity(), false, true));
            return p.toArray(new IFluidTankProperties[0]);
        }

        @Override public int fill(FluidStack fs, boolean doFill) {
            if (fs == null || def == MachineDef.REFINERY_MODULE || def.kind == MachineDef.Kind.PUMP) return 0;
            if (def.kind == MachineDef.Kind.CHARGER) return tank.fill(fs, doFill);
            if (frame != null) return tank != null && frame.acceptsFluid(fs.getFluid()) ? tank.fill(fs, doFill) : 0;
            if (drone != null) return fluidAddon ? tank.fill(fs, doFill) : 0;
            if (boiler && fs.getFluid() == FluidRegistry.WATER) return boilerIn.fill(fs, doFill);
            if (!acceptsFluid(fs.getFluid())) return 0;
            return tank.fill(fs, doFill);
        }

        @Override public FluidStack drain(FluidStack fs, boolean doDrain) {
            if (fs == null) return null;
            for (FluidTank t : outs()) if (fs.isFluidEqual(t.getFluid())) return t.drainInternal(fs.amount, doDrain);
            return null;
        }

        @Override public FluidStack drain(int max, boolean doDrain) {
            for (FluidTank t : outs()) if (t.getFluidAmount() > 0) return t.drainInternal(max, doDrain);
            return null;
        }
    };

    @Override
    public boolean hasCapability(Capability<?> cap, EnumFacing f) {
        if (def == null) return super.hasCapability(cap, f);
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return hasFluids();
        if (def == MachineDef.REFINERY_MODULE) return super.hasCapability(cap, f);
        if (cap == CapabilityEnergy.ENERGY) return !laserPowered();
        if (cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return true;
        return super.hasCapability(cap, f);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> cap, EnumFacing f) {
        if (def == null) return super.getCapability(cap, f);
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return hasFluids() ? (T) fluids : null;
        if (def == MachineDef.REFINERY_MODULE) return super.getCapability(cap, f);
        if (cap == CapabilityEnergy.ENERGY && laserPowered()) return null;
        if (cap == CapabilityEnergy.ENERGY)
            return (T) (def.kind != MachineDef.Kind.STORAGE || f == null ? energy : f == facing() ? storageOut : storageIn);
        if (cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return (T) items;
        return super.getCapability(cap, f);
    }

    // ---------------------------------------------------------------- animation (client)
    private static final java.util.Set<String> HAS_DEPLOY = new java.util.HashSet<>(java.util.Arrays.asList(
            "assembler_block", "bio_generator_block", "centrifuge_block", "foundry_block", "fragment_forge_block", "lava_generator_block", "powered_furnace_block",
            "refinery_block", "refinery_module_block", "fuel_generator_block", "cooler_block", "steam_engine_block", "big_solar_panel_block",
            "laser_arm_block", "deep_drill_block", "atomic_forge_block", "drone_port_block", "shrinker_block", "augment_application_block"));

    @Override
    public void registerControllers(AnimationData data) {
        AnimationController<TileMachine> c = new AnimationController<>(this, "main", 0, this::predicate);
        c.registerSoundListener(e -> {
            if (!OriConfig.client.machineSounds) return;
            String[] p = e.sound.split("\\|");
            SoundEvent ev = SoundEvent.REGISTRY.getObject(new ResourceLocation(p[0]));
            if (ev == null) return;
            float vol = p.length > 1 ? Float.parseFloat(p[1]) : 1f, pitch = p.length > 2 ? Float.parseFloat(p[2]) : 1f;
            world.playSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, ev, SoundCategory.BLOCKS, vol * 0.6f, pitch, false);
        });
        data.addAnimationController(c);
    }

    private PlayState predicate(AnimationEvent<TileMachine> e) {
        AnimationController<?> c = e.getController();
        if (def == null || world == null) return PlayState.STOP;
        if (def.isMultiblock() && !assembled) {
            c.animationSpeed = 1;
            c.setAnimation(new AnimationBuilder().addAnimation("packaged", true));
            return PlayState.CONTINUE;
        }
        long since = world.getTotalWorldTime() - deployAt;
        if (!working && OriConfig.client.deployAnimations && HAS_DEPLOY.contains(def.name) && since >= 0 && since < 200) {
            c.animationSpeed = 1;
            c.setAnimation(new AnimationBuilder().addAnimation("deploy", false).addAnimation("idle", true));
            return PlayState.CONTINUE;
        }
        if (def.kind == MachineDef.Kind.SHRINKER && world.getTotalWorldTime() - shrinkAt < 60) {
            c.animationSpeed = 1;
            c.setAnimation(new AnimationBuilder().addAnimation("work", false));
            return PlayState.CONTINUE;
        }
        if (drone != null && !"idle".equals(drone.anim) && world.getTotalWorldTime() - drone.animAt < (drone.anim.equals("takeoff") ? 270 : 246)) {
            c.animationSpeed = 1;
            c.setAnimation(new AnimationBuilder().addAnimation(drone.anim, false));
            return PlayState.CONTINUE;
        }
        if (arcane != null) { // Oritech enchanter / catalyst triggered animations
            c.animationSpeed = 1;
            c.setAnimation(new AnimationBuilder().addAnimation(arcane.anim, !"unpowered".equals(arcane.anim)));
            return PlayState.CONTINUE;
        }
        if (def.kind == MachineDef.Kind.GEN_SOLAR) {
            // Oritech: folds at night / without sky light, unfolds at day ("folded" = fold's last frame, made by convert.py)
            c.animationSpeed = 1;
            if (!sunUp()) c.setAnimation(new AnimationBuilder().addAnimation("fold", false).addAnimation("folded", true));
            else c.setAnimation(new AnimationBuilder().addAnimation("unfold", false).addAnimation("idle", true));
            return PlayState.CONTINUE;
        }
        if (working) {
            int recipe = maxProgress > 0 && !def.isGenerator() ? maxProgress : def.animTicks;
            if (def.kind == MachineDef.Kind.GEN_STEAM) c.animationSpeed = Math.max(0.3, Math.min(3, steamSpeed / 4));
            else c.animationSpeed = def.isGenerator() ? 1 / Math.max(0.25, speed) : Math.max(0.2, Math.min(4, (double) def.animTicks / recipe * 0.99));
            c.setAnimation(new AnimationBuilder().addAnimation("working", true));
        } else {
            c.animationSpeed = 1;
            c.setAnimation(new AnimationBuilder().addAnimation("idle", true));
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimationFactory getFactory() { return factory; }
}
