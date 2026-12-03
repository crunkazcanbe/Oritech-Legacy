package com.pride.oritech;

import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import java.util.ArrayList;
import java.util.List;

/** Oritech LastEventPacket + ParticleRenderTrail in one: accelerator status for the GUI, trail for the renderer, sounds. */
public class AccelMessage implements IMessage {
    public BlockPos pos, eventPos;
    public int event;
    public long speed;
    public float bend;
    public List<Vec3d> trail;

    public AccelMessage() {}
    public AccelMessage(BlockPos pos, int event, long speed, BlockPos eventPos, float bend, List<Vec3d> trail) {
        this.pos = pos; this.event = event; this.speed = speed; this.eventPos = eventPos; this.bend = bend; this.trail = trail;
    }

    @Override public void fromBytes(ByteBuf b) {
        pos = BlockPos.fromLong(b.readLong()); event = b.readByte(); speed = b.readLong(); eventPos = BlockPos.fromLong(b.readLong()); bend = b.readFloat();
        int n = b.readShort();
        if (n >= 0) { trail = new ArrayList<>(); for (int i = 0; i < n; i++) trail.add(new Vec3d(b.readFloat(), b.readFloat(), b.readFloat())); }
    }

    @Override public void toBytes(ByteBuf b) {
        b.writeLong(pos.toLong()); b.writeByte(event); b.writeLong(speed); b.writeLong(eventPos.toLong()); b.writeFloat(bend);
        int n = trail == null ? -1 : Math.min(trail.size(), 2000);
        b.writeShort(n);
        for (int i = 0; i < n; i++) { Vec3d v = trail.get(i); b.writeFloat((float) v.x); b.writeFloat((float) v.y); b.writeFloat((float) v.z); }
    }

    public static class Handler implements IMessageHandler<AccelMessage, IMessage> {
        @Override public IMessage onMessage(AccelMessage m, MessageContext ctx) {
            Oritech.PROXY.accelMessage(m);
            return null;
        }
    }
}
