package ru.pomnyu.local;

import android.app.Dialog;
import android.os.Build;
import android.view.*;
import android.widget.*;
import static ru.pomnyu.local.Ui.*;

final class PreferencesSheet {
    private final MainActivity a;
    private final LinearLayout body;
    private final Dialog dialog;
    PreferencesSheet(MainActivity activity) {
        a=activity;
        body=a.box(false); dialog=a.sheet(body);
    }
    void show() {
        render();
        dialog.show();
        body.getViewTreeObserver().addOnWindowFocusChangeListener(focused->{
            if(focused && dialog.isShowing()) render();
        });
        dialog.setOnDismissListener(d->a.preferencesClosed(this));
    }
    void refresh() { if(dialog.isShowing()) render(); }
    void dismiss() { dialog.dismiss(); }
    private void render() {
        body.removeAllViews();
        LinearLayout header=a.box(true);
        a.add(header,a.label("Настройки",24,a.INK,true),0,WRAP,1);
        a.add(header,a.icon(R.drawable.close,"Закрыть",a.SUB,a.SOFT,12,dialog::dismiss),44,44);
        a.add(body,header,FILL,WRAP); a.gap(body,16);
        LinearLayout permissions=a.box(true);
        permissions.setGravity(Gravity.TOP);
        boolean allowed=Alarms.allowed(a);
        boolean exact=Alarms.exact(a);
        permission(permissions,R.drawable.ring,"Уведомления",allowed?"Включены":"Выключены",allowed,()->{
            if(!allowed && a.getSystemService(android.app.NotificationManager.class).areNotificationsEnabled())
                ReminderSound.system(a);
            else a.notifications(true);
        });
        if(Build.VERSION.SDK_INT>=31) {
            a.gap(permissions,10);
            permission(permissions,R.drawable.clock,"Точное время",exact?"Разрешено":"Разрешить",exact,()->Delivery.exactSettings(a));
        }
        a.add(body,permissions,FILL,WRAP); a.gap(body,12);
        if(!exact || !allowed) {
            a.add(body,a.label(allowed?"Без точного времени напоминания могут задерживаться.":"Включите уведомления, чтобы получать напоминания.",14,a.RED,false),FILL,WRAP);
            a.gap(body,10);
        }
        row(R.drawable.theme,"Тема",THEMES[mode(a)],a.PURPLE,a.PALE,this::chooseTheme);
        row(R.drawable.music,"Мелодия напоминания",ReminderSound.title(a),a.PURPLE,a.PALE,()->ReminderSound.show(a));
        if(Voice.selectable(a)) {
            String[] engines={"Vosk","TinyASR"};
            int current=Voice.tiny(a)?1:0;
            row(R.drawable.mic,"Голосовой ввод",engines[current],a.PURPLE,a.PALE,()->
                new Prompt(a).setTitle("Голосовой ввод")
                    .setMessage("Обе модели работают без интернета. Выбор действует для задач и заметок. TinyASR добавляет знаки препинания.")
                    .setSingleChoiceItems(engines,current,(d,n)->{
                        a.getSharedPreferences("speech",0).edit().putBoolean("tiny",n==1).apply();
                        feedback(body,false);
                        render();
                    }).setNegativeButton("Отмена",null).show());
        }
        if(!Voice.test(a)) row(R.drawable.cloud,Cloud.LABEL,Cloud.summary(a),a.dark?0xff93c7ff:0xff095bbd,a.dark?0xff1d3554:0xffe7f2ff,()->new Cloud(a).show());
        if(Cloud.diagnostics(a)) row(R.drawable.clock,"Проверка доставки","",a.PURPLE,a.PALE,()->Delivery.show(a));
        row(R.drawable.info,"О приложении и данных","",a.dark?a.PURPLE:0xff4362bc,a.dark?a.PALE:0xffe9eeff,()->About.show(a));
    }
    private void chooseTheme() {
        int current=mode(a);
        new Prompt(a).setTitle("Тема")
            .setSingleChoiceItems(THEMES,current,(d,n)->{
                d.dismiss();
                if(current==n) return;
                feedback(body,false);
                a.getSharedPreferences("appearance",0).edit().putInt("theme",n).apply();
                if(a.dark!=night(a)) a.recreate();
                else render();
            }).setNegativeButton("Отмена",null).show();
    }
    private void permission(LinearLayout parent,int icon,String title,String status,boolean ok,Runnable run) {
        int color=ok?a.GREEN:a.RED;
        LinearLayout tile=a.box(false); a.pad(tile,12,12);
        a.pill(tile,a.dark?(ok?0xff1d3836:0xff442a37):(ok?0xfff0f8f6:0xffffeff2),18);
        tile.setOnClickListener(v->run.run());
        LinearLayout top=a.box(true);
        a.add(top,a.icon(icon,null,color,0,1,null),24,24);
        a.add(top,new Space(a),0,1,1);
        a.add(top,a.icon(ok?R.drawable.check:R.drawable.add,null,a.ON_ACCENT,color,3,null),19,19);
        a.add(tile,top,FILL,WRAP); a.gap(tile,7);
        a.add(tile,a.label(title,15,a.INK,true),FILL,WRAP);
        a.add(tile,a.label(status,14,color,false),FILL,WRAP);
        a.add(parent,tile,0,WRAP,1);
    }
    private void row(int icon,String title,String summary,int color,int bg,Runnable run) {
        LinearLayout row=a.box(true); a.pill(row,a.SURFACE,16); a.pad(row,2,11);
        row.setMinimumHeight(a.dp(64)); row.setOnClickListener(v->run.run());
        a.add(row,a.icon(icon,null,color,bg,10,null),44,44); a.gap(row,12);
        LinearLayout text=a.box(false);
        a.add(text,a.label(title,16,a.INK,true),FILL,WRAP);
        if(!summary.isEmpty()) {
            a.gap(text,2);
            TextView detail=a.label(summary,14,a.SUB,false);
            detail.setMaxLines(3); detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
            a.add(text,detail,FILL,WRAP);
        }
        a.add(row,text,0,WRAP,1);
        a.add(row,a.icon(R.drawable.forward,null,0xff938fa8,0,2,null),22,22);
        a.add(body,row,FILL,WRAP);
    }
}
