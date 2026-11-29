package com.example.arenashowdown.match;

import java.util.UUID;

/** One human or bot taking part in the current match. */
public final class Participant {
    public final String key;
    public final String name;
    public final boolean bot;
    /** Human player UUID (null for bots). */
    public final UUID human;
    public Team team;
    /** Current in-world entity (player or bot entity). */
    public UUID entity;
    public boolean alive;
    public int kills, deaths, assists;

    public Participant(String key, String name, boolean bot, UUID human, Team team) {
        this.key = key;
        this.name = name;
        this.bot = bot;
        this.human = human;
        this.team = team;
        this.entity = human;
    }
}
