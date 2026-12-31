package com.riplikash.earbudfinder;

import android.content.Context;
import android.media.*;
import android.os.SystemClock;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.*;

final class AcousticSession {
    private final AudioManager audio;
    private final AudioDeviceInfo output;
    private final IntSupplier scoreFallback;
    private final Consumer<String> onError;
    private final AtomicBoolean running=new AtomicBoolean(true);
    private final Signal detector=new Signal();
    private volatile AudioTrack track;
    private volatile AudioRecord record;
    private volatile int side=0;
    private volatile float volume=.15f;
    private volatile long nextPulse=Long.MAX_VALUE, blankUntil;
    private volatile boolean playing, locked, armed;
    private volatile double db;
    AcousticSession(Context ctx,AudioDeviceInfo output,IntSupplier fallback,Consumer<String> error) {
        this.audio=ctx.getSystemService(AudioManager.class);this.output=output;this.scoreFallback=fallback;this.onError=error;
    }
    void setSide(int value){side=value;}
    void setVolume(float value){volume=value;}
    boolean locked(){return locked;}
    double level(){return db;}
    boolean isRunning(){return running.get();}
    boolean canVibrate(){return running.get()&&!playing&&nextPulse-SystemClock.elapsedRealtime()>130;}
    void blankForVibration(){blankUntil=SystemClock.elapsedRealtime()+140;}
    void start(){new Thread(this::run,"earbud-audio").start();}
    void stop(){running.set(false); AudioTrack t=track;if(t!=null)try{t.setVolume(0);t.pause();t.flush();}catch(RuntimeException ignored){} AudioRecord r=record;if(r!=null)try{r.stop();}catch(RuntimeException ignored){}}
    private void fail(String reason){if(running.getAndSet(false))onError.accept(reason);}
    private AudioDeviceInfo builtIn(){for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS))if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC)return d;return null;}
    private boolean correctOutput(AudioTrack t){AudioDeviceInfo d=t.getRoutedDevice();return d!=null&&d.getId()==output.getId();}
    private boolean correctInput(AudioRecord r){AudioDeviceInfo d=r.getRoutedDevice();return d!=null&&d.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC;}
    private void run(){
        Thread reader=null;
        try {
            AudioDeviceInfo mic=builtIn();if(mic==null)throw new IllegalStateException("No built-in phone microphone available.");
            int recMin=AudioRecord.getMinBufferSize(Signal.RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(recMin<=0)throw new IllegalStateException("16 kHz microphone capture unavailable.");
            int source="true".equals(audio.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED))?MediaRecorder.AudioSource.UNPROCESSED:MediaRecorder.AudioSource.VOICE_RECOGNITION;
            AudioRecord r=new AudioRecord.Builder().setAudioSource(source).setAudioFormat(new AudioFormat.Builder().setSampleRate(Signal.RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(Math.max(recMin,Signal.FRAME*8)).build();
            record=r;
            if(r.getState()!=AudioRecord.STATE_INITIALIZED||!r.setPreferredDevice(mic))throw new IllegalStateException("Could not select phone microphone.");
            int sampleRate=48000;
            int outMin=AudioTrack.getMinBufferSize(sampleRate,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);
            if(outMin<=0)throw new IllegalStateException("Stereo playback unavailable");
            AudioTrack t=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(outMin,3840)).build();
            track=t;
            if(t.getState()!=AudioTrack.STATE_INITIALIZED||!t.setPreferredDevice(output))throw new IllegalStateException("Couldn't select Bluetooth audio.");
            t.setVolume(0);
            t.addOnRoutingChangedListener(router->{if(running.get()&&armed&&!correctOutput(t)){t.setVolume(0);fail("Audio route changed. Playback stopped.");}},new android.os.Handler(android.os.Looper.getMainLooper()));
            r.startRecording();t.play();
            short[] zeros=new short[1920];
            long deadline=SystemClock.elapsedRealtime()+1800;
            while(running.get()&&SystemClock.elapsedRealtime()<deadline&&(!correctOutput(t)||!correctInput(r))){t.write(zeros,0,zeros.length);SystemClock.sleep(20);}
            if(!running.get())return;
            if(!correctOutput(t))throw new IllegalStateException("Bluetooth media isn't the active audio route. Reconnect the earbud.");
            if(!correctInput(r))throw new IllegalStateException("Android routed recording away from the phone microphone.");
            armed=true;reader=new Thread(()->read(r),"earbud-microphone");reader.start();
            nextPulse=SystemClock.elapsedRealtime();
            while(running.get()){
                if(!correctOutput(t)||!correctInput(r)){t.setVolume(0);fail("Audio route changed. Playback stopped.");break;}
                long now=SystemClock.elapsedRealtime();
                if(now>=nextPulse){
                    playing=true;t.setVolume(1);
                    short[] mono=Signal.chirp(volume);int c=side;
                    // Upsample 16 kHz signature to 48 kHz stereo using linear interpolation.
                    short[] stereo=new short[mono.length*6];
                    for(int i=0;i<mono.length*3;i++){int a=i/3;int b=Math.min(a+1,mono.length-1);short v=(short)(mono[a]+(mono[b]-mono[a])*(i%3)/3);stereo[i*2]=c==2?0:v;stereo[i*2+1]=c==1?0:v;}
                    for(int i=0;i<stereo.length&&running.get();){
                        if(!correctOutput(t)){t.setVolume(0);fail("Bluetooth audio disconnected.");break;}
                        int n=t.write(stereo,i,Math.min(zeros.length,stereo.length-i));if(n<=0){fail("Couldn't play chirp.");break;}i+=n;
                    }
                    playing=false;
                    int score=locked?Signal.acousticScore(db):scoreFallback.getAsInt();
                    nextPulse=now+Signal.interval(score);
                }else{
                    int n=t.write(zeros,0,zeros.length);if(n<0&&running.get())throw new IllegalStateException("Audio playback interrupted.");
                }
            }
        }catch(Exception e){fail(e.getMessage()==null?"Audio unavailable":e.getMessage());}
        finally{
            running.set(false);locked=false;
            AudioRecord r=record;if(r!=null)try{r.stop();}catch(Exception ignored){}
            if(reader!=null)try{reader.join(500);}catch(InterruptedException ignored){}
            if(r!=null)r.release();record=null;
            AudioTrack t=track;if(t!=null){try{t.setVolume(0);t.stop();}catch(Exception ignored){}t.release();}track=null;
        }
    }
    private void read(AudioRecord r){
        short[] b=new short[Signal.FRAME];int filled=0;
        try{
            while(running.get()){
                int n=r.read(b,filled,b.length-filled);if(n<=0){if(running.get())fail("Microphone capture interrupted.");return;}filled+=n;
                if(filled==b.length){
                    long now=SystemClock.elapsedRealtime();
                    if(now>blankUntil)detector.accept(b,now);
                    locked=detector.locked(now);db=detector.levelDb();filled=0;
                }
            }
        }catch(Exception e){if(running.get())fail("Microphone capture interrupted.");}
    }
}
