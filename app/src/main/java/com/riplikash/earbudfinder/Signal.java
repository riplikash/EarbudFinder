package com.riplikash.earbudfinder;

/** Pure signal processing: 20 ms analysis frames, a six-tone signature with distinct transitions. */
public final class Signal {
    public static final int RATE=16000, FRAME=320;
    public static final int[] FREQ={1900,2500,3100}, CODE={0,2,1,0,1,2};
    public static final int SYMBOL_FRAMES=3;
    private int pos, last=-1, count, quiet;
    private double accum, level;
    private long lastMatch=-1;
    public static short[] chirp(float amplitude) {
        short[] result=new short[FRAME*SYMBOL_FRAMES*CODE.length];
        int n=FRAME*SYMBOL_FRAMES;
        for(int k=0;k<CODE.length;k++) for(int j=0;j<n;j++) {
            double edge=Math.min(1, Math.min(j,n-1-j)/80.0);
            result[k*n+j]=(short)(32767*amplitude*edge*Math.sin(2*Math.PI*FREQ[CODE[k]]*j/RATE));
        }
        return result;
    }
    private static double energy(short[] samples,int f) {
        double s=0,c=0;
        for(int i=0;i<FRAME;i++){double angle=2*Math.PI*f*i/RATE; double v=samples[i]/32768.0;s+=v*Math.sin(angle);c+=v*Math.cos(angle);}
        return 2*(s*s+c*c)/(FRAME*FRAME);
    }
    public boolean accept(short[] frame,long timeMs) {
        if(frame.length!=FRAME) throw new IllegalArgumentException("frame length");
        double total=0; for(short v:frame){double n=v/32768.0;total+=n*n;} total/=FRAME;
        int best=-1;double top=0,runner=0;
        for(int j=0;j<FREQ.length;j++){double p=energy(frame,FREQ[j]);if(p>top){runner=top;top=p;best=j;}else runner=Math.max(runner,p);}
        int tone=top>1e-8 && top>total*.25 && top>runner*3 ?best:-1;
        if(tone<0){if(++quiet>2){pos=0;last=-1;count=0;accum=0;}return false;}
        quiet=0;
        if(tone==last){count++;if(count>5){pos=0;accum=0;}return false;}
        last=tone;count=1;
        if(tone==CODE[pos]){pos++;accum+=top;}
        else {pos=tone==CODE[0]?1:0;accum=pos==1?top:0;}
        if(pos==CODE.length){
            double db=10*Math.log10(Math.max(accum/CODE.length,1e-12));
            level=lastMatch<0 || timeMs-lastMatch>3500?db:.65*level+.35*db;
            lastMatch=timeMs;pos=0;accum=0;return true;
        }
        return false;
    }
    public boolean locked(long timeMs){return lastMatch>=0 && timeMs-lastMatch<=3200;}
    public double levelDb(){return level;}
    public static int acousticScore(double db){return clamp((int)Math.round((db+75)*100/45));}
    public static int radioScore(double rssi){return clamp((int)Math.round((rssi+100)*100/60));}
    public static int clamp(int n){return Math.max(0,Math.min(100,n));}
    public static long interval(int score){return 2300-Math.round(clamp(score)*16.5);}
}
