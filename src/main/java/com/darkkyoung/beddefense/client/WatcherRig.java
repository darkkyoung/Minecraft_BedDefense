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
    private static final int SIDES = 20;
    static final float BODY_SCALE=1.85f;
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
                var center=new ModelPart.Vertex(q.cx,q.y,q.cz,146/256f,112/128f);
                a=a.remap(145/256f,111/128f); b=b.remap(147/256f,111/128f);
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
    private static List<ModelPart.Cube> tooth(float x,float y,float z,float length,float radius){
        // Reverse rings rather than normals for upward lower teeth.
        Ring base=r(y,radius,radius*.82f,x,z,109), tip=r(y+length,.015f,.015f,x+.05f,z+.035f,116);
        return length>0?mesh(5,130,14,base,tip):mesh(5,130,14,tip,base);
    }
    static ModelPart build(){
        var skullKids=children();
        // Oversized, vertically elongated bone-white face. Upper and lower jaw share the rim.
        // The mouth is physically open in the resting pose; the inner caps are charcoal.
        var lower=new ArrayList<>(mesh(SIDES,0,128,
            r(0,2.43f,2.10f,.04f,-1.56f,68),r(1.65f,2.22f,2.03f,.10f,-1.53f,84),
            r(3.0f,1.56f,1.46f,.16f,-1.35f,99),r(3.48f,.54f,.62f,.11f,-1.06f,108)));
        // Individual pointed teeth follow the curved bite rim, not a flat overlay.
        var upper=new ArrayList<>(mesh(SIDES,0,128,
            r(-8.5f,.35f,.43f,-.18f,.26f,1),r(-8.10f,1.72f,1.60f,-.25f,.21f,9),
            r(-7.1f,2.55f,2.03f,-.21f,.05f,20),r(-5.5f,2.95f,2.40f,-.13f,-.04f,35),
            r(-3.8f,2.83f,2.45f,.04f,-.10f,51),r(-2.10f,2.58f,2.34f,.08f,-.02f,64),
            r(-1.5f,2.43f,2.10f,.04f,.04f,68)));
        for(int j=0;j<13;j++){
            double a=Math.PI*(.54+.92*j/12.0);
            float x=.04f-(float)Math.sin(a)*2.22f,z=.04f+(float)Math.cos(a)*1.94f;
            float length= .62f+ .57f*(float)Math.abs(Math.sin(j*2.51)) + (j%5==1?.48f:0);
            upper.addAll(tooth(x,-1.60f,z,length,.17f+(j%3)*.045f));
            lower.addAll(tooth(x,-.05f,z-1.56f,-length*.83f,.16f+(j%4)*.035f));
        }
        skullKids.put("jaw",part(0,-1.5f,1.60f,lower,children()));
        var skull=part(0,-2.60f,0,upper,skullKids);
        var neckKids=children();neckKids.put("head",skull);
        var neck=part(0,-9.40f,0,dark(r(-3.65f,.92f,.90f,4),r(-1.95f,.75f,.66f,35),r(0,.93f,.84f,70),r(.5f,1.08f,.94f,96)),neckKids);
        var chestKids=children();chestKids.put("neck",neck);
        var pelvisKids=children();
        for(int i=0;i<2;i++){
            int sign=i==0?-1:1;float armLen=i==0?11.15f:11.8f,fore=i==0?12.1f:11.55f;
            var handKids=children();
            for(int j=0;j<5;j++){
                boolean thumb=j==4;float len=thumb?1.85f:3.35f-Math.abs(j-1.35f)*.43f;
                float x=thumb?-sign*1.25f:-1.05f+j*.68f;float y=thumb?.9f:2.15f;float z=thumb?-.42f:0;
                var distal=part(0,len,0,link(len*.83f,.25f,.055f),children());
                var fingerKids=children();fingerKids.put("tip",distal);
                handKids.put("finger"+j,part(x,y,z,link(len,.32f,.23f),fingerKids));
            }
            var hand=part(0,fore,0,dark(r(-.45f,.44f,.39f,3),r(.42f,1.35f,.68f,27),r(1.75f,1.36f,.58f,63),r(2.23f,1.14f,.49f,93)),handKids);
            var elbowKids=children();elbowKids.put("hand",hand);
            var elbow=part(0,armLen,0,link(fore,.84f,.51f),elbowKids);
            var armKids=children();armKids.put("elbow",elbow);
            chestKids.put("arm"+i,part(sign*3.26f,i==0?-8.64f:-9.37f,0,link(armLen,1.12f,.83f),armKids));
            var foot=part(0,10.05f,0,dark(r(-.52f,.59f,.82f,0,-.26f,3),r(.14f,.91f,1.61f,0,-.68f,55),r(.71f,.82f,1.54f,0,-.74f,94)),children());
            var kneeKids=children();kneeKids.put("foot",foot);
            var knee=part(0,10.05f,0,link(10.1f,.83f,.57f),kneeKids);
            var thighKids=children();thighKids.put("knee",knee);
            pelvisKids.put("thigh"+i,part(sign*1.45f,0,0,link(10.05f,.94f,.83f),thighKids));
        }
        pelvisKids.put("spine",part(0,0,0,dark(r(-10.35f,1.0f,.93f,3),r(-9.45f,3.04f,1.26f,-.09f,0,18),
            r(-7.35f,2.74f,1.56f,.06f,-.1f,39),r(-5.05f,1.95f,1.27f,.15f,-.04f,58),
            r(-2.35f,1.38f,.95f,.12f,0,79),r(.45f,1.43f,1.03f,96)),chestKids));
        var rootKids=children();rootKids.put("hips",part(0,3.2f,0,dark(r(-1.15f,1.46f,1.02f,3),r(.32f,2.06f,1.19f,50),r(1.45f,1.66f,.91f,96)),pelvisKids));
        return part(0,0,0,List.of(),rootKids);
    }
    private static float ease(float x){x=Math.clamp(x,0,1);return x*x*(3-2*x);}
    private static float sin(float x){return (float)Math.sin(x);}
    /** Sample-and-hold irregular joint positions: no interpolation between abrupt poses. */
    private static float irregular(float clock,int salt){
        int n=(int)Math.floor(clock/(2+(salt%3)))*0x45d9f3b+salt*0x27d4eb2d;
        n^=n>>>16;n*=0x45d9f3b;n^=n>>>16;
        return ((n&65535)/32767.5f)-1f;
    }
    void animate(HorrorModel.State s){
        float age=s.phaseAge,clock=s.ageInTicks;
        boolean walk=s.phase==SleeplessMob.WALK,run=s.phase==SleeplessMob.RUN,watch=s.phase==SleeplessMob.WATCH,held=s.phase==SleeplessMob.GRIP;
        boolean leap=s.phase==SleeplessMob.LEAP,hover=s.phase==SleeplessMob.HOVER,skitter=s.phase==SleeplessMob.SKITTER,snap=s.phase==SleeplessMob.SNAP;
        float wind=s.phase==SleeplessMob.WINDUP?ease(age/HorrorKind.WATCHER.windup):0;
        float hit=s.phase==SleeplessMob.STRIKE?1-ease(age/8f):0;
        float recover=s.phase==SleeplessMob.RECOVER?1-ease(age/14f):0;
        float grip=held?ease(age/13f):0;
        float stride=walk||run||skitter?sin((float)Math.floor(clock/(run||skitter?2:4))*(run||skitter?1.37f:.67f)):0;
        float twitch=irregular(clock,3), jerk=irregular(clock,9);
        float stop=walk&&Math.floorMod((int)clock,31)<9? .08f:1;
        // Spider-inspired, four-point scuttle: low chest, bent knees, splayed shoulders,
        // alternating hand reaches and abrupt, independent changes of joint angle.
        float low=skitter?.98f:run?.66f:walk?.28f:leap?.44f:0;
        hips.y+=7.4f*low+(walk||run||skitter?Math.abs(stride)*.55f:0);
        hips.yRot=stride*.19f;spine.yRot=-hips.yRot*1.8f+jerk*.13f;
        spine.zRot=.04f+stride*.22f+twitch*.065f;spine.xRot=1.03f*low+(hover?-.17f:0);
        neck.zRot=-spine.zRot+(watch&&age>2?1.05f:.23f*twitch);
        neck.xRot=-.46f*spine.xRot+wind*.25f+hit*.40f-recover*.13f;
        head.zRot=watch&&age>3?1.18f:wind*.42f+.16f*jerk+.13f;
        if(snap){neck.zRot=1.58f;head.zRot=-.65f;spine.yRot=.52f*jerk;}
        head.xRot=-spine.xRot-neck.xRot+Math.clamp(s.xRot,-42f,42f)*.0174533f;
        head.yRot=Math.clamp(s.yRot,-55f,55f)*.0174533f-spine.yRot+.19f*twitch;
        if(held){hips.y=3.2f;hips.yRot=0;spine.xRot=.025f;spine.zRot=0;spine.yRot=0;
            neck.zRot=0;neck.xRot=.08f;head.zRot=.06f*(1-grip);head.xRot=.07f;head.yRot=0;}
        // Positive x rotation opens the forward (-Z) jaw down; resting mouth already gapes.
        jaw.xRot=.52f+.17f*Math.abs(jerk)+.50f*grip+.45f*wind+.38f*hit+(leap?.25f:0);
        jaw.zRot=.04f*twitch+.08f*hit;
        for(int i=0;i<2;i++){
            var l=limbs[i];int side=i==0?-1:1;float swing=stride*side, off=irregular(clock,11+i);
            float reach=held?1:Math.max(hit,ease((wind-.30f)*1.6f));
            l.thigh.xRot=-swing*(run||skitter?1.02f:.58f)*stop+low*.72f;
            l.thigh.zRot=-side*(.05f+low*.56f);
            l.knee.xRot=-low*1.31f+Math.max(0,swing)*.74f*stop;
            l.foot.xRot=-l.thigh.xRot-l.knee.xRot-.30f*low;
            l.arm.xRot=-.36f*low+swing*.72f*stop-reach*1.51f+off*.14f;
            l.arm.zRot=side*(-.09f-low*.77f-wind*.54f*(1-reach)-.10f*reach);
            l.elbow.xRot=-.12f-low*.81f-.45f*reach+off*.13f;
            l.hand.yRot=-side*reach*.77f;l.hand.zRot=.18f*twitch*(1-reach);
            if(leap){l.thigh.xRot=side*.46f+.71f;l.knee.xRot=-1.22f;l.arm.xRot=-1.83f+side*.26f;l.arm.zRot=side*(-.62f);l.elbow.xRot=-.54f;}
            if(hover){l.thigh.xRot=.22f*side+.20f*off;l.knee.xRot=-.48f;l.arm.xRot=-.38f+off*.55f;l.arm.zRot=side*(-.57f);l.elbow.xRot=-.58f;}
            if(held){
                // Reach toward the player's real lifted torso using planar two-link IK.
                float a=i==0?11.15f:11.8f,b=i==0?12.1f:11.55f;
                float dY=24f-(1.0f+1.55f*grip)*16f/BODY_SCALE-(3.2f+(i==0?-8.64f:-9.37f));
                float dZ=-Math.clamp(s.gripDistance,1.65f,2.8f)*16f/BODY_SCALE;
                float d=Math.clamp((float)Math.hypot(dY,dZ),Math.abs(a-b)+.1f,a+b-.2f);
                float aim=(float)Math.atan2(dZ,dY);
                l.arm.xRot=aim-(float)Math.acos(Math.clamp((a*a+d*d-b*b)/(2*a*d),-1,1));
                l.elbow.xRot=(float)(Math.PI-Math.acos(Math.clamp((a*a+b*b-d*d)/(2*a*b),-1,1)));
                l.arm.zRot=side*.07f;l.hand.yRot=-side*.92f;l.hand.zRot=side*.11f;
            }
            for(int j=0;j<5;j++){
                float curl=held?(.51f+.67f*grip):.18f+.31f*irregular(clock,20+i*5+j)+low*.54f+.48f*hit;
                l.fingers[j].xRot=-curl;l.tips[j].xRot=-curl*.89f;
                l.fingers[j].zRot=j==4?side*.59f:(j-1.5f)*(.14f-.09f*reach);
            }
        }
    }
}
