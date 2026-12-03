package com.pride.oritech.tile;

import com.pride.oritech.Recipes;
import com.pride.oritech.block.BlockReactor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemStackHandler;

/**
 * Oritech ReactorFuelPortEntity / ReactorAbsorberPortEntity: one input slot. Fuel ports burn reactor recipe items
 * (uranium pellet 4,000 units, plutonium pellet 40,000, small ones a tenth); absorber ports take ice / packed ice (1,000 units).
 */
public class TileReactorPort extends TileEntity {
    public int available, capacity;
    public final ItemStackHandler inv = new ItemStackHandler(1) {
        @Override public boolean isItemValid(int slot, ItemStack s) { return valid(s); }
        @Override public ItemStack insertItem(int slot, ItemStack s, boolean sim) { return valid(s) ? super.insertItem(slot, s, sim) : s; }
        @Override protected void onContentsChanged(int slot) { markDirty(); }
    };

    public boolean fuel() {
        return world != null && world.getBlockState(pos).getBlock() instanceof BlockReactor && ((BlockReactor) world.getBlockState(pos).getBlock()).part == BlockReactor.Part.FUEL_PORT;
    }

    boolean valid(ItemStack s) {
        if (s.isEmpty()) return false;
        if (!fuel()) return s.getItem() == Item.getItemFromBlock(Blocks.ICE) || s.getItem() == Item.getItemFromBlock(Blocks.PACKED_ICE);
        return fuelValue(s) > 0;
    }

    static int fuelValue(ItemStack s) {
        for (Recipes.MachineRecipe r : Recipes.of("reactor")) if (!r.inputs.isEmpty() && r.inputs.get(0).test(s)) return r.time;
        return 0;
    }

    /** fuel port: consumes internal fuel; only loads a new item when not disabled */
    public boolean tryConsumeFuel(int amount, boolean disabled) {
        if (available >= amount) { available -= amount; markDirty(); return true; }
        if (disabled) return false;
        ItemStack in = inv.getStackInSlot(0);
        int cap = fuelValue(in);
        if (in.isEmpty() || cap <= 0) return false;
        capacity = cap;
        available = cap - amount;
        in.shrink(1);
        markDirty();
        net.minecraft.util.SoundEvent e = net.minecraft.util.SoundEvent.REGISTRY.getObject(new net.minecraft.util.ResourceLocation("oritech", "reactor_loading"));
        if (e != null) world.playSound(null, pos, e, net.minecraft.util.SoundCategory.BLOCKS, 0.5f, 0.8f + world.rand.nextFloat() * 0.6f - 0.2f);
        return true;
    }

    /** absorber port: coolant left (loads ice when empty) */
    public int availableCoolant() {
        if (available > 0) return available;
        ItemStack in = inv.getStackInSlot(0);
        if (!valid(in)) return 0;
        capacity = 1000;
        available = 1000;
        in.shrink(1);
        markDirty();
        ((WorldServer) world).spawnParticle(EnumParticleTypes.SNOW_SHOVEL, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 15, 1.2, 1.2, 1.2, 0d);
        return available;
    }

    public void consumeCoolant(int n) {
        if (available < n) return;
        available -= n;
        markDirty();
        if (world.getTotalWorldTime() % 5 == 0) ((WorldServer) world).spawnParticle(EnumParticleTypes.SNOW_SHOVEL, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 1, 1.2, 1.2, 1.2, 0d);
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound t) {
        super.writeToNBT(t); t.setInteger("available", available); t.setInteger("capacity", capacity); t.setTag("inv", inv.serializeNBT()); return t;
    }
    @Override public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t); available = t.getInteger("available"); capacity = t.getInteger("capacity"); inv.deserializeNBT(t.getCompoundTag("inv"));
    }
    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(c, f); }
    @Override @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> c, EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) inv : super.getCapability(c, f); }
    @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }

    /** redstone port state (mode in the tile because facing x mode does not fit in meta) */
    public static class Redstone extends TileEntity {
        public int mode, power;
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setInteger("mode", mode); t.setInteger("power", power); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); mode = t.getInteger("mode"); power = t.getInteger("power"); }
        @Override public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }
        @Override public net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() { return new net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }
        @Override public void onDataPacket(net.minecraft.network.NetworkManager n, net.minecraft.network.play.server.SPacketUpdateTileEntity p) { readFromNBT(p.getNbtCompound()); world.markBlockRangeForRenderUpdate(pos, pos); }
        @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
    }
}
