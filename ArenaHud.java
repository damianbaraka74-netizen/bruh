package com.example.arenashowdown.client;

import com.example.arenashowdown.net.Row;
import com.example.arenashowdown.net.StatePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** In-match overlay: team scores, timer, round info and alive counts. */
public final class ArenaHud {
    private ArenaHud() {
    }

    public static String time(int secs) {
        return String.format("%d:%02d", secs / 60, secs % 60);
    }

    public static void render(GuiGraphics g, int w, int h) {
        StatePacket s = ClientState.state;
        Minecraft mc = Minecraft.getInstance();
        if (s.state == 0 || !s.inMatch || mc.options.hideGui) return;
        Font f = mc.font;
        int cx = w / 2;

        int redAlive = 0, blueAlive = 0;
        for (Row r : s.rows) {
            if (!r.alive) continue;
            if (r.team == 0) redAlive++; else blueAlive++;
        }

        g.fill(cx - 76, 4, cx - 26, 26, 0xD0B02E26);
        g.fill(cx + 26, 4, cx + 76, 26, 0xD03C44AA);
        g.fill(cx - 24, 4, cx + 24, 26, 0xD0101520);
        g.fill(cx - 76, 26, cx - 26, 28, 0xFFE0453A);
        g.fill(cx + 26, 26, cx + 76, 28, 0xFF3A7BE0);
        g.drawCenteredString(f, String.valueOf(s.red), cx - 51, 11, 0xFFFFFFFF);
        g.drawCenteredString(f, String.valueOf(s.blue), cx + 51, 11, 0xFFFFFFFF);

        String center = switch (s.state) {
            case 1 -> "LOBBY";
            case 2 -> "READY";
            case 3 -> time(s.secs);
            case 4 -> "END";
            default -> "DONE";
        };
        g.drawCenteredString(f, center, cx, 11, 0xFFE8ECF4);

        String sub = "ROUND " + Math.max(1, s.round) + "   FIRST TO " + s.wins;
        g.drawCenteredString(f, sub, cx, 42, 0xFFB8C0D0);
        if (s.sudden) {
            g.drawCenteredString(f, "SUDDEN DEATH", cx, 53, 0xFFFF5555);
        } else if (s.red == s.wins - 1 || s.blue == s.wins - 1) {
            g.drawCenteredString(f, "MATCH POINT", cx, 53, 0xFFF2B84B);
        }
        g.drawCenteredString(f, redAlive + " alive", cx - 51, 31, 0xFFE0453A);
        g.drawCenteredString(f, blueAlive + " alive", cx + 51, 31, 0xFF3A7BE0);

        if (s.state == 4) {
            g.drawCenteredString(f, "Press K to change your loadout", cx, 66, 0xFF4CD08A);
        }
    }
}
