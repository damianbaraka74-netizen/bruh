package com.example.arenashowdown.net;

import com.example.arenashowdown.match.MatchManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server request. The client never sends results, teams or rewards, only intents;
 * every action is validated in MatchManager.handleAction.
 */
public class ActionPacket {
    public final String action;
    public final String arg;
    public final int value;

    public ActionPacket(String action, String arg, int value) {
        this.action = action;
        this.arg = arg;
        this.value = value;
    }

    public ActionPacket(String action) {
        this(action, "", 0);
    }

    public void encode(FriendlyByteBuf b) {
        b.writeUtf(action, 32);
        b.writeUtf(arg, 128);
        b.writeVarInt(value);
    }

    public static ActionPacket decode(FriendlyByteBuf b) {
        return new ActionPacket(b.readUtf(32), b.readUtf(128), b.readVarInt());
    }

    public static void handle(ActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        ServerPlayer sender = c.getSender();
        c.enqueueWork(() -> {
            if (sender != null) MatchManager.get().handleAction(sender, msg);
        });
        c.setPacketHandled(true);
    }
}
