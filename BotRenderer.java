package com.example.arenashowdown.client;

import com.example.arenashowdown.bot.ArenaBot;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;

/** Renders bots as player-shaped figures wearing team-coloured leather armour and their rifle. */
public class BotRenderer extends HumanoidMobRenderer<ArenaBot, HumanoidModel<ArenaBot>> {
    private static final ResourceLocation TEXTURE = new ResourceLocation("textures/entity/player/wide/steve.png");

    public BotRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        this.addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                ctx.getModelManager()));
    }

    @Override
    public ResourceLocation getTextureLocation(ArenaBot bot) {
        return TEXTURE;
    }
}
