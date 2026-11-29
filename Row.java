package com.example.arenashowdown.net;

import net.minecraft.network.FriendlyByteBuf;

/** One scoreboard row. */
public final class Row {
    public String name = "";
    public int team;
    public int kills, deaths, assists;
    public boolean alive, bot;

    public void write(FriendlyByteBuf b) {
        b.writeUtf(name, 64);
        b.writeVarInt(team);
        b.writeVarInt(kills);
        b.writeVarInt(deaths);
        b.writeVarInt(assists);
        b.writeBoolean(alive);
        b.writeBoolean(bot);
    }

    public static Row read(FriendlyByteBuf b) {
        Row r = new Row();
        r.name = b.readUtf(64);
        r.team = b.readVarInt();
        r.kills = b.readVarInt();
        r.deaths = b.readVarInt();
        r.assists = b.readVarInt();
        r.alive = b.readBoolean();
        r.bot = b.readBoolean();
        return r;
    }
}
