package com.example.arenashowdown;

import com.example.arenashowdown.bot.ArenaBot;
import com.example.arenashowdown.command.ArenaCommand;
import com.example.arenashowdown.match.MatchManager;
import com.example.arenashowdown.weapons.WeaponCatalog;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Forge-bus (gameplay) events. Everything delegates to MatchManager. */
public class ArenaEvents {
    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent e) {
        ArenaCommand.register(e.getDispatcher());
    }

    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent e) {
        WeaponCatalog.refresh();
        MatchManager.get().init(e.getServer());
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent e) {
        MatchManager.get().shutdown();
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END) MatchManager.get().tick();
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onAttack(LivingAttackEvent e) {
        if (!e.getEntity().level().isClientSide) MatchManager.get().onAttack(e);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onDamage(LivingDamageEvent e) {
        if (!e.getEntity().level().isClientSide) MatchManager.get().onDamage(e);
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) MatchManager.get().onLogout(sp);
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) MatchManager.get().onLogin(sp);
    }

    @SubscribeEvent
    public void onBreak(BlockEvent.BreakEvent e) {
        if (MatchManager.get().isParticipant(e.getPlayer())) e.setCanceled(true);
    }

    @SubscribeEvent
    public void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (MatchManager.get().isParticipant(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public void onToss(ItemTossEvent e) {
        if (MatchManager.get().isParticipant(e.getPlayer())) e.setCanceled(true);
    }

    /** Bots that were not spawned by the current match (e.g. left over from a crash) are removed. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide && e.getEntity() instanceof ArenaBot bot && !bot.matchSpawned) {
            e.setCanceled(true);
        }
    }
}
