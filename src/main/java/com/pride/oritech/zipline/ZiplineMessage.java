package com.pride.oritech.zipline;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** Oritech ZiplinePlayerUsePacket: sent every tick while riding a cable - no fall damage, no "flying is not enabled" kick. */
public class ZiplineMessage implements IMessage {
    @Override public void fromBytes(ByteBuf b) {}
    @Override public void toBytes(ByteBuf b) {}

    public static class Handler implements IMessageHandler<ZiplineMessage, IMessage> {
        @Override
        public IMessage onMessage(ZiplineMessage m, MessageContext ctx) {
            EntityPlayerMP p = ctx.getServerHandler().player;
            p.getServerWorld().addScheduledTask(() -> {
                p.fallDistance = 0;
                try {
                    ReflectionHelper.setPrivateValue(net.minecraft.network.NetHandlerPlayServer.class, p.connection, 0, "floatingTickCount", "field_147365_f");
                } catch (RuntimeException ignored) {}
            });
            return null;
        }
    }
}
