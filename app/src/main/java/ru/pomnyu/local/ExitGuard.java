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
    private Runnable pendingExit;
    private View lastFocus;
    private int scrollY;
    ExitGuard(Ui a,LinearLayout container,LinearLayout content,String message) {
        this.a=a;this.content=content;
        a.add(container,content,FILL,WRAP);
        exitPanel=a.box(false); exitPanel.setVisibility(View.GONE);
        a.add(container,exitPanel,FILL,WRAP);
        LinearLayout warning=a.box(true);
        a.add(warning,a.icon(R.drawable.info,null,a.PURPLE,a.PALE,10,null),44,44);
        a.gap(warning,12);
        a.add(warning,a.label("Изменения не сохранены",20,a.INK,true),0,WRAP,1);
        a.add(exitPanel,warning,FILL,WRAP); a.gap(exitPanel,14);
        a.add(exitPanel,a.label(message,16,a.SUB,false),FILL,WRAP);
        a.gap(exitPanel,22);
        a.add(exitPanel,a.button("Остаться",a.ON_ACCENT,a.PURPLE,this::stay),FILL,50);
        a.gap(exitPanel,6);
        a.add(exitPanel,a.button("Выйти без сохранения",a.RED,0,()->{
            Runnable exit=pendingExit; pendingExit=null;
            if(exit!=null) exit.run();
        }),FILL,48);

    }
    private void stay() {
        pendingExit=null;
        exitPanel.setVisibility(View.GONE); content.setVisibility(View.VISIBLE);
        if(lastFocus!=null) lastFocus.requestFocus();
        ScrollView scroll=(ScrollView)content.getParent().getParent();
        scroll.post(()->scroll.scrollTo(0,scrollY));
        feedback(content,false);
    }
    void requestClose(Dialog dialog,boolean dirty,Runnable next) {
        if(pendingExit!=null) { stay(); return; }
        Runnable leave=()->{dialog.dismiss();if(next!=null) next.run();};
        if(!dirty) { leave.run(); return; }
        pendingExit=leave; lastFocus=content.findFocus();
        ScrollView scroll=(ScrollView)content.getParent().getParent();
        scrollY=scroll.getScrollY();
        a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(content.getWindowToken(),0);
        content.setVisibility(View.GONE); exitPanel.setVisibility(View.VISIBLE);
        scroll.scrollTo(0,0); warning(exitPanel);
        exitPanel.announceForAccessibility("Изменения не сохранены");
    }

}
