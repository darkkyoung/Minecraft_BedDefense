package com.darkkyoung.beddefense.client;

import com.darkkyoung.beddefense.SleeplessMob;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

final class HorrorRenderer extends HumanoidMobRenderer<SleeplessMob, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    static final Identifier STALKER = Identifier.fromNamespaceAndPath("beddefense", "textures/entity/threshold_stalker.png");
    static final Identifier MIMIC = Identifier.fromNamespaceAndPath("beddefense", "textures/entity/footstep_mimic.png");
    private final boolean tall;

    HorrorRenderer(EntityRendererProvider.Context context, boolean tall) {
        super(context, new HorrorModel(context.bakeLayer(ModelLayers.HUSK),tall), .40f);
        this.tall = tall;
    }
    @Override public HumanoidRenderState createRenderState() { return new HorrorModel.State(); }
    @Override public void extractRenderState(SleeplessMob mob,HumanoidRenderState render,float partial){
        super.extractRenderState(mob,render,partial);
        var state=(HorrorModel.State)render;
        state.phase=mob.animationPhase();
        state.phaseAge=mob.animationAge(partial);
    }
    @Override public Identifier getTextureLocation(HumanoidRenderState state) { return tall ? STALKER : MIMIC; }
    @Override protected int getBlockLightLevel(SleeplessMob mob, BlockPos pos) {
        return Math.max(4, super.getBlockLightLevel(mob, pos));
    }
    @Override protected void scale(HumanoidRenderState render, PoseStack stack) {
        if (tall) stack.scale(.99f, 1.21f, .99f);
    }
}
