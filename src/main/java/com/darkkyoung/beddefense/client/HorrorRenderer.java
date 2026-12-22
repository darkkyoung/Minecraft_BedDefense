package com.darkkyoung.beddefense.client;

import com.darkkyoung.beddefense.HorrorKind;
import com.darkkyoung.beddefense.SleeplessMob;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

final class HorrorRenderer extends MobRenderer<SleeplessMob, HorrorModel.State, HorrorModel> {
    private final Identifier skin;
    HorrorRenderer(EntityRendererProvider.Context context, HorrorKind kind) {
        super(context, new HorrorModel(kind), .35f);
        skin=Identifier.fromNamespaceAndPath("beddefense", "textures/entity/"+kind.id+".png");
    }
    @Override public HorrorModel.State createRenderState() { return new HorrorModel.State(); }
    @Override public void extractRenderState(SleeplessMob mob, HorrorModel.State state, float partial) {
        super.extractRenderState(mob,state,partial);
        state.phase=mob.animationPhase();
        state.phaseAge=mob.animationAge(partial);
        state.gripDistance=mob.gripDistance();
        if (state.phase==SleeplessMob.GRIP) state.bodyRot=mob.getYHeadRot();
    }
    @Override public Identifier getTextureLocation(HorrorModel.State state) { return skin; }
    @Override protected int getBlockLightLevel(SleeplessMob mob, BlockPos pos) {
        return Math.max(8, super.getBlockLightLevel(mob, pos));
    }
}
