package com.darkkyoung.beddefense.client;

import com.darkkyoung.beddefense.network.ChallengeScreenPayload;
import com.darkkyoung.beddefense.RaidSchedule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Cinematic art is bundled in the JAR; no network image loading or gameplay mutation here. */
public final class BedDefenseScreen extends Screen {
    private static final Identifier ART=Identifier.fromNamespaceAndPath("beddefense","textures/gui/night_guardian.png");
    private static final int PANEL=0xff171619, INK=0xfff5e9dc, MUTED=0xffb8aaa0, GOLD=0xffffca83, RED=0xffff8c82;
    private static final int HELP=5;
    private final ChallengeScreenPayload data;
    private int page,left,top,w,h;
    public BedDefenseScreen(ChallengeScreenPayload data){
        super(Component.literal("베드 디펜스"));this.data=data;this.page=data.page();
    }
    public int page(){return page;}
    public ChallengeScreenPayload snapshot(){return data;}
    @Override public boolean isPauseScreen(){return false;}
    private void command(String cmd){
        if(minecraft.player!=null)minecraft.player.connection.sendCommand("beddefense"+(cmd.isEmpty()?"":" "+cmd));
    }
    private void go(int next){page=next;rebuildWidgets();}
    private void button(int x,int y,int width,String label,boolean selected,Runnable action){
        addRenderableWidget(Button.builder(Component.literal((selected?"§6§l":"")+label),b->action.run())
            .bounds(left+x,top+y,width,19).build());
    }
    private void close(){super.onClose();}
    @Override public void onClose(){
        if(page==ChallengeScreenPayload.SETUP)command("setup cancel");
        else close();
    }
    @Override protected void init(){
        w=Math.min(340,width-12);h=Math.min(238,height-8);left=(width-w)/2;top=(height-h)/2;
        if(page==ChallengeScreenPayload.SETUP){
            // Compact 174px minimum (vanilla minimum scaled height is 240px); all controls stay in panel.
            int bottom=h-24;int start=Math.max(36,bottom-166);
            int col=(w-28)/3;
            for(int i=0;i<3;i++){
                String label=new String[]{"쉬움","보통","어려움"}[i],id=new String[]{"easy","normal","hard"}[i];
                button(12+i*col,start+11,col-3,label,data.difficulty().equals(label),()->command("setup difficulty "+id));
            }
            int half=(w-28)/2;
            button(12,start+49,half-3,"현재 시간 유지",!data.resetTime(),()->command("setup time keep"));
            button(12+half,start+49,half-3,"1일차 아침",data.resetTime(),()->command("setup time reset"));
            button(12,start+86,half-3,"ON · 초기화",data.resetInventory(),()->command("setup inventory on"));
            button(12+half,start+86,half-3,"OFF · 유지",!data.resetInventory(),()->command("setup inventory off"));
            int bw=(w-24)/5;
            int[] periods={1,3,5,10};
            for(int i=0;i<4;i++){
                int n=periods[i];
                button(12+i*bw,start+123,bw-2,n+"일",!data.customPeriod()&&data.period()==n,()->command("setup period "+n));
            }
            button(12+4*bw,start+123,bw-2,"커스텀",data.customPeriod(),()->command("setup manual"));
            if(data.customPeriod()){
                int step=(w-70)/6, x=12;
                for(int d:new int[]{-10,-5,-1,1,5,10}){
                    if(d==1)x+=46;
                    int delta=d;
                    button(x,start+143,step-2,(d>0?"+":"")+d,false,()->command("setup adjust "+delta));
                    x+=step;
                }
            }
            button(12,bottom,74,"취소",false,()->command("setup cancel"));
            button(90,bottom,w-102,"설정 완료 · 시작",true,()->command("setup confirm"));
        } else if(page==HELP){
            button(12,h-26,74,"이전",false,()->go(data.page()));
            button(90,h-26,w-102,"모드 설정",true,()->command("setup"));
        } else if(page==ChallengeScreenPayload.RUNNING){
            if(data.manualRaid())button(12,h-49,w-24,"오늘 밤 레이드 시작",true,()->{command("raid");close();});
            button(12,h-26,w-24,"계속하기",true,this::close);
        } else {
            boolean home=page==ChallengeScreenPayload.HOME;
            button(12,h-48,w-24,home?"게임 시작":"다시 시작",true,()->go(HELP));
            button(12,h-26,w-24,home?"나중에 · /beddefense":"닫기",false,this::close);
        }
    }
    private void line(GuiGraphicsExtractor g,int x,int y,String s,int color){g.text(font,s,left+x,top+y,color,true);}
    private void centered(GuiGraphicsExtractor g,int y,String s,int color){line(g,(w-font.width(s))/2,y,s,color);}
    private void big(GuiGraphicsExtractor g,int x,int y,String s,int color){
        var pose=g.pose();pose.pushMatrix();pose.translate(left+x,top+y);pose.scale(1.8f);
        g.text(font,s,0,0,color,true);pose.popMatrix();
    }
    private void art(GuiGraphicsExtractor g,int y,int area){
        // Aspect-cover the authored 1280x720 image, with a right-biased crop.
        float sourceWidth=Math.min(1280f,720f*w/area),sourceHeight=Math.min(720f,1280f*area/w);
        float u=(1280-sourceWidth)*.78f,v=(720-sourceHeight)*.44f;
        // 26.4 blit samples a region equal to draw dimensions in a virtual texture.
        int tw=Math.max(w,Math.round(1280*w/sourceWidth)),th=Math.max(area,Math.round(720*area/sourceHeight));
        g.blit(GuiPipeline.TEXTURED,ART,left,top+y,u*tw/1280f,v*th/720f,w,area,tw,th);
        g.fillGradient(left,top+y+area/2,left+w,top+y+area,0x00171619,PANEL);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g){
        g.fill(0,0,width,height,0xaa08070a);
        g.fill(left-2,top-2,left+w+2,top+h+2,0xff67443a);
        g.fill(left-1,top-1,left+w+1,top+h+1,0xff0a090b);
        g.fill(left,top,left+w,top+h,PANEL);
        if(page==ChallengeScreenPayload.SETUP){
            int bottom=h-24,start=Math.max(36,bottom-166);
            art(g,0,35);line(g,12,10,"BED DEFENSE",GOLD);line(g,w-105,10,"03 / 모드 설정",INK);
            line(g,12,start,"난이도",MUTED);
            line(g,12,start+38,"시작 시 인게임 시간",MUTED);
            line(g,12,start+75,"인벤토리 초기화",MUTED);
            line(g,12,start+112,"레이드 주기  ·  "+data.period()+"일마다",MUTED);
            if(data.customPeriod())centered(g,start+148,Integer.toString(data.period()),GOLD);
            return;
        }
        if(page==HELP){
            art(g,0,73);line(g,12,10,"BED DEFENSE  /  02",GOLD);
            line(g,12,54,"게임 방법",INK);
            line(g,12,80,"밤이 되면 몬스터들이 당신의 침대를 부수러 옵니다.",GOLD);
            line(g,12,94,"스폰 침대는 당신의 유일한 부활 지점입니다. (HP 100)",INK);
            line(g,12,108,"침대가 파괴되면, 당신은 하드코어 상태가 됩니다.",RED);
            line(g,12,122,"부활할 침대 없이 죽으면 챌린지에서 탈락합니다.",INK);
            line(g,12,138,"에메랄드로 수리 · 파괴된 침대는 최대 2회 복구",MUTED);
            line(g,12,156,"하지만 잠들지 않는 밤이 길어질수록...",MUTED);
            line(g,12,170,"어둠 속 무언가가 당신을 찾아올지도 모릅니다.",RED);
            line(g,12,190,"목표  ·  100일 안에 엔더 드래곤 처치",GOLD);
            return;
        }
        art(g,0,Math.min(146,h-82));big(g,13,16,"BED DEFENSE",GOLD);
        line(g,14,43,"100 DAYS SURVIVAL",INK);
        if(page==ChallengeScreenPayload.HOME){
            line(g,14,h-78,"침대를 지켜라. 밤을 살아남아라.",INK);
            line(g,14,h-64,"100일 안에 엔더 드래곤을 처치하세요.",MUTED);
        }else{
            String heading=page==ChallengeScreenPayload.RUNNING?"챌린지 진행 중":page==ChallengeScreenPayload.WON?"챌린지 성공!":"챌린지 실패";
            line(g,14,h-88,heading,page==ChallengeScreenPayload.LOST?RED:GOLD);
            long sec=Math.max(0,data.elapsed()/20);
            String time=String.format(java.util.Locale.ROOT,"%02d:%02d:%02d",sec/3600,sec/60%60,sec%60);
            line(g,14,h-73,data.day()+"일차  ·  "+time+"  ·  "+data.difficulty(),INK);
            if(page==ChallengeScreenPayload.RUNNING)
                line(g,14,h-60,"레이드 주기: "+(data.period()<0?"기존 매일":RaidSchedule.label(data.period())),MUTED);
            else line(g,14,h-60,font.plainSubstrByWidth(data.reason(),w-28),MUTED);
        }
    }
}
