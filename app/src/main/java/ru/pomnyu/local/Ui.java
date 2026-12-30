package ru.pomnyu.local;

import android.app.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

abstract class Ui extends Activity {
    boolean dark;
    int BG,SURFACE,INK,SUB,PURPLE,PALE,SOFT,RED,GOLD,GREEN,ON_ACCENT;
    static final String[] THEMES={"Системная","Светлая","Тёмная"};
    static int mode(android.content.Context c) {
        int value=c.getSharedPreferences("appearance",0).getInt("theme",0);
        return value>=0 && value<THEMES.length?value:0;
    }
    static boolean night(android.content.Context c) {
        int choice=mode(c);
        return choice==2 || choice==0 && (c.getResources().getConfiguration().uiMode &
            android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }
    @Override protected void onCreate(android.os.Bundle state) {
        dark=night(this);
        if(this instanceof ConfirmActivity) setTheme(dark?R.style.ConfirmDark:R.style.Confirm);
        else setTheme(dark?R.style.AppDark:R.style.App);
        super.onCreate(state);
        BG=dark?0xff121219:0xfff8f8fc;
        SURFACE=dark?0xff21212d:Color.WHITE;
        INK=dark?0xfff4f2ff:0xff242138;
        SUB=dark?0xffbbb8cc:0xff716e83;
        PURPLE=dark?0xffbdaaff:0xff6746dc;
        ON_ACCENT=dark?0xff26174d:Color.WHITE;
        PALE=dark?0xff392f58:0xffefebff;
        SOFT=dark?0xff30303e:0xffefeff6;
        RED=dark?0xffff95a5:0xffc33e56;
        GOLD=dark?0xffffbd59:0xffe49120;
        GREEN=dark?0xff75dbbd:0xff14785f;
    }
    static void feedback(View v,boolean confirm) {
        int effect=android.os.Build.VERSION.SDK_INT>=30 && confirm?
            HapticFeedbackConstants.CONFIRM:HapticFeedbackConstants.VIRTUAL_KEY;
        v.performHapticFeedback(effect);
    }
    // Use the system haptics setting and device-specific effects, including on older phones.
    static void warning(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        v.postDelayed(()->{
            if(v.isAttachedToWindow()) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        },120);
    }
    static void reject(View v) {
        if(android.os.Build.VERSION.SDK_INT>=30) v.performHapticFeedback(HapticFeedbackConstants.REJECT);
        else warning(v);
    }
    static final int FILL=-1, WRAP=-2;
    static final Locale RU=new Locale("ru");
    int dp(int v) { return v<0?v:Math.round(v*getResources().getDisplayMetrics().density); }
    LinearLayout box(boolean horizontal) {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(horizontal) l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    void pad(View v,int x,int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    void add(LinearLayout parent,View child,int w,int h,float weight) {
        parent.addView(child,new LinearLayout.LayoutParams(dp(w),dp(h),weight));
    }
    void add(LinearLayout parent,View child,int w,int h) { add(parent,child,w,h,0); }
    void gap(LinearLayout parent,int n) { add(parent,new Space(this),n,n); }
    GradientDrawable rounded(int color,int r) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color); bg.setCornerRadius(dp(r));
        return bg;
    }
    void pill(View v,int color,int r) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(dark?0x35bdaaff:0x206746dc),rounded(color,r),rounded(Color.WHITE,r)));
    }
    TextView label(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    TextView button(String s,int fg,int bg,Runnable run) {
        TextView b=label(s,15,fg,true); pad(b,12,10);
        b.setGravity(Gravity.CENTER); b.setMinHeight(dp(44)); pill(b,bg,15);
        b.setOnClickListener(v->run.run());
        return b;
    }
    ImageView icon(int res,String desc,int color,int bg,int inset,Runnable run) {
        ImageView i=new ImageView(this);
        i.setImageResource(res); if(res!=R.drawable.yandex_disk) i.setColorFilter(color); i.setContentDescription(desc);
        i.setScaleType(ImageView.ScaleType.FIT_CENTER); pad(i,inset,inset); pill(i,bg,40);
        if(run!=null) i.setOnClickListener(v->{ if(res==R.drawable.mic||res==R.drawable.pin||res==R.drawable.pinned||res==R.drawable.check) feedback(v,false); run.run(); });
        return i;
    }
    EditText field(String hint,int size) {
        EditText e=new EditText(this);
        e.setHint(hint); e.setTextSize(size); e.setTextColor(INK); e.setHintTextColor(dark?SUB:0xff89869c);
        e.setBackground(null); pad(e,0,6); e.setGravity(Gravity.TOP|Gravity.START);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        return e;
    }
    void watch(EditText e,Runnable run) {
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable s) { run.run(); }
        });
    }
    void keyboard(EditText e) {
        e.requestFocus();
        e.postDelayed(()->{if(e.isAttachedToWindow()) getSystemService(InputMethodManager.class).showSoftInput(e,0);},180);
    }
    void toast(String message) { Toast.makeText(this,message,Toast.LENGTH_SHORT).show(); }
    static String format(LocalDateTime t,String pattern) { return t.format(DateTimeFormatter.ofPattern(pattern,RU)); }
    static String date(LocalDateTime t) {
        LocalDate d=t.toLocalDate(), today=LocalDate.now();
        if(d.equals(today)) return "Сегодня";
        if(d.equals(today.plusDays(1))) return "Завтра";
        return format(t,d.getYear()==today.getYear()?"d MMMM":"d MMM yyyy");
    }
    void sheetTitle(LinearLayout body,Dialog d,String title) {
        LinearLayout row=box(true);
        add(row,icon(R.drawable.back,"Назад",INK,SOFT,11,d::cancel),44,44);
        gap(row,12);
        add(row,label(title,21,INK,true),0,WRAP,1);
        add(body,row,FILL,WRAP);
    }
    Dialog sheet(LinearLayout body) { return sheet(body,null); }
    Dialog sheet(LinearLayout body,Runnable requestClose) {
        Dialog d=new Dialog(this) {
            @Override public void cancel() {
                if(requestClose!=null) requestClose.run();
                else super.cancel();
            }
        };
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(this);
        GradientDrawable bg=rounded(SURFACE,0);
        float r=dp(28);
        bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0}); scroll.setBackground(bg);
        scroll.addView(body); pad(body,20,18);
        d.setContentView(scroll);
        Window w=d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT)); w.setGravity(Gravity.BOTTOM);
        w.setDimAmount(.32f); w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        w.setLayout(Math.min(dp(560),getResources().getDisplayMetrics().widthPixels),WRAP);
        d.setCanceledOnTouchOutside(true);
        return d;
    }
}
