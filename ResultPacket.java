package com.example.arenashowdown.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Server -> client end-of-match results. */
public class ResultPacket {
    public int winner = -1, myTeam = -1, red, blue, xpGain, newLevel = 1;
    public final List<Row> rows = new ArrayList<>();

    public void encode(FriendlyByteBuf b) {
        b.writeVarInt(winner + 1);
        b.writeVarInt(myTeam + 1);
        b.writeVarInt(red);
        b.writeVarInt(blue);
        b.writeVarInt(xpGain);
        b.writeVarInt(newLevel);
        b.writeVarInt(rows.size());
        for (Row r : rows) r.write(b);
    }

    public static ResultPacket decode(FriendlyByteBuf b) {
        ResultPacket p = new ResultPacket();
        p.winner = b.readVarInt() - 1;
        p.myTeam = b.readVarInt() - 1;
        p.red = b.readVarInt();
        p.blue = b.readVarInt();
        p.xpGain = b.readVarInt();
        p.newLevel = b.readVarInt();
        int n = Math.min(64, b.readVarInt());
        for (int i = 0; i < n; i++) p.rows.add(Row.read(b));
        return p;
    }

    public static void handle(ResultPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.example.arenashowdown.client.ClientHooks.handleResult(msg)));
        c.setPacketHandled(true);
    }
}
