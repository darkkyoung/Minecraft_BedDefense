package com.darkkyoung.beddefense;

/** New periods count challenge days. -1 is the pre-Alpha.17 nightly stride contract. */
public final class RaidSchedule {
    private RaidSchedule(){}
    public static boolean valid(int period){return period==0||validNew(period);}
    public static boolean validNew(int period){return period>=1&&period<=100;}
    public static boolean preset(int period){return period==1||period==3||period==5||period==10;}
    public static boolean validDelta(int delta){return delta== -10||delta== -5||delta== -1||delta==1||delta==5||delta==10;}
    public static int adjust(int period,int delta){return Math.clamp(period+delta,1,100);}
    public static boolean automatic(int period,int day){return day>=1&&day<=100&&(period<0||(period>0&&day%period==0));}
    public static int roster(int day,int period,int legacyStride){return ChallengeBalance.rosterDay(day,period<0?legacyStride:1);}
    public static String label(int period){return period==0?"수동":period+"일마다";}
}
