package com.darkkyoung.beddefense.client;

import com.darkkyoung.beddefense.HorrorKind;
import com.darkkyoung.beddefense.SleeplessMob;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** Independent joint hierarchy, in sixteenths of a block. The face has a finer grid. */
final class HorrorModel extends EntityModel<HorrorModel.State> {
    static final class State extends LivingEntityRenderState {
        int phase;
        float phaseAge;
        float gripDistance=2.15f;
    }
    private final HorrorKind kind;
    private final WatcherRig watcher;
    private final ModelPart hips, spine, neck, head, jaw;
    private final Limb[] limbs = new Limb[2];
    private record Limb(ModelPart arm, ModelPart elbow, ModelPart hand, ModelPart fingers,
                        ModelPart thigh, ModelPart knee, ModelPart foot) {}

    HorrorModel(HorrorKind kind) {
        super(kind == HorrorKind.WATCHER ? WatcherRig.build() : build(kind));
        this.kind = kind;
        watcher=kind==HorrorKind.WATCHER?new WatcherRig(root):null;
        if(watcher!=null){hips=spine=neck=head=jaw=null;return;}
        hips = root.getChild("hips");
        spine = hips.getChild("spine");
        neck = spine.getChild("neck");
        head = neck.getChild("head");
        jaw = head.getChild("jaw");
        for (int i=0; i<2; i++) {
            var arm = spine.getChild("arm"+i);
            var elbow = arm.getChild("elbow");
            var hand = elbow.getChild("hand");
            var thigh = hips.getChild("thigh"+i);
            var knee = thigh.getChild("knee");
            limbs[i] = new Limb(arm, elbow, hand, hand.getChild("fingers"), thigh, knee, knee.getChild("foot"));
        }
    }

    private static CubeListBuilder shade(int n) {
        return CubeListBuilder.create().texOffs(160, n*24);
    }
    private static CubeListBuilder link(int color, float width, float length) {
        return shade(color).addBox(-width/2, -.35f, -width/2, width, length+.65f, width);
    }
    private static ModelPart build(HorrorKind kind) {
        boolean tall = kind == HorrorKind.WATCHER, low = kind == HorrorKind.CRAWLER;
        boolean veil = kind == HorrorKind.INTRUDER, copy = kind == HorrorKind.MIMIC;
        float leg = tall ? 8 : low ? 5 : 6.5f;
        float back = tall ? 10 : low ? 9 : 8.5f;
        float throat = tall ? 4 : veil ? 5 : 2;
        float arm = tall ? 9 : low ? 5.35f : veil ? 8.2f : 5.8f;
        float shoulder = low ? 4.2f : copy ? 4.5f : 3.5f;
        float width = copy ? 2.9f : low ? 1.85f : 1.52f;
        int skin = low ? 3 : 0;
        MeshDefinition mesh = new MeshDefinition();
        var pelvis = mesh.getRoot().addOrReplaceChild("hips", shade(skin)
            .addBox(-2.4f,-1,-1.5f,4.8f,2.3f,3), PartPose.offset(0,24-2*leg,0));
        var torso = shade(copy ? 2 : skin)
            .addBox(-1.7f,-back,-1.4f,3.4f,back,2.8f)
            .addBox(-shoulder+.3f,-back-1,-1.8f,2*shoulder-.6f,copy?9:4,3.6f);
        if (low || tall) {
            for (int j=0;j<5;j++) {
                float w=5.6f-.45f*j;
                torso.texOffs(190, low ? 96 : 24).addBox(-w/2,-back+j*1.24f,-1.95f,w,.43f,3.97f);
                torso.addBox(-.5f,-back+j*1.5f,1.44f,1,.87f,1.37f);
            }
        }
        if (veil) {
            for (int j=0;j<7;j++) torso.texOffs(192,(j%2)*24)
                .addBox(j-3.5f,-back,-1.7f+(j%3)*.75f,1.08f,15+(j*5)%7,2.25f);
        }
        if (copy) torso.texOffs(188,24).addBox(-.5f,-back,-2,1,8,.33f);
        var body = pelvis.addOrReplaceChild("spine",torso,PartPose.ZERO);
        var neck = body.addOrReplaceChild("neck",shade(skin)
            .addBox(-.97f,-throat-3,-.95f,1.94f,throat+4,1.9f), PartPose.offset(0,-back,0));
        var skull = neck.addOrReplaceChild("head",shade(0)
            .addBox(-2.76f,-3.85f,-2.88f,5.52f,7.8f,5.63f)
            .addBox(-2.28f,-3.18f,2.64f,4.56f,5.15f,.72f),PartPose.offset(0,-throat-4,0));
        // The lower 24 rows pivot at the jaw.
        for (int part=0;part<2;part++) {
            var mask=CubeListBuilder.create();
            mask.texOffs(0,part==0?0:83).addBox(-32,0,-31,64,part==0?56:24,2);
            skull.addOrReplaceChild(part==0?"face":"jaw",mask,
                new PartPose(0,part==0?-4:1.6f,0,0,0,0,.1f,.1f,.1f));
        }
        for (int i=0;i<2;i++) {
            int side=i==0?-1:1;
            var upper = body.addOrReplaceChild("arm"+i,link(copy?2:skin,width,arm),
                PartPose.offset(shoulder*side,-back,0));
            var fore=upper.addOrReplaceChild("elbow",link(copy?1:skin,width*.81f,arm),
                PartPose.offset(0,arm,0));
            var palm=fore.addOrReplaceChild("hand",shade(low||copy?3:1)
                .addBox(-1.13f,-.3f,-.64f,2.26f,2.26f,1.28f)
                .addBox(-side*1.14f-.32f,.45f,-.83f,.64f,2,.73f),PartPose.offset(0,arm,0));
            var fingers=shade(low||copy?3:1);
            for(int j=0;j<4;j++) fingers.addBox(j*.6f-1.14f,0,-.37f,.39f,
                (copy?1.6f:3.65f)-Math.abs(j-1.4f)*.44f,.62f);
            palm.addOrReplaceChild("fingers",fingers,PartPose.offset(0,1.85f,0));
            var thigh=pelvis.addOrReplaceChild("thigh"+i,link(skin,width,leg),PartPose.offset(side*1.52f,0,0));
            var shin=thigh.addOrReplaceChild("knee",link(skin,width*.84f,leg-.85f),PartPose.offset(0,leg,0));
            shin.addOrReplaceChild("foot",shade(skin).addBox(-1,-.22f,-2.45f,2,1.22f,3.35f),
                PartPose.offset(0,leg-1,0));
        }
        return mesh.getRoot().bake(256,128);
    }
    private static float wave(float x) { return (float)Math.sin(x); }
    private static float ease(float x) { x=Math.clamp(x,0,1); return x*x*(3-2*x); }

    @Override public void setupAnim(State s) {
        super.setupAnim(s);
        if(watcher!=null){watcher.animate(s);return;}
        float age=s.phaseAge;
        boolean low=kind==HorrorKind.CRAWLER, copy=kind==HorrorKind.MIMIC;
        boolean veil=kind==HorrorKind.INTRUDER, tall=kind==HorrorKind.WATCHER;
        boolean run=s.phase==SleeplessMob.RUN;
        boolean moving=run||s.phase==SleeplessMob.WALK;
        boolean held=s.phase==SleeplessMob.GRIP;
        float wind=s.phase==SleeplessMob.WINDUP?ease(age/kind.windup):0;
        float hit=s.phase==SleeplessMob.STRIKE?1-ease(age/8):0;
        float grip=held?ease(age/19):0;
        float reach=held?1:Math.max(hit,ease((wind-.6f)*2.5f));
        // Step the pose clock only. World movement, interpolation and camera remain real time.
        float step=(float)Math.floor(age/(copy?4:2))*(copy?-.88f:run?1.08f:.51f);
        float stride=moving?wave(step):0;
        float tremor=wave((float)Math.floor(s.ageInTicks*.58f)*8.3f);
        float snap=s.phase==SleeplessMob.WATCH && age>=4 ? 1 : wind;
        float rise=low?(run?.82f:Math.max(wind,hit)):0;
        if (low) {
            hips.y+=2.65f*(1-rise)-.4f*rise-2.65f*Math.abs(stride)*(1-rise);
            spine.xRot=1.04f-.89f*rise+.065f*stride;
            neck.xRot=-.62f*spine.xRot;
            head.zRot=.35f*stride+hit*1.38f;
        } else if (veil) {
            hips.y-=2.1f+wave(s.ageInTicks*.092f)*.75f;
            neck.yScale=1+.32f*wind;
            spine.zRot=tremor*.086f;
            head.zRot=.08f+wind*2.88f;
            head.xScale=head.yScale=head.zScale=1+reach*.36f;
        } else if (copy) {
            spine.yRot=stride*.46f;
            head.yRot=-spine.yRot*1.9f;
            head.zRot=-.12f+(tremor>.62f?.68f:0)+wind*.98f;
            spine.xRot=.11f+hit*.55f;
        } else {
            spine.xRot=.07f+(run?.21f:0);
            head.zRot=.045f*tremor+(held?.14f*(1-grip):snap*1.36f);
            neck.xRot=held?0:-wind*.47f;
            if (held) spine.xRot=0;
        }
        head.yRot+=Math.clamp(s.yRot,-43,43)*.01745f;
        head.xRot=-spine.xRot-neck.xRot+Math.clamp(s.xRot,-36,36)*.01745f;
        if (held) head.xRot=head.yRot=0;
        jaw.y+=(copy?2.6f:1.38f)*Math.max(wind,Math.max(grip,hit));
        jaw.xRot=-(hit+grip)*.16f;
        for (int i=0;i<2;i++) {
            var l=limbs[i];
            int side=i==0?-1:1;
            float swing=stride*side;
            l.thigh.xRot=veil?.12f*side:-swing*(low?.8f:.46f);
            l.knee.xRot=veil?.06f:Math.max(0,swing)*.44f;
            if(low) {
                l.thigh.xRot=1.19f*(1-rise)-swing*.44f;
                l.thigh.zRot=-side*.33f;
                l.knee.xRot=-1.46f*(1-rise)+.45f*Math.max(0,swing);
            }
            l.foot.xRot=-l.thigh.xRot-l.knee.xRot;
            l.arm.xRot=-spine.xRot+(veil?-.12f:copy?.42f*swing:.13f*swing)-reach*1.33f;
            l.arm.zRot=side*(-.14f-wind*.98f*(1-reach)-.14f*reach);
            l.elbow.xRot=-.14f-reach*.25f;
            if (low) {
                l.arm.xRot+=.24f*swing-.60f*(1-rise);
                l.elbow.xRot-=.24f*(1-rise);
                l.arm.zRot-=side*.22f;
            }
            if (veil) {
                l.foot.visible=false;
                l.knee.yScale=i==0?.63f:.37f;
                l.arm.yScale=1+.32f*reach;
                l.arm.zRot+=side*.1f*tremor;
            }
            if (copy) l.arm.xRot+=side*(wind-hit)*1.19f;
            l.hand.yRot=-side*reach*1.1f;
            l.fingers.xRot=-.16f-(held?grip:hit)*1.31f;
        }
    }
}
