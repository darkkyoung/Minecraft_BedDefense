package com.darkkyoung.beddefense.client;

import com.darkkyoung.beddefense.HorrorKind;
import com.darkkyoung.beddefense.SleeplessMob;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

/** Original faceted, continuous-surface rig. Units are 1/16 of an unscaled block. */
final class WatcherRig {
    private static final int SIDES = 12;
    record Ring(float y, float rx, float rz, float cx, float cz, float v) {}
    private record Limb(ModelPart arm, ModelPart elbow, ModelPart hand, ModelPart[] fingers,
                        ModelPart[] tips, ModelPart thigh, ModelPart knee, ModelPart foot) {}
    private final ModelPart hips, spine, neck, head, jaw;
    private final Limb[] limbs = new Limb[2];

    WatcherRig(ModelPart root) {
        hips=root.getChild("hips"); spine=hips.getChild("spine"); neck=spine.getChild("neck");
        head=neck.getChild("head"); jaw=head.getChild("jaw");
        for(int i=0;i<2;i++){
            var arm=spine.getChild("arm"+i); var elbow=arm.getChild("elbow"); var hand=elbow.getChild("hand");
            var fingers=new ModelPart[5]; var tips=new ModelPart[5];
            for(int j=0;j<5;j++){ fingers[j]=hand.getChild("finger"+j);tips[j]=fingers[j].getChild("tip"); }
            var thigh=hips.getChild("thigh"+i); var knee=thigh.getChild("knee");
            limbs[i]=new Limb(arm,elbow,hand,fingers,tips,thigh,knee,knee.getChild("foot"));
        }
    }
    private static Ring r(float y,float rx,float rz,float cx,float cz,float v){return new Ring(y,rx,rz,cx,cz,v);}
    private static Ring r(float y,float rx,float rz,float v){return r(y,rx,rz,0,0,v);}
    private static ModelPart part(float x,float y,float z,List<ModelPart.Cube> mesh,Map<String,ModelPart> children){
        var p=new ModelPart(mesh,children);p.setInitialPose(PartPose.offset(x,y,z));p.resetPose();return p;
    }
    private static Map<String,ModelPart> children(){return new LinkedHashMap<>();}
    private static ModelPart.Vertex point(Ring ring,int j,int sides,float u0,float width){
        double a=j*Math.PI*2/sides;
        return new ModelPart.Vertex(ring.cx-(float)Math.sin(a)*ring.rx,ring.y,
            ring.cz+(float)Math.cos(a)*ring.rz,(u0+width*j/sides)/256f,ring.v/128f);
    }
    private static ModelPart.Polygon poly(ModelPart.Vertex a,ModelPart.Vertex b,ModelPart.Vertex c,ModelPart.Vertex d){
        Vector3f normal=new Vector3f(b.x()-a.x(),b.y()-a.y(),b.z()-a.z())
            .cross(new Vector3f(c.x()-a.x(),c.y()-a.y(),c.z()-a.z()));
        if(normal.lengthSquared()<1e-9f)normal.set(0,-1,0);else normal.normalize();
        return new ModelPart.Polygon(new ModelPart.Vertex[]{a,b,c,d},normal);
    }
    // ModelPart.Cube exposes an array of polygons; group up to six quads per cube.
    // Geometry and UVs are authored directly, without a flat face overlay or duplicate coplanar surfaces.
    private static List<ModelPart.Cube> mesh(int sides,float u,float width,Ring... rings){
        var polygons=new ArrayList<ModelPart.Polygon>();
        for(int i=0;i<rings.length-1;i++)for(int j=0;j<sides;j++){
            var a=point(rings[i],j,sides,u,width);var b=point(rings[i],j+1,sides,u,width);
            var c=point(rings[i+1],j+1,sides,u,width);var d=point(rings[i+1],j,sides,u,width);
            polygons.add(poly(a,d,c,b));
        }
        // End caps, using degenerate quads as triangles, with real non-zero surface area.
        for(int end=0;end<2;end++){
            var q=rings[end==0?0:rings.length-1];
            if(q.rx==0||q.rz==0)continue;
            for(int j=0;j<sides;j++){
                var a=point(q,j,sides,u,width);var b=point(q,j+1,sides,u,width);
                var center=new ModelPart.Vertex(q.cx,q.y,q.cz,132/256f,112/128f);
                a=a.remap(131/256f,111/128f); b=b.remap(133/256f,111/128f);
                polygons.add(end==0?poly(center,a,b,b):poly(center,b,a,a));
            }
        }
        var cubes=new ArrayList<ModelPart.Cube>();
        Direction[] dirs=Direction.values();
        for(int i=0;i<polygons.size();i+=6){
            int n=Math.min(6,polygons.size()-i);var faces=EnumSet.noneOf(Direction.class);
            float minX=Float.POSITIVE_INFINITY,minY=minX,minZ=minX,maxX=Float.NEGATIVE_INFINITY,maxY=maxX,maxZ=maxX;
            for(int j=0;j<n;j++){
                faces.add(dirs[j]);for(var v:polygons.get(i+j).vertices()){
                    minX=Math.min(minX,v.x());minY=Math.min(minY,v.y());minZ=Math.min(minZ,v.z());
                    maxX=Math.max(maxX,v.x());maxY=Math.max(maxY,v.y());maxZ=Math.max(maxZ,v.z());
                }
            }
            var cube=new ModelPart.Cube(0,0,minX,minY,minZ,Math.max(.01f,maxX-minX),Math.max(.01f,maxY-minY),Math.max(.01f,maxZ-minZ),0,0,0,false,256,128,faces);
            for(int j=0;j<n;j++)cube.polygons[j]=polygons.get(i+j);
            cubes.add(cube);
        }
        return cubes;
    }
    private static List<ModelPart.Cube> dark(Ring... rings){return mesh(8,152,96,rings);}
    private static List<ModelPart.Cube> link(float length,float start,float end){
        return dark(r(-.42f,start*.74f,start*.74f,3),r(.25f,start,start*.9f,10),
            r(length*.48f,start*.74f,start*.71f,46),r(length,end,end*.86f,89),r(length+.38f,end*.65f,end*.65f,96));
    }
    static ModelPart build(){
        var skullKids=children();
        // Split at the actual mouth plane. Identical rim coordinates at rest, continuous UVs.
        var lower=mesh(SIDES,0,128,r(0,1.35f,1.54f,0,-.94f,72),r(.94f,1.29f,1.32f,.08f,-.98f,84),
            r(1.85f,.89f,.92f,.13f,-.88f,94),r(2.15f,.42f,.43f,.12f,-.84f,99));
        skullKids.put("jaw",part(0,-1.65f,1,lower,children()));
        var skull=part(0,-3.55f,0,mesh(SIDES,0,128,r(-8.0f,.34f,.42f,-.06f,.21f,1),
            r(-7.62f,1.19f,1.09f,-.14f,.14f,8),r(-6.67f,1.84f,1.51f,-.18f,.06f,20),
            r(-5.30f,2.02f,1.79f,-.09f,0,37),r(-3.82f,1.91f,1.83f,.04f,-.05f,54),
            r(-2.52f,1.63f,1.71f,.07f,0,66),r(-1.65f,1.35f,1.54f,0,.06f,72)),skullKids);
        var neckKids=children();neckKids.put("head",skull);
        var neck=part(0,-9.92f,0,dark(r(-3.65f,.68f,.73f,4),r(-1.95f,.75f,.66f,35),r(0,.93f,.84f,70),r(.5f,1.08f,.94f,96)),neckKids);
        var chestKids=children();chestKids.put("neck",neck);
        var pelvisKids=children();
        for(int i=0;i<2;i++){
            int sign=i==0?-1:1;float upper=i==0?7.9f:8.55f,fore=i==0?9.2f:8.6f;
            var handKids=children();
            for(int j=0;j<5;j++){
                boolean thumb=j==4;float len=thumb?1.25f:2.45f-Math.abs(j-1.35f)*.35f;
                float x=thumb?-sign*.88f:-.69f+j*.45f;float y=thumb?.7f:1.68f;float z=thumb?-.42f:0;
                var distal=part(0,len,0,link(len*.72f,.19f,.075f),children());
                var fingerKids=children();fingerKids.put("tip",distal);
                handKids.put("finger"+j,part(x,y,z,link(len,.25f,.18f),fingerKids));
            }
            var hand=part(0,fore,0,dark(r(-.45f,.44f,.39f,3),r(.42f,.91f,.50f,27),r(1.45f,.92f,.42f,63),r(1.82f,.78f,.36f,93)),handKids);
            var elbowKids=children();elbowKids.put("hand",hand);
            var elbow=part(0,upper,0,link(fore,.77f,.45f),elbowKids);
            var armKids=children();armKids.put("elbow",elbow);
            chestKids.put("arm"+i,part(sign*2.91f,i==0?-8.64f:-9.37f,0,link(upper,.99f,.74f),armKids));
            var foot=part(0,7.45f,0,dark(r(-.52f,.59f,.82f,0,-.26f,3),r(.14f,.91f,1.61f,0,-.68f,55),r(.71f,.82f,1.54f,0,-.74f,94)),children());
            var kneeKids=children();kneeKids.put("foot",foot);
            var knee=part(0,7.85f,0,link(7.5f,.75f,.55f),kneeKids);
            var thighKids=children();thighKids.put("knee",knee);
            pelvisKids.put("thigh"+i,part(sign*1.15f,0,0,link(7.85f,.92f,.73f),thighKids));
        }
        pelvisKids.put("spine",part(0,0,0,dark(r(-10.35f,1.0f,.93f,3),r(-9.45f,3.04f,1.26f,-.09f,0,18),
            r(-7.35f,2.74f,1.56f,.06f,-.1f,39),r(-5.05f,1.95f,1.27f,.15f,-.04f,58),
            r(-2.35f,1.38f,.95f,.12f,0,79),r(.45f,1.43f,1.03f,96)),chestKids));
        var rootKids=children();rootKids.put("hips",part(0,8,0,dark(r(-1.15f,1.46f,1.02f,3),r(.32f,2.06f,1.19f,50),r(1.45f,1.66f,.91f,96)),pelvisKids));
        return part(0,0,0,List.of(),rootKids);
    }
    private static float ease(float x){x=Math.clamp(x,0,1);return x*x*(3-2*x);}
    private static float sin(float x){return (float)Math.sin(x);}
    void animate(HorrorModel.State s){
        float age=s.phaseAge,clock=s.ageInTicks;
        boolean walk=s.phase==SleeplessMob.WALK,run=s.phase==SleeplessMob.RUN,watch=s.phase==SleeplessMob.WATCH,held=s.phase==SleeplessMob.GRIP;
        float wind=s.phase==SleeplessMob.WINDUP?ease(age/HorrorKind.WATCHER.windup):0;
        float hit=s.phase==SleeplessMob.STRIKE?1-ease(age/8f):0;
        float recover=s.phase==SleeplessMob.RECOVER?1-ease(age/14f):0;
        float grip=held?ease(age/17f):0;
        // Movement clocks are deliberately stepped at different rates, not renderer interpolation.
        float stride=walk||run?sin((float)Math.floor(clock/(run?2:4))*(run?1.13f:.59f)):0;
        float twitch=sin((float)Math.floor(clock/5f)*9.7f);
        float glide=walk&&Math.floorMod((int)clock,64)<22? .13f:1;
        float reach=held?(.78f+.22f*grip):Math.max(hit,ease((wind-.36f)*1.7f));
        hips.y+=(walk||run)?Math.abs(stride)*(run?.43f:.12f)*glide:0;
        hips.yRot=stride*.13f;spine.yRot=-hips.yRot*1.7f;
        spine.zRot=.055f+stride*.09f;spine.xRot=run?.44f:walk?.10f:.025f;
        neck.zRot=-spine.zRot+(watch&&age>3?.58f:.06f*twitch);
        neck.xRot=wind*.30f+grip*.26f+hit*.35f-recover*.16f;
        head.zRot=watch&&age>4?.76f:wind*.58f+.05f*twitch;
        head.xRot=-spine.xRot-neck.xRot+Math.clamp(s.xRot,-32f,32f)*.0174533f;
        head.yRot=Math.clamp(s.yRot,-43f,43f)*.0174533f-spine.yRot;
        if(held){spine.xRot=.08f*grip;spine.zRot=0;neck.zRot=0;head.zRot=.08f*(1-grip);head.xRot=.18f*grip;head.yRot=0;}
        jaw.xRot=(.66f*grip+.50f*wind+.62f*hit+.12f*recover);jaw.zRot=.10f*hit;
        for(int i=0;i<2;i++){
            var l=limbs[i];int side=i==0?-1:1;float swing=stride*side;
            l.thigh.xRot=-swing*(run?.79f:.34f)*glide;l.thigh.zRot=side*.04f;
            l.knee.xRot=Math.max(0,swing)*(run?.63f:.31f)*glide;l.foot.xRot=-l.thigh.xRot-l.knee.xRot;
            l.arm.xRot=(run?-.35f:0)+swing*.24f*glide-reach*1.58f;
            l.arm.zRot=side*(-.08f-wind*.55f*(1-reach)-.17f*reach);
            l.elbow.xRot=-.16f- .52f*reach-(run?.36f:0);
            l.hand.yRot=-side*reach*.79f;l.hand.zRot=.09f*twitch*(1-reach);
            for(int j=0;j<5;j++){
                float curl=held?(.45f+.62f*grip):.19f+.14f*sin(clock*.15f+j*2)+.48f*hit;
                l.fingers[j].xRot=-curl;l.tips[j].xRot=-curl*.83f;
                l.fingers[j].zRot=j==4?side*.42f:(j-1.5f)*.069f*(1-reach);
            }
        }
    }
}
