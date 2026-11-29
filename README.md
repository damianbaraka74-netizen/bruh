# Arena Showdown 1.1.0 (Minecraft 1.20.1, Forge 47.2.0)

Round-based Red vs Blue arena shooter with a full menu system, four-slot loadouts, practice bots, an
original arena, progression, and TaCZ / L6D7 Guns / LesRaisins Tactical / Delta Force Melee integration.

## STATUS - READ FIRST
This source was written against class and method names read directly from your installed jars, but it has
**not been compiled** (the authoring environment had no Forge/Gradle/network). The first GitHub Actions run is the
first real compile. If it reports errors, paste them back and they get fixed class by class.

## Install / build
1. Copy this folder over your existing repo (keep your `.git`). Replace `build.gradle`, `settings.gradle`,
   `gradle.properties`, `src/`, `.github/workflows/build.yml`. If your repo has a `gradlew`, the workflow uses it.
2. Push. GitHub Actions (Java 17) builds and uploads `arenashowdown-jar` (build/libs/arenashowdown-1.1.0.jar).
3. Put the jar in `mods/` together with: TaCZ 1.2.0, L6D7 Guns 1.1.8, LesRaisins Tactical 0.4.4 and the
   Delta Force Melee Pack in TaCZ's gun pack folder. All three mods are optional; missing ones just hide their items.

## Use
`/arena` or key **K** opens the menu. **PLAY MATCH** (or `/arena start`) builds the arena on first use at your
position, balances teams, spawns bots, opens weapon selection, then runs lobby -> countdown -> rounds -> results.
Commands: `/arena start|stop|restart|stats|teams|setspawn red|blue|build|difficulty 0-2` (stop/restart/setspawn/build/difficulty need OP).

## Implemented
- Catalog of every weapon id verified from the jars: 70 TaCZ guns, 20 L6D7 guns, L6D7 melee/throwables/supplies,
  LesRaisins melee/throwables/consumables, 11 Delta Force melee. Availability is checked at runtime on the server and
  synced to clients.
- Four slots (hotbar 1-4), server-validated, saved per player, applied every round with reserve ammo.
- Menu pages: home/profile/match info, arsenal (4 categories, icons, preview, equipped/unlock status), loadout,
  teams, scoreboard, settings, results (victory/defeat), pause menu button. Resolution-independent scaling.
- Match: first to 5 (configurable), round timer, match point, sudden death at 4-4, draws replay, intermission loadout
  changes, countdown/title announcements, round + match results, kill feed.
- Teams: auto-balance, preferences, scoreboard teams/colours, friendly-fire blocked, mid-lobby switching.
- Bots: real `ArenaBot` entity with pathfinding goals, targeting, strafing, hitscan shooting/melee, 3 difficulties,
  name tags with team + live health, per-round respawn, 1 ally + 2 enemies for a solo player.
- Progression: XP, levels, kills/assists/deaths, wins/losses, playtime, cosmetic titles; all stored server-side.
- Arena: original symmetric map (spawn rooms, centre platform, cover, corridors, elevated platforms, towers, lights),
  boundary enforcement (barrier wall + teleport-back).
- Robustness: logout handling, inventory/position restore (survives restarts), duplicate-start guard, leftover-bot
  cleanup, missing-mod tolerance.

## Known limitations (be aware)
- NOT COMPILED OR RUN. Untested in-game.
- Bots shoot with a built-in hitscan model, not TaCZ bullets (TaCZ's firing API for non-player entities was not verified).
  They hold a real gun item visually.
- Throwable/consumable stacks and LesRaisins ids rely on NBT keys read from the jar (MeleeWeaponId, ThrowableId, ConsumableId).
- Players could still rearrange hotbar items; slots are re-filled each round but not locked.
- Gun fire during the countdown is not blocked (movement is frozen).
- Sounds are vanilla (no custom audio files were created), so "original ambience" is not provided.
- Friendly fire blocking depends on TaCZ bullet damage exposing the shooter as the damage source.
- Heavy weapons (minigun, RPG-7, M320, grenade launcher) are banned by default (constant in WeaponCatalog).
- Weapon unlock-by-level is off by default (Settings > Weapon unlocks).
- Settings: client prefs are volume, menu size, animations; server settings are admin-only.

## Multiplayer test plan
1. Dedicated server + 2 clients with identical mod lists. Client A runs `/arena start`; both should get the arsenal.
2. Check teams are balanced and bots fill to 2v2 (or more per Settings).
3. Select weapons on each client; press READY; verify hotbar 1-4 and ammo.
4. Play a round; verify eliminations, spectator, round win, score on HUD.
5. Disconnect one client mid-round: match continues; inventory returns on rejoin.
6. Finish a match; verify results screen and persistent XP after a server restart.
