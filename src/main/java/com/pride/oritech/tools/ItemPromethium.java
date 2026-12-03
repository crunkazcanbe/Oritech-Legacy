package com.pride.oritech.tools;

import com.google.common.collect.Multimap;
import com.pride.oritech.tile.TileMachine;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Enchantments;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.PlayState;
import software.bernie.geckolib3.core.builder.AnimationBuilder;
import software.bernie.geckolib3.core.controller.AnimationController;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;

import java.util.*;

/**
 * Oritech PromethiumPickaxeItem / PromethiumAxeItem: tier speed 24, +5 damage bonus, 10,000 uses but unbreakable, +2 reach.
 * Pickaxe: sneak + right click toggles area (3x3 facing the clicked side, sneaking mines one) / silk touch mode.
 * Axe: sneak while chopping fells the whole tree (8 blocks per tick).
 */
public class ItemPromethium extends Item implements IAnimatable {
    static final UUID REACH = UUID.fromString("4b0f4e0e-7f43-4b55-9c1b-5d3d8c7b1a02");
    public final boolean axe;
    private final AnimationFactory factory = new AnimationFactory(this);
    /** Oritech PromethiumAxeItem.pendingBlocks */
    static final Deque<Object[]> PENDING = new ArrayDeque<>();

    public ItemPromethium(boolean axe) {
        this.axe = axe;
        setMaxStackSize(1);
        setFull3D();
        setHarvestLevel(axe ? "axe" : "pickaxe", 4);
        if (!axe) setHarvestLevel("shovel", 4); // Oritech DRILL_MINEABLE = pickaxe + shovel blocks
    }

    @Override public EnumRarity getRarity(ItemStack s) { return EnumRarity.EPIC; }
    @Override public boolean isEnchantable(ItemStack s) { return true; }
    @Override public int getItemEnchantability() { return 28; }

    boolean effective(IBlockState st) {
        String t = st.getBlock().getHarvestTool(st);
        if (t != null) return axe ? t.equals("axe") : t.equals("pickaxe") || t.equals("shovel");
        net.minecraft.block.material.Material m = st.getMaterial();
        if (axe) return m == net.minecraft.block.material.Material.WOOD || m == net.minecraft.block.material.Material.PLANTS || m == net.minecraft.block.material.Material.GOURD;
        return m == net.minecraft.block.material.Material.ROCK || m == net.minecraft.block.material.Material.IRON || m == net.minecraft.block.material.Material.ANVIL
                || m == net.minecraft.block.material.Material.GROUND || m == net.minecraft.block.material.Material.GRASS || m == net.minecraft.block.material.Material.SAND;
    }

    @Override public float getDestroySpeed(ItemStack s, IBlockState st) { return effective(st) ? 24 : 1; }
    @Override public boolean canHarvestBlock(IBlockState st, ItemStack s) { return effective(st); }

    @Override
    public Multimap<String, AttributeModifier> getAttributeModifiers(EntityEquipmentSlot slot, ItemStack s) {
        Multimap<String, AttributeModifier> m = super.getAttributeModifiers(slot, s);
        if (slot == EntityEquipmentSlot.MAINHAND) {
            m.put(SharedMonsterAttributes.ATTACK_DAMAGE.getName(), new AttributeModifier(ATTACK_DAMAGE_MODIFIER, "Tool modifier", (axe ? 12 : 3) + 5, 0));
            m.put(SharedMonsterAttributes.ATTACK_SPEED.getName(), new AttributeModifier(ATTACK_SPEED_MODIFIER, "Tool modifier", axe ? -2.1 : -2.4, 0));
            m.put(EntityPlayer.REACH_DISTANCE.getName(), new AttributeModifier(REACH, "Promethium reach", 2, 0));
        }
        return m;
    }

    public static boolean area(ItemStack s) { return s.hasTagCompound() && s.getTagCompound().getBoolean("aoe"); }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World w, EntityPlayer p, EnumHand hand) {
        ItemStack s = p.getHeldItem(hand);
        if (!axe && !w.isRemote && p.isSneaking()) {
            if (!s.hasTagCompound()) s.setTagCompound(new NBTTagCompound());
            s.getTagCompound().setBoolean("aoe", !area(s));
            p.sendMessage(new TextComponentTranslation(area(s) ? "message.oritech.tool_mode.area_effect" : "message.oritech.tool_mode.silk_touch"));
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, s);
    }

    /** Oritech preMine (BlockEvent.BreakEvent): pickaxe area = 8 extra blocks, silk mode = drop the block itself */
    public static void onBreak(net.minecraftforge.event.world.BlockEvent.BreakEvent e) {
        EntityPlayer p = e.getPlayer();
        ItemStack s = p.getHeldItemMainhand();
        if (!(s.getItem() instanceof ItemPromethium) || p.world.isRemote || BUSY.get()) return;
        ItemPromethium it = (ItemPromethium) s.getItem();
        World w = e.getWorld();
        if (it.axe) {
            if (p.isSneaking() && w.getBlockState(e.getPos().up()).getBlock().isWood(w, e.getPos().up()))
                for (BlockPos b : TileMachine.treeAt(e.getPos().up(), w)) PENDING.add(new Object[]{w, b});
            return;
        }
        if (area(s)) {
            if (p.isSneaking()) return;
            RayTraceResult hit = p.rayTrace(p.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue(), 1);
            if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) return;
            EnumFacing side = hit.sideHit;
            EnumFacing a = EnumFacing.EAST, b = EnumFacing.NORTH;
            if (side.getAxis() == EnumFacing.Axis.Z) { a = EnumFacing.UP; b = EnumFacing.EAST; }
            else if (side.getAxis() == EnumFacing.Axis.X) { a = EnumFacing.UP; b = EnumFacing.NORTH; }
            BUSY.set(true);
            try {
                for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                    if (x == 0 && z == 0) continue;
                    BlockPos o = e.getPos().offset(a, x).offset(b, z);
                    IBlockState st = w.getBlockState(o);
                    if (!it.effective(st) || st.getBlockHardness(w, o) < 0 || !w.isBlockModifiable(p, o)) continue;
                    if (net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.world.BlockEvent.BreakEvent(w, o, st, p))) continue;
                    st.getBlock().harvestBlock(w, p, o, st, w.getTileEntity(o), s);
                    w.playEvent(2001, o, net.minecraft.block.Block.getStateId(st));
                    w.setBlockToAir(o);
                }
            } finally { BUSY.set(false); }
        } else if (EnchantmentHelper.getEnchantmentLevel(Enchantments.SILK_TOUCH, s) == 0) {
            IBlockState st = e.getState();
            if (st.getBlock().canSilkHarvest(w, e.getPos(), st, p)) {
                Item ib = Item.getItemFromBlock(st.getBlock());
                if (ib != net.minecraft.init.Items.AIR) {
                    e.setCanceled(true);
                    w.setBlockToAir(e.getPos());
                    w.playEvent(2001, e.getPos(), net.minecraft.block.Block.getStateId(st));
                    w.spawnEntity(new EntityItem(w, e.getPos().getX() + 0.5, e.getPos().getY() + 0.5, e.getPos().getZ() + 0.5,
                            new ItemStack(ib, 1, ib.getHasSubtypes() ? st.getBlock().getMetaFromState(st) : 0)));
                }
            }
        }
    }

    static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);

    /** Oritech processPendingBlocks: 8 leaves / 1 log per tick, soul fire sparks */
    public static void tick(World w) {
        for (int i = 0; i < 8 && !PENDING.isEmpty(); i++) {
            Object[] c = PENDING.peekFirst();
            if (c[0] != w) return;
            PENDING.pollFirst();
            BlockPos p = (BlockPos) c[1];
            IBlockState st = w.getBlockState(p);
            boolean log = st.getBlock().isWood(w, p);
            if (!log && !st.getBlock().isLeaves(st, w, p)) return;
            NonNullList<ItemStack> drops = NonNullList.create();
            st.getBlock().getDrops(drops, w, p, st, 0);
            w.setBlockToAir(p);
            for (ItemStack d : drops) w.spawnEntity(new EntityItem(w, p.getX(), p.getY(), p.getZ(), d));
            w.playEvent(2001, p, net.minecraft.block.Block.getStateId(st));
            ((WorldServer) w).spawnParticle(EnumParticleTypes.FLAME, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 4, 0.6, 0.6, 0.6, 0d);
            if (log) break;
        }
    }

    @Override
    public void registerControllers(AnimationData data) {
        if (axe) return;
        data.addAnimationController(new AnimationController<>(this, "mode", 0, e -> {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            boolean a = mc.player != null && area(mc.player.getHeldItemMainhand());
            e.getController().setAnimation(new AnimationBuilder().addAnimation(a ? "area" : "silk_touch", true));
            return PlayState.CONTINUE;
        }));
    }

    @Override public AnimationFactory getFactory() { return factory; }

    @Override
    public void addInformation(ItemStack s, World w, List<String> tip, ITooltipFlag f) {
        if (!axe) tip.add(TextFormatting.GOLD + I18n.translateToLocal(area(s) ? "tooltip.oritech.tool_mode.area_range.area" : "tooltip.oritech.tool_mode.area_range.single"));
        tip.add(TextFormatting.DARK_GRAY + I18n.translateToLocal(axe ? "tooltip.oritech.promethium_axe" : "tooltip.oritech.promethium_pick"));
    }
}
