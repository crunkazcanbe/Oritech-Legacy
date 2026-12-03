package com.pride.oritech.armor;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** Oritech JetpackUsageUpdatePacket: the client flew, store its new energy / fuel on the worn jetpack. */
public class JetpackMessage implements IMessage {
    int energy, fuel;

    public JetpackMessage() {}
    public JetpackMessage(int energy, int fuel) { this.energy = energy; this.fuel = fuel; }

    @Override public void fromBytes(ByteBuf b) { energy = b.readInt(); fuel = b.readInt(); }
    @Override public void toBytes(ByteBuf b) { b.writeInt(energy); b.writeInt(fuel); }

    public static class Handler implements IMessageHandler<JetpackMessage, IMessage> {
        @Override
        public IMessage onMessage(JetpackMessage m, MessageContext ctx) {
            EntityPlayerMP p = ctx.getServerHandler().player;
            p.getServerWorld().addScheduledTask(() -> {
                ItemStack s = p.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
                if (!(s.getItem() instanceof ItemJetpack)) return;
                // only ever lower the stored amounts (a client cannot charge itself)
                Energy.set(s, Math.min(Energy.get(s), m.energy));
                ItemJetpack.setFuel(s, Math.min(ItemJetpack.fuel(s), m.fuel));
                try { // Oritech: aboveGroundTickCount = 0, so servers without allow-flight do not kick
                    ReflectionHelper.setPrivateValue(net.minecraft.network.NetHandlerPlayServer.class, p.connection, 0, "floatingTickCount", "field_147365_f");
                } catch (RuntimeException ignored) {}
            });
            return null;
        }
    }
}
