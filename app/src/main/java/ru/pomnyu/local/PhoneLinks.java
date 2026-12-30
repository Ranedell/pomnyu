package ru.pomnyu.local;

import android.content.*;
import android.net.Uri;
import android.text.*;
import android.text.method.LinkMovementMethod;
import android.text.style.*;
import android.view.*;
import android.widget.TextView;
import java.util.regex.*;

final class PhoneLinks {
    private static final String SEP="[ \\u00a0\\u202f\\-‑–]?";
    private static final Pattern NUMBER=Pattern.compile("(?<![\\p{L}\\d+*#])(?:"+
        "(?:\\+?7|8)"+SEP+"(?:\\(\\d{3}\\)|\\d{3})"+SEP+"\\d{3}"+SEP+"\\d{2}"+SEP+"\\d{2}"+
        "|\\+[1-689](?:"+SEP+"\\d){7,14}|9\\d{2}"+SEP+"\\d{3}"+SEP+"\\d{2}"+SEP+"\\d{2})(?![\\p{L}\\d*#])");
    final String number,caption;
    private static String normalize(String value) {
        String n=value.replaceAll("[^0-9+]","");
        if(n.startsWith("+")) return n;
        return n.length()==10?"+7"+n:"+7"+n.substring(1);
    }
    private PhoneLinks(String title,Matcher match) {
        number=normalize(match.group());
        caption=(title.substring(0,match.start()).trim()+" "+title.substring(match.end()).trim()).trim();
    }
    static PhoneLinks first(String title) {
        Matcher m=NUMBER.matcher(title);
        return m.find()?new PhoneLinks(title,m):null;
    }
    static void dial(Ui a,String number) {
        try { a.startActivity(new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",number,null))); }
        catch(ActivityNotFoundException|SecurityException ex) { a.toast("Приложение телефона недоступно"); }
    }
    CharSequence underlined() {
        SpannableString s=new SpannableString(number);
        s.setSpan(new UnderlineSpan(),0,s.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }
    static void bind(Ui a,TextView view) {
        SpannableString s=new SpannableString(view.getText());
        Matcher m=NUMBER.matcher(s);
        if(!m.find()) return;
        do {
            String phone=normalize(m.group());
            s.setSpan(new ClickableSpan(){
                @Override public void onClick(View v) { Ui.feedback(v,false); dial(a,phone); }
            },m.start(),m.end(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } while(m.find());
        view.setText(s); view.setLinkTextColor(a.PURPLE);
        // Only consume touches starting on a number. The rest of the card still opens its editor.
        view.setMovementMethod(new LinkMovementMethod() {
            @Override public boolean onTouchEvent(TextView t,Spannable text,MotionEvent event) {
                if(event.getActionMasked()==MotionEvent.ACTION_DOWN) {
                    int pos=t.getOffsetForPosition(event.getX(),event.getY());
                    if(pos<0||text.getSpans(pos,pos,ClickableSpan.class).length==0) return false;
                }
                return super.onTouchEvent(t,text,event);
            }
        });
        view.setClickable(false); view.setLongClickable(false); view.setFocusable(false);
    }
}
