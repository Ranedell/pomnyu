package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="ru-rRU-w393dp-h850dp-xxhdpi")
public class SpeechTest {
    private MainActivity a;
    private View screen;
    @Before public void setup() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true);
        a=Robolectric.buildActivity(MainActivity.class).setup().get();
        shadowOf(a.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS");
        screen=a.getWindow().getDecorView();
    }
    private View find(View v,String text) {
        if(text.contentEquals(String.valueOf(v.getContentDescription()))) return v;
        if(v instanceof TextView && text.contentEquals(((TextView)v).getText())) return v;
        if(v instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++) {
                View found=find(group.getChildAt(i),text);
                if(found!=null) return found;
            }
        }
        return null;
    }
    private EditText input(View v) {
        if(v instanceof EditText) return (EditText)v;
        if(v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++) {
                EditText e=input(g.getChildAt(i));
                if(e!=null) return e;
            }
        }
        return null;
    }
    private void click(View root,String text) {
        View target=find(root,text); assertNotNull(text,target);
        while(!target.isClickable()) target=(View)target.getParent();
        assertTrue(target.performClick());
    }
    private View dialog() { return ShadowDialog.getLatestDialog().getWindow().getDecorView(); }
    private void idle() { shadowOf(android.os.Looper.getMainLooper()).idle(); }
    @Test public void installedModels() throws Exception {
        for(String name:new String[]{"en-ru-uk.tzf","silero_vad.onnx"}) {
            java.io.File file=new java.io.File(TinySpeech.asset(a,name));
            assertTrue(file.length()>1000000);
            assertEquals(file.getAbsolutePath(),TinySpeech.asset(a,name));
        }
        for(String name:new String[]{"Apache-TinyASR.txt","SILERO-LICENSE.txt","ru.zip"})
            try(java.io.InputStream in=a.getAssets().open(name)) { assertTrue(in.read()>=0); }
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) public void chooseAndDictate() throws Exception {
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.class,"SUPPORTED_ABIS",new String[]{"arm64-v8a"});
        assertTrue(Voice.selectable(a));
        assertFalse(Voice.tiny(a));
        click(screen,"Настройки"); idle();
        View prefs=dialog();
        assertEquals(!Voice.test(a),find(prefs,Cloud.LABEL)!=null);
        click(prefs,"Голосовой ввод"); idle();
        assertNotNull(find(dialog(),"Vosk"));
        click(dialog(),"TinyASR"); idle();
        assertTrue(Voice.tiny(a));
        assertNotNull(find(prefs,"TinyASR"));
        click(prefs,"Голосовой ввод"); idle();
        snapshot(dialog(),"asr-selection");
        click(dialog(),"Отмена"); idle();
        click(prefs,"Закрыть"); idle();
        Editor e=new Editor(a,new Item()); e.show(false);
        e.acceptSpeech("","Завтра в 8 вечера позвонить маме.");
        assertEquals("Позвонить маме",input(dialog()).getText().toString());
        assertNotNull(find(dialog(),"20:00"));
        click(dialog(),"Сохранить"); idle();
        assertEquals(LocalDate.now().plusDays(1).atTime(20,0),Item.all(a).get(0).due);
        Item note=new Item(); note.note=true;
        e=new Editor(a,note); e.show(false);
        e.acceptSpeech("","Завтра в 8 вечера позвонить маме.");
        assertNotNull(find(dialog(),"Завтра в 8 вечера позвонить маме."));
        e.dialog.dismiss();idle();
        click(screen,"Настройки"); idle(); click(dialog(),"Голосовой ввод"); idle();
        click(dialog(),"Vosk");idle();assertFalse(Voice.tiny(a));
    }
    private void snapshot(View v,String name) throws Exception {
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue(v.getWidth()>0 && v.getHeight()>0);
        android.graphics.Bitmap image=android.graphics.Bitmap.createBitmap(v.getWidth(),v.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
        v.draw(new android.graphics.Canvas(image));
        try(java.io.OutputStream out=new java.io.FileOutputStream("build/"+name+".png")) {
            image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);
        }
    }
}
