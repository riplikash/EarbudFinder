package com.riplikash.earbudfinder;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Color;
import android.graphics.drawable.Icon;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.*;
import android.view.View;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private static final int BG=0xff10283b, MINT=0xff50e3c2, PALE=0xffe3f4fa, MUTED=0xffa6c4d0;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ArrayList<AudioDeviceInfo> outputs=new ArrayList<>();
    private final LinkedHashMap<String,Radio> radios=new LinkedHashMap<>();
    private final ArrayList<String> radioKeys=new ArrayList<>();
    private AudioManager audio;
    private BluetoothLeScanner scanner;
    private AcousticSession session;
    private Spinner outputPicker, radioPicker, sidePicker;
    private TextView headline, detail, audioStatus, radioStatus;
    private ProgressBar audioMeter, radioMeter;
    private SeekBar volume;
    private Button start, scan;
    private CheckBox haptics;
    private boolean scanning, radioOnly;
    private volatile int radioScore;
    private long lastHaptic;
    private int trendScore=-1; private long trendAt; private String trend=""; private boolean trendAcoustic;
    private String selectedRadio, error="";
    private static final class Radio {String name;double rssi;long seen;Radio(String n,int r){name=n;rssi=r;seen=SystemClock.elapsedRealtime();}}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);audio=getSystemService(AudioManager.class);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(22),dp(28),dp(22),dp(20));scroll.addView(root);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,w)->{android.graphics.Insets i=w.getInsets(android.view.WindowInsets.Type.systemBars());v.setPadding(dp(22)+i.left,dp(28)+i.top,dp(22)+i.right,dp(20)+i.bottom);return w;});
        add(root,"EARBUD FINDER",30,MINT);add(root,"Follow the signal, not just the sound.",16,MUTED);
        headline=add(root,"READY TO SEARCH",24,PALE);detail=add(root,"Connect your earbuds, then start a search.",15,MUTED);
        add(root,"BLUETOOTH  •  COARSE",13,MINT);radioStatus=add(root,"Not scanning",18,PALE);radioMeter=meter(root);
        add(root,"ACOUSTIC  •  PRECISE",13,MINT);audioStatus=add(root,"Not listening",18,PALE);audioMeter=meter(root);
        add(root,"Connected audio output",14,MUTED);outputPicker=new Spinner(this);root.addView(outputPicker);
        Button refresh=button(root,"Refresh connected earbuds");refresh.setOnClickListener(v->refreshOutputs());
        add(root,"Earbud side (if stereo supported)",14,MUTED);sidePicker=new Spinner(this);setSpinner(sidePicker,Arrays.asList("Both","Left only","Right only"));root.addView(sidePicker);
        sidePicker.setOnItemSelectedListener(new Selection(()->{if(session!=null)session.setSide(sidePicker.getSelectedItemPosition());}));
        add(root,"Chirp volume · remove earbuds from ears",14,MUTED);
        volume=new SeekBar(this);volume.setMax(100);volume.setProgress(25);root.addView(volume);volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int p,boolean user){if(session!=null)session.setVolume(amplitude());}});
        scan=button(root,"Scan for nearby Bluetooth signals");scan.setOnClickListener(v->{if(scanning)stopScan();else requestScan();});
        radioPicker=new Spinner(this);root.addView(radioPicker);setSpinner(radioPicker,Collections.singletonList("No Bluetooth target selected"));
        radioPicker.setOnItemSelectedListener(new Selection(()->{int i=radioPicker.getSelectedItemPosition();selectedRadio=i>0&&i<=radioKeys.size()?radioKeys.get(i-1):null;}));
        add(root,"If the earbud advertises under a different name, explicitly select its matching Bluetooth signal. Optional.",13,MUTED);
        haptics=new CheckBox(this);haptics.setText("Vibrate faster as I get closer");haptics.setChecked(true);root.addView(haptics);
        start=button(root,"START SEARCH");start.setTextColor(BG);start.setBackgroundTintList(android.content.res.ColorStateList.valueOf(MINT));start.setOnClickListener(v->{if(session!=null||radioOnly)stopSearch();else requestStart();});
        Button pin=button(root,"Add to home screen");pin.setOnClickListener(v->pinShortcut(true));
        add(root,"Proximity is relative. Signals can be blocked by cushions, walls or the closed case. Audio is processed on-device and not saved.",13,MUTED);
        setContentView(scroll);refreshOutputs();
        ui.postDelayed(tick,180);
        if(!getPreferences(0).getBoolean("pin_offered",false)){
            getPreferences(0).edit().putBoolean("pin_offered",true).apply();
            ui.post(()->pinShortcut(false));
        }
    }
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5);}
    private TextView add(LinearLayout root,String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(9),0,dp(5));root.addView(t);return t;}
    private ProgressBar meter(LinearLayout root){ProgressBar p=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);p.setMax(100);p.setProgressTintList(android.content.res.ColorStateList.valueOf(MINT));p.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff315060));root.addView(p,new LinearLayout.LayoutParams(-1,dp(12)));return p;}
    private Button button(LinearLayout root,String text){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setMinHeight(dp(48));root.addView(b);return b;}
    private void setSpinner(Spinner s,List<String> names){ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);}
    private static class Selection implements android.widget.AdapterView.OnItemSelectedListener{final Runnable r;Selection(Runnable r){this.r=r;}public void onItemSelected(AdapterView<?> a,View v,int i,long l){r.run();}public void onNothingSelected(AdapterView<?> a){}}
    private void refreshOutputs(){
        if(session!=null)return;
        outputs.clear();ArrayList<String> labels=new ArrayList<>();
        labels.add("No connected audio output (Bluetooth only)");
        try{for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
            int t=d.getType();if(t==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || (Build.VERSION.SDK_INT>=31&&(t==AudioDeviceInfo.TYPE_BLE_HEADSET||t==AudioDeviceInfo.TYPE_BLE_SPEAKER))){
                outputs.add(d);labels.add(d.getProductName().toString());
            }
        }}catch(Exception ignored){}
        setSpinner(outputPicker,labels); if(outputs.size()==1)outputPicker.setSelection(1);
    }
    private boolean granted(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
    private void requestScan(){
        ArrayList<String> p=new ArrayList<>();
        if(Build.VERSION.SDK_INT>=31){if(!granted(Manifest.permission.BLUETOOTH_SCAN))p.add(Manifest.permission.BLUETOOTH_SCAN);if(!granted(Manifest.permission.BLUETOOTH_CONNECT))p.add(Manifest.permission.BLUETOOTH_CONNECT);}
        else if(!granted(Manifest.permission.ACCESS_FINE_LOCATION))p.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if(p.isEmpty())startScan();else requestPermissions(p.toArray(new String[0]),11);
    }
    private void requestStart(){
        if(outputPicker.getSelectedItemPosition()<=0){
            if(selectedRadio==null){error="Choose a connected earbud or Bluetooth scan target.";return;}
            if(!scanning){requestScan();if(!scanning)return;}
            radioOnly=true;error="";start.setText("STOP SEARCH");return;
        }
        ArrayList<String> permissions=new ArrayList<>();
        if(!granted(Manifest.permission.RECORD_AUDIO))permissions.add(Manifest.permission.RECORD_AUDIO);
        if(Build.VERSION.SDK_INT>=31){if(!granted(Manifest.permission.BLUETOOTH_SCAN))permissions.add(Manifest.permission.BLUETOOTH_SCAN);if(!granted(Manifest.permission.BLUETOOTH_CONNECT))permissions.add(Manifest.permission.BLUETOOTH_CONNECT);}
        else if(!granted(Manifest.permission.ACCESS_FINE_LOCATION))permissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if(!permissions.isEmpty()){requestPermissions(permissions.toArray(new String[0]),12);return;}
        confirmStart();
    }
    private void confirmStart(){new AlertDialog.Builder(this).setTitle("Earbuds out of ears?").setMessage("The selected earbud will chirp repeatedly. Make sure it isn't being worn. Start quietly; increase the volume only if necessary.").setNegativeButton("Cancel",null).setPositiveButton("Start",(d,w)->startAudio()).show();}
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] result){super.onRequestPermissionsResult(code,p,result);boolean ok=result.length>0;for(int v:result)ok&=v==PackageManager.PERMISSION_GRANTED;if(code==12){if(granted(Manifest.permission.RECORD_AUDIO))confirmStart();else error="Microphone permission is required for acoustic search.";return;}if(!ok){error="Permission denied. Enable it in Android Settings if you want this feature.";return;}if(code==11)startScan();}
    private float amplitude(){return .035f+.365f*volume.getProgress()/100f;}
    private void startAudio(){
        int index=outputPicker.getSelectedItemPosition()-1;if(index<0||index>=outputs.size()){error="No connected Bluetooth output.";return;}
        AudioDeviceInfo out=outputs.get(index);String address=out.getAddress();if(radios.containsKey(address)){selectedRadio=address;int ri=radioKeys.indexOf(address);if(ri>=0)radioPicker.setSelection(ri+1);}
        error="";if(!scanning&&((Build.VERSION.SDK_INT>=31&&granted(Manifest.permission.BLUETOOTH_SCAN)&&granted(Manifest.permission.BLUETOOTH_CONNECT))||(Build.VERSION.SDK_INT<31&&granted(Manifest.permission.ACCESS_FINE_LOCATION))))startScan();
        session=new AcousticSession(this,out,()->radioScore,reason->ui.post(()->{error=reason;stopSearch();}));session.setSide(sidePicker.getSelectedItemPosition());session.setVolume(amplitude());session.start();start.setText("STOP SEARCH");outputPicker.setEnabled(false);
    }
    private void startScan(){
        try{
            BluetoothManager manager=getSystemService(BluetoothManager.class);BluetoothAdapter adapter=manager.getAdapter();
            if(adapter==null||!adapter.isEnabled()){error="Turn Bluetooth on first.";return;}
            scanner=adapter.getBluetoothLeScanner();if(scanner==null){error="Bluetooth scanning unavailable.";return;}
            error="";scanning=true;scan.setText("Stop Bluetooth scan");
            scanner.startScan(null,new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),callback);
        }catch(Exception ex){error="Bluetooth scan failed: "+ex.getMessage();scanning=false;scan.setText("Scan for nearby Bluetooth signals");}
    }
    private final ScanCallback callback=new ScanCallback(){
        @Override public void onScanResult(int type,ScanResult result){ui.post(()->{
            try{if(!scanning)return;String key=result.getDevice().getAddress();String name=result.getScanRecord()!=null?result.getScanRecord().getDeviceName():null;if(name==null)name=result.getDevice().getName();if(name==null)name="Unnamed device";
                Radio old=radios.get(key);if(old==null&&radios.size()<100){radios.put(key,new Radio(name,result.getRssi()));updateRadios();}else if(old!=null){old.rssi=.7*old.rssi+.3*result.getRssi();old.seen=SystemClock.elapsedRealtime();}
                int index=outputPicker.getSelectedItemPosition()-1;if(selectedRadio==null&&index>=0&&index<outputs.size()&&key.equals(outputs.get(index).getAddress()))radioPicker.setSelection(radioKeys.indexOf(key)+1);
            }catch(Exception ignored){}
        });}
        @Override public void onScanFailed(int code){ui.post(()->{error="Bluetooth scan error "+code;stopScan();});}
    };
    private void updateRadios(){
        String keep=selectedRadio;radioKeys.clear();radioKeys.addAll(radios.keySet());ArrayList<String> names=new ArrayList<>();names.add("No Bluetooth target selected");
        for(String key:radioKeys){Radio r=radios.get(key);names.add(r.name+" · "+key.substring(Math.max(0,key.length()-5)));}
        setSpinner(radioPicker,names);int i=radioKeys.indexOf(keep);if(i>=0)radioPicker.setSelection(i+1);
    }
    private void stopScan(){if(scanner!=null)try{scanner.stopScan(callback);}catch(Exception ignored){}scanning=false;scan.setText("Scan for nearby Bluetooth signals");radioScore=0;}
    private void stopSearch(){AcousticSession s=session;session=null;if(s!=null)s.stop();radioOnly=false;stopScan();start.setText("START SEARCH");outputPicker.setEnabled(true);}
    private final Runnable tick=new Runnable(){public void run(){
        long now=SystemClock.elapsedRealtime();Radio r=radios.get(selectedRadio);boolean radio=scanning&&r!=null&&now-r.seen<6000;
        radioScore=radio?Signal.radioScore(r.rssi):0;
        radioMeter.setProgress(radioScore);radioStatus.setText(radio?"Detected · "+Math.round(r.rssi)+" dBm":scanning?(selectedRadio==null?"Scanning · "+radios.size()+" signals":"Selected signal not heard"):"Not scanning");
        AcousticSession s=session;boolean lock=s!=null&&s.locked();int acoustic=lock?Signal.acousticScore(s.level()):0;
        audioMeter.setProgress(acoustic);audioStatus.setText(lock?"Pattern detected · "+Math.round(s.level())+" dBFS":s!=null?"Listening · no pattern detected":"Not listening");
        boolean active=s!=null||radioOnly;boolean detected=lock||radio;int score=lock?acoustic:radioScore;
        headline.setText(active?(detected?(score>=80?"HOT":score>=45?"WARM":"COOL"):"SEARCHING"):"READY TO SEARCH");headline.setTextColor(detected?MINT:PALE);
        if(!active||!detected){trendScore=-1;trend="";}else if(trendScore<0||trendAcoustic!=lock){trendScore=score;trendAt=now;trendAcoustic=lock;trend="";}else if(now-trendAt>=1200){int delta=score-trendScore;trend=delta>3?" · getting warmer":delta<-3?" · getting colder":"";trendAt=now;trendScore=score;}
        detail.setText(!error.isEmpty()?error:active?(lock?"Acoustic lock"+trend:radio?"Radio guidance"+trend:"No signal yet. Move slowly and listen."):"Choose a connected earbud or Bluetooth target.");
        if(active&&detected&&haptics.isChecked()&&now-lastHaptic>=Signal.interval(score)&&(s==null||s.canVibrate())){
            Vibrator vibrator=getSystemService(Vibrator.class);if(vibrator!=null&&vibrator.hasVibrator()){if(s!=null)s.blankForVibration();vibrator.vibrate(VibrationEffect.createOneShot(48,VibrationEffect.DEFAULT_AMPLITUDE));}lastHaptic=now;
        }
        ui.postDelayed(this,120);
    }};
    private void pinShortcut(boolean explicit){
        ShortcutManager manager=getSystemService(ShortcutManager.class);
        if(manager==null||!manager.isRequestPinShortcutSupported()){if(explicit)Toast.makeText(this,"Use your launcher’s app drawer to add EarbudFinder.",Toast.LENGTH_LONG).show();return;}
        if(manager.getPinnedShortcuts().stream().anyMatch(s->s.getId().equals("finder"))){if(explicit)Toast.makeText(this,"Already pinned",Toast.LENGTH_SHORT).show();return;}
        Intent launch=new Intent(this,MainActivity.class).setAction(Intent.ACTION_VIEW);
        ShortcutInfo shortcut=new ShortcutInfo.Builder(this,"finder").setShortLabel("EarbudFinder").setIcon(Icon.createWithResource(this,R.mipmap.ic_launcher)).setIntent(launch).build();
        manager.requestPinShortcut(shortcut,null);
    }
    @Override protected void onStop(){super.onStop();stopSearch();stopScan();}
    @Override protected void onDestroy(){ui.removeCallbacksAndMessages(null);super.onDestroy();}
}
