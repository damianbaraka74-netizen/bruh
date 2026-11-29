package com.example.arenashowdown.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;

/** Server -> client list of weapon keys that really exist on this server (so menus never show missing items). */
public class CatalogPacket {
    public final Set<String> keys;

    public CatalogPacket(Set<String> keys) {
        this.keys = keys;
    }

    public void encode(FriendlyByteBuf b) {
        b.writeVarInt(keys.size());
        for (String k : keys) b.writeUtf(k, 128);
    }

    public static CatalogPacket decode(FriendlyByteBuf b) {
        int n = Math.min(1024, b.readVarInt());
        Set<String> keys = new LinkedHashSet<>();
        for (int i = 0; i < n; i++) keys.add(b.readUtf(128));
        return new CatalogPacket(keys);
    }

    public static void handle(CatalogPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.example.arenashowdown.client.ClientHooks.handleCatalog(msg)));
        c.setPacketHandled(true);
    }
}
