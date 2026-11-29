package com.example.arenashowdown.client;

import com.example.arenashowdown.data.PlayerProfile;
import com.example.arenashowdown.match.Team;
import com.example.arenashowdown.net.ActionPacket;
import com.example.arenashowdown.net.ModNetwork;
import com.example.arenashowdown.net.ResultPacket;
import com.example.arenashowdown.net.Row;
import com.example.arenashowdown.net.StatePacket;
import com.example.arenashowdown.weapons.Slot;
import com.example.arenashowdown.weapons.WeaponCatalog;
import com.example.arenashowdown.weapons.WeaponDef;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The whole Arena UI. It is drawn in a fixed 860x480 virtual space that is scaled to fit any window, so layouts and
 * hit-testing are resolution independent. Pages: home, arsenal (weapon selection), loadout, teams, scoreboard,
 * settings, results and pause menu. Every button sends an ActionPacket; the server decides what actually happens.
 */
public class ArenaScreen extends Screen {
    private static final int W = 860, H = 480;

    private static final int BG = 0xF0111621;
    private static final int PANEL = 0xFF171D2B;
    private static final int PANEL2 = 0xFF1F2738;
    private static final int TEXT = 0xFFE8ECF4;
    private static final int DIM = 0xFF8A94A8;
    private static final int RED = 0xFFE0453A;
    private static final int BLUE = 0xFF3A7BE0;
    private static final int GOLD = 0xFFF2B84B;
    private static final int GREEN = 0xFF4CD08A;

    private static final class Btn {
        String id;
        int x, y, w, h;
        String label;
        int accent;
        boolean selected, enabled = true, draw = true;
        Runnable action;

        boolean hit(double vx, double vy) {
            return vx >= x && vx < x + w && vy >= y && vy < y + h;
        }
    }

    private int page;
    private long pageStart = System.currentTimeMillis();
    private Slot catSlot = Slot.PRIMARY;
    private int scroll;
    private WeaponDef hoverDef;
    private final List<Btn> btns = new ArrayList<>();
    private final Map<String, Float> hoverAnim = new HashMap<>();
    private float sc = 1.0F;
    private float ox, oy, animOffsetY;
    private double vmx, vmy;

    public ArenaScreen(int page) {
        super(Component.literal("Arena Showdown"));
        this.page = page;
    }

    // ------------------------------------------------------------------ state helpers

    private StatePacket st() {
        return ClientState.state;
    }

    public void setPage(int p) {
        if (p != page) {
            page = p;
            pageStart = System.currentTimeMillis();
            scroll = 0;
        }
        build();
    }

    public void refresh() {
        build();
    }

    @Override
    protected void init() {
        computeScale();
        build();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void computeScale() {
        float fit = Math.min((width - 12.0F) / W, (height - 12.0F) / H);
        sc = Math.max(0.35F, fit * ClientPrefs.SCALE.get() / 100.0F);
        ox = (width - W * sc) / 2.0F;
        oy = (height - H * sc) / 2.0F;
    }

    private static void send(String action, String arg, int value) {
        ModNetwork.sendToServer(new ActionPacket(action, arg, value));
    }

    private WeaponDef equipped(Slot s) {
        StatePacket st = st();
        WeaponDef d = WeaponCatalog.get(st.loadout[s.ordinal()]);
        if (d == null || d.slot != s || !WeaponCatalog.usable(d, st.level, st.locks)) {
            d = WeaponCatalog.defaultFor(s, st.level, st.locks);
        }
        return d;
    }

    private static String statusText(StatePacket s) {
        return switch (s.state) {
            case 1 -> "LOBBY  " + s.secs + "s";
            case 2 -> "STARTING  " + s.secs;
            case 3 -> "ROUND " + s.round + "  " + ArenaHud.time(s.secs);
            case 4 -> "ROUND OVER";
            case 5 -> "MATCH OVER";
            default -> "NO MATCH";
        };
    }

    // ------------------------------------------------------------------ buttons per page

    private Btn btn(String id, int x, int y, int w, int h, String label, int accent, boolean selected, boolean enabled, Runnable action) {
        Btn b = new Btn();
        b.id = id;
        b.x = x;
        b.y = y;
        b.w = w;
        b.h = h;
        b.label = label;
        b.accent = accent;
        b.selected = selected;
        b.enabled = enabled;
        b.action = action;
        btns.add(b);
        return b;
    }

    private void goTo(int p) {
        setPage(p);
    }

    private void build() {
        btns.clear();
        StatePacket s = st();
        boolean tabs = page <= ModNetwork.PAGE_SETTINGS;
        if (tabs) {
            String[] names = {"HOME", "ARSENAL", "LOADOUT", "TEAMS", "SCORES", "SETTINGS"};
            int[] pages = {ModNetwork.PAGE_MAIN, ModNetwork.PAGE_ARSENAL, ModNetwork.PAGE_LOADOUT, ModNetwork.PAGE_TEAM,
                    ModNetwork.PAGE_SCORES, ModNetwork.PAGE_SETTINGS};
            for (int i = 0; i < names.length; i++) {
                final int target = pages[i];
                btn("tab" + i, 20 + i * 112, 54, 106, 26, names[i], GOLD, page == target, true, () -> goTo(target));
            }
        }
        if (page != ModNetwork.PAGE_PAUSE) {
            btn("close", W - 44, 10, 30, 28, "X", RED, false, true, this::onClose);
        }

        switch (page) {
            case ModNetwork.PAGE_MAIN -> buildMain(s);
            case ModNetwork.PAGE_ARSENAL -> buildArsenal();
            case ModNetwork.PAGE_LOADOUT -> buildLoadout(s);
            case ModNetwork.PAGE_TEAM -> buildTeams(s);
            case ModNetwork.PAGE_SETTINGS -> buildSettings(s);
            case ModNetwork.PAGE_RESULTS -> buildResults(s);
            case ModNetwork.PAGE_PAUSE -> buildPause(s);
            default -> {
            }
        }
        // persistent ready button while choosing a loadout
        if (s.state == 1 && s.inMatch && (page == ModNetwork.PAGE_ARSENAL || page == ModNetwork.PAGE_LOADOUT)) {
            btn("ready", W - 220, H - 50, 200, 34, "READY / DEPLOY", GREEN, false, true, () -> send("ready", "", 0));
        }
    }

    private void matchButtons(StatePacket s, int x, int y, int w) {
        if (s.state == 0) {
            btn("play", x, y, w, 40, "PLAY MATCH", GREEN, false, true, () -> send("play", "", 0));
        } else if (s.state == 1 && !s.inMatch) {
            btn("join", x, y, w, 40, "JOIN LOBBY", GREEN, false, true, () -> send("play", "", 0));
        } else if (s.state == 1) {
            btn("ready2", x, y, w, 40, "READY / DEPLOY", GREEN, false, true, () -> send("ready", "", 0));
        }
        if (s.inMatch) {
            btn("leave", x, y + 48, w, 30, "LEAVE MATCH", RED, false, true, () -> send("leave", "", 0));
        }
        if (s.op && s.state != 0) {
            btn("stop", x, y + (s.inMatch ? 86 : 48), w, 26, "STOP MATCH (ADMIN)", RED, false, true, () -> send("stop", "", 0));
        }
    }

    private void buildMain(StatePacket s) {
        matchButtons(s, 286, 250, 300);
        btn("editload", 602, 410, 238, 40, "EDIT LOADOUT", GOLD, false, true, () -> goTo(ModNetwork.PAGE_LOADOUT));
        // cosmetic titles
        int ty = 330;
        for (int i = 0; i < PlayerProfile.TITLES.length; i++) {
            final String t = PlayerProfile.TITLES[i];
            boolean unlocked = s.level >= PlayerProfile.TITLE_LEVELS[i];
            btn("title" + i, 28 + (i % 3) * 78, ty + (i / 3) * 24, 74, 20, t, GOLD, t.equals(s.title), unlocked,
                    () -> send("title", t, 0));
        }
    }

    private void buildArsenal() {
        Slot[] slots = Slot.values();
        for (int i = 0; i < slots.length; i++) {
            final Slot sl = slots[i];
            btn("cat" + i, 20 + i * 134, 90, 128, 28, sl.label, sl == Slot.PRIMARY ? RED : BLUE, catSlot == sl, true, () -> {
                catSlot = sl;
                scroll = 0;
            });
        }
    }

    private void buildLoadout(StatePacket s) {
        Slot[] slots = Slot.values();
        for (int i = 0; i < slots.length; i++) {
            final Slot sl = slots[i];
            Btn b = btn("slot" + i, 20 + i * 206, 96, 198, 260, sl.label, GOLD, false, true, () -> {
                catSlot = sl;
                goTo(ModNetwork.PAGE_ARSENAL);
            });
            b.draw = false;
        }
        btn("reset", 20, 372, 200, 30, "RESET TO DEFAULT", RED, false, true, () -> send("resetloadout", "", 0));
    }

    private void buildTeams(StatePacket s) {
        boolean can = s.state == 0 || s.state == 1;
        btn("tred", 20, 420, 200, 36, "JOIN RED", RED, s.prefTeam == 0, can, () -> send("team", "red", 0));
        btn("tauto", 230, 420, 200, 36, "AUTO BALANCE", GOLD, s.prefTeam == -1, can, () -> send("team", "auto", 0));
        btn("tblue", 440, 420, 200, 36, "JOIN BLUE", BLUE, s.prefTeam == 1, can, () -> send("team", "blue", 0));
    }

    private void stepper(StatePacket s, int x, int y, String id, int value, int step, int min, int max, String key) {
        boolean en = s.op;
        btn(id + "-", x, y, 26, 22, "-", GOLD, false, en && value > min, () -> send("setting", key, Math.max(min, value - step)));
        btn(id + "+", x + 130, y, 26, 22, "+", GOLD, false, en && value < max, () -> send("setting", key, Math.min(max, value + step)));
    }

    private void toggle(StatePacket s, int x, int y, String id, boolean value, String key) {
        btn(id, x, y, 156, 22, value ? "ON" : "OFF", value ? GREEN : RED, value, s.op, () -> send("setting", key, value ? 0 : 1));
    }

    private void buildSettings(StatePacket s) {
        // client column
        int cx = 250;
        int vol = ClientPrefs.VOLUME.get();
        btn("vol-", cx, 130, 26, 22, "-", GOLD, false, vol > 0, () -> {
            ClientPrefs.VOLUME.set(Mth.clamp(ClientPrefs.VOLUME.get() - 10, 0, 100));
            build();
        });
        btn("vol+", cx + 130, 130, 26, 22, "+", GOLD, false, vol < 100, () -> {
            ClientPrefs.VOLUME.set(Mth.clamp(ClientPrefs.VOLUME.get() + 10, 0, 100));
            build();
        });
        int gs = ClientPrefs.SCALE.get();
        btn("gs-", cx, 164, 26, 22, "-", GOLD, false, gs > 50, () -> {
            ClientPrefs.SCALE.set(Mth.clamp(ClientPrefs.SCALE.get() - 10, 50, 100));
            computeScale();
            build();
        });
        btn("gs+", cx + 130, 164, 26, 22, "+", GOLD, false, gs < 100, () -> {
            ClientPrefs.SCALE.set(Mth.clamp(ClientPrefs.SCALE.get() + 10, 50, 100));
            computeScale();
            build();
        });
        boolean anim = ClientPrefs.ANIM.get();
        btn("anim", cx, 198, 156, 22, anim ? "ON" : "OFF", anim ? GREEN : RED, anim, true, () -> {
            ClientPrefs.ANIM.set(!ClientPrefs.ANIM.get());
            build();
        });

        // server column
        int sx = 684;
        String[] diffs = {"EASY", "NORMAL", "HARD"};
        btn("diff", sx, 130, 156, 22, diffs[Mth.clamp(s.difficulty, 0, 2)], GOLD, false, s.op,
                () -> send("setting", "difficulty", (s.difficulty + 1) % 3));
        stepper(s, sx, 164, "rt", s.roundSeconds, 15, 30, 600, "round");
        stepper(s, sx, 198, "ts", s.teamSize, 1, 1, 6, "teamsize");
        stepper(s, sx, 232, "mp", s.maxPlayers, 1, 2, 16, "maxplayers");
        toggle(s, sx, 266, "fb", s.fillBots, "fillbots");
        toggle(s, sx, 300, "ff", s.friendlyFire, "ff");
        toggle(s, sx, 334, "pt", s.particles, "particles");
        toggle(s, sx, 368, "lk", s.locks, "locks");
        stepper(s, sx, 402, "half", s.arenaHalf, 4, 20, 48, "half");
        btn("build", 440, 436, 400, 28, "REBUILD ARENA AT MY POSITION (ADMIN)", RED, false, s.op && s.state == 0, () -> send("build", "", 0));
    }

    private void buildResults(StatePacket s) {
        btn("cont", W / 2 - 210, 420, 200, 36, "CONTINUE", GOLD, false, true, this::onClose);
        btn("again", W / 2 + 10, 420, 200, 36, "PLAY AGAIN", GREEN, false, s.state == 0, () -> send("play", "", 0));
    }

    private void buildPause(StatePacket s) {
        int x = W / 2 - 130;
        int y = 120;
        btn("p_resume", x, y, 260, 34, "RESUME", GREEN, false, true, this::onClose);
        btn("p_home", x, y + 44, 260, 34, "ARENA MENU", GOLD, false, true, () -> goTo(ModNetwork.PAGE_MAIN));
        btn("p_load", x, y + 88, 260, 34, "LOADOUT", GOLD, false, true, () -> goTo(ModNetwork.PAGE_LOADOUT));
        btn("p_score", x, y + 132, 260, 34, "SCOREBOARD", GOLD, false, true, () -> goTo(ModNetwork.PAGE_SCORES));
        btn("p_set", x, y + 176, 260, 34, "SETTINGS", GOLD, false, true, () -> goTo(ModNetwork.PAGE_SETTINGS));
        btn("p_leave", x, y + 220, 260, 34, "LEAVE MATCH", RED, false, s.inMatch, () -> {
            send("leave", "", 0);
            onClose();
        });
        if (s.op) btn("p_stop", x, y + 262, 260, 28, "STOP MATCH (ADMIN)", RED, false, s.state != 0, () -> send("stop", "", 0));
    }

    // ------------------------------------------------------------------ drawing helpers

    private float anim;

    private int a(int argb) {
        int al = (int) (((argb >>> 24) & 0xFF) * anim);
        if (al < 6) al = 6;
        return (al << 24) | (argb & 0xFFFFFF);
    }

    private void rect(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x, y, x + w, y + h, a(c));
    }

    private void txt(GuiGraphics g, String s, int x, int y, int c) {
        g.drawString(font, s, x, y, a(c), false);
    }

    private void ctxt(GuiGraphics g, String s, int cx, int y, int c) {
        g.drawString(font, s, cx - font.width(s) / 2, y, a(c), false);
    }

    private void big(GuiGraphics g, String s, int x, int y, int c, float scale) {
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(x, y, 0);
        ps.scale(scale, scale, 1.0F);
        g.drawString(font, s, 0, 0, a(c), false);
        ps.popPose();
    }

    private void bigCentered(GuiGraphics g, String s, int cx, int y, int c, float scale) {
        big(g, s, cx - (int) (font.width(s) * scale / 2), y, c, scale);
    }

    private void icon(GuiGraphics g, ItemStack stack, int x, int y, float scale) {
        if (stack.isEmpty()) return;
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(x, y, 0);
        ps.scale(scale, scale, 1.0F);
        g.renderItem(stack, 0, 0);
        ps.popPose();
    }

    private String clip(String s, int width) {
        return font.plainSubstrByWidth(s, width);
    }

    private void wrapped(GuiGraphics g, String text, int x, int y, int width, int color) {
        List<FormattedCharSequence> lines = font.split(FormattedText.of(text), width);
        for (int i = 0; i < lines.size() && i < 6; i++) {
            g.drawString(font, lines.get(i), x, y + i * 10, a(color), false);
        }
    }

    private void bar(GuiGraphics g, int x, int y, int w, int h, float frac, int color) {
        rect(g, x, y, w, h, 0xFF0C1019);
        rect(g, x, y, (int) (w * Mth.clamp(frac, 0.0F, 1.0F)), h, color);
    }

    // ------------------------------------------------------------------ render

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fillGradient(0, 0, width, height, 0xE0060810, 0xF00E1420);
        computeScale();
        float t = Mth.clamp((System.currentTimeMillis() - pageStart) / 280.0F, 0.0F, 1.0F);
        anim = ClientPrefs.ANIM.get() ? 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t) : 1.0F;
        animOffsetY = (1.0F - anim) * 16.0F;
        vmx = (mx - ox) / sc;
        vmy = (my - oy) / sc - animOffsetY;

        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(ox, oy + animOffsetY * sc, 0);
        ps.scale(sc, sc, 1.0F);

        if (page == ModNetwork.PAGE_PAUSE) {
            drawPauseFrame(g);
        } else {
            drawFrame(g);
        }
        hoverDef = null;
        switch (page) {
            case ModNetwork.PAGE_MAIN -> drawMain(g);
            case ModNetwork.PAGE_ARSENAL -> drawArsenal(g);
            case ModNetwork.PAGE_LOADOUT -> drawLoadout(g);
            case ModNetwork.PAGE_TEAM -> drawTeams(g);
            case ModNetwork.PAGE_SCORES -> drawScores(g);
            case ModNetwork.PAGE_SETTINGS -> drawSettings(g);
            case ModNetwork.PAGE_RESULTS -> drawResults(g);
            default -> {
            }
        }
        drawButtons(g);
        ps.popPose();
    }

    private void drawFrame(GuiGraphics g) {
        rect(g, 0, 0, W, H, BG);
        rect(g, 0, 0, W / 2, 4, RED);
        rect(g, W / 2, 0, W / 2, 4, BLUE);
        big(g, "ARENA SHOWDOWN", 20, 14, TEXT, 2.0F);
        txt(g, "RED vs BLUE  -  FIRST TO " + st().wins + " ROUNDS", 22, 36, DIM);
        String status = statusText(st());
        txt(g, status, W - 60 - font.width(status), 14, GOLD);
        String score = "RED " + st().red + "  -  " + st().blue + " BLUE";
        if (st().state != 0) txt(g, score, W - 60 - font.width(score), 28, TEXT);
        rect(g, 0, 84, W, 1, 0xFF2A3347);
    }

    private void drawPauseFrame(GuiGraphics g) {
        rect(g, W / 2 - 170, 40, 340, 400, BG);
        rect(g, W / 2 - 170, 40, 170, 4, RED);
        rect(g, W / 2, 40, 170, 4, BLUE);
        bigCentered(g, "PAUSED", W / 2, 60, TEXT, 2.0F);
        ctxt(g, statusText(st()), W / 2, 90, GOLD);
    }

    private void drawButtons(GuiGraphics g) {
        for (Btn b : btns) {
            if (!b.draw) continue;
            boolean over = b.enabled && b.hit(vmx, vmy);
            float h = hoverAnim.getOrDefault(b.id, 0.0F);
            h += ((over ? 1.0F : 0.0F) - h) * 0.3F;
            hoverAnim.put(b.id, h);
            int base = b.selected ? 0xFF2B3550 : 0xFF1B2232;
            int bg = lerpColor(base, 0xFF2F3B5A, h);
            int accent = b.enabled ? b.accent : 0xFF4A5266;
            rect(g, b.x, b.y, b.w, b.h, bg);
            rect(g, b.x, b.y, 3, b.h, accent);
            if (b.selected) rect(g, b.x, b.y + b.h - 2, b.w, 2, accent);
            int tc = b.enabled ? TEXT : 0xFF666E80;
            ctxt(g, b.label, b.x + b.w / 2, b.y + (b.h - 8) / 2, tc);
        }
    }

    private static int lerpColor(int c1, int c2, float t) {
        int r = (int) Mth.lerp(t, (c1 >> 16) & 255, (c2 >> 16) & 255);
        int gr = (int) Mth.lerp(t, (c1 >> 8) & 255, (c2 >> 8) & 255);
        int b = (int) Mth.lerp(t, c1 & 255, c2 & 255);
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }

    // ------------------------------------------------------------------ pages

    private void drawMain(GuiGraphics g) {
        StatePacket s = st();
        // profile
        rect(g, 20, 96, 250, 360, PANEL);
        txt(g, "PLAYER PROFILE", 28, 104, GOLD);
        int lvl = s.level;
        big(g, "LV " + lvl, 28, 122, TEXT, 2.0F);
        txt(g, s.title, 100, 130, GOLD);
        long base = PlayerProfile.xpForLevel(lvl);
        long next = PlayerProfile.xpForLevel(lvl + 1);
        bar(g, 28, 152, 234, 8, (s.xp - base) / (float) Math.max(1, next - base), GREEN);
        txt(g, s.xp + " / " + next + " XP", 28, 164, DIM);
        String[][] rows = {
                {"Kills", String.valueOf(s.kills)}, {"Deaths", String.valueOf(s.deaths)},
                {"K/D", String.format("%.2f", s.deaths == 0 ? (float) s.kills : s.kills / (float) s.deaths)},
                {"Assists", String.valueOf(s.assists)}, {"Wins / Losses", s.winsTotal + " / " + s.losses},
                {"Matches", String.valueOf(s.matches)}, {"Playtime", (s.playSecs / 3600) + "h " + ((s.playSecs / 60) % 60) + "m"}};
        for (int i = 0; i < rows.length; i++) {
            txt(g, rows[i][0], 28, 184 + i * 16, DIM);
            txt(g, rows[i][1], 262 - font.width(rows[i][1]), 184 + i * 16, TEXT);
        }
        txt(g, "TITLES (cosmetic, unlock by level)", 28, 316, GOLD);

        // match
        rect(g, 286, 96, 300, 360, PANEL);
        txt(g, "MATCH", 294, 104, GOLD);
        String score = s.red + "  :  " + s.blue;
        rect(g, 294, 120, 140, 50, 0xFF3A1B1B);
        rect(g, 438, 120, 140, 50, 0xFF1B2540);
        rect(g, 294, 168, 140, 2, RED);
        rect(g, 438, 168, 140, 2, BLUE);
        bigCentered(g, String.valueOf(s.red), 364, 130, TEXT, 3.0F);
        bigCentered(g, String.valueOf(s.blue), 508, 130, TEXT, 3.0F);
        ctxt(g, "RED", 364, 175, RED);
        ctxt(g, "BLUE", 508, 175, BLUE);
        ctxt(g, statusText(s), 436, 196, GOLD);
        String[] diffs = {"Easy", "Normal", "Hard"};
        txt(g, "Players: " + s.humans + "   Ready: " + s.readyCount, 294, 216, DIM);
        txt(g, "Bots: " + diffs[Mth.clamp(s.difficulty, 0, 2)] + (s.fillBots ? " (auto-fill)" : "") + "   Round time: " + s.roundSeconds + "s", 294, 228, DIM);
        if (s.sudden) ctxt(g, "SUDDEN DEATH", 436, 240, RED);
        else if (s.state != 0 && (s.red == s.wins - 1 || s.blue == s.wins - 1)) ctxt(g, "MATCH POINT", 436, 240, GOLD);

        // loadout preview
        rect(g, 602, 96, 238, 360, PANEL);
        txt(g, "YOUR LOADOUT", 610, 104, GOLD);
        for (Slot sl : Slot.values()) {
            int y = 124 + sl.ordinal() * 70;
            rect(g, 610, y, 222, 62, PANEL2);
            txt(g, sl.label, 676, y + 8, DIM);
            WeaponDef d = equipped(sl);
            if (d != null) {
                icon(g, WeaponCatalog.icon(d), 618, y + 14, 2.0F);
                txt(g, clip(d.name, 150), 658, y + 26, TEXT);
                txt(g, clip(d.source, 150), 658, y + 40, DIM);
            } else {
                txt(g, "Nothing available", 658, y + 26, DIM);
            }
        }
    }

    private static final int AX = 20, AY = 132, AW = 540, AH = 334, CW = 266, CH = 56, PITCH = 64;

    private List<WeaponDef> list() {
        return WeaponCatalog.bySlot(catSlot);
    }

    private void drawArsenal(GuiGraphics g) {
        StatePacket s = st();
        List<WeaponDef> list = list();
        WeaponDef eq = equipped(catSlot);
        int rows = (list.size() + 1) / 2;
        int maxScroll = Math.max(0, rows * PITCH - AH);
        scroll = Mth.clamp(scroll, 0, maxScroll);

        rect(g, AX - 4, AY - 4, AW + 8, AH + 8, PANEL);
        if (list.isEmpty()) {
            txt(g, "No compatible " + catSlot.label.toLowerCase() + " items were found on this server.", AX + 10, AY + 10, DIM);
        }

        // scissor in real GUI coordinates
        int sx1 = (int) (ox + AX * sc);
        int sy1 = (int) (oy + animOffsetY * sc + AY * sc);
        int sx2 = (int) (ox + (AX + AW) * sc);
        int sy2 = (int) (oy + animOffsetY * sc + (AY + AH) * sc);
        g.enableScissor(sx1, sy1, sx2, sy2);
        for (int i = 0; i < list.size(); i++) {
            WeaponDef d = list.get(i);
            int x = AX + (i % 2) * (CW + 8);
            int y = AY + (i / 2) * PITCH - scroll;
            if (y + CH < AY || y > AY + AH) continue;
            boolean selected = eq != null && eq.key.equals(d.key);
            boolean locked = s.locks && s.level < d.unlockLevel;
            boolean over = vmx >= x && vmx < x + CW && vmy >= y && vmy < y + CH && vmy >= AY && vmy < AY + AH;
            if (over) hoverDef = d;
            int bg = selected ? 0xFF2A3A5C : over ? 0xFF2A3350 : PANEL2;
            rect(g, x, y, CW, CH, bg);
            if (selected) {
                rect(g, x, y, 3, CH, GREEN);
                rect(g, x + CW - 3, y, 3, CH, GREEN);
            } else {
                rect(g, x, y, 3, CH, locked ? 0xFF4A5266 : catSlot == Slot.PRIMARY ? RED : BLUE);
            }
            icon(g, WeaponCatalog.icon(d), x + 10, y + 12, 2.0F);
            txt(g, clip(d.name, 200), x + 52, y + 10, locked ? DIM : TEXT);
            txt(g, clip(d.category + " - " + d.source, 205), x + 52, y + 24, DIM);
            String status = selected ? "EQUIPPED" : locked ? "LOCKED - LEVEL " + d.unlockLevel : "UNLOCKED";
            txt(g, status, x + 52, y + 38, selected ? GREEN : locked ? RED : 0xFF6FA0D8);
        }
        g.disableScissor();

        // scroll hint
        if (maxScroll > 0) {
            int bh = Math.max(20, (int) (AH * (AH / (float) (rows * PITCH))));
            int by = AY + (int) ((AH - bh) * (scroll / (float) maxScroll));
            rect(g, AX + AW + 1, AY, 3, AH, 0xFF0C1019);
            rect(g, AX + AW + 1, by, 3, bh, GOLD);
        }

        // preview panel
        rect(g, 576, AY - 4, 268, AH + 8, PANEL);
        WeaponDef pv = hoverDef != null ? hoverDef : eq;
        txt(g, hoverDef != null ? "PREVIEW" : "EQUIPPED IN " + catSlot.label, 586, AY + 4, GOLD);
        if (pv != null) {
            rect(g, 586, AY + 20, 248, 110, 0xFF10151F);
            icon(g, WeaponCatalog.icon(pv), 586 + 124 - 48, AY + 20 + 55 - 48, 6.0F);
            bigCentered(g, clip(pv.name, 160), 710, AY + 140, TEXT, 1.5F);
            ctxt(g, pv.category, 710, AY + 160, catSlot == Slot.PRIMARY ? RED : BLUE);
            ctxt(g, pv.source, 710, AY + 172, DIM);
            wrapped(g, pv.desc, 590, AY + 190, 240, TEXT);
            boolean locked = s.locks && s.level < pv.unlockLevel;
            ctxt(g, locked ? "LOCKED until level " + pv.unlockLevel : "Unlocked", 710, AY + 262, locked ? RED : GREEN);
        } else {
            txt(g, "Nothing to preview.", 590, AY + 30, DIM);
        }
        ctxt(g, "Click a weapon to equip it. Scroll for more.", 710, AY + 292, DIM);
        if (s.state == 3 || s.state == 2) {
            ctxt(g, "Loadout changes apply next round.", 710, AY + 306, DIM);
        }
    }

    private void drawLoadout(GuiGraphics g) {
        for (Slot sl : Slot.values()) {
            int x = 20 + sl.ordinal() * 206;
            int y = 96;
            boolean over = vmx >= x && vmx < x + 198 && vmy >= y && vmy < y + 260;
            rect(g, x, y, 198, 260, over ? 0xFF222C42 : PANEL);
            rect(g, x, y, 198, 4, sl == Slot.PRIMARY ? RED : sl == Slot.SECONDARY ? BLUE : sl == Slot.MELEE ? GOLD : GREEN);
            ctxt(g, "SLOT " + (sl.ordinal() + 1) + "  -  " + sl.label, x + 99, y + 14, GOLD);
            WeaponDef d = equipped(sl);
            rect(g, x + 10, y + 34, 178, 96, 0xFF10151F);
            if (d != null) {
                icon(g, WeaponCatalog.icon(d), x + 99 - 40, y + 34 + 48 - 40, 5.0F);
                bigCentered(g, clip(d.name, 120), x + 99, y + 140, TEXT, 1.4F);
                ctxt(g, clip(d.category, 170), x + 99, y + 160, DIM);
                ctxt(g, clip(d.source, 170), x + 99, y + 172, DIM);
                wrapped(g, d.desc, x + 12, y + 190, 174, 0xFFB8C0D0);
            } else {
                ctxt(g, "Nothing available", x + 99, y + 90, DIM);
            }
            ctxt(g, "Click to change", x + 99, y + 246, over ? TEXT : DIM);
        }
        txt(g, "Your loadout is saved on the server and applied to your hotbar slots 1-4 every round.", 20, 412, DIM);
        txt(g, "Changes are allowed in the lobby and between rounds.", 20, 424, DIM);
    }

    private void drawTeams(GuiGraphics g) {
        StatePacket s = st();
        for (int t = 0; t < 2; t++) {
            int x = 20 + t * 420;
            int col = t == 0 ? RED : BLUE;
            rect(g, x, 96, 400, 310, PANEL);
            rect(g, x, 96, 400, 4, col);
            txt(g, (t == 0 ? "RED TEAM" : "BLUE TEAM") + "   score " + (t == 0 ? s.red : s.blue), x + 10, 108, col);
            int y = 128;
            for (Row r : s.rows) {
                if (r.team != t || y > 390) continue;
                txt(g, (r.bot ? "[BOT] " : "") + clip(r.name, 300), x + 10, y, r.alive || s.state < 3 ? TEXT : DIM);
                y += 14;
            }
            if (s.rows.isEmpty()) txt(g, "Start a match to see the teams.", x + 10, 128, DIM);
        }
        String pref = s.prefTeam == 0 ? "RED" : s.prefTeam == 1 ? "BLUE" : "AUTO";
        txt(g, "Your preference: " + pref + (s.state == 0 || s.state == 1 ? "" : "   (locked during a match)"), 660, 428, DIM);
    }

    private void drawScores(GuiGraphics g) {
        StatePacket s = st();
        rect(g, 20, 96, 820, 360, PANEL);
        txt(g, "PLAYER", 30, 104, GOLD);
        txt(g, "TEAM", 330, 104, GOLD);
        txt(g, "K", 450, 104, GOLD);
        txt(g, "D", 500, 104, GOLD);
        txt(g, "A", 550, 104, GOLD);
        txt(g, "STATUS", 620, 104, GOLD);
        int y = 124;
        for (Row r : s.rows) {
            if (y > 440) break;
            int col = r.team == 0 ? RED : BLUE;
            rect(g, 24, y - 2, 812, 14, 0xFF1B2232);
            rect(g, 24, y - 2, 3, 14, col);
            txt(g, (r.bot ? "[BOT] " : "") + clip(r.name, 270), 32, y, TEXT);
            txt(g, r.team == 0 ? "RED" : "BLUE", 330, y, col);
            txt(g, String.valueOf(r.kills), 450, y, TEXT);
            txt(g, String.valueOf(r.deaths), 500, y, TEXT);
            txt(g, String.valueOf(r.assists), 550, y, TEXT);
            txt(g, r.alive ? "ALIVE" : s.state == 3 ? "ELIMINATED" : "-", 620, y, r.alive ? GREEN : DIM);
            y += 18;
        }
        if (s.rows.isEmpty()) txt(g, "No match running.", 30, 124, DIM);
    }

    private void settingRow(GuiGraphics g, int x, int y, String label, String value, boolean shaded) {
        txt(g, label, x, y + 7, shaded ? DIM : TEXT);
        if (value != null) ctxt(g, value, x + 0 + 0, y + 7, TEXT);
    }

    private void drawSettings(GuiGraphics g) {
        StatePacket s = st();
        rect(g, 20, 96, 410, 360, PANEL);
        rect(g, 440, 96, 400, 360, PANEL);
        txt(g, "CLIENT (just for you)", 30, 104, GOLD);
        txt(g, "SERVER (operators only)" + (s.op ? "" : "  - read only"), 450, 104, GOLD);

        txt(g, "Sound volume", 30, 137, TEXT);
        ctxt(g, ClientPrefs.VOLUME.get() + "%", 250 + 78, 137, TEXT);
        txt(g, "Menu size", 30, 171, TEXT);
        ctxt(g, ClientPrefs.SCALE.get() + "%", 250 + 78, 171, TEXT);
        txt(g, "Menu animations", 30, 205, TEXT);

        String[] diffs = {"EASY", "NORMAL", "HARD"};
        int cx = 684 + 78;
        txt(g, "Bot difficulty", 450, 137, TEXT);
        txt(g, "Match duration (round time)", 450, 171, TEXT);
        ctxt(g, s.roundSeconds + "s", cx, 171, TEXT);
        txt(g, "Players per team (target)", 450, 205, TEXT);
        ctxt(g, String.valueOf(s.teamSize), cx, 205, TEXT);
        txt(g, "Match player limit", 450, 239, TEXT);
        ctxt(g, String.valueOf(s.maxPlayers), cx, 239, TEXT);
        txt(g, "Bot spawning (fill teams)", 450, 273, TEXT);
        txt(g, "Friendly fire", 450, 307, TEXT);
        txt(g, "Particle effects", 450, 341, TEXT);
        txt(g, "Weapon unlocks by level", 450, 375, TEXT);
        txt(g, "Arena size (next build)", 450, 409, TEXT);
        ctxt(g, (s.arenaHalf * 2 + 1) + " blocks", cx, 409, TEXT);
        txt(g, s.arenaBuilt ? "Arena: built" : "Arena: builds automatically on first match", 450, 438, DIM);
    }

    private void drawResults(GuiGraphics g) {
        ResultPacket r = ClientState.result;
        rect(g, 60, 40, W - 120, 440, BG);
        if (r == null) {
            ctxt(g, "No results yet.", W / 2, 200, DIM);
            return;
        }
        boolean win = r.winner == r.myTeam;
        int col = win ? GREEN : RED;
        rect(g, 60, 40, (W - 120) / 2, 4, RED);
        rect(g, W / 2, 40, (W - 120) / 2, 4, BLUE);
        bigCentered(g, win ? "VICTORY" : "DEFEAT", W / 2, 60, col, 4.0F);
        ctxt(g, (r.winner == 0 ? "RED" : "BLUE") + " TEAM WINS   " + r.red + " - " + r.blue, W / 2, 106, TEXT);
        ctxt(g, "+" + r.xpGain + " XP    LEVEL " + r.newLevel, W / 2, 122, GOLD);

        txt(g, "PLAYER", 120, 150, GOLD);
        txt(g, "TEAM", 360, 150, GOLD);
        txt(g, "K", 470, 150, GOLD);
        txt(g, "D", 520, 150, GOLD);
        txt(g, "A", 570, 150, GOLD);
        int y = 168;
        for (Row row : r.rows) {
            if (y > 400) break;
            int c = row.team == 0 ? RED : BLUE;
            rect(g, 100, y - 2, W - 200, 14, 0xFF1B2232);
            rect(g, 100, y - 2, 3, 14, c);
            txt(g, (row.bot ? "[BOT] " : "") + clip(row.name, 230), 120, y, TEXT);
            txt(g, row.team == 0 ? "RED" : "BLUE", 360, y, c);
            txt(g, String.valueOf(row.kills), 470, y, TEXT);
            txt(g, String.valueOf(row.deaths), 520, y, TEXT);
            txt(g, String.valueOf(row.assists), 570, y, TEXT);
            y += 18;
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        double vx = (mx - ox) / sc;
        double vy = (my - oy - animOffsetY * sc) / sc;

        for (int i = btns.size() - 1; i >= 0; i--) {
            Btn b = btns.get(i);
            if (b.hit(vx, vy)) {
                if (!b.enabled) return true;
                ClientHooks.click();
                b.action.run();
                return true;
            }
        }
        if (page == ModNetwork.PAGE_ARSENAL && vy >= AY && vy < AY + AH) {
            List<WeaponDef> list = list();
            for (int i = 0; i < list.size(); i++) {
                int x = AX + (i % 2) * (CW + 8);
                int y = AY + (i / 2) * PITCH - scroll;
                if (vx >= x && vx < x + CW && vy >= y && vy < y + CH) {
                    WeaponDef d = list.get(i);
                    if (st().locks && st().level < d.unlockLevel) {
                        ClientHooks.play(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASS, 0.5F);
                    } else {
                        ClientHooks.click();
                        send("select", d.key, 0);
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (page == ModNetwork.PAGE_ARSENAL) {
            scroll = Math.max(0, scroll - (int) (delta * 40));
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (ClientSetup.OPEN.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
