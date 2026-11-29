package com.example.arenashowdown.match;

import com.example.arenashowdown.ModEntities;
import com.example.arenashowdown.bot.ArenaBot;
import com.example.arenashowdown.data.ArenaData;
import com.example.arenashowdown.data.PlayerProfile;
import com.example.arenashowdown.net.ActionPacket;
import com.example.arenashowdown.net.CatalogPacket;
import com.example.arenashowdown.net.ModNetwork;
import com.example.arenashowdown.net.OpenPacket;
import com.example.arenashowdown.net.ResultPacket;
import com.example.arenashowdown.net.Row;
import com.example.arenashowdown.net.StatePacket;
import com.example.arenashowdown.weapons.Loadout;
import com.example.arenashowdown.weapons.Slot;
import com.example.arenashowdown.weapons.StackFactory;
import com.example.arenashowdown.weapons.WeaponCatalog;
import com.example.arenashowdown.weapons.WeaponDef;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server-authoritative match controller. Clients only send intents (ActionPacket); teams, scores, eliminations,
 * rewards and loadouts are all decided and validated here.
 */
public final class MatchManager {
    public enum State { IDLE, LOBBY, COUNTDOWN, ROUND, ROUND_END, MATCH_END }

    private static final MatchManager INSTANCE = new MatchManager();

    public static MatchManager get() {
        return INSTANCE;
    }

    private static final int INTERMISSION_TICKS = 10 * 20;

    private MinecraftServer server;
    private ServerLevel level;
    private ArenaData data;

    private State state = State.IDLE;
    private final Map<String, Participant> parts = new LinkedHashMap<>();
    private final Map<UUID, Participant> byEntity = new HashMap<>();
    private final Set<UUID> ready = new HashSet<>();
    private final Map<UUID, Map<UUID, Long>> hurtBy = new HashMap<>();
    private final int[] score = new int[2];
    private int round;
    private int ticks;
    private long tickCount;
    private boolean sudden;
    private boolean matchOver;
    private int lastWinner = -1;
    private int botCounter;
    private ResultPacket lastResult;

    private MatchManager() {
    }

    // ------------------------------------------------------------------ lifecycle

    public void init(MinecraftServer server) {
        this.server = server;
        this.data = ArenaData.get(server);
        this.state = State.IDLE;
        this.parts.clear();
        this.byEntity.clear();
    }

    public void shutdown() {
        if (state != State.IDLE) stop("Server stopping");
        this.server = null;
        this.data = null;
        this.level = null;
    }

    public State state() {
        return state;
    }

    public boolean isRoundLive() {
        return state == State.ROUND;
    }

    public boolean isBotManaged(ArenaBot bot) {
        return state != State.IDLE && byEntity.containsKey(bot.getUUID());
    }

    public boolean isParticipant(Entity e) {
        return state != State.IDLE && e != null && byEntity.containsKey(e.getUUID());
    }

    // ------------------------------------------------------------------ start / stop

    public void start(ServerPlayer starter) {
        if (server == null) init(starter.server);
        if (state == State.LOBBY) {
            if (!isParticipant(starter)) {
                addHuman(starter);
                rebuildTeams();
                openPage(starter, ModNetwork.PAGE_ARSENAL);
                syncAll();
            } else {
                openPage(starter, ModNetwork.PAGE_ARSENAL);
            }
            return;
        }
        if (state != State.IDLE) {
            msg(starter, "A match is already running. Wait for it to finish.");
            return;
        }
        data = ArenaData.get(server);
        WeaponCatalog.refresh();

        // arena
        ServerLevel start = starter.serverLevel();
        if (!data.built) {
            msg(starter, "Building the arena around you...");
            ArenaBuilder.build(start, starter.blockPosition(), data);
        }
        ServerLevel arenaLevel = server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(data.dim)));
        if (arenaLevel == null) {
            msg(starter, "The arena dimension is not available. Use /arena build.");
            return;
        }
        level = arenaLevel;

        // reset
        parts.clear();
        byEntity.clear();
        ready.clear();
        hurtBy.clear();
        score[0] = 0;
        score[1] = 0;
        round = 0;
        sudden = false;
        matchOver = false;
        lastWinner = -1;
        botCounter = 0;
        lastResult = null;

        // 1-3: connected players, balance, practice bots
        List<ServerPlayer> online = new ArrayList<>(server.getPlayerList().getPlayers());
        online.remove(starter);
        online.add(0, starter);
        for (ServerPlayer p : online) {
            if (parts.size() >= data.maxPlayers) break;
            addHuman(p);
        }
        ensureScoreboardTeams();
        rebuildTeams();

        // 4: weapon selection
        state = State.LOBBY;
        ticks = data.lobbySeconds * 20;
        broadcast(Component.literal("Match starting! Choose your loadout and press READY.").withStyle(ChatFormatting.YELLOW));
        for (Participant p : parts.values()) {
            ServerPlayer sp = player(p);
            if (sp != null) {
                sendCatalog(sp);
                openPage(sp, ModNetwork.PAGE_ARSENAL);
            }
        }
        syncAll();
    }

    public void restart(ServerPlayer starter) {
        stop("Match restarted");
        start(starter);
    }

    public void stop(String reason) {
        if (state == State.IDLE) return;
        broadcast(Component.literal("Match stopped: " + reason).withStyle(ChatFormatting.RED));
        List<Participant> copy = new ArrayList<>(parts.values());
        discardBots();
        for (Participant p : copy) {
            ServerPlayer sp = player(p);
            if (sp != null) restoreHuman(sp);
        }
        removeScoreboardMembers();
        resetToIdle();
        syncAllOnline();
    }

    private void resetToIdle() {
        state = State.IDLE;
        parts.clear();
        byEntity.clear();
        ready.clear();
        hurtBy.clear();
        score[0] = 0;
        score[1] = 0;
        round = 0;
        ticks = 0;
    }

    // ------------------------------------------------------------------ participants / teams

    private void addHuman(ServerPlayer p) {
        if (parts.containsKey(p.getStringUUID())) return;
        if (!data.returnStates.containsKey(p.getUUID())) {
            data.returnStates.put(p.getUUID(), capture(p));
            data.setDirty();
        }
        Participant part = new Participant(p.getStringUUID(), p.getName().getString(), false, p.getUUID(), Team.RED);
        parts.put(part.key, part);
        byEntity.put(p.getUUID(), part);
        p.getInventory().clearContent();
        p.removeAllEffects();
        p.setGameMode(GameType.ADVENTURE);
        teleportToSpawn(p, part.team, 0);
    }

    private void rebuildTeams() {
        List<Participant> humans = new ArrayList<>();
        for (Participant p : parts.values()) if (!p.bot) humans.add(p);
        // drop old bot participants
        for (Participant p : new ArrayList<>(parts.values())) {
            if (p.bot) {
                parts.remove(p.key);
                if (p.entity != null) byEntity.remove(p.entity);
            }
        }
        removeScoreboardMembers();
        humans.sort(Comparator.comparingInt((Participant p) -> data.profile(p.human).prefTeam == -1 ? 1 : 0));
        int r = 0, b = 0;
        for (Participant p : humans) {
            int pref = data.profile(p.human).prefTeam;
            Team t;
            if (pref == 0 && r <= b) t = Team.RED;
            else if (pref == 1 && b <= r) t = Team.BLUE;
            else t = r <= b ? Team.RED : Team.BLUE;
            p.team = t;
            if (t == Team.RED) r++; else b++;
        }
        fillBots(humans.size(), r, b);
        applyScoreboard();
    }

    /** Create bot participants: one ally + two enemies for a lone player, otherwise fill to team size. */
    private void fillBots(int humanCount, int red, int blue) {
        int target = Math.max(data.teamSize, Math.max(red, blue));
        if (!data.fillBots && humanCount > 1) target = Math.max(red, blue);
        if (humanCount <= 1) target = Math.max(target, 2);
        for (Team t : Team.values()) {
            int have = t == Team.RED ? red : blue;
            for (int i = have; i < target; i++) {
                botCounter++;
                Participant bot = new Participant("bot:" + botCounter, t.label + " Bot " + botCounter, true, null, t);
                parts.put(bot.key, bot);
            }
        }
    }

    private int countTeam(Team t) {
        int n = 0;
        for (Participant p : parts.values()) if (p.team == t) n++;
        return n;
    }

    private int aliveCount(Team t) {
        int n = 0;
        for (Participant p : parts.values()) if (p.team == t && p.alive) n++;
        return n;
    }

    private ServerPlayer player(Participant p) {
        return p.human == null || server == null ? null : server.getPlayerList().getPlayer(p.human);
    }

    private List<ServerPlayer> humans() {
        List<ServerPlayer> out = new ArrayList<>();
        for (Participant p : parts.values()) {
            ServerPlayer sp = player(p);
            if (sp != null) out.add(sp);
        }
        return out;
    }

    // ------------------------------------------------------------------ scoreboard teams

    private PlayerTeam sbTeam(Team t) {
        Scoreboard sb = server.getScoreboard();
        String name = "arena_" + t.label.toLowerCase();
        PlayerTeam pt = sb.getPlayerTeam(name);
        if (pt == null) pt = sb.addPlayerTeam(name);
        pt.setColor(t.format);
        pt.setAllowFriendlyFire(data.friendlyFire);
        pt.setSeeFriendlyInvisibles(true);
        pt.setPlayerPrefix(Component.literal("[" + t.label.charAt(0) + "] ").withStyle(t.format));
        return pt;
    }

    private void ensureScoreboardTeams() {
        sbTeam(Team.RED);
        sbTeam(Team.BLUE);
    }

    private void applyScoreboard() {
        Scoreboard sb = server.getScoreboard();
        for (Participant p : parts.values()) {
            if (p.bot) continue;
            ServerPlayer sp = player(p);
            if (sp != null) sb.addPlayerToTeam(sp.getScoreboardName(), sbTeam(p.team));
        }
    }

    private void removeScoreboardMembers() {
        if (server == null) return;
        Scoreboard sb = server.getScoreboard();
        for (Team t : Team.values()) {
            PlayerTeam pt = sb.getPlayerTeam("arena_" + t.label.toLowerCase());
            if (pt == null) continue;
            for (String n : new ArrayList<>(pt.getPlayers())) sb.removePlayerFromTeam(n, pt);
        }
    }

    // ------------------------------------------------------------------ spawn / deploy

    private Vec3 spawnPos(Team t, int index) {
        BlockPos base = data.spawnFor(t == Team.RED);
        int off = ((index + 1) / 2) * 3 * (index % 2 == 0 ? 1 : -1);
        double x = base.getX() + 0.5D + off;
        double lim = data.half - 2;
        x = Math.max(data.cx - lim, Math.min(data.cx + lim, x));
        return new Vec3(x, base.getY(), base.getZ() + 0.5D);
    }

    private float yaw(Team t) {
        return t == Team.RED ? 0.0F : 180.0F;
    }

    private void teleportToSpawn(ServerPlayer p, Team t, int index) {
        Vec3 sp = spawnPos(t, index);
        p.teleportTo(level, sp.x, sp.y, sp.z, yaw(t), 0.0F);
        p.fallDistance = 0.0F;
    }

    private void ensureBots() {
        int red = 0, blue = 0, humansN = 0;
        for (Participant p : parts.values()) {
            if (!p.bot) humansN++;
            if (p.team == Team.RED) red++; else blue++;
        }
        if (humansN > 0) {
            // only top up teams that fell below the target (e.g. after a player left)
            int target = Math.max(data.teamSize, Math.max(red, blue));
            if (!data.fillBots && humansN > 1) target = Math.max(red, blue);
            if (humansN <= 1) target = Math.max(target, 2);
            for (Team t : Team.values()) {
                int have = t == Team.RED ? red : blue;
                for (int i = have; i < target; i++) {
                    botCounter++;
                    Participant bot = new Participant("bot:" + botCounter, t.label + " Bot " + botCounter, true, null, t);
                    parts.put(bot.key, bot);
                }
            }
        }
    }

    private void discardBots() {
        for (Participant p : parts.values()) {
            if (!p.bot || p.entity == null) continue;
            if (level != null) {
                Entity e = level.getEntity(p.entity);
                if (e != null) e.discard();
            }
            byEntity.remove(p.entity);
            p.entity = null;
        }
    }

    private void deployRound(boolean first) {
        discardBots();
        ensureBots();
        round++;
        sudden = score[0] >= data.winsNeeded - 1 && score[1] >= data.winsNeeded - 1;
        hurtBy.clear();
        applyScoreboard();

        int idxR = 0, idxB = 0;
        ticks = (first ? 8 : 5) * 20;
        for (Participant part : new ArrayList<>(parts.values())) {
            int idx = part.team == Team.RED ? idxR++ : idxB++;
            part.alive = true;
            Vec3 sp = spawnPos(part.team, idx);
            if (part.bot) {
                spawnBot(part, sp);
            } else {
                ServerPlayer p = player(part);
                if (p == null) {
                    parts.remove(part.key);
                    continue;
                }
                prepareHuman(p, part, sp);
            }
        }
        state = State.COUNTDOWN;
        broadcastTitle(Component.literal("ROUND " + round).withStyle(ChatFormatting.WHITE),
                Component.literal(sudden ? "SUDDEN DEATH" : score[0] + " - " + score[1]).withStyle(sudden ? ChatFormatting.DARK_RED : ChatFormatting.GRAY));
        syncAll();
    }

    private void prepareHuman(ServerPlayer p, Participant part, Vec3 sp) {
        p.setGameMode(GameType.SURVIVAL);
        p.removeAllEffects();
        p.clearFire();
        p.setInvulnerable(false);
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(20.0F);
        p.getInventory().clearContent();
        Loadout.give(p, data.profile(p.getUUID()), data.progressionLocks);
        p.connection.send(new ClientboundSetCarriedItemPacket(0));
        p.teleportTo(level, sp.x, sp.y, sp.z, yaw(part.team), 0.0F);
        p.fallDistance = 0.0F;
        // freeze during the countdown
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks + 10, 10, false, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.JUMP, ticks + 10, 128, false, false, false));
        p.inventoryMenu.broadcastChanges();
    }

    private void spawnBot(Participant part, Vec3 sp) {
        ArenaBot bot = ModEntities.BOT.get().create(level);
        if (bot == null) return;
        bot.moveTo(sp.x, sp.y, sp.z, yaw(part.team), 0.0F);
        bot.setup(part.team, data.difficulty, part.name);
        bot.matchSpawned = true;
        // visual equipment: a real primary weapon from the catalog + team coloured leather armour
        List<WeaponDef> prim = WeaponCatalog.bySlot(Slot.PRIMARY);
        prim.removeIf(WeaponCatalog::isBanned);
        if (!prim.isEmpty()) {
            ItemStack gun = StackFactory.build(prim.get(bot.getRandom().nextInt(prim.size())));
            if (!gun.isEmpty()) bot.setItemSlot(EquipmentSlot.MAINHAND, gun);
        }
        equipArmor(bot, EquipmentSlot.HEAD, Items.LEATHER_HELMET, part.team);
        equipArmor(bot, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE, part.team);
        equipArmor(bot, EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS, part.team);
        equipArmor(bot, EquipmentSlot.FEET, Items.LEATHER_BOOTS, part.team);
        for (EquipmentSlot s : EquipmentSlot.values()) bot.setDropChance(s, 0.0F);

        part.entity = bot.getUUID();
        byEntity.put(bot.getUUID(), part);
        level.addFreshEntity(bot);
        server.getScoreboard().addPlayerToTeam(bot.getScoreboardName(), sbTeam(part.team));
    }

    private void equipArmor(ArenaBot bot, EquipmentSlot slot, net.minecraft.world.item.Item item, Team t) {
        ItemStack a = new ItemStack(item);
        ((DyeableLeatherItem) item).setColor(a, t.dye);
        bot.setItemSlot(slot, a);
    }

    // ------------------------------------------------------------------ main tick

    public void tick() {
        if (state == State.IDLE || server == null || data == null) return;
        tickCount++;

        switch (state) {
            case LOBBY -> {
                ticks--;
                if (ticks <= 0 || allReady()) deployRound(true);
            }
            case COUNTDOWN -> {
                ticks--;
                if (ticks > 0 && ticks % 20 == 0) {
                    int s = ticks / 20;
                    broadcastTitle(Component.literal(String.valueOf(s)).withStyle(s <= 3 ? ChatFormatting.RED : ChatFormatting.YELLOW),
                            Component.literal("Get ready").withStyle(ChatFormatting.GRAY));
                }
                if (ticks <= 0) beginRound();
            }
            case ROUND -> {
                ticks--;
                if (tickCount % 5 == 0) checkRoundEnd();
                if (state == State.ROUND && ticks <= 0) timeUp();
            }
            case ROUND_END -> {
                ticks--;
                if (ticks <= 0) {
                    if (matchOver) endMatch();
                    else deployRound(false);
                }
            }
            case MATCH_END -> {
                ticks--;
                if (ticks <= 0) finish();
            }
            default -> {
            }
        }
        if (state == State.IDLE) return;

        if (tickCount % 10 == 0) boundary();
        if (tickCount % 20 == 0) {
            for (Participant part : parts.values()) {
                ServerPlayer p = player(part);
                if (p == null) continue;
                data.profile(p.getUUID()).playTicks += 20;
                p.getFoodData().setFoodLevel(20);
            }
            data.setDirty();
            syncAll();
        }
    }

    private boolean allReady() {
        boolean any = false;
        for (Participant p : parts.values()) {
            if (p.bot) continue;
            any = true;
            if (!ready.contains(p.human)) return false;
        }
        return any;
    }

    private void beginRound() {
        state = State.ROUND;
        ticks = data.roundSeconds * 20;
        for (ServerPlayer p : humans()) {
            p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            p.removeEffect(MobEffects.JUMP);
        }
        String sub = sudden ? "SUDDEN DEATH - next elimination wins" : "First to " + data.winsNeeded + " rounds";
        broadcastTitle(Component.literal("FIGHT!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                Component.literal(sub).withStyle(ChatFormatting.GRAY));
        for (Team t : Team.values()) {
            if (score[t.ordinal()] == data.winsNeeded - 1 && !sudden) {
                broadcast(Component.literal("MATCH POINT: " + t.label + " team").withStyle(t.format, ChatFormatting.BOLD));
            }
        }
        syncAll();
    }

    private void checkRoundEnd() {
        int ra = aliveCount(Team.RED);
        int ba = aliveCount(Team.BLUE);
        if (ra == 0 && ba == 0) endRound(-1);
        else if (ra == 0) endRound(1);
        else if (ba == 0) endRound(0);
    }

    private void timeUp() {
        int ra = aliveCount(Team.RED);
        int ba = aliveCount(Team.BLUE);
        if (ra > ba) endRound(0);
        else if (ba > ra) endRound(1);
        else if (sudden) {
            ticks = 30 * 20;
            broadcast(Component.literal("Sudden death extended by 30 seconds.").withStyle(ChatFormatting.DARK_RED));
        } else {
            endRound(-1);
        }
    }

    private void endRound(int winner) {
        state = State.ROUND_END;
        ticks = INTERMISSION_TICKS;
        lastWinner = winner;
        if (winner >= 0) {
            score[winner]++;
            Team w = Team.byIndex(winner);
            matchOver = score[winner] >= data.winsNeeded;
            broadcastTitle(Component.literal(w.label + " WINS THE ROUND").withStyle(w.format, ChatFormatting.BOLD),
                    Component.literal(score[0] + " - " + score[1]).withStyle(ChatFormatting.WHITE));
            if (!matchOver && score[winner] == data.winsNeeded - 1) {
                broadcast(Component.literal("MATCH POINT: " + w.label).withStyle(w.format, ChatFormatting.BOLD));
            }
            if (data.particles) {
                Vec3 sp = spawnPos(w, 0);
                level.sendParticles(ParticleTypes.FIREWORK, sp.x, sp.y + 2, sp.z, 60, 2.0, 1.5, 2.0, 0.1);
            }
            if (matchOver) ticks = 60;
        } else {
            round--;
            matchOver = false;
            broadcastTitle(Component.literal("ROUND DRAW").withStyle(ChatFormatting.GRAY),
                    Component.literal("Replaying round").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (!matchOver) {
            broadcast(Component.literal("Intermission: change your loadout in the menu (default key K).").withStyle(ChatFormatting.AQUA));
        }
        syncAll();
    }

    private void endMatch() {
        state = State.MATCH_END;
        ticks = 15 * 20;
        int winner = score[0] > score[1] ? 0 : 1;
        lastWinner = winner;
        discardBots();

        ResultPacket base = new ResultPacket();
        base.winner = winner;
        base.red = score[0];
        base.blue = score[1];
        base.rows.addAll(rows());

        for (Participant part : parts.values()) {
            ServerPlayer p = player(part);
            if (p == null) continue;
            PlayerProfile pr = data.profile(p.getUUID());
            boolean won = part.team.ordinal() == winner;
            int xp = (won ? 100 : 40) + part.kills * 25 + part.assists * 10 + score[part.team.ordinal()] * 20;
            int oldLevel = pr.level();
            pr.xp += xp;
            pr.kills += part.kills;
            pr.deaths += part.deaths;
            pr.assists += part.assists;
            pr.matches++;
            if (won) pr.wins++; else pr.losses++;

            ResultPacket r = new ResultPacket();
            r.winner = winner;
            r.red = score[0];
            r.blue = score[1];
            r.myTeam = part.team.ordinal();
            r.xpGain = xp;
            r.newLevel = pr.level();
            r.rows.addAll(base.rows);
            ModNetwork.sendTo(p, r);
            if (pr.level() > oldLevel) {
                msg(p, "Level up! You are now level " + pr.level() + ".");
            }
            p.setGameMode(GameType.ADVENTURE);
            p.setHealth(p.getMaxHealth());
            p.removeAllEffects();
            if (data.particles && won) {
                level.sendParticles(ParticleTypes.FIREWORK, p.getX(), p.getY() + 1, p.getZ(), 40, 1.0, 1.0, 1.0, 0.1);
            }
        }
        data.setDirty();
        Team w = Team.byIndex(winner);
        broadcast(Component.literal(w.label + " TEAM WINS THE MATCH " + score[0] + " - " + score[1]).withStyle(w.format, ChatFormatting.BOLD));
        syncAll();
    }

    private void finish() {
        List<Participant> copy = new ArrayList<>(parts.values());
        discardBots();
        for (Participant p : copy) {
            ServerPlayer sp = player(p);
            if (sp != null) restoreHuman(sp);
        }
        removeScoreboardMembers();
        resetToIdle();
        syncAllOnline();
    }

    // ------------------------------------------------------------------ combat events

    public void onAttack(LivingAttackEvent e) {
        if (state == State.IDLE) return;
        Participant victim = byEntity.get(e.getEntity().getUUID());
        if (victim == null) return;
        if (state != State.ROUND || !victim.alive) {
            e.setCanceled(true);
            return;
        }
        Entity src = e.getSource().getEntity();
        Participant attacker = src == null ? null : byEntity.get(src.getUUID());
        if (attacker != null && attacker != victim && attacker.team == victim.team && !data.friendlyFire) {
            e.setCanceled(true);
        }
    }

    public void onDamage(LivingDamageEvent e) {
        if (state != State.ROUND) return;
        LivingEntity ent = e.getEntity();
        Participant victim = byEntity.get(ent.getUUID());
        if (victim == null || !victim.alive) return;
        Entity src = e.getSource().getEntity();
        Participant attacker = src == null ? null : byEntity.get(src.getUUID());
        if (attacker != null && attacker != victim) {
            hurtBy.computeIfAbsent(ent.getUUID(), k -> new HashMap<>()).put(src.getUUID(), tickCount);
        }
        if (ent.getHealth() - e.getAmount() <= 0.0F) {
            e.setCanceled(true);
            eliminate(victim, ent, attacker, src);
        }
    }

    private void eliminate(Participant victim, LivingEntity ent, Participant killer, Entity killerEntity) {
        victim.alive = false;
        victim.deaths++;
        if (killer != null && killer != victim) {
            killer.kills++;
            Map<UUID, Long> m = hurtBy.get(ent.getUUID());
            if (m != null) {
                for (Map.Entry<UUID, Long> en : m.entrySet()) {
                    if (killerEntity != null && en.getKey().equals(killerEntity.getUUID())) continue;
                    if (tickCount - en.getValue() > 200) continue;
                    Participant ap = byEntity.get(en.getKey());
                    if (ap != null && ap != victim && ap.team != victim.team) ap.assists++;
                }
            }
        }
        Component feed = killer != null && killer != victim
                ? Component.literal(killer.name).withStyle(killer.team.format)
                .append(Component.literal(" \u27A4 ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(victim.name).withStyle(victim.team.format))
                : Component.literal(victim.name).withStyle(victim.team.format).append(Component.literal(" was eliminated").withStyle(ChatFormatting.GRAY));
        broadcast(feed);

        if (data.particles) {
            level.sendParticles(ParticleTypes.CLOUD, ent.getX(), ent.getY() + 1.0, ent.getZ(), 12, 0.3, 0.5, 0.3, 0.05);
        }
        if (victim.bot) {
            byEntity.remove(ent.getUUID());
            victim.entity = null;
            ent.discard();
        } else if (ent instanceof ServerPlayer sp) {
            sp.setHealth(sp.getMaxHealth());
            sp.clearFire();
            sp.setGameMode(GameType.SPECTATOR);
            msg(sp, "You were eliminated. Spectating until the next round.");
        }
        syncAll();
    }

    // ------------------------------------------------------------------ boundaries / logout / login

    private void boundary() {
        if (level == null) return;
        double lim = data.half - 1.5D;
        for (Participant part : parts.values()) {
            ServerPlayer p = player(part);
            if (p == null || p.isCreative()) continue;
            if (p.level() != level) {
                teleportToSpawn(p, part.team, 0);
                continue;
            }
            double x = p.getX(), y = p.getY(), z = p.getZ();
            double nx = Math.max(data.cx - lim, Math.min(data.cx + lim, x));
            double nz = Math.max(data.cz - lim, Math.min(data.cz + lim, z));
            double ny = y < data.cy - 6 ? data.cy + 1 : y;
            if (nx != x || nz != z || ny != y) {
                p.teleportTo(level, nx, ny, nz, p.getYRot(), p.getXRot());
                p.fallDistance = 0.0F;
                p.displayClientMessage(Component.literal("Stay inside the arena!").withStyle(ChatFormatting.RED), true);
            }
        }
    }

    public void onLogout(ServerPlayer p) {
        if (state == State.IDLE) return;
        Participant part = byEntity.remove(p.getUUID());
        if (part == null) return;
        parts.remove(part.key);
        ready.remove(p.getUUID());
        broadcast(Component.literal(part.name + " left the match.").withStyle(ChatFormatting.GRAY));
        boolean anyHuman = false;
        for (Participant q : parts.values()) if (!q.bot) anyHuman = true;
        if (!anyHuman) {
            stop("All players left");
            return;
        }
        if (state == State.LOBBY) rebuildTeams();
        syncAll();
    }

    public void onLogin(ServerPlayer p) {
        if (server == null) return;
        sendCatalog(p);
        if (data != null && data.returnStates.containsKey(p.getUUID()) && !isParticipant(p)) {
            restoreHuman(p);
        }
        sync(p);
    }

    // ------------------------------------------------------------------ return state

    private CompoundTag capture(ServerPlayer p) {
        CompoundTag c = new CompoundTag();
        c.put("inv", p.getInventory().save(new ListTag()));
        c.putString("dim", p.level().dimension().location().toString());
        c.putDouble("x", p.getX());
        c.putDouble("y", p.getY());
        c.putDouble("z", p.getZ());
        c.putFloat("yaw", p.getYRot());
        c.putFloat("pitch", p.getXRot());
        c.putInt("mode", p.gameMode.getGameModeForPlayer().getId());
        c.putFloat("hp", p.getHealth());
        c.putInt("food", p.getFoodData().getFoodLevel());
        return c;
    }

    private void restoreHuman(ServerPlayer p) {
        CompoundTag rs = data.returnStates.remove(p.getUUID());
        data.setDirty();
        p.removeAllEffects();
        p.setInvulnerable(false);
        server.getScoreboard().removePlayerFromTeam(p.getScoreboardName());
        if (rs == null) {
            p.setGameMode(GameType.SURVIVAL);
            return;
        }
        p.getInventory().clearContent();
        p.getInventory().load(rs.getList("inv", 10));
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(rs.getString("dim")));
        ServerLevel dest = server.getLevel(key);
        if (dest == null) dest = server.overworld();
        p.teleportTo(dest, rs.getDouble("x"), rs.getDouble("y"), rs.getDouble("z"), rs.getFloat("yaw"), rs.getFloat("pitch"));
        p.setGameMode(GameType.byId(rs.getInt("mode")));
        p.setHealth(Math.max(1.0F, Math.min(rs.getFloat("hp"), p.getMaxHealth())));
        p.getFoodData().setFoodLevel(rs.getInt("food"));
        p.inventoryMenu.broadcastChanges();
    }

    // ------------------------------------------------------------------ AI helpers

    public LivingEntity nearestEnemy(ArenaBot bot) {
        Participant me = byEntity.get(bot.getUUID());
        if (me == null || !(bot.level() instanceof ServerLevel lvl)) return null;
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (Participant p : parts.values()) {
            if (!p.alive || p.team == me.team || p.entity == null) continue;
            Entity e = lvl.getEntity(p.entity);
            if (e instanceof LivingEntity le && le.isAlive()) {
                double d = bot.distanceToSqr(le);
                if (d < bd) {
                    bd = d;
                    best = le;
                }
            }
        }
        return best;
    }

    public LivingEntity nearestHumanTeammate(ArenaBot bot) {
        Participant me = byEntity.get(bot.getUUID());
        if (me == null || !(bot.level() instanceof ServerLevel lvl)) return null;
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (Participant p : parts.values()) {
            if (p.bot || !p.alive || p.team != me.team || p.entity == null) continue;
            Entity e = lvl.getEntity(p.entity);
            if (e instanceof LivingEntity le && le.isAlive()) {
                double d = bot.distanceToSqr(le);
                if (d < bd) {
                    bd = d;
                    best = le;
                }
            }
        }
        return best;
    }

    /** A random point biased toward the enemy half of the arena. */
    public Vec3 patrolPoint(ArenaBot bot) {
        Participant me = byEntity.get(bot.getUUID());
        if (me == null || data == null) return null;
        double sign = me.team == Team.RED ? 1.0D : -1.0D;
        double x = data.cx + (bot.getRandom().nextDouble() * 2.0D - 1.0D) * data.half * 0.8D;
        double z = data.cz + sign * (bot.getRandom().nextDouble() * 1.4D - 0.4D) * data.half * 0.7D;
        return new Vec3(x, data.cy, z);
    }

    // ------------------------------------------------------------------ actions from clients

    public void handleAction(ServerPlayer p, ActionPacket a) {
        if (server == null) init(p.server);
        data = ArenaData.get(server);
        PlayerProfile pr = data.profile(p.getUUID());
        switch (a.action) {
            case "sync" -> {
                sendCatalog(p);
                sync(p);
            }
            case "play" -> start(p);
            case "ready" -> {
                if (state == State.LOBBY && isParticipant(p)) {
                    ready.add(p.getUUID());
                    broadcast(Component.literal(p.getName().getString() + " is ready.").withStyle(ChatFormatting.GREEN));
                    syncAll();
                }
            }
            case "leave" -> leave(p);
            case "stop" -> {
                if (p.hasPermissions(2)) stop("Stopped by " + p.getName().getString());
            }
            case "select" -> select(p, pr, a.arg);
            case "resetloadout" -> {
                if (canEditLoadout(p)) {
                    for (int i = 0; i < 4; i++) pr.loadout[i] = null;
                    data.setDirty();
                    sync(p);
                }
            }
            case "team" -> {
                pr.prefTeam = a.arg.equals("red") ? 0 : a.arg.equals("blue") ? 1 : -1;
                data.setDirty();
                if (state == State.LOBBY && isParticipant(p)) {
                    rebuildTeams();
                    syncAll();
                } else if (state == State.IDLE || !isParticipant(p)) {
                    sync(p);
                } else {
                    msg(p, "Teams can only be changed between matches.");
                }
            }
            case "title" -> {
                if (pr.titleUnlocked(a.arg)) {
                    pr.title = a.arg;
                    data.setDirty();
                    sync(p);
                }
            }
            case "setting" -> setting(p, a);
            case "build" -> {
                if (!p.hasPermissions(2)) return;
                if (state != State.IDLE) {
                    msg(p, "Cannot rebuild the arena during a match.");
                    return;
                }
                ArenaBuilder.build(p.serverLevel(), p.blockPosition(), data);
                msg(p, "Arena built around you.");
                sync(p);
            }
            default -> {
            }
        }
    }

    private boolean canEditLoadout(ServerPlayer p) {
        return state == State.IDLE || state == State.LOBBY || state == State.ROUND_END || !isParticipant(p);
    }

    private void select(ServerPlayer p, PlayerProfile pr, String key) {
        WeaponDef d = WeaponCatalog.get(key);
        if (d == null) {
            msg(p, "Unknown weapon.");
            return;
        }
        if (!canEditLoadout(p)) {
            msg(p, "You can change your loadout in the lobby or between rounds.");
            return;
        }
        if (!WeaponCatalog.usable(d, pr.level(), data.progressionLocks)) {
            msg(p, d.name + " is not available or still locked (level " + d.unlockLevel + ").");
            return;
        }
        pr.loadout[d.slot.ordinal()] = d.key;
        data.setDirty();
        sync(p);
    }

    private void leave(ServerPlayer p) {
        if (state == State.IDLE || !isParticipant(p)) return;
        Participant part = byEntity.remove(p.getUUID());
        parts.remove(part.key);
        ready.remove(p.getUUID());
        restoreHuman(p);
        boolean anyHuman = false;
        for (Participant q : parts.values()) if (!q.bot) anyHuman = true;
        broadcast(Component.literal(part.name + " left the match.").withStyle(ChatFormatting.GRAY));
        if (!anyHuman) stop("All players left");
        else if (state == State.LOBBY) rebuildTeams();
        syncAll();
        sync(p);
    }

    private void setting(ServerPlayer p, ActionPacket a) {
        if (!p.hasPermissions(2)) {
            msg(p, "Only operators can change server settings.");
            return;
        }
        int v = a.value;
        switch (a.arg) {
            case "round" -> data.roundSeconds = Math.max(30, Math.min(600, v));
            case "difficulty" -> data.difficulty = Math.max(0, Math.min(2, v));
            case "teamsize" -> data.teamSize = Math.max(1, Math.min(6, v));
            case "maxplayers" -> data.maxPlayers = Math.max(2, Math.min(16, v));
            case "lobby" -> data.lobbySeconds = Math.max(10, Math.min(180, v));
            case "half" -> {
                if (state == State.IDLE) data.half = Math.max(20, Math.min(48, v));
            }
            case "fillbots" -> data.fillBots = v != 0;
            case "ff" -> {
                data.friendlyFire = v != 0;
                if (server != null && state != State.IDLE) ensureScoreboardTeams();
            }
            case "particles" -> data.particles = v != 0;
            case "locks" -> data.progressionLocks = v != 0;
            default -> {
                return;
            }
        }
        data.setDirty();
        syncAllOnline();
    }

    // ------------------------------------------------------------------ sync / messages

    private List<Row> rows() {
        List<Participant> list = new ArrayList<>(parts.values());
        list.sort(Comparator.comparingInt((Participant p) -> p.team.ordinal()).thenComparingInt(p -> -p.kills));
        List<Row> out = new ArrayList<>();
        for (Participant p : list) {
            Row r = new Row();
            r.name = p.name;
            r.team = p.team.ordinal();
            r.kills = p.kills;
            r.deaths = p.deaths;
            r.assists = p.assists;
            r.alive = p.alive;
            r.bot = p.bot;
            out.add(r);
        }
        return out;
    }

    private void syncAll() {
        for (ServerPlayer p : humans()) sync(p);
    }

    private void syncAllOnline() {
        if (server == null) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sync(p);
    }

    public void sendCatalog(ServerPlayer p) {
        WeaponCatalog.refresh();
        ModNetwork.sendTo(p, new CatalogPacket(WeaponCatalog.availableKeys()));
    }

    public void sync(ServerPlayer p) {
        if (data == null) return;
        PlayerProfile pr = data.profile(p.getUUID());
        Participant me = byEntity.get(p.getUUID());
        StatePacket s = new StatePacket();
        s.state = state.ordinal();
        s.red = score[0];
        s.blue = score[1];
        s.round = round;
        s.wins = data.winsNeeded;
        s.secs = state == State.IDLE ? 0 : Math.max(0, ticks / 20);
        s.myTeam = me == null ? -1 : me.team.ordinal();
        s.inMatch = me != null;
        s.difficulty = data.difficulty;
        int h = 0;
        for (Participant q : parts.values()) if (!q.bot) h++;
        s.humans = h;
        s.readyCount = ready.size();
        s.lastWinner = lastWinner;
        s.sudden = sudden;
        s.op = p.hasPermissions(2);
        for (int i = 0; i < 4; i++) s.loadout[i] = pr.loadout[i] == null ? "" : pr.loadout[i];
        s.xp = pr.xp;
        s.level = pr.level();
        s.kills = pr.kills;
        s.deaths = pr.deaths;
        s.assists = pr.assists;
        s.winsTotal = pr.wins;
        s.losses = pr.losses;
        s.matches = pr.matches;
        s.prefTeam = pr.prefTeam;
        s.playSecs = pr.playTicks / 20;
        s.title = pr.title;
        s.roundSeconds = data.roundSeconds;
        s.teamSize = data.teamSize;
        s.maxPlayers = data.maxPlayers;
        s.lobbySeconds = data.lobbySeconds;
        s.arenaHalf = data.half;
        s.fillBots = data.fillBots;
        s.friendlyFire = data.friendlyFire;
        s.particles = data.particles;
        s.locks = data.progressionLocks;
        s.arenaBuilt = data.built;
        s.rows.addAll(rows());
        ModNetwork.sendTo(p, s);
    }

    private void openPage(ServerPlayer p, int page) {
        ModNetwork.sendTo(p, new OpenPacket(page));
    }

    private void msg(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal("[Arena] ").withStyle(ChatFormatting.GOLD).append(Component.literal(text).withStyle(ChatFormatting.WHITE)));
    }

    private void broadcast(Component c) {
        Component full = Component.literal("[Arena] ").withStyle(ChatFormatting.GOLD).append(c);
        for (ServerPlayer p : humans()) p.sendSystemMessage(full);
    }

    private void broadcastTitle(Component title, Component sub) {
        for (ServerPlayer p : humans()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(4, 30, 8));
            p.connection.send(new ClientboundSetSubtitleTextPacket(sub));
            p.connection.send(new ClientboundSetTitleTextPacket(title));
        }
    }

    // ------------------------------------------------------------------ command reports

    public List<Component> teamsReport() {
        List<Component> out = new ArrayList<>();
        if (state == State.IDLE) {
            out.add(Component.literal("No match running."));
            return out;
        }
        out.add(Component.literal("State: " + state + "  Round " + round + "  RED " + score[0] + " - " + score[1] + " BLUE"));
        for (Team t : Team.values()) {
            StringBuilder sb = new StringBuilder(t.label + " (" + countTeam(t) + "): ");
            for (Participant p : parts.values()) if (p.team == t) sb.append(p.name).append(p.alive ? "" : " (out)").append(", ");
            out.add(Component.literal(sb.toString()).withStyle(t.format));
        }
        return out;
    }

    public List<Component> statsReport(ServerPlayer p) {
        List<Component> out = new ArrayList<>();
        if (data == null) return out;
        PlayerProfile pr = data.profile(p.getUUID());
        out.add(Component.literal("Level " + pr.level() + " (" + pr.xp + " XP) - " + pr.title));
        out.add(Component.literal("Kills " + pr.kills + "  Deaths " + pr.deaths + "  Assists " + pr.assists));
        out.add(Component.literal("Wins " + pr.wins + "  Losses " + pr.losses + "  Matches " + pr.matches));
        out.add(Component.literal("Playtime " + (pr.playTicks / 20 / 60) + " min"));
        if (state != State.IDLE) {
            for (Row r : rows()) {
                out.add(Component.literal(r.name + "  K" + r.kills + " D" + r.deaths + " A" + r.assists + (r.alive ? "" : " (out)"))
                        .withStyle(Team.byIndex(r.team).format));
            }
        }
        return out;
    }

    public void setSpawn(ServerPlayer p, Team t) {
        if (data == null) data = ArenaData.get(p.server);
        BlockPos pos = p.blockPosition();
        if (t == Team.RED) data.redSpawn = pos; else data.blueSpawn = pos;
        data.setDirty();
    }
}
