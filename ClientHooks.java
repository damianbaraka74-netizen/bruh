package com.example.arenashowdown.client;

import com.example.arenashowdown.net.CatalogPacket;
import com.example.arenashowdown.net.ModNetwork;
import com.example.arenashowdown.net.OpenPacket;
import com.example.arenashowdown.net.ResultPacket;
import com.example.arenashowdown.net.StatePacket;
import com.example.arenashowdown.weapons.WeaponCatalog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Client-side packet handlers. Only ever loaded on the client (called through DistExecutor). */
public final class ClientHooks {
    private ClientHooks() {
    }

    public static void handleState(StatePacket s) {
        StatePacket old = ClientState.state;
        ClientState.state = s;
        transitionSounds(old, s);
        if (Minecraft.getInstance().screen instanceof ArenaScreen screen) screen.refresh();
    }

    public static void handleResult(ResultPacket r) {
        ClientState.result = r;
        open(ModNetwork.PAGE_RESULTS);
    }

    public static void handleCatalog(CatalogPacket c) {
        WeaponCatalog.setServerKeys(c.keys);
        if (Minecraft.getInstance().screen instanceof ArenaScreen screen) screen.refresh();
    }

    public static void handleOpen(OpenPacket o) {
        open(o.page);
    }

    public static void open(int page) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ArenaScreen screen) {
            screen.setPage(page);
        } else {
            mc.setScreen(new ArenaScreen(page));
        }
    }

    private static float volume() {
        return ClientPrefs.VOLUME.get() / 100.0F;
    }

    public static void play(Holder<SoundEvent> sound, float pitch) {
        float v = volume();
        if (v > 0.0F) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, v));
    }

    public static void play(SoundEvent sound, float pitch) {
        float v = volume();
        if (v > 0.0F) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, v));
    }

    public static void click() {
        play(SoundEvents.UI_BUTTON_CLICK, 1.0F);
    }

    /** Countdown beeps, fight horn and round / match jingles are played client-side so the volume setting applies. */
    private static void transitionSounds(StatePacket old, StatePacket s) {
        if (s.state == 2 && s.secs != old.secs && s.secs >= 1 && s.secs <= 3) {
            play(SoundEvents.NOTE_BLOCK_PLING, 1.0F);
        }
        if (s.state != old.state) {
            switch (s.state) {
                case 3 -> play(SoundEvents.NOTE_BLOCK_PLING, 2.0F);
                case 4 -> {
                    if (s.lastWinner >= 0 && s.lastWinner == s.myTeam) play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F);
                    else if (s.lastWinner >= 0) play(SoundEvents.NOTE_BLOCK_BASS, 0.6F);
                }
                case 5 -> play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, s.lastWinner == s.myTeam ? 1.2F : 0.7F);
                default -> {
                }
            }
        }
    }
}
