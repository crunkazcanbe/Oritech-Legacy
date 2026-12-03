package com.pride.oritech.tools;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Oritech LaserPlayerUsePacket: the client holds attack with a mining-mode portable laser this tick */
public class LaserUseMessage implements IMessage {
    @Override public void fromBytes(ByteBuf b) {}
    @Override public void toBytes(ByteBuf b) {}

    public static class Handler implements IMessageHandler<LaserUseMessage, IMessage> {
        @Override public IMessage onMessage(LaserUseMessage m, MessageContext ctx) {
            net.minecraft.entity.player.EntityPlayerMP p = ctx.getServerHandler().player;
            p.getServerWorld().addScheduledTask(() -> ItemPortableLaser.onUseTick(p));
            return null;
        }
    }
}
