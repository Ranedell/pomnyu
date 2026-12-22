package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import java.util.Locale;
import static ru.pomnyu.local.Ui.*;

final class Delivery {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("delivery",0); }

    static void offer(MainActivity a) {
        if(Alarms.exact(a)||!Alarms.allowed(a)||prefs(a).getBoolean("explained",false)) return;
        for(Item i:Item.all(a)) if(i.alarmTime()>0) {
            prefs(a).edit().putBoolean("explained",true).apply();
            new Prompt(a).setTitle("Напомнить вовремя?")
                .setMessage("Разрешите «Будильники и напоминания». Без этого Android может задержать сигнал до разблокировки. Телефон может показывать ближайшую задачу как будильник.")
                .setPositiveButton("Разрешить",(d,n)->exactSettings(a)).setNegativeButton("Позже",null).show();
            return;
        }
    }
    static void exactSettings(MainActivity a) {
        if(Build.VERSION.SDK_INT<31) return;
        try { a.startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+a.getPackageName()))); }
        catch(ActivityNotFoundException|SecurityException ex) { a.appSettings(); }
    }
    static void record(Context c,long planned,boolean test) {
        String key=test?"test":"alarm";
        prefs(c).edit().putLong(key+"at",planned).putLong(key+"received",System.currentTimeMillis())
            .putBoolean(key+"locked",c.getSystemService(KeyguardManager.class).isKeyguardLocked())
            .putBoolean(key+"off",!c.getSystemService(PowerManager.class).isInteractive()).apply();
    }
    private static String time(long millis) { return format(Item.local(millis),"HH:mm:ss"); }
    static String report(Context c,boolean test) {
        SharedPreferences p=prefs(c);
        String key=test?"test":"alarm";
        long at=p.getLong(key+"at",0), got=p.getLong(key+"received",0);
        if(at==0) return "";
        String label=test?"Проверка":"Последнее напоминание";
        if(got==0) return label+" в "+time(at)+(at<System.currentTimeMillis()?" · сигнал пока не получен":" · ожидается");
        long seconds=Math.max(0,got-at)/1000;
        return label+" · "+time(at)+" → "+time(got)+"\nЗадержка "+seconds+" с · "+
            (p.getBoolean(key+"locked",false)?"телефон заблокирован":p.getBoolean(key+"off",false)?"экран выключен":"экран включён");
    }
    static void scheduleTest(Context c,long at) {
        Intent check=new Intent(c,Alarms.class).setAction("screen-test").putExtra("planned",at);
        PendingIntent pi=PendingIntent.getBroadcast(c,-20,check,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        prefs(c).edit().putLong("testat",at).remove("testreceived").apply();
        Alarms.scheduleAt(c,-20,at,pi);
    }
    static void testFired(Context c,Intent intent) {
        long planned=intent.getLongExtra("planned",0);
        if(planned<=0||planned!=prefs(c).getLong("testat",0)) return;
        record(c,planned,true);
        Alarms.channel(c);
        if(!Alarms.allowed(c)) return;
        PendingIntent open=PendingIntent.getActivity(c,-20,new Intent(c,MainActivity.class)
            .setAction("ru.pomnyu.local.TEST_RESULT"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        c.getSystemService(NotificationManager.class).notify(-20,new Notification.Builder(c,ReminderSound.id(c))
            .setContentTitle("Проверка напоминания").setContentText("Сигнал получен в "+time(System.currentTimeMillis()))
            .setSmallIcon(R.drawable.bell).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open).setAutoCancel(true).setCategory(Notification.CATEGORY_REMINDER).build());
    }
    static void show(MainActivity a) {
        LinearLayout l=a.box(false); Dialog d=a.sheet(l);
        a.add(l,a.label("Проверка доставки",22,a.INK,true),FILL,WRAP);
        a.gap(l,10);
        boolean exact=Alarms.exact(a), enabled=Alarms.allowed(a);
        boolean restricted=Build.VERSION.SDK_INT>=28&&a.getSystemService(ActivityManager.class).isBackgroundRestricted();
        boolean power=a.getSystemService(PowerManager.class).isPowerSaveMode();
        a.add(l,a.label(enabled?"Уведомления разрешены":"Уведомления отключены",15,enabled?a.GREEN:a.RED,true),FILL,WRAP);
        a.add(l,a.label(exact?"Точные будильники разрешены":"Нет доступа к точным будильникам",15,exact?a.GREEN:a.RED,true),FILL,WRAP);
        if(restricted||power) a.add(l,a.label(restricted?"Android ограничивает работу в фоне":"Включено энергосбережение",15,a.RED,true),FILL,WRAP);
        a.gap(l,10);
        for(boolean test:new boolean[]{true,false}) {
            String result=report(a,test);
            if(!result.isEmpty()) { a.add(l,a.label(result,14,a.INK,false),FILL,WRAP); a.gap(l,8); }
        }
        a.add(l,a.label("Запустите тест и сразу заблокируйте телефон. Здесь будет время получения сигнала приложением. Показ на экране и звук зависят от настроек телефона.",14,a.SUB,false),FILL,WRAP);
        a.gap(l,12);
        if(!enabled) {
            a.add(l,a.button("Разрешить уведомления",a.ON_ACCENT,a.PURPLE,()->{d.dismiss();a.notifications(true);}),FILL,WRAP);
        } else if(!exact) {
            a.add(l,a.button("Разрешить точные будильники",a.ON_ACCENT,a.PURPLE,()->{d.dismiss();exactSettings(a);}),FILL,WRAP);
        } else {
            a.add(l,a.button("Проверить через 1 минуту",a.ON_ACCENT,a.PURPLE,()->{
                long at=System.currentTimeMillis()+60000;
                scheduleTest(a,at); d.dismiss(); a.toast("Сигнал в "+time(at)+". Заблокируйте телефон");
            }),FILL,WRAP);
        }
        a.gap(l,10);
        String maker=(Build.BRAND+" "+Build.MANUFACTURER).toLowerCase(Locale.ROOT);
        String hint=(maker.contains("oneplus")||maker.contains("oppo")||maker.contains("realme"))?
            "В ColorOS проверьте для «Помню» автозапуск, фоновую активность, уведомления на экране блокировки и включение экрана. Названия зависят от прошивки.":
            "Проверьте показ на экране блокировки и разрешение работать в фоне. Android может показывать значок ближайшего будильника.";
        a.add(l,a.label(hint,14,a.SUB,false),FILL,WRAP); a.gap(l,10);
        a.add(l,a.button("Показ и звук уведомлений",a.PURPLE,a.PALE,()->{d.dismiss();ReminderSound.system(a);}),FILL,WRAP);
        a.gap(l,6);
        a.add(l,a.button("Параметры приложения",a.PURPLE,a.PALE,()->{d.dismiss();a.appSettings();}),FILL,WRAP);
        a.gap(l,6);
        a.add(l,a.button("Закрыть",a.INK,a.SOFT,d::dismiss),FILL,WRAP);
        d.show();
    }
}
