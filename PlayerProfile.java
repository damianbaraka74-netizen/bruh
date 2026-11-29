package com.example.arenashowdown.data;

import net.minecraft.nbt.CompoundTag;

/** Persistent, server-side player data. Never trusted from the client. */
public class PlayerProfile {
    public static final String[] TITLES = {"Rookie", "Gunner", "Operator", "Veteran", "Elite", "Legend"};
    public static final int[] TITLE_LEVELS = {1, 3, 5, 8, 12, 16};

    public final String[] loadout = new String[4];
    public long xp;
    public int kills, deaths, assists, wins, losses, matches;
    public long playTicks;
    public String title = TITLES[0];
    /** -1 auto, 0 red, 1 blue. */
    public int prefTeam = -1;

    public static int levelForXp(long xp) {
        return 1 + (int) Math.floor(Math.sqrt(Math.max(0, xp) / 60.0));
    }

    public static long xpForLevel(int level) {
        long l = Math.max(1, level) - 1;
        return l * l * 60L;
    }

    public int level() {
        return levelForXp(xp);
    }

    public boolean titleUnlocked(String t) {
        for (int i = 0; i < TITLES.length; i++) {
            if (TITLES[i].equals(t)) return level() >= TITLE_LEVELS[i];
        }
        return false;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        for (int i = 0; i < 4; i++) {
            if (loadout[i] != null) t.putString("slot" + i, loadout[i]);
        }
        t.putLong("xp", xp);
        t.putInt("kills", kills);
        t.putInt("deaths", deaths);
        t.putInt("assists", assists);
        t.putInt("wins", wins);
        t.putInt("losses", losses);
        t.putInt("matches", matches);
        t.putLong("play", playTicks);
        t.putString("title", title);
        t.putInt("pref", prefTeam);
        return t;
    }

    public static PlayerProfile load(CompoundTag t) {
        PlayerProfile p = new PlayerProfile();
        for (int i = 0; i < 4; i++) {
            if (t.contains("slot" + i)) p.loadout[i] = t.getString("slot" + i);
        }
        p.xp = t.getLong("xp");
        p.kills = t.getInt("kills");
        p.deaths = t.getInt("deaths");
        p.assists = t.getInt("assists");
        p.wins = t.getInt("wins");
        p.losses = t.getInt("losses");
        p.matches = t.getInt("matches");
        p.playTicks = t.getLong("play");
        if (t.contains("title")) p.title = t.getString("title");
        p.prefTeam = t.contains("pref") ? t.getInt("pref") : -1;
        return p;
    }
}
