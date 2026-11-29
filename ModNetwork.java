package com.example.arenashowdown.net;

import com.example.arenashowdown.ArenaShowdown;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetwork {
    public static final String VERSION = "2";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ArenaShowdown.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    public static final int PAGE_MAIN = 0, PAGE_ARSENAL = 1, PAGE_LOADOUT = 2, PAGE_TEAM = 3,
            PAGE_SCORES = 4, PAGE_SETTINGS = 5, PAGE_RESULTS = 6, PAGE_PAUSE = 7;

    private ModNetwork() {
    }

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(ActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ActionPacket::encode).decoder(ActionPacket::decode).consumerMainThread(ActionPacket::handle).add();
        CHANNEL.messageBuilder(StatePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(StatePacket::encode).decoder(StatePacket::decode).consumerMainThread(StatePacket::handle).add();
        CHANNEL.messageBuilder(ResultPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ResultPacket::encode).decoder(ResultPacket::decode).consumerMainThread(ResultPacket::handle).add();
        CHANNEL.messageBuilder(CatalogPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CatalogPacket::encode).decoder(CatalogPacket::decode).consumerMainThread(CatalogPacket::handle).add();
        CHANNEL.messageBuilder(OpenPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(OpenPacket::encode).decoder(OpenPacket::decode).consumerMainThread(OpenPacket::handle).add();
    }

    public static void sendTo(ServerPlayer player, Object msg) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }

    public static void sendToServer(Object msg) {
        CHANNEL.sendToServer(msg);
    }
}
