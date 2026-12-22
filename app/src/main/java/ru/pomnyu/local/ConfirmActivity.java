package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import java.time.LocalDateTime;

public final class ConfirmActivity extends Ui {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Item item=Item.get(this,getIntent().getIntExtra("id",0));
        if(item==null || item.done || item.note) { finish(); return; }
        if("move".equals(getIntent().getAction())) {
            long posted=getIntent().getLongExtra("at",0);
            if(posted==0||Delivery.prefs(this).getLong("posted"+item.id,0)!=posted) { finish(); return; }
            SchedulePicker picker=new SchedulePicker(this,LocalDateTime.now().plusHours(1),false,true,t->{
                Item latest=Item.get(this,item.id);
                if(latest==null || latest.changed!=item.changed || latest.done ||
                        !Alarms.move(this,latest,posted,Item.millis(t))) { toast("Напоминание уже изменилось"); return; }
                toast("Перенесено на "+Ui.format(t,"d MMMM, HH:mm"));
                sendBroadcast(new Intent(Alarms.REFRESH).setPackage(getPackageName()));
            });
            picker.dialog.setOnDismissListener(d->finish()); picker.show(); return;
        }
        ask(this,item,true,this::finish);
    }

    static void ask(Ui a,Item i,boolean notification,Runnable close) {
        boolean advance=i.repeat>0 && !notification && i.snooze==0;
        String message=i.title;
        if(i.repeat>0) {
            LocalDateTime next=advance?i.next(LocalDateTime.now()):i.due;
            message+="\n\nСледующий повтор — "+Ui.format(next,"d MMMM, HH:mm");
        }
        new Prompt(a).setTitle("Отметить выполненной?")
            .setMessage(message).setNegativeButton("Отмена",null)
            .setPositiveButton("Выполнено",(dialog,n)->{
                Item latest=Item.get(a,i.id);
                if(latest==null || latest.done || latest.changed!=i.changed) {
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
