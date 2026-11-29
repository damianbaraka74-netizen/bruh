package com.example.arenashowdown.client;

import com.example.arenashowdown.ArenaShowdown;
import com.example.arenashowdown.net.ActionPacket;
import com.example.arenashowdown.net.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge-bus client events: open key and the extra button on the vanilla pause menu. */
@Mod.EventBusSubscriber(modid = ArenaShowdown.MODID, value = Dist.CLIENT)
public final class ClientForgeEvents {
    private ClientForgeEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        while (ClientSetup.OPEN.consumeClick()) {
            if (mc.player == null) continue;
            if (mc.screen instanceof ArenaScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null) {
                ModNetwork.sendToServer(new ActionPacket("sync"));
                ClientHooks.open(ClientState.state.state == 1 ? ModNetwork.PAGE_ARSENAL : ModNetwork.PAGE_MAIN);
            }
        }
    }

    @SubscribeEvent
    public static void onPauseInit(ScreenEvent.Init.Post e) {
        if (e.getScreen() instanceof PauseScreen) {
            e.addListener(Button.builder(Component.literal("ARENA"), b -> {
                ModNetwork.sendToServer(new ActionPacket("sync"));
                ClientHooks.open(ModNetwork.PAGE_PAUSE);
            }).bounds(e.getScreen().width - 108, 8, 100, 20).build());
        }
    }
}
