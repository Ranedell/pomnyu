package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import java.time.LocalDateTime;
import android.widget.*;

public final class ConfirmActivity extends Ui {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Item item=Item.get(this,getIntent().getIntExtra("id",0));
        if(item==null || item.done || item.note) { finish(); return; }
        long posted=getIntent().getLongExtra("at",0);
        if(posted==0||Delivery.prefs(this).getLong("posted"+item.id,0)!=posted) { finish(); return; }
        Ringing.stop(this,item.id);
        if("dial".equals(getIntent().getAction())) {
            PhoneLinks phone=PhoneLinks.first(item.title);
            if(phone!=null) PhoneLinks.dial(this,phone.number);
            finish(); return;
        }
        if("view".equals(getIntent().getAction())) { details(item,posted); return; }
        if("move".equals(getIntent().getAction())) {
            SchedulePicker picker=new SchedulePicker(this,LocalDateTime.now().plusHours(1),false,true,t->{
                Item latest=Item.get(this,item.id);
                if(latest==null || latest.changed!=item.changed || latest.done ||
                        !Alarms.move(this,latest,posted,Item.millis(t))) { toast("Напоминание уже изменилось"); return; }
                toast("Перенесено на "+Ui.format(t,"d MMMM, HH:mm"));
                sendBroadcast(new Intent(Alarms.REFRESH).setPackage(getPackageName()));
            });
            picker.dialog.setOnDismissListener(d->finish()); picker.show(); return;
        }
        finish();
    }
    private void details(Item item,long at) {
        LinearLayout l=box(false);
        Dialog dialog=sheet(l);
        LinearLayout header=box(true);
        add(header,icon(item.alarm?R.drawable.alarm:R.drawable.bell,null,PURPLE,PALE,10,null),42,42);
        gap(header,10);
        LocalDateTime t=Item.local(at);
        add(header,label(date(t)+" · "+format(t,"HH:mm"),16,PURPLE,true),0,WRAP,1);
        add(header,icon(R.drawable.close,"Закрыть",SUB,SOFT,12,dialog::dismiss),42,42);
        add(l,header,FILL,WRAP); gap(l,18);
        TextView title=label(item.title,25,INK,true);
        title.setTextIsSelectable(true); PhoneLinks.bind(this,title); add(l,title,FILL,WRAP);
        if(!item.tags.isEmpty()) { gap(l,6); add(l,label(item.tagLine(),14,PURPLE,true),FILL,WRAP); }
        if(item.repeat>0) {
            gap(l,10); add(l,label("Следующий повтор · "+format(item.due,"d MMMM, HH:mm"),14,SUB,false),FILL,WRAP);
        }
        gap(l,22);
        add(l,button("✓  Выполнить",0xffffffff,0xff107452,()->ask(this,item,true,()->{
            if(Delivery.prefs(this).getLong("posted"+item.id,0)!=at) dialog.dismiss();
        })),FILL,52);
        gap(l,10);
        LinearLayout row=box(true);
        String[] times={"+10 мин","+1 час","+1 день"}, actions={"later","hour","tomorrow"};
        for(int n=0;n<3;n++) {
            String action=actions[n];
            if(n!=0) gap(row,7);
            TextView quick=button(times[n],PURPLE,PALE,()->{
                Item latest=Item.get(this,item.id);
                if(latest!=null&&!latest.done&&Delivery.prefs(this).getLong("posted"+item.id,0)==at) {
                    feedback(l,true);
                    Alarms.handle(this,latest,new Intent(action).putExtra("at",at));
                    sendBroadcast(new Intent(Alarms.REFRESH).setPackage(getPackageName()));
                    toast("Отложено до "+format(Item.local(latest.snooze),"d MMMM, HH:mm"));
                } else toast("Напоминание уже изменилось");
                dialog.dismiss();
            });
            pad(quick,2,6); add(row,quick,0,48,1);
        }
        add(l,row,FILL,WRAP); gap(l,10);
        add(l,button("Выбрать дату и время",PURPLE,PALE,()->{
            new SchedulePicker(this,LocalDateTime.now().plusHours(1),false,true,value->{
                Item latest=Item.get(this,item.id);
                if(latest!=null&&Alarms.move(this,latest,at,Item.millis(value))) {
                    sendBroadcast(new Intent(Alarms.REFRESH).setPackage(getPackageName()));
                    toast("Перенесено на "+format(value,"d MMMM, HH:mm"));
                } else toast("Напоминание уже изменилось");
                dialog.dismiss();
            }).show();
        }),FILL,48);
        gap(l,8);
        add(l,button("Редактировать",SUB,0,()->{
            startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("id",item.id));
            dialog.dismiss();
        }),FILL,44);
        dialog.setOnDismissListener(d->finish()); dialog.show();
    }

    static void ask(Ui a,Item i,boolean notification,Runnable close) {
        long posted=Delivery.prefs(a).getLong("posted"+i.id,0);
        boolean advance=i.repeat>0 && !notification && posted==0 && i.snooze==0;
        String message=i.title;
        if(i.repeat>0) {
            LocalDateTime next=advance?i.next(LocalDateTime.now()):i.due;
            message+="\n\nСледующий повтор — "+Ui.format(next,"d MMMM, HH:mm");
        }
        new Prompt(a).setTitle("Отметить выполненной?")
            .setMessage(message).setNegativeButton("Отмена",null)
            .setPositiveButton("Выполнено",(dialog,n)->{
                Item latest=Item.get(a,i.id);
                if(latest==null || latest.done || latest.changed!=i.changed ||
                    (notification && (posted==0 || Delivery.prefs(a).getLong("posted"+i.id,0)!=posted))) {
                    android.widget.Toast.makeText(a,"Задача уже изменилась",android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                // A repeating alarm advances when it rings. Confirming it must not skip the next one.
                if(latest.repeat>0 && !advance) {
                    Alarms.clear(a,i.id);
                    if(latest.snooze!=0) { latest.snooze=0; latest.save(a); }
                } else latest.toggle(a);
                Ui.feedback(((Dialog)dialog).getWindow().getDecorView(),true);
                a.sendBroadcast(new Intent(Alarms.REFRESH).setPackage(a.getPackageName()));
            })
            .setOnDismissListener(d->close.run()).show();
    }
}
