package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.widget.LinearLayout;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;
import static ru.pomnyu.local.Ui.*;

final class ReminderSound {
    static final int PICK=83;
    static final String DEFAULT="tasks";
    private static final String PREFIX="tasks.tone.";
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("alerts",0); }
    static String id(Context c) { return prefs(c).getString("channel",DEFAULT); }
    private static Uri sound(Context c) {
        NotificationChannel current=c.getSystemService(NotificationManager.class).getNotificationChannel(id(c));
        if(current!=null) return current.getSound();
        String saved=prefs(c).getString("uri",Settings.System.DEFAULT_NOTIFICATION_URI.toString());
        return saved.isEmpty()?null:Uri.parse(saved);
    }
    static void ensure(Context c) {
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(nm.getNotificationChannel(id(c))==null)
            nm.createNotificationChannel(make(id(c),sound(c),null));
    }
    private static NotificationChannel make(String id,Uri uri,NotificationChannel previous) {
        NotificationChannel ch=new NotificationChannel(id,"Напоминания",
            previous==null?NotificationManager.IMPORTANCE_HIGH:previous.getImportance());
        ch.enableVibration(previous==null||previous.shouldVibrate());
        if(previous!=null) {
            ch.enableLights(previous.shouldShowLights());
            ch.setShowBadge(previous.canShowBadge());
            ch.setLockscreenVisibility(previous.getLockscreenVisibility());
        }
        ch.setSound(uri,new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        return ch;
    }
    // Android freezes channel audio settings after creation. Switch only on explicit selection.
    static boolean select(Context c,Uri uri) {
        ensure(c);
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel old=nm.getNotificationChannel(id(c));
        if(old.getImportance()==NotificationManager.IMPORTANCE_NONE) return false;
        if(Objects.equals(old.getSound(),uri)) return true;
        String raw=uri==null?"":uri.toString();
        String key=PREFIX+UUID.nameUUIDFromBytes(raw.getBytes(StandardCharsets.UTF_8));
        nm.createNotificationChannel(make(key,uri,old));
        NotificationChannel selected=nm.getNotificationChannel(key);
        if(selected==null||selected.getImportance()==NotificationManager.IMPORTANCE_NONE) return false;
        prefs(c).edit().putString("channel",key).putString("uri",raw).apply();
        // Keep channels that still own a visible reminder so the user can act on it.
        for(NotificationChannel other:nm.getNotificationChannels()) {
            String name=other.getId();
            if(name.equals(key)||(!name.equals(DEFAULT)&&!name.startsWith(PREFIX))) continue;
            boolean live=false;
            for(StatusBarNotification posted:nm.getActiveNotifications())
                if(name.equals(posted.getNotification().getChannelId())) { live=true; break; }
            if(!live) nm.deleteNotificationChannel(name);
        }
        return true;
    }
    static String title(Context c) {
        Uri uri=sound(c);
        if(uri==null) return "Без звука";
        if(RingtoneManager.isDefault(uri)) return "Системная";
        try {
            Ringtone tone=RingtoneManager.getRingtone(c,uri);
            if(tone!=null) return tone.getTitle(c);
        } catch(RuntimeException ignored) {}
        return "Выбранная мелодия";
    }
    static Intent picker(Context c) {
        return new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE,"Мелодия напоминания")
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,RingtoneManager.TYPE_NOTIFICATION)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT,true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,Settings.System.DEFAULT_NOTIFICATION_URI)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,sound(c));
    }
    static void result(MainActivity a,int result,Intent data) {
        if(result==Activity.RESULT_OK&&data!=null&&data.hasExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)) {
            Uri selected=data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            apply(a,selected);
        }
        show(a);
    }
    private static void apply(MainActivity a,Uri uri) {
        try {
            if(!select(a,uri)) a.toast("Проверьте разрешение на уведомления в Android");
        } catch(RuntimeException ex) { a.toast("Мелодия недоступна. Выберите звук в настройках Android"); }
    }
    static void system(MainActivity a) {
        try { a.startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,id(a))); }
        catch(ActivityNotFoundException ex) { a.appSettings(); }
    }
    static void show(MainActivity a) {
        LinearLayout l=a.box(false); Dialog d=a.sheet(l);
        a.sheetTitle(l,d,"Мелодия напоминания");
        a.gap(l,8); a.add(l,a.label(title(a),17,a.PURPLE,true),FILL,WRAP);
        a.gap(l,16);
        a.add(l,a.button("Выбрать мелодию",a.ON_ACCENT,a.PURPLE,()->{
            d.dismiss();
            try { a.startActivityForResult(picker(a),PICK); }
            catch(ActivityNotFoundException|SecurityException ex) { show(a); system(a); }
        }),FILL,WRAP);
        a.gap(l,8);
        LinearLayout defaults=a.box(true);
        a.add(defaults,a.button("Системная",a.PURPLE,a.PALE,()->{d.dismiss(); apply(a,Settings.System.DEFAULT_NOTIFICATION_URI); show(a);}),0,WRAP,1);
        a.gap(defaults,8);
        a.add(defaults,a.button("Без звука",a.PURPLE,a.PALE,()->{d.dismiss(); apply(a,null); show(a);}),0,WRAP,1);
        a.add(l,defaults,FILL,WRAP);
        a.gap(l,8);
        a.add(l,a.button("Пробное уведомление",a.PURPLE,a.PALE,()->{
            if(!Alarms.allowed(a)) { d.dismiss(); a.notifications(true); return; }
            a.getSystemService(NotificationManager.class).notify(-15,new Notification.Builder(a,id(a))
                .setSmallIcon(R.drawable.bell).setContentTitle("Проверка напоминания")
                .setContentText(title(a)).setTimeoutAfter(6500).setAutoCancel(true).build());
        }),FILL,WRAP);
        a.gap(l,12);
        a.add(l,a.label("Звук зависит от громкости уведомлений и режима «Не беспокоить» на телефоне.",14,a.SUB,false),FILL,WRAP);
        a.gap(l,8);
        a.add(l,a.button("Настройки звука Android",a.PURPLE,0,()->{d.dismiss();system(a);}),FILL,WRAP);
        a.add(l,a.button("Готово",a.INK,a.SOFT,d::dismiss),FILL,WRAP);
        d.show();
    }
}
