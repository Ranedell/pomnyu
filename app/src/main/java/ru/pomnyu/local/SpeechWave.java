package ru.pomnyu.local;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.View;
import java.util.Arrays;

/** Short level history. Stores amplitudes only, never raw samples. */
final class SpeechWave extends View {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] history=new float[32];
    private final ValueAnimator scroll=ValueAnimator.ofFloat(0,1);
    private float offset;
    SpeechWave(Ui context) {
        super(context);
        setVisibility(GONE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        ink.setColor(context.PURPLE);
        ink.setStrokeCap(Paint.Cap.ROUND);
        scroll.setDuration(100);
        scroll.setInterpolator(null);
        scroll.addUpdateListener(anim->{
            offset=(float)anim.getAnimatedValue();
            invalidate();
        });
    }
    void level(float level) {
        setVisibility(VISIBLE);
        System.arraycopy(history,1,history,0,history.length-1);
        history[history.length-1]=level;
        if(ValueAnimator.areAnimatorsEnabled()) scroll.start();
        else { offset=1; invalidate(); }
    }
    void reset() {
        scroll.cancel();
        Arrays.fill(history,0);
        setVisibility(GONE);
    }
    @Override protected void onDetachedFromWindow() {
        reset();
        super.onDetachedFromWindow();
    }
    @Override protected void onDraw(Canvas canvas) {
        float mid=getHeight()/2f, density=getResources().getDisplayMetrics().density;
        float step=Math.max(6*density,getWidth()/(history.length-1f));
        ink.setStrokeWidth(3.4f*density);
        for(int i=history.length-1;i>=0;i--) {
            float x=getWidth()-(history.length-1-i+offset-.5f)*step;
            if(x<0) break;
            float h=Math.max(0,mid-3*density)*history[i];
            ink.setAlpha((int)((80+175*history[i])*Math.min(1,x/(step*6))));
            canvas.drawLine(x,mid-h,x,mid+h,ink);
        }
    }
}
