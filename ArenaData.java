package com.example.arenashowdown.data;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * World-saved arena layout, admin settings, player profiles and the "return state" of players that were pulled into a
 * match (so inventories survive crashes / restarts).
 */
public class ArenaData extends SavedData {
    public static final String NAME = "arenashowdown_data";

    // arena
    public boolean built;
    public String dim = "minecraft:overworld";
    public int cx, cy, cz;
    public int half = 30;
    public BlockPos redSpawn, blueSpawn;

    // settings (admin)
    public int roundSeconds = 120;
    public int winsNeeded = 5;
    /** 0 easy, 1 normal, 2 hard. */
    public int difficulty = 1;
    public int teamSize = 2;
    public int maxPlayers = 8;
    public int lobbySeconds = 40;
    public boolean fillBots = true;
    public boolean friendlyFire = false;
    public boolean particles = true;
    public boolean progressionLocks = false;

    public final Map<UUID, PlayerProfile> profiles = new HashMap<>();
    public final Map<UUID, CompoundTag> returnStates = new HashMap<>();

    public static ArenaData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ArenaData::load, ArenaData::new, NAME);
    }

    public PlayerProfile profile(UUID id) {
        return profiles.computeIfAbsent(id, k -> new PlayerProfile());
    }

    public BlockPos spawnFor(boolean red) {
        BlockPos custom = red ? redSpawn : blueSpawn;
        if (custom != null) return custom;
        return new BlockPos(cx, cy, red ? cz - (half - 4) : cz + (half - 4));
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean("built", built);
        tag.putString("dim", dim);
        tag.putInt("cx", cx);
        tag.putInt("cy", cy);
        tag.putInt("cz", cz);
        tag.putInt("half", half);
        if (redSpawn != null) tag.putIntArray("red", new int[]{redSpawn.getX(), redSpawn.getY(), redSpawn.getZ()});
        if (blueSpawn != null) tag.putIntArray("blue", new int[]{blueSpawn.getX(), blueSpawn.getY(), blueSpawn.getZ()});

        tag.putInt("roundSeconds", roundSeconds);
        tag.putInt("winsNeeded", winsNeeded);
        tag.putInt("difficulty", difficulty);
        tag.putInt("teamSize", teamSize);
        tag.putInt("maxPlayers", maxPlayers);
        tag.putInt("lobbySeconds", lobbySeconds);
        tag.putBoolean("fillBots", fillBots);
        tag.putBoolean("friendlyFire", friendlyFire);
        tag.putBoolean("particles", particles);
        tag.putBoolean("locks", progressionLocks);

        ListTag profs = new ListTag();
        for (Map.Entry<UUID, PlayerProfile> e : profiles.entrySet()) {
            CompoundTag c = e.getValue().save();
            c.putUUID("id", e.getKey());
            profs.add(c);
        }
        tag.put("profiles", profs);

        ListTag rets = new ListTag();
        for (Map.Entry<UUID, CompoundTag> e : returnStates.entrySet()) {
            CompoundTag c = e.getValue().copy();
            c.putUUID("id", e.getKey());
            rets.add(c);
        }
        tag.put("returns", rets);
        return tag;
    }

    public static ArenaData load(CompoundTag tag) {
        ArenaData d = new ArenaData();
        d.built = tag.getBoolean("built");
        if (tag.contains("dim")) d.dim = tag.getString("dim");
        d.cx = tag.getInt("cx");
        d.cy = tag.getInt("cy");
        d.cz = tag.getInt("cz");
        if (tag.contains("half")) d.half = tag.getInt("half");
        int[] r = tag.getIntArray("red");
        if (r.length == 3) d.redSpawn = new BlockPos(r[0], r[1], r[2]);
        int[] b = tag.getIntArray("blue");
        if (b.length == 3) d.blueSpawn = new BlockPos(b[0], b[1], b[2]);

        if (tag.contains("roundSeconds")) d.roundSeconds = tag.getInt("roundSeconds");
        if (tag.contains("winsNeeded")) d.winsNeeded = tag.getInt("winsNeeded");
        if (tag.contains("difficulty")) d.difficulty = tag.getInt("difficulty");
        if (tag.contains("teamSize")) d.teamSize = tag.getInt("teamSize");
        if (tag.contains("maxPlayers")) d.maxPlayers = tag.getInt("maxPlayers");
        if (tag.contains("lobbySeconds")) d.lobbySeconds = tag.getInt("lobbySeconds");
        if (tag.contains("fillBots")) d.fillBots = tag.getBoolean("fillBots");
        if (tag.contains("friendlyFire")) d.friendlyFire = tag.getBoolean("friendlyFire");
        if (tag.contains("particles")) d.particles = tag.getBoolean("particles");
        if (tag.contains("locks")) d.progressionLocks = tag.getBoolean("locks");

        for (Tag t : tag.getList("profiles", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            d.profiles.put(c.getUUID("id"), PlayerProfile.load(c));
        }
        for (Tag t : tag.getList("returns", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            d.returnStates.put(c.getUUID("id"), c);
        }
        return d;
    }
}
