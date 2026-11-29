package com.example.arenashowdown.command;

import com.example.arenashowdown.data.ArenaData;
import com.example.arenashowdown.match.ArenaBuilder;
import com.example.arenashowdown.match.MatchManager;
import com.example.arenashowdown.match.Team;
import com.example.arenashowdown.net.ModNetwork;
import com.example.arenashowdown.net.OpenPacket;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class ArenaCommand {
    private ArenaCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("arena")
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    MatchManager.get().sendCatalog(p);
                    MatchManager.get().sync(p);
                    ModNetwork.sendTo(p, new OpenPacket(ModNetwork.PAGE_MAIN));
                    return 1;
                })
                .then(Commands.literal("start").executes(c -> {
                    MatchManager.get().start(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("stop").requires(s -> s.hasPermission(2)).executes(c -> {
                    MatchManager.get().stop("Stopped by " + c.getSource().getTextName());
                    return 1;
                }))
                .then(Commands.literal("restart").requires(s -> s.hasPermission(2)).executes(c -> {
                    MatchManager.get().restart(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("stats").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    for (Component line : MatchManager.get().statsReport(p)) {
                        c.getSource().sendSuccess(() -> line, false);
                    }
                    return 1;
                }))
                .then(Commands.literal("teams").executes(c -> {
                    for (Component line : MatchManager.get().teamsReport()) {
                        c.getSource().sendSuccess(() -> line, false);
                    }
                    return 1;
                }))
                .then(Commands.literal("setspawn").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("red").executes(c -> setSpawn(c.getSource(), Team.RED)))
                        .then(Commands.literal("blue").executes(c -> setSpawn(c.getSource(), Team.BLUE))))
                .then(Commands.literal("build").requires(s -> s.hasPermission(2)).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (MatchManager.get().state() != MatchManager.State.IDLE) {
                        c.getSource().sendFailure(Component.literal("Stop the running match first."));
                        return 0;
                    }
                    ArenaBuilder.build(p.serverLevel(), p.blockPosition(), ArenaData.get(p.server));
                    c.getSource().sendSuccess(() -> Component.literal("Arena built around you."), true);
                    return 1;
                }))
                .then(Commands.literal("difficulty").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("level", IntegerArgumentType.integer(0, 2)).executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            ArenaData data = ArenaData.get(p.server);
                            data.difficulty = IntegerArgumentType.getInteger(c, "level");
                            data.setDirty();
                            c.getSource().sendSuccess(() -> Component.literal("Bot difficulty set (0 easy, 1 normal, 2 hard)."), true);
                            return 1;
                        }))));
    }

    private static int setSpawn(CommandSourceStack src, Team t) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        MatchManager.get().setSpawn(p, t);
        src.sendSuccess(() -> Component.literal(t.label + " spawn set to your position."), true);
        return 1;
    }
}
