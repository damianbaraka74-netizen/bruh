package com.example.arenashowdown.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Server -> client snapshot of match state, the player's own profile, settings and the scoreboard. */
public class StatePacket {
    // match
    public int state;          // MatchManager.State ordinal, 0 = IDLE
    public int red, blue, round, wins, secs, myTeam = -1, difficulty, humans, readyCount, lastWinner = -1;
    public boolean sudden, op, inMatch;
    // profile
    public String[] loadout = {"", "", "", ""};
    public long xp;
    public int level = 1, kills, deaths, assists, winsTotal, losses, matches, prefTeam = -1;
    public long playSecs;
    public String title = "Rookie";
    // settings
    public int roundSeconds = 120, teamSize = 2, maxPlayers = 8, lobbySeconds = 40, arenaHalf = 30;
    public boolean fillBots = true, friendlyFire, particles = true, locks, arenaBuilt;
    public final List<Row> rows = new ArrayList<>();

    public void encode(FriendlyByteBuf b) {
        b.writeVarInt(state);
        b.writeVarInt(red);
        b.writeVarInt(blue);
        b.writeVarInt(round);
        b.writeVarInt(wins);
        b.writeVarInt(secs);
        b.writeVarInt(myTeam + 1);
        b.writeVarInt(difficulty);
        b.writeVarInt(humans);
        b.writeVarInt(readyCount);
        b.writeVarInt(lastWinner + 1);
        b.writeBoolean(sudden);
        b.writeBoolean(op);
        b.writeBoolean(inMatch);
        for (int i = 0; i < 4; i++) b.writeUtf(loadout[i] == null ? "" : loadout[i], 128);
        b.writeLong(xp);
        b.writeVarInt(level);
        b.writeVarInt(kills);
        b.writeVarInt(deaths);
        b.writeVarInt(assists);
        b.writeVarInt(winsTotal);
        b.writeVarInt(losses);
        b.writeVarInt(matches);
        b.writeVarInt(prefTeam + 1);
        b.writeLong(playSecs);
        b.writeUtf(title, 32);
        b.writeVarInt(roundSeconds);
        b.writeVarInt(teamSize);
        b.writeVarInt(maxPlayers);
        b.writeVarInt(lobbySeconds);
        b.writeVarInt(arenaHalf);
        b.writeBoolean(fillBots);
        b.writeBoolean(friendlyFire);
        b.writeBoolean(particles);
        b.writeBoolean(locks);
        b.writeBoolean(arenaBuilt);
        b.writeVarInt(rows.size());
        for (Row r : rows) r.write(b);
    }

    public static StatePacket decode(FriendlyByteBuf b) {
        StatePacket p = new StatePacket();
        p.state = b.readVarInt();
        p.red = b.readVarInt();
        p.blue = b.readVarInt();
        p.round = b.readVarInt();
        p.wins = b.readVarInt();
        p.secs = b.readVarInt();
        p.myTeam = b.readVarInt() - 1;
        p.difficulty = b.readVarInt();
        p.humans = b.readVarInt();
        p.readyCount = b.readVarInt();
        p.lastWinner = b.readVarInt() - 1;
        p.sudden = b.readBoolean();
        p.op = b.readBoolean();
        p.inMatch = b.readBoolean();
        for (int i = 0; i < 4; i++) p.loadout[i] = b.readUtf(128);
        p.xp = b.readLong();
        p.level = b.readVarInt();
        p.kills = b.readVarInt();
        p.deaths = b.readVarInt();
        p.assists = b.readVarInt();
        p.winsTotal = b.readVarInt();
        p.losses = b.readVarInt();
        p.matches = b.readVarInt();
        p.prefTeam = b.readVarInt() - 1;
        p.playSecs = b.readLong();
        p.title = b.readUtf(32);
        p.roundSeconds = b.readVarInt();
        p.teamSize = b.readVarInt();
        p.maxPlayers = b.readVarInt();
        p.lobbySeconds = b.readVarInt();
        p.arenaHalf = b.readVarInt();
        p.fillBots = b.readBoolean();
        p.friendlyFire = b.readBoolean();
        p.particles = b.readBoolean();
        p.locks = b.readBoolean();
        p.arenaBuilt = b.readBoolean();
        int n = Math.min(64, b.readVarInt());
        for (int i = 0; i < n; i++) p.rows.add(Row.read(b));
        return p;
    }

    public static void handle(StatePacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.example.arenashowdown.client.ClientHooks.handleState(msg)));
        c.setPacketHandled(true);
    }
}
