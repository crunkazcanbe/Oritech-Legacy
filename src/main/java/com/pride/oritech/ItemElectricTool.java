package com.pride.oritech;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.pride.oritech.tile.TileMachine;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/**
 * Oritech hand drill (DrillItem) and chainsaw (ChainsawItem): ElectricToolMaterial (speed 9, netherite tier, +3 damage),
 * 10,000 RF, 512 RF/t charging, RF used per block = hardness x 10. Empty = 10% speed. Sneak + chainsaw on a log = fell the tree.
 */
public class ItemElectricTool extends Item {
    public static final int CAPACITY = 10_000, CHARGE = 512, USE = 10;
    final boolean chainsaw;
    final Set<String> classes;

    public ItemElectricTool(boolean chainsaw) {
        this.chainsaw = chainsaw;
        this.classes = chainsaw ? Collections.singleton("axe") : new java.util.HashSet<>(java.util.Arrays.asList("pickaxe", "shovel"));
        setMaxStackSize(1);
        for (String c : classes) setHarvestLevel(c, 4);
    }

    public static int stored(ItemStack s) { return s.hasTagCompound() ? s.getTagCompound().getInteger("energy") : 0; }

    static void setStored(ItemStack s, int e) {
        if (!s.hasTagCompound()) s.setTagCompound(new NBTTagCompound());
        s.getTagCompound().setInteger("energy", Math.max(0, Math.min(CAPACITY, e)));
    }

    boolean effective(IBlockState st) {
        String tool = st.getBlock().getHarvestTool(st);
        if (tool != null && classes.contains(tool)) return true;
        Material m = st.getMaterial();
        if (chainsaw) return m == Material.WOOD || m == Material.LEAVES || m == Material.PLANTS || m == Material.VINE || m == Material.GOURD || st.getBlock() == Blocks.WEB;
        return m == Material.ROCK || m == Material.IRON || m == Material.ANVIL || m == Material.GROUND || m == Material.GRASS || m == Material.SAND
                || m == Material.SNOW || m == Material.CRAFTED_SNOW || m == Material.CLAY || m == Material.GLASS || m == Material.PACKED_ICE || m == Material.ICE;
    }

    @Override
    public float getDestroySpeed(ItemStack s, IBlockState st) {
        if (!effective(st)) return 1;
        float speed = st.getBlock() == Blocks.WEB ? 15 : 9;
        float hardness;
        try { hardness = st.getBlock().getBlockHardness(st, null, BlockPos.ORIGIN); } catch (RuntimeException e) { hardness = 1; }
        boolean enough = stored(s) >= hardness * USE;
        return speed * (enough ? 1 : 0.1f);
    }

    @Override
    public boolean canHarvestBlock(IBlockState st, ItemStack s) { return effective(st); }

    @Override
    public boolean onBlockDestroyed(ItemStack s, World w, IBlockState st, BlockPos pos, EntityLivingBase miner) {
        if (!(miner instanceof EntityPlayer) || w.isRemote) return true;
        int amount = (int) Math.min(st.getBlockHardness(w, pos) * USE, stored(s));
        if (!((EntityPlayer) miner).capabilities.isCreativeMode) setStored(s, stored(s) - amount);
        // Oritech chainsawTreeCutting: sneak-mining a log fells the tree above it
        if (chainsaw && miner.isSneaking() && amount > 0) {
            BlockPos up = pos.up();
            Deque<BlockPos> tree = TileMachine.treeAt(up, w);
            int extra = tree.size() * USE / 2;
            for (BlockPos b : tree) {
                if (stored(s) <= 0) break;
                IBlockState bs = w.getBlockState(b);
                NonNullList<ItemStack> drops = NonNullList.create();
                bs.getBlock().getDrops(drops, w, b, bs, 0);
                w.playEvent(2001, b, net.minecraft.block.Block.getStateId(bs));
                w.setBlockToAir(b);
                for (ItemStack d : drops) net.minecraft.block.Block.spawnAsEntity(w, pos, d);
            }
            if (!((EntityPlayer) miner).capabilities.isCreativeMode) setStored(s, stored(s) - extra);
        }
        return true;
    }

    @Override
    public boolean hitEntity(ItemStack s, EntityLivingBase target, EntityLivingBase attacker) { return true; }

    @Override
    @SuppressWarnings("deprecation")
    public Multimap<String, AttributeModifier> getItemAttributeModifiers(EntityEquipmentSlot slot) {
        Multimap<String, AttributeModifier> m = HashMultimap.create();
        if (slot == EntityEquipmentSlot.MAINHAND) {
            // Oritech: AxeItem.createAttributes(5, -2.4) / PickaxeItem.createAttributes(1, -2.4) on a +3 material
            m.put(SharedMonsterAttributes.ATTACK_DAMAGE.getName(), new AttributeModifier(ATTACK_DAMAGE_MODIFIER, "Tool modifier", chainsaw ? 8 : 4, 0));
            m.put(SharedMonsterAttributes.ATTACK_SPEED.getName(), new AttributeModifier(ATTACK_SPEED_MODIFIER, "Tool modifier", -2.4, 0));
        }
        return m;
    }

    @Override public int getItemEnchantability() { return 22; }
    @Override public boolean isEnchantable(ItemStack s) { return true; }
    @Override public boolean showDurabilityBar(ItemStack s) { return true; }
    @Override public double getDurabilityForDisplay(ItemStack s) { return 1 - stored(s) / (double) CAPACITY; }
    @Override public int getRGBDurabilityForDisplay(ItemStack s) { return 0xff7007; }
    @Override public boolean shouldCauseReequipAnimation(ItemStack a, ItemStack b, boolean slotChanged) { return slotChanged || a.getItem() != b.getItem(); }
    @Override public boolean shouldCauseBlockBreakReset(ItemStack a, ItemStack b) { return a.getItem() != b.getItem(); }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack s, @Nullable World w, List<String> tip, ITooltipFlag f) {
        tip.add(TextFormatting.GOLD + I18n.format("tooltip.oritech.energy_indicator", stored(s), CAPACITY));
        if (chainsaw) tip.add(TextFormatting.DARK_GRAY + I18n.format("tooltip.oritech.promethium_axe"));
    }

    @Override
    public ICapabilityProvider initCapabilities(ItemStack s, @Nullable NBTTagCompound nbt) {
        return new ICapabilityProvider() {
            final IEnergyStorage e = new IEnergyStorage() {
                public int receiveEnergy(int max, boolean sim) {
                    int n = Math.min(CAPACITY - stored(s), Math.min(CHARGE, max));
                    if (!sim && n > 0) setStored(s, stored(s) + n);
                    return n;
                }
                public int extractEnergy(int max, boolean sim) { return 0; }
                public int getEnergyStored() { return stored(s); }
                public int getMaxEnergyStored() { return CAPACITY; }
                public boolean canExtract() { return false; }
                public boolean canReceive() { return true; }
            };
            @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityEnergy.ENERGY; }
            @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(e) : null; }
        };
    }
}
