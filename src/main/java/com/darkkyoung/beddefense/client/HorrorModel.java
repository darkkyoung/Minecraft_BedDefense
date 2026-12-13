package com.darkkyoung.beddefense.client;

import com.darkkyoung.beddefense.SleeplessMob;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** Original proportional rig and procedural key poses; phase comes from the authoritative mob AI. */
final class HorrorModel extends HumanoidModel<HumanoidRenderState> {
    static final class State extends HumanoidRenderState {
        int phase;
        float phaseAge;
    }
    private final boolean tall;
    HorrorModel(ModelPart root,boolean tall){super(root);this.tall=tall;}
    private static float wave(float x){return (float)Math.sin(x);}
    private static float ease(float x){x=Math.clamp(x,0f,1f);return x*x*(3-2*x);}
    private static float lerp(float a,float b,float k){return a+(b-a)*k;}
    private static void scalePart(ModelPart p,float x,float y,float z){p.xScale=x;p.yScale=y;p.zScale=z;}
    @Override public void setupAnim(HumanoidRenderState render){
        super.setupAnim(render);
        State s=(State)render;
        float a=s.phaseAge, age=s.ageInTicks, blend=ease(a/4f);
        // A narrow, long-armed silhouette versus a crooked, broader human imitation.
        scalePart(head,tall?.79f:.96f,tall?1.13f:1f,tall?.82f:1f);
        scalePart(body,tall?.76f:.91f,1f,tall?.82f:.95f);
        scalePart(rightArm,tall?.67f:.83f,tall?1.39f:1.10f,tall?.72f:.86f);
        scalePart(leftArm,tall?.67f:.88f,tall?1.39f:1.19f,tall?.72f:.89f);
        scalePart(rightLeg,tall?.76f:.91f,1f,tall?.80f:.93f);
        scalePart(leftLeg,tall?.76f:.93f,1f,tall?.80f:.93f);
        head.zRot+=tall?.025f*wave(age*.07f):.13f+.035f*wave(age*.11f);
        rightArm.zRot+=tall?.09f:.12f;
        leftArm.zRot-=tall?.09f:.18f;
        switch(s.phase){
            case SleeplessMob.WATCH, SleeplessMob.IDLE -> {
                // Hold still rather than playing the ordinary zombie walk at rest.
                rightArm.xRot=lerp(rightArm.xRot,-.10f+.02f*wave(age*.11f),blend);
                leftArm.xRot=lerp(leftArm.xRot,.12f-.02f*wave(age*.11f),blend);
                head.zRot=lerp(head.zRot,tall?.20f+.045f*wave(age*.08f):-.19f,blend);
                rightLeg.xRot*=1-blend;leftLeg.xRot*=1-blend;
            }
            case SleeplessMob.WALK -> {
                rightArm.xRot=rightArm.xRot*(tall?.40f:.72f)-.13f;
                leftArm.xRot=leftArm.xRot*(tall?.40f:.72f)+.12f;
                head.zRot+=.055f*wave(age*.21f);
            }
            case SleeplessMob.RUN -> {
                rightArm.xRot=lerp(rightArm.xRot,-.80f+.38f*wave(age*.8f),blend);
                leftArm.xRot=lerp(leftArm.xRot,.35f-.58f*wave(age*.8f),blend);
                head.xRot+=.15f;head.zRot+=.12f*wave(age*.48f);
                rightLeg.xRot*=1.2f;leftLeg.xRot*=1.2f;
            }
            case SleeplessMob.WINDUP -> {
                float k=ease(a/(tall?15f:8f));
                rightArm.xRot=lerp(rightArm.xRot,tall?-1.65f:-2.30f,k);
                leftArm.xRot=lerp(leftArm.xRot,tall?-1.65f:-.88f,k);
                rightArm.yRot=lerp(rightArm.yRot,-.24f,k);
                leftArm.yRot=lerp(leftArm.yRot,.24f,k);
                head.zRot+=.12f*k;head.xRot-=.13f*k;
            }
            case SleeplessMob.GRIP -> {
                float tense=.055f*wave(a*1.15f);
                rightArm.xRot=lerp(rightArm.xRot,-1.57f+tense,blend);
                leftArm.xRot=lerp(leftArm.xRot,-1.57f-tense,blend);
                rightArm.yRot=-.27f;leftArm.yRot=.27f;
                head.zRot=.06f*wave(a*.78f);
                head.xRot+=.12f*ease(a/12f);
            }
            case SleeplessMob.STRIKE -> {
                float k=1-ease(a/8f);
                rightArm.xRot=lerp(rightArm.xRot,-2.05f,k);
                leftArm.xRot=lerp(leftArm.xRot,tall?-1.8f:-.42f,k);
                head.xRot+=.28f*k;head.zRot+=.11f*k;
            }
            case SleeplessMob.RECOVER -> {
                float k=1-ease(a/6f);
                rightArm.xRot-=.7f*k;leftArm.xRot-=.4f*k;
            }
            default -> {}
        }
    }
}
