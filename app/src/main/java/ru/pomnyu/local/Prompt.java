package ru.pomnyu.local;

import android.app.Dialog;
import android.content.DialogInterface;
import android.view.*;
import android.widget.*;
import static ru.pomnyu.local.Ui.*;

/** Share the same layout, colors and actions as the main editor. */
final class Prompt {
    private final Ui a;
    private String title="",message="",yes="",no="";
    private View content;
    private DialogInterface.OnClickListener accept,cancel,select;
    private DialogInterface.OnDismissListener dismissed;
    private String[] options;
    private int current;
    Prompt(Ui ui) { a=ui; }
    Prompt setTitle(String s) { title=s; return this; }
    Prompt setMessage(String s) { message=s; return this; }
    Prompt setView(View v) { content=v; return this; }
    Prompt setPositiveButton(String s,DialogInterface.OnClickListener f) { yes=s; accept=f; return this; }
    Prompt setNegativeButton(String s,DialogInterface.OnClickListener f) { no=s; cancel=f; return this; }
    Prompt setOnDismissListener(DialogInterface.OnDismissListener f) { dismissed=f; return this; }
    Prompt setSingleChoiceItems(String[] values,int chosen,DialogInterface.OnClickListener f) {
        options=values; current=chosen; select=f; return this;
    }
    Dialog show() {
        LinearLayout l=a.box(false); Dialog d=a.sheet(l);
        if(!title.isEmpty()) { a.sheetTitle(l,d,title); a.gap(l,14); }
        if(!message.isEmpty()) {
            TextView detail=a.label(message,16,a.INK,false);
            detail.setLineSpacing(a.dp(3),1); a.add(l,detail,FILL,WRAP); a.gap(l,16);
        }
        if(content!=null) { a.add(l,content,FILL,WRAP); a.gap(l,14); }
        if(options!=null) for(int i=0;i<options.length;i++) {
            int n=i;
            LinearLayout row=a.box(true); a.pad(row,14,9);
            a.pill(row,i==current?a.PALE:a.SURFACE,15); row.setMinimumHeight(a.dp(50));
            a.add(row,a.label(options[i],16,i==current?a.PURPLE:a.INK,i==current),0,WRAP,1);
            a.add(row,a.icon(i==current?R.drawable.check:R.drawable.circle,null,i==current?a.PURPLE:a.SUB,0,2,null),24,24);
            row.setSelected(i==current);
            row.setOnClickListener(v->{select.onClick(d,n); d.dismiss();});
            a.add(l,row,FILL,WRAP); a.gap(l,3);
        }
        LinearLayout actions=a.box(true);
        if(!no.isEmpty()) a.add(actions,a.button(no,a.INK,a.SOFT,()->{
            if(cancel!=null) cancel.onClick(d,DialogInterface.BUTTON_NEGATIVE);
            d.dismiss();
        }),0,WRAP,1);
        if(!yes.isEmpty()) {
            if(!no.isEmpty()) a.gap(actions,10);
            boolean danger=yes.equals("Удалить")||yes.equals("Отключить")||yes.equals("Выйти")||yes.equals("Снять");
            a.add(actions,a.button(yes,yes.equals("Выполнено")?0xffffffff:a.ON_ACCENT,yes.equals("Выполнено")?0xff107452:danger?a.RED:a.PURPLE,()->{
                if(accept!=null) accept.onClick(d,DialogInterface.BUTTON_POSITIVE);
                d.dismiss();
            }),0,WRAP,1);
        }
        if(actions.getChildCount()>0) a.add(l,actions,FILL,WRAP);
        d.setOnDismissListener(dismissed);
        d.show(); return d;
    }
}
