package com.example.arenashowdown.match;

import com.example.arenashowdown.data.ArenaData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Builds an original, symmetric Red vs Blue arena out of vanilla blocks.
 * Local coordinates: dx / dz are offsets from the arena centre, dy is relative to the standing level
 * (floor blocks are at dy = -1). Red spawn is on the -Z side, Blue on the +Z side.
 */
public final class ArenaBuilder {
    private final ServerLevel level;
    private final int cx, y0, cz, half;

    private ArenaBuilder(ServerLevel level, BlockPos origin, int half) {
        this.level = level;
        this.cx = origin.getX();
        this.y0 = origin.getY();
        this.cz = origin.getZ();
        this.half = half;
    }

    public static void build(ServerLevel level, BlockPos origin, ArenaData data) {
        int half = Math.max(20, Math.min(48, data.half));
        new ArenaBuilder(level, origin, half).run();
        data.built = true;
        data.dim = level.dimension().location().toString();
        data.cx = origin.getX();
        data.cy = origin.getY();
        data.cz = origin.getZ();
        data.half = half;
        data.redSpawn = null;
        data.blueSpawn = null;
        data.setDirty();
    }

    // ------------------------------------------------------------------ helpers

    private void set(int dx, int dy, int dz, BlockState s) {
        level.setBlock(new BlockPos(cx + dx, y0 + dy, cz + dz), s, Block.UPDATE_CLIENTS);
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    set(x, y, z, s);
                }
            }
        }
    }

    /** Fill a box and its mirror images in X and Z (4 copies). */
    private void sym(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        fill(x1, y1, z1, x2, y2, z2, s);
        fill(-x1, y1, z1, -x2, y2, z2, s);
        fill(x1, y1, -z1, x2, y2, -z2, s);
        fill(-x1, y1, -z1, -x2, y2, -z2, s);
    }

    private static BlockState b(Block b) {
        return b.defaultBlockState();
    }

    // ------------------------------------------------------------------ build

    private void run() {
        final BlockState air = b(Blocks.AIR);
        final BlockState tiles = b(Blocks.DEEPSLATE_TILES);
        final BlockState polished = b(Blocks.POLISHED_DEEPSLATE);
        final BlockState bricks = b(Blocks.DEEPSLATE_BRICKS);
        final BlockState wall = b(Blocks.POLISHED_BLACKSTONE_BRICKS);
        final BlockState lantern = b(Blocks.SEA_LANTERN);
        final BlockState red = b(Blocks.RED_CONCRETE);
        final BlockState blue = b(Blocks.BLUE_CONCRETE);
        final BlockState glass = b(Blocks.TINTED_GLASS);
        final BlockState bars = b(Blocks.IRON_BARS);
        final BlockState quartz = b(Blocks.SMOOTH_QUARTZ);
        final int top = 32;

        // 1. clear the volume and lay a solid foundation
        fill(-half, 0, -half, half, top, half, air);
        fill(-half, -4, -half, half, -2, half, b(Blocks.STONE_BRICKS));

        // 2. floor: checkerboard with team zones and lighting
        for (int x = -half; x <= half; x++) {
            for (int z = -half; z <= half; z++) {
                BlockState f = ((x + z) & 1) == 0 ? tiles : polished;
                if (z <= -(half - 9)) f = ((x + z) & 1) == 0 ? red : b(Blocks.RED_TERRACOTTA);
                if (z >= (half - 9)) f = ((x + z) & 1) == 0 ? blue : b(Blocks.BLUE_TERRACOTTA);
                if (Math.floorMod(x, 8) == 0 && Math.floorMod(z, 8) == 0) f = lantern;
                if (z == 0 && Math.abs(x) < half - 1) f = quartz;
                set(x, -1, z, f);
            }
        }
        // centre emblem: ring of dark prismarine
        for (int x = -7; x <= 7; x++) {
            for (int z = -7; z <= 7; z++) {
                int d2 = x * x + z * z;
                if (d2 >= 36 && d2 <= 49) set(x, -1, z, b(Blocks.DARK_PRISMARINE));
            }
        }

        // 3. perimeter wall with light strip + invisible barrier so nobody can jump out
        for (int i = -half; i <= half; i++) {
            for (int dy = 0; dy <= 9; dy++) {
                BlockState w = dy == 4 && Math.floorMod(i, 6) == 0 ? lantern : wall;
                set(i, dy, -half, w);
                set(i, dy, half, w);
                set(-half, dy, i, w);
                set(half, dy, i, w);
            }
            for (int dy = 10; dy <= 26; dy++) {
                set(i, dy, -half, b(Blocks.BARRIER));
                set(i, dy, half, b(Blocks.BARRIER));
                set(-half, dy, i, b(Blocks.BARRIER));
                set(half, dy, i, b(Blocks.BARRIER));
            }
        }

        // 4. spawn zones: divider walls with three gates, coloured trim, roofed and lit
        for (int side = -1; side <= 1; side += 2) {
            BlockState team = side < 0 ? red : blue;
            int dz = side * (half - 10);
            for (int x = -half + 1; x <= half - 1; x++) {
                boolean gate = Math.abs(x) <= 3 || Math.abs(Math.abs(x) - 17) <= 1;
                if (gate) continue;
                fill(x, 0, dz, x, 0, dz, team);
                fill(x, 1, dz, x, 4, dz, wall);
                fill(x, 5, dz, x, 5, dz, team);
            }
            for (int x = -half + 1; x <= half - 1; x++) {
                for (int z = Math.min(side * (half - 1), dz); z <= Math.max(side * (half - 1), dz); z++) {
                    set(x, 7, z, b(Blocks.SMOOTH_STONE));
                    if (Math.floorMod(x, 5) == 0 && Math.floorMod(z, 5) == 0) set(x, 6, z, b(Blocks.GLOWSTONE));
                }
            }
        }

        // 5. central raised platform (11x11) with steps on all sides
        fill(-5, 0, -5, 5, 2, 5, bricks);
        fill(-4, 3, -4, 4, 3, 4, polished);
        fill(-5, 3, -5, 5, 3, -5, bars);
        fill(-5, 3, 5, 5, 3, 5, bars);
        fill(-5, 3, -5, -5, 3, 5, bars);
        fill(5, 3, -5, 5, 3, 5, bars);
        for (int s = -1; s <= 1; s += 2) { // stairs to the platform from +/-Z and +/-X
            fill(-1, 0, s * 6, 1, 0, s * 6, bricks);
            fill(-1, 1, s * 5, 1, 1, s * 5, air);
            fill(-1, 3, s * 5, 1, 3, s * 5, air);
            fill(s * 6, 0, -1, s * 6, 0, 1, bricks);
            fill(s * 5, 3, -1, s * 5, 3, 1, air);
        }
        // centre cover on the platform
        fill(-1, 4, -1, 1, 4, 1, bricks);
        set(0, 5, 0, lantern);

        // 6. cover blocks (mirrored in four quadrants)
        sym(8, 0, 6, 10, 1, 7, bricks);
        sym(14, 0, 12, 15, 2, 13, bricks);
        sym(20, 0, 3, 20, 1, 8, bricks);
        sym(5, 0, 14, 9, 1, 14, wall);
        sym(26, 0, 14, 27, 2, 15, bricks);
        sym(12, 0, 20, 13, 1, 21, b(Blocks.POLISHED_ANDESITE));
        sym(3, 0, 19, 3, 2, 19, b(Blocks.IRON_BLOCK));

        // 7. side corridors: inner walls with gaps and window slits
        for (int sx = -1; sx <= 1; sx += 2) {
            int wx = sx * (half - 9);
            for (int z = -(half - 12); z <= half - 12; z++) {
                boolean gap = Math.abs(z) <= 3 || Math.abs(Math.abs(z) - 15) <= 1;
                if (gap) continue;
                fill(wx, 0, z, wx, 1, z, wall);
                fill(wx, 2, z, wx, 2, z, Math.floorMod(z, 4) == 0 ? bars : wall);
                fill(wx, 3, z, wx, 3, z, wall);
            }
        }

        // 8. elevated flank platforms (height 4) reached by steps, with railings
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                int px = sx * 17;
                int pz = sz * 10;
                // pillars
                for (int ox = -3; ox <= 3; ox += 6) {
                    for (int oz = -3; oz <= 3; oz += 6) {
                        fill(px + ox, 0, pz + oz, px + ox, 3, pz + oz, bricks);
                    }
                }
                fill(px - 3, 4, pz - 3, px + 3, 4, pz + 3, polished);
                // railings
                for (int i = -3; i <= 3; i++) {
                    set(px + i, 5, pz - 3, bars);
                    set(px + i, 5, pz + 3, bars);
                    set(px - 3, 5, pz + i, bars);
                    set(px + 3, 5, pz + i, bars);
                }
                // steps toward the map centre line (z direction)
                for (int i = 0; i < 4; i++) {
                    int zz = pz + (-sz) * (4 + i);
                    fill(px, 0, zz, px + 1, i, zz, bricks);
                }
                // open the railing where the steps arrive
                set(px, 5, pz + (-sz) * 3, air);
                set(px + 1, 5, pz + (-sz) * 3, air);
                set(px, 4, pz + (-sz) * 3, polished);
                set(px + 1, 4, pz + (-sz) * 3, polished);
                set(px, 5, pz, lantern);
            }
        }

        // 9. observation towers in the four corners (ladder inside, glass windows, deck on top)
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                int tx = sx * (half - 4);
                int tz = sz * (half - 14);
                fill(tx - 2, 0, tz - 2, tx + 2, 9, tz + 2, wall);
                fill(tx - 1, 0, tz - 1, tx + 1, 8, tz + 1, air);
                fill(tx - 2, 3, tz, tx - 2, 5, tz, glass);
                fill(tx + 2, 3, tz, tx + 2, 5, tz, glass);
                // doorway facing the arena centre
                int dz = -sz;
                fill(tx, 0, tz + dz * 2, tx, 1, tz + dz * 2, air);
                // ladder on the outer-facing wall inside the tower
                Direction face = sz > 0 ? Direction.NORTH : Direction.SOUTH;
                for (int dy = 0; dy <= 8; dy++) {
                    set(tx + 1, dy, tz + sz, b(Blocks.LADDER).setValue(LadderBlock.FACING, face));
                }
                fill(tx - 2, 9, tz - 2, tx + 2, 9, tz + 2, polished);
                fill(tx + 1, 9, tz + sz, tx + 1, 9, tz + sz, air);
                for (int i = -2; i <= 2; i++) {
                    set(tx + i, 10, tz - 2, bars);
                    set(tx + i, 10, tz + 2, bars);
                    set(tx - 2, 10, tz + i, bars);
                    set(tx + 2, 10, tz + i, bars);
                }
                set(tx, 10, tz, lantern);
            }
        }

        // 10. team banners: coloured concrete columns beside each spawn
        for (int x : new int[]{-half + 2, half - 2}) {
            fill(x, 0, -(half - 2), x, 5, -(half - 2), red);
            fill(x, 0, half - 2, x, 5, half - 2, blue);
            set(x, 6, -(half - 2), lantern);
            set(x, 6, half - 2, lantern);
        }
    }
}
