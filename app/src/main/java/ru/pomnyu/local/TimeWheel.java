package ru.pomnyu.local;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.view.accessibility.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.NumberPicker;

final class TimeWheel extends View {
    private final Ui ui;
    private final String[] labels;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final GestureDetector gestures;
    private final Typeface medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private int value;
    private float offset;
    private ValueAnimator motion;
    private boolean tapping;

    TimeWheel(Ui a,String name,int count,int initial) {
        super(a);
        ui=a;
        labels=new String[count];
        for(int i=0;i<count;i++) labels[i]=String.format(Ui.RU,"%02d",i);
        value=initial;
        setContentDescription(name);
        setFocusable(true);
        paint.setTextAlign(Paint.Align.CENTER);
        gestures=new GestureDetector(a,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) {
                cancelMotion();
                return true;
            }
            @Override public boolean onScroll(MotionEvent down,MotionEvent e,float dx,float dy) {
                shift(dy/rowHeight());
                return true;
            }
            @Override public boolean onFling(MotionEvent down,MotionEvent e,float vx,float vy) {
                // Coast at most half a turn, then land exactly on a number.
                int limit=count/2;
                int steps=Math.round(offset-vy*.095f/rowHeight());
                snap(Math.max(-limit,Math.min(limit,steps)));
                return true;
            }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                snap(e.getY()<rowHeight()?-1:e.getY()>2*rowHeight()?1:0);
                tapping=true;
                return true;
            }
        });
        gestures.setIsLongpressEnabled(false);
    }
    private float rowHeight() { return getHeight()/3f; }
    int getValue() { return value; }
    void settle() {
        cancelMotion();
        offset=0;
        invalidate();
    }
    private void cancelMotion() {
        // A quick tap selects the adjacent number even if Save is pressed immediately.
        if(motion!=null) {
            if(tapping) motion.end(); else motion.cancel();
            motion=null;
        }
        tapping=false;
    }
    private void shift(float rows) {
        offset+=rows;
        int steps=Math.round(offset);
        if(steps!=0) {
            offset-=steps;
            value=Math.floorMod(value+steps,labels.length);
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED);
        }
        invalidate();
    }
    private void snap(int steps) {
        cancelMotion();
        if(offset==steps) return;
        float start=value+offset;
        motion=ValueAnimator.ofFloat(start,value+steps);
        motion.setDuration(Math.min(650,120+Math.abs(steps)*38));
        motion.setInterpolator(new DecelerateInterpolator());
        motion.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            float previous=start;
            @Override public void onAnimationUpdate(ValueAnimator animator) {
                float next=(float)animator.getAnimatedValue();
                shift(next-previous);
                previous=next;
            }
        });
        motion.start();
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
        gestures.onTouchEvent(e);
        if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_UP) {
            if(motion==null) snap(0);
            getParent().requestDisallowInterceptTouchEvent(false);
        }
        return true;
    }
    @Override protected void onDetachedFromWindow() {
        settle();
        super.onDetachedFromWindow();
    }
    @Override protected void onDraw(Canvas canvas) {
        float step=rowHeight(),center=getHeight()/2f,r=ui.dp(15);
        paint.setColor(ui.PALE);
        canvas.drawRoundRect(0,center-step/2,getWidth(),center+step/2,r,r,paint);
        if(isFocused()) {
            paint.setColor(ui.PURPLE);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(ui.dp(2));
            canvas.drawRoundRect(1,center-step/2,getWidth()-1,center+step/2,r,r,paint);
            paint.setStyle(Paint.Style.FILL);
        }
        for(int i=-2;i<=2;i++) {
            float distance=i-offset,weight=Math.max(0,1-Math.abs(distance));
            paint.setColor(i==0?ui.PURPLE:ui.SUB);
            paint.setTypeface(i==0?medium:Typeface.DEFAULT);
            paint.setTextSize(ui.dp(16)+weight*ui.dp(8));
            float y=center+distance*step-(paint.ascent()+paint.descent())/2;
            canvas.drawText(labels[Math.floorMod(value+i,labels.length)],getWidth()/2f,y,paint);
        }
    }
    @Override public boolean onKeyDown(int key,KeyEvent e) {
        if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN) {
            settle(); shift(key==KeyEvent.KEYCODE_DPAD_DOWN?1:-1); return true;
        }
        return super.onKeyDown(key,e);
    }
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(NumberPicker.class.getName());
        info.setContentDescription(getContentDescription()+", "+labels[value]);
        info.setScrollable(true);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }
    @Override public boolean performAccessibilityAction(int action,Bundle args) {
        if(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD||action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            settle(); shift(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD?1:-1); return true;
        }
        return super.performAccessibilityAction(action,args);
    }
}
