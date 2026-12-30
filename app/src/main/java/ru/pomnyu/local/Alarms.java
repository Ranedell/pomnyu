package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;
import java.time.*;

public final class Alarms extends BroadcastReceiver {
    static final String REFRESH="ru.pomnyu.local.REFRESH";
    private static final int FLAGS=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
    static void channel(Context c) {
        ReminderSound.ensure(c);
    }
    static boolean allowed(Context c) {
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel ch=nm.getNotificationChannel(ReminderSound.id(c));
        return nm.areNotificationsEnabled() && (ch==null || ch.getImportance()!=NotificationManager.IMPORTANCE_NONE);
    }
    static boolean exact(Context c) {
        return Build.VERSION.SDK_INT<31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }
    static void clear(Context c,int id) {
        Ringing.stop(c,id);
        c.getSystemService(NotificationManager.class).cancel(id);
        Delivery.prefs(c).edit().remove("posted"+id).remove("confirm"+id).apply();
    }
    private static PendingIntent action(Context c,int id,String type) {
        return PendingIntent.getBroadcast(c,id,new Intent(c,Alarms.class).setAction(type).putExtra("id",id),FLAGS);
    }
    static void cancel(Context c,int id) {
        c.getSystemService(AlarmManager.class).cancel(action(c,id,"ring"));
    }
    static void schedule(Context c,Item i) {
        long at=i.alarmTime();
        if(at==0) { cancel(c,i.id); return; }
        scheduleAt(c,i.id,at,action(c,i.id,"ring"));
    }
    static void scheduleAt(Context c,int id,long at,PendingIntent pi) {
        AlarmManager manager=c.getSystemService(AlarmManager.class);
        if(exact(c)) {
            try {
                PendingIntent show=PendingIntent.getActivity(c,id,new Intent(c,MainActivity.class)
                    .setAction("ru.pomnyu.local.UPCOMING").putExtra("id",Math.max(0,id)),FLAGS);
                manager.setAlarmClock(new AlarmManager.AlarmClockInfo(at,show),pi);
                return;
            } catch(SecurityException ignored) { /* Access changed while scheduling. */ }
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi);
    }
    static void restore(Context c) {
        for(Item i:Item.all(c)) if(i.alarmTime()>0) {
            if(i.alarmTime()<=System.currentTimeMillis()&&allowed(c)) ring(c,i);
            else if(i.alarmTime()>System.currentTimeMillis()) schedule(c,i);
        }
    }
    private static void ring(Context c,Item i) {
        long at=i.alarmTime();
        if(at==0) return;
        if(at>System.currentTimeMillis()+1000) { schedule(c,i); return; }
        channel(c);
        if(!allowed(c)) return;
        Delivery.record(c,at,false);
        Delivery.prefs(c).edit().putLong("posted"+i.id,at).remove("confirm"+i.id).apply();
        boolean loud=i.alarm&&Ringing.available(c);
        c.getSystemService(NotificationManager.class).notify(i.id,notification(c,i,at,false,false,loud?Ringing.CHANNEL:ReminderSound.id(c)));
        if(loud) Ringing.start(c,i,at);
        boolean regular=!i.fired && Item.millis(i.due)<=System.currentTimeMillis()+1000;
        i.snooze=0;
        if(regular) {
            if(i.repeat==0) i.fired=true;
            else i.due=i.next(LocalDateTime.now());
        }
        i.save(c);
    }
    private static PendingIntent button(Context c,int id,long at,String type) {
        Intent intent=new Intent(c,Alarms.class).setAction(type).putExtra("id",id).putExtra("at",at)
            .setData(Uri.parse("pomnyu://reminder/"+id+"/"+at));
        return PendingIntent.getBroadcast(c,id,intent,FLAGS);
    }
    private static RemoteViews layout(Context c,Item i,long at,boolean confirming,int layout) {
        RemoteViews v=new RemoteViews(c.getPackageName(),layout);
        PhoneLinks phone=confirming?null:PhoneLinks.first(i.title);
        String title=phone==null?i.title:phone.caption;
        v.setViewVisibility(R.id.task_title,title.isEmpty()?View.GONE:View.VISIBLE);
        v.setTextViewText(R.id.task_title,confirming?"Выполнить «"+i.title+"»?":title);
        if(phone!=null) {
            v.setViewVisibility(R.id.task_phone,View.VISIBLE);
            v.setTextViewText(R.id.task_phone,phone.underlined());
            v.setContentDescription(R.id.task_phone,"Открыть в телефоне "+phone.number);
            Intent dial=new Intent(c,ConfirmActivity.class).setAction("dial").putExtra("id",i.id)
                .putExtra("at",at).setData(Uri.parse("pomnyu://dial/"+i.id+"/"+at));
            v.setOnClickPendingIntent(R.id.task_phone,PendingIntent.getActivity(c,i.id,dial,FLAGS));
        } else v.setViewVisibility(R.id.task_phone,View.GONE);
        v.setViewVisibility(R.id.choices,confirming?View.GONE:View.VISIBLE);
        v.setViewVisibility(R.id.confirm_row,confirming?View.VISIBLE:View.GONE);
        v.setOnClickPendingIntent(R.id.finish_task,button(c,i.id,at,"confirm"));
        v.setOnClickPendingIntent(R.id.plus_ten,button(c,i.id,at,"later"));
        v.setOnClickPendingIntent(R.id.plus_hour,button(c,i.id,at,"hour"));
        v.setOnClickPendingIntent(R.id.tomorrow,button(c,i.id,at,"tomorrow"));
        v.setOnClickPendingIntent(R.id.back,button(c,i.id,at,"back"));
        v.setOnClickPendingIntent(R.id.yes,button(c,i.id,at,"complete"));
        Intent pick=new Intent(c,ConfirmActivity.class).setAction("move").putExtra("id",i.id).putExtra("at",at)
            .setData(Uri.parse("pomnyu://move/"+i.id+"/"+at));
        v.setOnClickPendingIntent(R.id.move_task,PendingIntent.getActivity(c,i.id,pick,FLAGS));
        return v;
    }
    static boolean move(Context c,Item i,long at,long target) {
        if(at==0||i.done||i.note||i.due==null||target<=System.currentTimeMillis()||
                Delivery.prefs(c).getLong("posted"+i.id,0)!=at) return false;
        clear(c,i.id);
        if(i.repeat==0) {
            i.due=Item.local(target); i.fired=false; i.snooze=0;
        } else {
            // Keep the cadence. Skip any occurrences covered by the requested delay.
            if(Item.millis(i.due)<=target) i.due=i.next(Item.local(target));
            i.snooze=target;
        }
        i.save(c); return true;
    }
    // Some notification hosts recolor TextViews when grouping reminders. Keep the
    // lettering independent of the host theme and leave spoken labels in the layout.
    private static void caption(Context c,RemoteViews compact,RemoteViews big,int id,String text) {
        android.util.DisplayMetrics metrics=c.getResources().getDisplayMetrics();
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        paint.setTextSize(13*metrics.density);
        paint.setColor(id==R.id.yes?Color.WHITE:0xff40278d);
        Paint.FontMetricsInt font=paint.getFontMetricsInt();
        Bitmap label=Bitmap.createBitmap(metrics,(int)Math.ceil(paint.measureText(text))+4,
            font.bottom-font.top+2,Bitmap.Config.ARGB_8888);
        new Canvas(label).drawText(text,2,1-font.top,paint);
        compact.setImageViewBitmap(id,label);
        big.setImageViewBitmap(id,label);
    }
    static Notification notification(Context c,Item i,long at,boolean confirming,boolean update,String channel) {
        PendingIntent open=PendingIntent.getActivity(c,i.id,new Intent(c,ConfirmActivity.class)
            .setAction("view").setData(Uri.parse("pomnyu://view/"+i.id+"/"+at))
            .putExtra("at",at).putExtra("id",i.id),FLAGS);
        RemoteViews big=layout(c,i,at,confirming,R.layout.reminder);
        RemoteViews compact=layout(c,i,at,confirming,R.layout.reminder_compact);
        if(confirming) {
            caption(c,compact,big,R.id.back,"Отмена");
            caption(c,compact,big,R.id.yes,"✓ Да, выполнено");
        } else {
            caption(c,compact,big,R.id.plus_ten,"+10 мин");
            caption(c,compact,big,R.id.plus_hour,"+1 час");
            caption(c,compact,big,R.id.tomorrow,"+1 день");
        }
        Notification hidden=new Notification.Builder(c,channel).setSmallIcon(R.drawable.bell)
            .setContentTitle("Помню").setContentText("Напоминание").setContentIntent(open).build();
        return new Notification.Builder(c,channel).setSmallIcon(R.drawable.bell)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(hidden)
            .setColor(0xff6847e3).setContentTitle(i.title).setWhen(at)
            .setContentText(confirming?"Отметить выполненной?":"Напоминание")
            .setCustomContentView(compact).setCustomHeadsUpContentView(compact).setCustomBigContentView(big).setStyle(new Notification.DecoratedCustomViewStyle())
            .setOnlyAlertOnce(update).setAutoCancel(false)
            .setDeleteIntent(button(c,i.id,at,"dismiss"))
            .setCategory(i.alarm?Notification.CATEGORY_ALARM:Notification.CATEGORY_REMINDER).setContentIntent(open).build();
    }
    static void handle(Context c,Item i,Intent intent) {
        SharedPreferences p=Delivery.prefs(c);
        long at=p.getLong("posted"+i.id,0);
        if(at==0 || at!=intent.getLongExtra("at",-1)) return;
        Ringing.stop(c,i.id);
        String type=intent.getAction();
        if("dismiss".equals(type)) { clear(c,i.id); return; }
        if("confirm".equals(type)||"back".equals(type)) {
            boolean confirm="confirm".equals(type);
            p.edit().putBoolean("confirm"+i.id,confirm).apply();
            c.getSystemService(NotificationManager.class).notify(i.id,notification(c,i,at,confirm,true,
                i.alarm&&Ringing.available(c)?Ringing.CHANNEL:ReminderSound.id(c)));
        } else if("complete".equals(type)&&p.getBoolean("confirm"+i.id,false)) {
            clear(c,i.id);
            // A repeating task has already advanced when the reminder rang.
            if(i.repeat==0) i.toggle(c);
        } else if("later".equals(type)||"hour".equals(type)||"tomorrow".equals(type)) {
            clear(c,i.id);
            i.snooze="tomorrow".equals(type)?Item.millis(LocalDate.now().plusDays(1)
                .atTime(Item.local(at).toLocalTime().withSecond(0).withNano(0))):
                System.currentTimeMillis()+("hour".equals(type)?3600000L:600000L);
            if(i.repeat>0 && i.due!=null && Item.millis(i.due)<i.snooze) i.due=i.next(Item.local(i.snooze));
            i.save(c);
        }
    }
    @Override public void onReceive(Context c,Intent intent) {
        int id=intent.getIntExtra("id",0);
        if("screen-test".equals(intent.getAction())) { Delivery.testFired(c,intent); return; }
        if(id==0) { restore(c); return; }
        Item i=Item.get(c,id);
        if(i==null || i.done) return;
        String type=intent.getAction();
        if("ring".equals(type)) ring(c,i);
        else handle(c,i,intent);
        c.sendBroadcast(new Intent(REFRESH).setPackage(c.getPackageName()));
    }
}
