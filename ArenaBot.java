package com.example.arenashowdown.bot;

import com.example.arenashowdown.match.MatchManager;
import com.example.arenashowdown.match.Team;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.level.Level;

/**
 * A real, server-ticked combat bot (not a villager). Movement uses the vanilla ground navigation,
 * decisions are made by custom goals (see BotGoals). Team and difficulty are synced entity data.
 */
public class ArenaBot extends PathfinderMob {
    private static final EntityDataAccessor<Integer> TEAM = SynchedEntityData.defineId(ArenaBot.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DIFFICULTY = SynchedEntityData.defineId(ArenaBot.class, EntityDataSerializers.INT);

    /** Set by MatchManager before the entity is added. Bots loaded from disk never have it and are removed. */
    public boolean matchSpawned;
    private String botName = "Bot";

    public ArenaBot(EntityType<? extends ArenaBot> type, Level level) {
        super(type, level);
        this.setCustomNameVisible(true);
        this.setPersistenceRequired();
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.FOLLOW_RANGE, 48.0D)
                .add(Attributes.ATTACK_DAMAGE, 3.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(TEAM, 0);
        this.entityData.define(DIFFICULTY, 1);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new BotGoals.Combat(this));
        this.goalSelector.addGoal(2, new BotGoals.Advance(this));
        this.goalSelector.addGoal(3, new RandomLookAroundGoal(this));
    }

    public Team getTeam_() {
        return Team.byIndex(this.entityData.get(TEAM));
    }

    public int getTeamIndex() {
        return this.entityData.get(TEAM);
    }

    public int getBotDifficulty() {
        return this.entityData.get(DIFFICULTY);
    }

    public void setup(Team team, int difficulty, String name) {
        this.entityData.set(TEAM, team.ordinal());
        this.entityData.set(DIFFICULTY, Math.max(0, Math.min(2, difficulty)));
        this.botName = name;
        refreshName();
    }

    /** Name tag shows team colour and live health. */
    public void refreshName() {
        Team t = getTeam_();
        int hp = (int) Math.ceil(this.getHealth());
        int max = (int) this.getMaxHealth();
        this.setCustomName(Component.literal("[" + t.label + "] " + botName + "  " + hp + "/" + max + " \u2764")
                .withStyle(t.format));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!this.level().isClientSide && this.tickCount % 10 == 0) {
            refreshName();
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** Bots are never written to disk, so a crash or restart cannot leave orphan bots behind. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        // intentionally nothing
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide && !MatchManager.get().isBotManaged(this)) {
            this.discard();
        }
    }
}
