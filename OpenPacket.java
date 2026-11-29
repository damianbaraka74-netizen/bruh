package com.example.arenashowdown.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: open the arena screen on a given page. */
public class OpenPacket {
    public final int page;

    public OpenPacket(int page) {
        this.page = page;
    }

    public void encode(FriendlyByteBuf b) {
        b.writeVarInt(page);
    }

    public static OpenPacket decode(FriendlyByteBuf b) {
        return new OpenPacket(b.readVarInt());
    }

    public static void handle(OpenPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.example.arenashowdown.client.ClientHooks.handleOpen(msg)));
        c.setPacketHandled(true);
    }
}
