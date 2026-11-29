package com.example.arenashowdown.bot;

import com.example.arenashowdown.match.MatchManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Goals that drive ArenaBot. All run server-side only. */
public final class BotGoals {
    private BotGoals() {
    }

    // difficulty tables: easy / normal / hard
    private static final float[] DAMAGE = {2.0F, 3.0F, 4.0F};
    private static final float[] ACCURACY = {0.35F, 0.55F, 0.78F};
    private static final int[] COOLDOWN = {26, 18, 11};
    private static final double[] RANGE = {18.0D, 24.0D, 30.0D};

    /** Find the nearest enemy, close in to a firing distance, strafe, shoot (hitscan) or melee. */
    public static class Combat extends Goal {
        private final ArenaBot bot;
        private LivingEntity target;
        private int cooldown;
        private int retarget;
        private int strafeTicks;
        private float strafe;

        public Combat(ArenaBot bot) {
            this.bot = bot;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!MatchManager.get().isRoundLive()) return false;
            if (--retarget <= 0 || target == null || !target.isAlive()) {
                retarget = 10;
                target = MatchManager.get().nearestEnemy(bot);
            }
            return target != null && target.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void stop() {
            target = null;
            bot.getNavigation().stop();
        }

        @Override
        public void tick() {
            if (target == null) return;
            int diff = bot.getBotDifficulty();
            bot.getLookControl().setLookAt(target, 40.0F, 40.0F);
            double dist = bot.distanceTo(target);
            boolean los = bot.hasLineOfSight(target);
            double preferred = 9.0D + diff * 3.0D;

            if (!los || dist > preferred + 6.0D) {
                bot.getNavigation().moveTo(target, 1.15D);
            } else if (dist < 4.0D) {
                bot.getNavigation().stop();
                bot.getMoveControl().strafe(-0.6F, strafe);
            } else {
                bot.getNavigation().stop();
                if (--strafeTicks <= 0) {
                    strafeTicks = 15 + bot.getRandom().nextInt(25);
                    strafe = bot.getRandom().nextBoolean() ? 0.8F : -0.8F;
                }
                bot.getMoveControl().strafe(0.0F, strafe);
            }

            if (cooldown > 0) cooldown--;
            if (cooldown > 0 || !(bot.level() instanceof ServerLevel level)) return;

            if (dist <= 2.6D) {
                cooldown = 20;
                bot.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                target.hurt(level.damageSources().mobAttack(bot), 4.0F);
            } else if (los && dist <= RANGE[diff]) {
                cooldown = COOLDOWN[diff];
                shoot(level, diff);
            }
        }

        private void shoot(ServerLevel level, int diff) {
            Vec3 from = bot.getEyePosition();
            Vec3 to = target.getEyePosition();
            bot.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            level.playSound(null, bot.getX(), bot.getY(), bot.getZ(), SoundEvents.ARROW_SHOOT, SoundSource.HOSTILE, 0.8F, 1.9F);

            boolean hit = bot.getRandom().nextFloat() < ACCURACY[diff];
            Vec3 aim = hit ? to : to.add((bot.getRandom().nextDouble() - 0.5D) * 3.0D, (bot.getRandom().nextDouble() - 0.5D) * 2.0D, (bot.getRandom().nextDouble() - 0.5D) * 3.0D);
            var clip = level.clip(new ClipContext(from, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, bot));
            Vec3 end = clip.getType() == HitResult.Type.MISS ? aim : clip.getLocation();
            // tracer particles
            Vec3 dir = end.subtract(from);
            int steps = Math.min(12, (int) (dir.length() / 1.5D));
            for (int i = 1; i <= steps; i++) {
                Vec3 p = from.add(dir.scale(i / (double) (steps + 1)));
                level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            }
            if (hit && clip.getType() == HitResult.Type.MISS) {
                target.hurt(level.damageSources().mobAttack(bot), DAMAGE[diff]);
            }
        }
    }

    /** No target: follow a human teammate, otherwise push through the arena toward the enemy half. */
    public static class Advance extends Goal {
        private final ArenaBot bot;
        private int repath;

        public Advance(ArenaBot bot) {
            this.bot = bot;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return MatchManager.get().isRoundLive();
        }

        @Override
        public void tick() {
            if (--repath > 0 && !bot.getNavigation().isDone()) return;
            repath = 40 + bot.getRandom().nextInt(40);
            LivingEntity mate = MatchManager.get().nearestHumanTeammate(bot);
            if (mate != null && bot.distanceTo(mate) > 9.0F) {
                bot.getNavigation().moveTo(mate, 1.0D);
                return;
            }
            Vec3 obj = MatchManager.get().patrolPoint(bot);
            if (obj != null && bot.level() instanceof ServerLevel level) {
                BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(obj));
                bot.getNavigation().moveTo(top.getX() + 0.5D, top.getY(), top.getZ() + 0.5D, 1.0D);
            }
        }
    }
}
