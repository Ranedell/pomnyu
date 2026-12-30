package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import java.util.*;

/** One playback session shared by overlapping alarms. All callbacks run on the main thread. */
public final class Ringing extends Service {
    static final String CHANNEL="ringing-v1";
    private static Ringing instance;
    private final Map<Integer,Notification> active=new LinkedHashMap<>();
    private int foreground;
    private MediaPlayer player;
    private Vibrator vibrator;
    private AudioFocusRequest focus;
    private final AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();

    static boolean available(Context c) {
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel channel=nm.getNotificationChannel(CHANNEL);
        if(channel==null) {
            channel=new NotificationChannel(CHANNEL,"Будильники",NotificationManager.IMPORTANCE_HIGH);
            channel.setSound(null,null); channel.enableVibration(false);
            nm.createNotificationChannel(channel);
        }
        return channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static void start(Context c,Item item,long at) {
        Delivery.prefs(c).edit().putLong("ringing"+item.id,at).apply();
        try {
            c.startForegroundService(new Intent(c,Ringing.class).putExtra("id",item.id).putExtra("at",at));
        } catch(RuntimeException ex) { fallback(c,item,at); }
    }
    static void stop(Context c,int id) {
        Delivery.prefs(c).edit().remove("ringing"+id).apply();
        if(instance!=null) instance.remove(id);
    }
    private static void fallback(Context c,Item item,long at) {
        stop(c,item.id);
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.cancel(item.id);
        nm.notify(item.id,Alarms.notification(c,item,at,false,false,ReminderSound.id(c)));
    }
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        int id=intent==null?0:intent.getIntExtra("id",0);
        long at=intent==null?0:intent.getLongExtra("at",0);
        Item item=Item.get(this,id);
        SharedPreferences p=Delivery.prefs(this);
        if(item==null||item.done||!item.alarm||at==0||p.getLong("ringing"+id,0)!=at||p.getLong("posted"+id,0)!=at) {
            if(active.isEmpty()) stopSelf(startId);
            return START_NOT_STICKY;
        }
        instance=this;
        Notification n=Alarms.notification(this,item,at,false,true,CHANNEL);
        try {
            active.put(id,n);
            if(foreground==0||foreground==id) {
                startForeground(id,n); foreground=id;
            }
        } catch(RuntimeException ex) { fallback(this,item,at); return START_NOT_STICKY; }
        if(active.size()==1 && player==null) play();
        return START_NOT_STICKY;
    }
    private void remove(int id) {
        if(active.remove(id)==null) return;
        if(foreground==id) {
            stopForeground(STOP_FOREGROUND_DETACH); foreground=0;
            if(!active.isEmpty()) {
                int next=active.keySet().iterator().next();
                try { startForeground(next,active.get(next)); foreground=next; }
                catch(RuntimeException ex) { active.clear(); }
            }
        }
        if(active.isEmpty()) { silence(); stopSelf(); }
    }
    private void play() {
        try {
            vibrator=getSystemService(Vibrator.class);
            vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0,450,250,450,1150},0),attributes);
        } catch(RuntimeException ignored) {}
        try {
            focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes).setOnAudioFocusChangeListener(change->{
                    if(change==AudioManager.AUDIOFOCUS_LOSS && player!=null) releaseAudio();
                }).build();
            getSystemService(AudioManager.class).requestAudioFocus(focus);
        } catch(RuntimeException ignored) {}
        Uri uri=ReminderSound.sound(this);
        if(uri==null||RingtoneManager.isDefault(uri)) uri=Settings.System.DEFAULT_ALARM_ALERT_URI;
        prepare(uri,!Settings.System.DEFAULT_ALARM_ALERT_URI.equals(uri));
    }
    private void prepare(Uri uri,boolean retry) {
        try {
            player=new MediaPlayer();
            player.setAudioAttributes(attributes);
            player.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
            player.setLooping(true);
            player.setOnErrorListener((mp,what,extra)->{if(player==mp) failed(retry);return true;});
            player.setOnPreparedListener(mp->{if(player==mp) try { mp.start(); } catch(RuntimeException ex) {failed(retry);} });
            player.setDataSource(this,uri);
            player.prepareAsync();
        } catch(Exception ex) { failed(retry); }
    }
    private void failed(boolean retry) {
        releaseAudio();
        if(retry) prepare(Settings.System.DEFAULT_ALARM_ALERT_URI,false);
    }
    private void releaseAudio() {
        MediaPlayer mp=player; player=null;
        if(mp!=null) mp.release();
    }
    private void silence() {
        releaseAudio();
        if(vibrator!=null) { vibrator.cancel(); vibrator=null; }
        if(focus!=null) { getSystemService(AudioManager.class).abandonAudioFocusRequest(focus); focus=null; }
    }
    @Override public void onDestroy() {
        if(instance==this) instance=null;
        silence(); active.clear(); super.onDestroy();
    }
}
