package com.pride.oritech.gui;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Screen button -> open container's enchantItem(player, id) with a full int (the vanilla CPacketEnchantItem sends a byte, too
 * small for augment indexes, modded enchantment ids and the reactor warning threshold).
 */
public class ButtonMessage implements IMessage {
    int window, id;

    public ButtonMessage() {}

    ButtonMessage(int window, int id) { this.window = window; this.id = id; }

    @Override public void fromBytes(ByteBuf b) { window = b.readInt(); id = b.readInt(); }
    @Override public void toBytes(ByteBuf b) { b.writeInt(window); b.writeInt(id); }

    public static class Handler implements IMessageHandler<ButtonMessage, IMessage> {
        @Override
        public IMessage onMessage(ButtonMessage m, MessageContext ctx) {
            EntityPlayerMP p = ctx.getServerHandler().player;
            p.getServerWorld().addScheduledTask(() -> {
                if (p.openContainer.windowId != m.window || p.isSpectator()) return;
                p.openContainer.enchantItem(p, m.id);
                p.openContainer.detectAndSendChanges();
            });
            return null;
        }
    }
}
