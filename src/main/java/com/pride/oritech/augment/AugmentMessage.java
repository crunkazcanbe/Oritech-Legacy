package com.pride.oritech.augment;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** server -> client: the player's installed / disabled augments (bit = augment index), for client-side movement augments */
public class AugmentMessage implements IMessage {
    public static int clientInstalled, clientDisabled;
    int installed, disabled;

    public AugmentMessage() {}
    public AugmentMessage(int i, int d) { installed = i; disabled = d; }

    @Override public void fromBytes(ByteBuf b) { installed = b.readInt(); disabled = b.readInt(); }
    @Override public void toBytes(ByteBuf b) { b.writeInt(installed); b.writeInt(disabled); }

    public static boolean[] clientEnabled() {
        boolean[] r = new boolean[32];
        for (int i = 0; i < 32; i++) r[i] = (clientInstalled >> i & 1) != 0 && (clientDisabled >> i & 1) == 0;
        return r;
    }

    public static class Handler implements IMessageHandler<AugmentMessage, IMessage> {
        @Override public IMessage onMessage(AugmentMessage m, MessageContext ctx) { clientInstalled = m.installed; clientDisabled = m.disabled; return null; }
    }
}
