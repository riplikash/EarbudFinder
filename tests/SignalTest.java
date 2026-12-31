import com.riplikash.earbudfinder.Signal;
import java.util.Arrays;
import java.util.Random;
public class SignalTest {
    static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    static boolean feed(Signal s,short[] signal,long start){boolean result=false;for(int i=0;i+Signal.FRAME<=signal.length;i+=Signal.FRAME)result|=s.accept(Arrays.copyOfRange(signal,i,i+Signal.FRAME),start+i*1000L/Signal.RATE);return result;}
    public static void main(String[] args){
        Signal detector=new Signal();check(feed(detector,Signal.chirp(.15f),0),"clean code");
        check(detector.locked(1000),"lock");check(!detector.locked(4000),"expiry");
        double loud=detector.levelDb(); Signal quiet=new Signal();check(feed(quiet,Signal.chirp(.015f),0),"quiet code");check(quiet.levelDb()<loud-15,"amplitude");
        short[] noise=new short[Signal.RATE*3];Random r=new Random(3);for(int i=0;i<noise.length;i++)noise[i]=(short)(r.nextInt(2000)-1000);
        check(!feed(new Signal(),noise,0),"noise rejects");
        short[] constant=new short[Signal.RATE];for(int i=0;i<constant.length;i++)constant[i]=(short)(6000*Math.sin(2*Math.PI*1900*i/Signal.RATE));
        check(!feed(new Signal(),constant,0),"unmodulated tone rejects");
        short[] mixed=Signal.chirp(.075f);for(int i=0;i<mixed.length;i++)mixed[i]+=(short)(r.nextInt(1100)-550);check(feed(new Signal(),mixed,0),"noisy code");
        check(Signal.interval(90)<Signal.interval(10),"adaptive interval");check(Signal.radioScore(-50)>Signal.radioScore(-85),"radio score");
        System.out.println("7 signal checks passed");
    }
}
