package ru.pomnyu.local;

import android.app.Dialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.function.Consumer;
import static ru.pomnyu.local.Ui.*;

final class Sketch extends View {
    private static final int[] INKS={0xff242138,0xff6746dc,0xff1784e0,0xff158569,0xffe49120,0xffd83963};
    private final ArrayList<Stroke> strokes=new ArrayList<>();
    private int color=INKS[0];
    private boolean drawing;
    private static final class Stroke {
        final Path path=new Path();
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Stroke(int color,float x,float y) {
            paint.setStyle(Paint.Style.STROKE); paint.setColor(color);
            paint.setStrokeWidth(color==Color.WHITE?57:9);
            paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);
            path.moveTo(x,y); path.lineTo(x+.1f,y+.1f);
        }
    }
    Sketch(Ui a) {
        super(a); setBackground(a.rounded(Color.WHITE,18)); setClipToOutline(true);
        setContentDescription("Полотно для рисунка");
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        int action=event.getActionMasked();
        float k=1200f/getWidth(),x=event.getX()*k,y=event.getY()*k;
        if(action==MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true);
            drawing=true; strokes.add(new Stroke(color,x,y));
        } else if(drawing) {
            Path path=strokes.get(strokes.size()-1).path;
            for(int i=0;i<event.getHistorySize();i++) path.lineTo(event.getHistoricalX(i)*k,event.getHistoricalY(i)*k);
            path.lineTo(x,y);
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL) {
                drawing=false; getParent().requestDisallowInterceptTouchEvent(false);
            }
        }
        invalidate(); return true;
    }
    private void drawLines(Canvas c) { for(Stroke s:strokes) c.drawPath(s.path,s.paint); }
    @Override protected void onDraw(Canvas c) {
        c.save(); float k=getWidth()/1200f; c.scale(k,k); drawLines(c); c.restore();
    }
    static void open(Ui a,Consumer<Bitmap> accept) {
        LinearLayout l=a.box(false); Dialog d=a.sheet(l);
        a.sheetTitle(l,d,"Рисунок"); a.gap(l,14);
        Sketch canvas=new Sketch(a);
        FrameLayout border=new FrameLayout(a);
        border.setBackground(a.rounded(a.SOFT,20)); a.pad(border,2,2);
        border.addView(canvas,new FrameLayout.LayoutParams(FILL,FILL));
        int size=Math.min(a.dp(510),a.getResources().getDisplayMetrics().widthPixels-a.dp(40));
        a.add(l,border,FILL,Math.round(size/a.getResources().getDisplayMetrics().density));
        a.gap(l,10);
        LinearLayout colors=a.box(true);
        String[] names={"Графит","Фиолетовый","Синий","Зелёный","Оранжевый","Красный"};
        TextView eraser=a.button("Ластик",a.PURPLE,a.PALE,null);
        Runnable refresh=()->{
            boolean erase=canvas.color==Color.WHITE;
            a.pill(eraser,erase?a.PURPLE:a.PALE,16);
            eraser.setTextColor(erase?a.ON_ACCENT:a.PURPLE);
            eraser.setSelected(erase);
            for(int n=0;n<INKS.length;n++) {
                ImageView v=(ImageView)colors.getChildAt(n);
                v.setSelected(canvas.color==INKS[n]);
                v.setImageResource(v.isSelected()?R.drawable.check:0);
                v.setColorFilter(Color.WHITE);
            }
        };
        for(int i=0;i<INKS.length;i++) {
            int color=INKS[i];
            ImageView swatch=a.icon(R.drawable.check,names[i],0,color,8,()->{canvas.color=color;refresh.run();});
            a.add(colors,swatch,0,38,1);
            LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)swatch.getLayoutParams();
            params.setMargins(a.dp(3),0,a.dp(3),0);
        }
        refresh.run(); a.add(l,colors,FILL,WRAP); a.gap(l,12);
        LinearLayout actions=a.box(true);
        a.add(actions,a.button("Отменить",a.PURPLE,a.PALE,()->{
            canvas.drawing=false;
            if(!canvas.strokes.isEmpty()) canvas.strokes.remove(canvas.strokes.size()-1);
            canvas.invalidate();
        }),0,WRAP,1);
        a.gap(actions,7);
        eraser.setOnClickListener(v->{canvas.color=Color.WHITE;refresh.run();});
        a.add(actions,eraser,0,WRAP,1);
        a.gap(actions,7);
        a.add(actions,a.button("Готово",a.ON_ACCENT,a.PURPLE,()->{
            if(canvas.strokes.isEmpty()) { a.toast("Сначала нарисуйте что-нибудь");return; }
            Bitmap image=Bitmap.createBitmap(1200,1200,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(image); c.drawColor(Color.WHITE); canvas.drawLines(c); accept.accept(image); d.dismiss();
        }),0,WRAP,1);
        a.add(l,actions,FILL,WRAP); d.show();
    }
}
