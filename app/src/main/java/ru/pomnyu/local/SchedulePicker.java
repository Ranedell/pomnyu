package ru.pomnyu.local;

import android.app.Dialog;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.function.Consumer;
import static ru.pomnyu.local.Ui.*;

final class SchedulePicker {
    private final Ui a;
    private final LinearLayout body,grid;
    final Dialog dialog;
    private LocalDate day;
    private YearMonth page;
    private final TextView month,today,tomorrow;
    private final EditText hour,minute;

    SchedulePicker(Ui ui,LocalDateTime initial,boolean clockOnly,boolean move,Consumer<LocalDateTime> apply) {
        a=ui; day=initial.toLocalDate(); page=YearMonth.from(day);
        body=a.box(false); dialog=a.sheet(body);
        a.sheetTitle(body,dialog,move?"Перенести напоминание":clockOnly?"Время":"Дата и время");
        a.gap(body,16);
        LinearLayout shortcuts=a.box(true);
        today=a.button("Сегодня",a.PURPLE,a.PALE,()->choose(LocalDate.now()));
        tomorrow=a.button("Завтра",a.PURPLE,a.PALE,()->choose(LocalDate.now().plusDays(1)));
        a.add(shortcuts,today,0,WRAP,1); a.gap(shortcuts,8); a.add(shortcuts,tomorrow,0,WRAP,1);
        month=a.label("",17,a.INK,true); month.setGravity(Gravity.CENTER);
        grid=a.box(false);
        if(!clockOnly) {
            a.add(body,shortcuts,FILL,WRAP); a.gap(body,12);
            LinearLayout header=a.box(true);
            a.add(header,a.icon(R.drawable.back,"Предыдущий месяц",a.PURPLE,a.SOFT,10,()->turn(-1)),40,40);
            a.add(header,month,0,WRAP,1);
            a.add(header,a.icon(R.drawable.forward,"Следующий месяц",a.PURPLE,a.SOFT,10,()->turn(1)),40,40);
            a.add(body,header,FILL,WRAP); a.gap(body,8);
            a.add(body,grid,FILL,WRAP); a.gap(body,12); render();
        }
        LinearLayout time=a.box(true);
        a.add(time,a.label(clockOnly?date(initial):"Время",16,a.INK,true),0,WRAP,1);
        hour=digits("Часы",initial.getHour()); minute=digits("Минуты",initial.getMinute());
        a.add(time,hour,66,54);
        TextView colon=a.label(":",24,a.SUB,true); colon.setGravity(Gravity.CENTER); a.add(time,colon,20,54);
        a.add(time,minute,66,54);
        a.add(body,time,FILL,WRAP);
        TextView error=a.label("",14,a.RED,false); error.setVisibility(View.GONE);
        a.add(body,error,FILL,WRAP); a.gap(body,16);
        a.add(body,a.button(move?"Перенести":"Готово",a.ON_ACCENT,a.PURPLE,()->{
            int h=read(hour),m=read(minute);
            if(h<0||m<0||h>23||m>59) {
                error.setText("Укажите часы от 00 до 23 и минуты от 00 до 59"); error.setVisibility(View.VISIBLE); return;
            }
            LocalDateTime value=day.atTime(h,m);
            if(move&&!value.isAfter(LocalDateTime.now())) {
                error.setText("Выберите время в будущем"); error.setVisibility(View.VISIBLE); return;
            }
            feedback(body,false); apply.accept(value); dialog.dismiss();
        }),FILL,50);
    }
    void show() { dialog.show(); }
    private int read(EditText e) {
        try { return Integer.parseInt(e.getText().toString()); }
        catch(NumberFormatException ex) { return -1; }
    }
    private EditText digits(String label,int n) {
        EditText e=a.field("00",24);
        e.setInputType(InputType.TYPE_CLASS_NUMBER); e.setSingleLine(true);
        e.setContentDescription(label); e.setSelectAllOnFocus(true); e.setGravity(Gravity.CENTER);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});
        e.setText(String.format(RU,"%02d",n)); a.pill(e,a.PALE,16); e.setTextColor(a.PURPLE);
        e.setOnClickListener(v->e.selectAll());
        return e;
    }
    private void choose(LocalDate d) { day=d; page=YearMonth.from(d); render(); }
    private void turn(int by) {
        YearMonth target=page.plusMonths(by);
        if(target.isBefore(YearMonth.now())||target.getYear()>9999) return;
        page=target; render();
    }
    private void active(TextView v,boolean selected) {
        a.pill(v,selected?a.PURPLE:a.SOFT,15); v.setTextColor(selected?a.ON_ACCENT:a.INK); v.setSelected(selected);
    }
    private void render() {
        LocalDate now=LocalDate.now();
        active(today,day.equals(now)); active(tomorrow,day.equals(now.plusDays(1)));
        month.setText(When.capital(format(page.atDay(1).atStartOfDay(),"LLLL yyyy")));
        grid.removeAllViews();
        LinearLayout row=a.box(true);
        for(String name:When.SHORT_DAYS) {
            TextView label=a.label(name,13,a.SUB,true); label.setGravity(Gravity.CENTER); a.add(row,label,0,30,1);
        }
        a.add(grid,row,FILL,WRAP);
        int start=page.atDay(1).getDayOfWeek().getValue()-1;
        int end=start+page.lengthOfMonth();
        for(int n=0;n<((end+6)/7)*7;n++) {
            if(n%7==0) { row=a.box(true); a.add(grid,row,FILL,WRAP); }
            if(n<start||n>=end) { a.add(row,new Space(a),0,40,1); continue; }
            LocalDate d=page.atDay(n-start+1);
            boolean selected=day.equals(d);
            TextView v=a.label(String.valueOf(d.getDayOfMonth()),15,selected?a.ON_ACCENT:d.equals(now)?a.PURPLE:a.INK,selected||d.equals(now));
            v.setGravity(Gravity.CENTER); v.setSelected(selected); v.setContentDescription(format(d.atStartOfDay(),"d MMMM yyyy"));
            a.pill(v,selected?a.PURPLE:d.equals(now)?a.PALE:0,16);
            if(d.isBefore(now)) { v.setAlpha(.32f); v.setEnabled(false); }
            else v.setOnClickListener(x->choose(d));
            a.add(row,v,0,40,1);
        }
    }

    static void days(Ui a,int selected,Consumer<Integer> apply) {
        LinearLayout l=a.box(false); Dialog d=a.sheet(l);
        a.sheetTitle(l,d,"По дням недели"); a.gap(l,12);
        a.add(l,a.label("Выберите один или несколько дней",15,a.SUB,false),FILL,WRAP); a.gap(l,16);
        LinearLayout row=a.box(true);
        int[] mask={selected};
        TextView done=a.button("Применить",a.ON_ACCENT,a.PURPLE,()->{apply.accept(mask[0]); d.dismiss();});
        Runnable refresh=()->{
            for(int j=0;j<7;j++) {
                TextView v=(TextView)row.getChildAt(j);
                boolean on=(mask[0]&(1<<j))!=0;
                v.setSelected(on); v.setTextColor(on?a.ON_ACCENT:a.SUB);
                a.pill(v,on?a.PURPLE:a.SOFT,15);
            }
            done.setEnabled(mask[0]!=0); done.setAlpha(mask[0]==0?.4f:1f);
        };
        for(int i=0;i<7;i++) {
            final int bit=1<<i;
            TextView v=a.button(When.SHORT_DAYS[i],a.SUB,a.SOFT,()->{mask[0]^=bit;feedback(l,false);refresh.run();});
            a.pad(v,0,0); v.setTextSize(14);
            a.add(row,v,0,46,1); ((LinearLayout.LayoutParams)v.getLayoutParams()).setMarginEnd(a.dp(3));
        }
        a.add(l,row,FILL,WRAP); a.gap(l,18); a.add(l,done,FILL,50);
        refresh.run(); d.show();
    }
}
