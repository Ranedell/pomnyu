package ru.pomnyu.local;

import android.app.Dialog;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import static ru.pomnyu.local.Ui.*;

// Keep the edited views attached while the same sheet asks about discarding changes.
final class ExitGuard {
    private final Ui a;
    private final LinearLayout content,exitPanel;
    private final Dialog dialog;
    private Runnable pendingNext;
    private View lastFocus;
    private int scrollY;
    ExitGuard(Ui a,Dialog dialog,LinearLayout container,LinearLayout content,String message,Runnable save) {
        this.a=a;this.dialog=dialog;this.content=content;
        a.add(container,content,FILL,WRAP);
        exitPanel=a.box(false); exitPanel.setVisibility(View.GONE);
        a.add(container,exitPanel,FILL,WRAP);
        LinearLayout warning=a.box(true);
        a.add(warning,a.label("Изменения не сохранены",20,a.INK,true),0,WRAP,1);
        a.gap(warning,8);
        a.add(warning,a.icon(R.drawable.close,"Вернуться к редактированию",a.SUB,a.SOFT,12,this::stay),44,44);
        a.add(exitPanel,warning,FILL,WRAP); a.gap(exitPanel,14);
        a.add(exitPanel,a.label(message,16,a.SUB,false),FILL,WRAP);
        a.gap(exitPanel,22);
        TextView confirm=a.button("Сохранить",a.ON_ACCENT,a.GREEN,()->{
            Runnable next=pendingNext;
            restore();
            save.run();
            // Validation errors leave the editor open with its draft intact.
            if(!dialog.isShowing() && next!=null) next.run();
        });
        TextView discard=a.button("Выйти без сохранения",a.ON_ACCENT,a.RED,()->{
            Runnable next=pendingNext;
            pendingNext=null;
            dialog.dismiss();
            if(next!=null) next.run();
        });
        confirm.setMinHeight(a.dp(50)); discard.setMinHeight(a.dp(50));
        a.add(exitPanel,confirm,FILL,WRAP);
        a.gap(exitPanel,10);
        a.add(exitPanel,discard,FILL,WRAP);
    }
    private void restore() {
        pendingNext=null;
        exitPanel.setVisibility(View.GONE); content.setVisibility(View.VISIBLE);
        if(lastFocus!=null) lastFocus.requestFocus();
        ScrollView scroll=(ScrollView)content.getParent().getParent();
        scroll.post(()->scroll.scrollTo(0,scrollY));
    }
    private void stay() {
        restore(); feedback(content,false);
    }
    void requestClose(boolean dirty,Runnable next) {
        if(exitPanel.getVisibility()==View.VISIBLE) { stay(); return; }
        if(!dirty) { dialog.dismiss(); if(next!=null) next.run(); return; }
        pendingNext=next; lastFocus=content.findFocus();
        ScrollView scroll=(ScrollView)content.getParent().getParent();
        scrollY=scroll.getScrollY();
        a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(content.getWindowToken(),0);
        content.setVisibility(View.GONE); exitPanel.setVisibility(View.VISIBLE);
        scroll.scrollTo(0,0); warning(exitPanel);
        exitPanel.announceForAccessibility("Изменения не сохранены");
    }

}
