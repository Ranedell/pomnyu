package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="ru-rRU-w384dp-h728dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class StoreTest {
    private MainActivity a;
    private View screen;
    private final File folder=new File("RuStore/1.6.0/screenshots");
    private void idle() { shadowOf(android.os.Looper.getMainLooper()).idle(); }
    private View find(View v,String label) {
        if(v instanceof TextView && label.contentEquals(((TextView)v).getText())) return v;
        if(label.equals(v.getContentDescription())) return v;
        if(v instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++) {
                View result=find(group.getChildAt(i),label);
                if(result!=null) return result;
            }
        }
        return null;
    }
    private void click(View root,String label) {
        View target=find(root,label);
        assertNotNull(label,target);
        while(!target.isClickable()) target=(View)target.getParent();
        assertTrue(target.performClick()); idle();
    }
    private View dialog() { return ShadowDialog.getLatestDialog().getWindow().getDecorView(); }
    private void dismiss() { ShadowDialog.getLatestDialog().dismiss(); idle(); }
    private SpeechWave wave(View v) {
        if(v instanceof SpeechWave) return (SpeechWave)v;
        if(v instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++) {
                SpeechWave result=wave(group.getChildAt(i));
                if(result!=null) return result;
            }
        }
        return null;
    }
    private void task(String title,int hour,int minute,String tags,boolean star,boolean done) {
        Item i=new Item(); i.title=title; i.setTags(tags); i.star=star; i.done=done;
        i.due=LocalDate.now().plusDays(done?-1:1).atTime(hour,minute);
        i.anchor=i.due.getDayOfMonth(); i.save(a);
    }
    private void note(String title,String tags,boolean star) {
        Item i=new Item(); String[] parts=title.split("\\n",2); i.heading=parts[0]; i.title=parts.length==2?parts[1]:""; i.setTags(tags); i.note=true; i.star=star; i.save(a);
    }
    private void png(Bitmap b,File file) throws Exception {
        try(FileOutputStream stream=new FileOutputStream(file)) {
            assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,stream));
        }
        assertTrue(file.length()<3*1024*1024);
    }
    private void icon() throws Exception {
        Drawable logo=a.getDrawable(R.drawable.logo);
        Bitmap b=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);
        logo.setBounds(0,0,512,512); logo.draw(new Canvas(b));
        assertEquals(255,Color.alpha(b.getPixel(0,0)));
        png(b,new File("RuStore/1.6.0/icon-512.png"));
    }
    private void card(String name,String title,String caption,int start,int end,int accent,View sheet) throws Exception {
        idle();
        if(a.dark && !name.equals("test-night") && !name.equals("test-repeat")) {
            name="test-dark-"+name.replace("test-","");
            start=0xff34324b; end=0xff18152b; accent=0xffc7b5ff;
        }
        Bitmap b=Bitmap.createBitmap(1080,1920,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b); Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0,0,1080,1920,start,end,Shader.TileMode.CLAMP));
        c.drawRect(0,0,1080,1920,p); p.setShader(null);
        p.setColor(0x33ffffff); c.drawCircle(-455,1160,810,p); c.drawCircle(1310,1640,610,p);
        p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        p.setTextSize(84); p.setLetterSpacing(-0.035f);
        while(Math.max(p.measureText(title),p.measureText(caption))>974) p.setTextSize(p.getTextSize()-1);
        p.setColor(a.dark?0xfff4f2ff:0xff211d37); c.drawText(title,540,120,p);
        p.setColor(accent); c.drawText(caption,540,214,p);
        int w=screen.getWidth(),h=screen.getHeight(); assertTrue(w>0&&h>0);
        float scale=Math.min(842f/w,1532f/h), width=w*scale, height=h*scale;
        float x=(1080-width)/2,y=300;
        p.setColor(0xff262239); p.setShadowLayer(36,0,20,0x4921174d);
        c.drawRoundRect(x-14,y-14,x+width+14,y+height+14,69,69,p);
        p.clearShadowLayer(); p.setColor(Color.WHITE);
        Path glass=new Path(); glass.addRoundRect(x,y,x+width,y+height,56,56,Path.Direction.CW);
        c.save(); c.clipPath(glass); c.translate(x,y); c.scale(scale,scale);
        screen.draw(c);
        if(sheet!=null) {
            c.drawColor(0x450f1026);
            c.translate((w-sheet.getWidth())/2f,h-sheet.getHeight());
            sheet.draw(c);
        }
        c.restore();
        png(b,new File(name.startsWith("test-")?new File("build"):folder,name+".png"));
    }
    @Test public void storeLoginAndMigration() {
        a=Robolectric.buildActivity(MainActivity.class).setup().get();
        Item item=new Item(); item.title="Пример"; item.save(a);
        DriveSync.prefs(a).edit().putString("provider","google").putString("account","old").apply();
        Cloud.resume(a);
        assertFalse(Cloud.syncing(a)); assertFalse(DriveSync.prefs(a).contains("account"));
        assertEquals(1,Item.all(a).size());
        new Cloud(a).show(); click(dialog(),"Подключить Яндекс Диск");
        Intent launch=shadowOf(a).getNextStartedActivity();
        assertNotNull(launch);
        assertEquals("com.yandex.authsdk.internal.AuthSdkActivity",launch.getComponent().getClassName());
        a.onActivityResult(DriveAuth.YANDEX,Activity.RESULT_CANCELED,null);
        assertFalse(Cloud.syncing(a));
        DriveSync.prefs(a).edit().putString("provider","yandex").putString("account","test-login")
            .putString("client",a.getString(R.string.ya_client)).apply();
        Cloud.resume(a); idle(); assertTrue(Cloud.syncing(a));
        click(a.getWindow().getDecorView(),Cloud.LABEL+" · Яндекс Диск · test-login");
        assertNotNull(find(dialog(),"test-login"));
        View cloud=dialog(); click(cloud,"Изображения заметок");
        assertNotNull(find(dialog(),"Синхронизировать изображения?")); click(dialog(),"Отмена"); idle();
        assertFalse(PictureSync.enabled(a));
        click(cloud,"Отключить диск"); click(dialog(),"Отключить"); idle();
        assertFalse(Cloud.syncing(a));
        assertEquals(1,Item.all(a).size());
    }
    @Test public void darkTheme() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("appearance",0).edit().putInt("theme",2).apply();
        ShadowAlarmManager.setCanScheduleExactAlarms(true);
        a=Robolectric.buildActivity(MainActivity.class).setup().get();
        shadowOf(a.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS");
        assertTrue(a.dark);
        screen=a.getWindow().getDecorView(); idle();
        task("Забрать билеты",18,30,"личное",true,false);
        task("Обсудить макет с Лизой",10,0,"работа",false,false);
        a.refreshAfterRestore(); idle();
        click(screen,"Настройки"); assertNotNull(find(dialog(),"Тёмная"));
        card("test-night","Тёмная тема","в настройках",0xff34324b,0xff18152b,0xffc7b5ff,dialog());
        dismiss();
        Editor e=new Editor(a,new Item()); e.show(false);
        e.acceptSpeech("","каждый день в семь вечера позвонить маме");
        assertTrue(find(dialog(),"Каждый день").isSelected());
        card("test-repeat","Повтор задачи","каждый день",0xff34324b,0xff18152b,0xffc7b5ff,dialog());
        click(dialog(),"Каждый день"); click(dialog(),"По дням недели");
        click(dialog(),"Пн"); click(dialog(),"Ср"); click(dialog(),"Пт");
        card("test-days","Повторяйте дела","в выбранные дни",0,0,0,dialog());
        dismiss(); e.dialog.dismiss(); idle();
        new SchedulePicker(a,LocalDate.now().plusDays(1).atTime(18,30),false,true,x->{}).show();
        card("test-move","Переносите дела","на удобное время",0,0,0,dialog());
        dismiss(); click(screen,"Заметки");
        Item n=new Item(); n.note=true; n.heading="В дорогу"; n.title="Выезжаем в субботу утром.";
        n.list.add(new Item.Line("Билеты",true)); n.list.add(new Item.Line("Термос и кружки",false));
        n.list.add(new Item.Line("Зарядка",false));
        Editor note=new Editor(a,n); note.show(false);
        click(dialog(),"Рисунок");
        View board=find(dialog(),"Полотно для рисунка");
        float w=board.getWidth();
        String[] shades={"Синий","Фиолетовый","Оранжевый","Зелёный"};
        float[][] paths={{.08f,.64f,.36f,.25f,.54f,.53f,.68f,.36f,.92f,.64f},{.16f,.66f,.84f,.66f},
            {.66f,.18f,.72f,.20f,.75f,.25f,.73f,.30f,.68f,.32f,.63f,.30f,.61f,.25f,.62f,.21f,.66f,.18f},
            {.33f,.74f,.60f,.74f,.40f,.81f,.70f,.81f}};
        for(int j=0;j<paths.length;j++) {
            click(dialog(),shades[j]); float[] path=paths[j];
            for(int k=0;k<path.length;k+=2)
                board.onTouchEvent(MotionEvent.obtain(0,k,k==0?0:k==path.length-2?1:2,w*path[k],w*path[k+1],0));
        }
        card("test-sketch","Рисуйте от руки","прямо в заметке",0,0,0,dialog());
        click(dialog(),"Готово"); Backup.io.submit(()->{}).get();idle(); Backup.io.submit(()->{}).get();idle();
        assertEquals(1,note.tools.photos.size());
        card("test-list","Списки и фото","в одной заметке",0,0,0,note.dialog.getWindow().getDecorView());
    }
    @Test public void darkListing() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("appearance",0).edit().putInt("theme",2).apply();
        renderListing(true);
    }
    @Test public void listing() throws Exception { renderListing(false); }
    private void renderListing(boolean dark) throws Exception {
        folder.mkdirs();
        ShadowAlarmManager.setCanScheduleExactAlarms(true);
        a=Robolectric.buildActivity(MainActivity.class).setup().get();
        shadowOf(a.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS");
        screen=a.getWindow().getDecorView(); idle();
        assertNotNull(find(screen,"Голосовой ввод"));
        assertEquals(dark,a.dark);
        if(!dark) icon();
        task("Забрать билеты",18,30,"личное",true,false);
        task("Обсудить макет с Лизой",10,0,"работа",false,false);
        task("Заказать корм для кота",12,15,"дом",false,false);
        task("Отправить смету",15,0,"работа",false,false);
        task("Согласовать план встречи",17,0,"работа",false,false);
        task("Записаться в бассейн",8,30,"личное",false,true);
        task("Полить цветы",9,0,"дом",false,true);
        task("Сдать книги в библиотеку",16,30,"личное",false,true);
        task("Отправить открытку бабушке",11,0,"личное",false,true);
        note("Для новой полки\nШирина 85 см, глубина 24 см. Найти крепления в цвет стены.","дом",false);
        note("Идея на выходные\nДоехать на электричке до озера и пройти тропой вдоль берега.","поездки",false);
        note("В дорогу\nТермос, две кружки, плед и зарядка для фотоаппарата.","поездки",true);
        click(screen,"Задачи");
        card("01-tasks","Все дела","под рукой",0xfff0ecff,0xffb7a3ff,0xff6139d9,null);
        Editor editor=new Editor(a,new Item()); editor.show(false);
        editor.acceptSpeech("","каждый день в семь вечера позвонить маме");
        card("test-recognized","Диктуйте задачи","без интернета",0xffe6f9fa,0xff8ad9ce,0xff096e65,dialog());
        dismiss();
        Editor voice=new Editor(a,new Item()); voice.show(false);
        voice.listening("Слушаю…","завтра в семь вечера позвонить");
        SpeechWave levels=wave(dialog()); assertNotNull(levels);
        for(int level:new int[]{0,0,1,3,7,9,6,3,5,7,4,0,1,0,3,8,7,5,2,4,7,8,6,3,1,0,0,3,7,8,5,2})
            levels.level(level/10f);
        idle();
        assertTrue(levels.getWidth()>a.dp(100));
        card("02-voice","Диктуйте задачи","без интернета",0xffe6f9fa,0xff8ad9ce,0xff096e65,dialog());
        dismiss();
        click(screen,"#работа");
        card("03-tags","Разделяйте дела","по тегам",0xfffff2e8,0xffffbf97,0xffb4491c,null);
        click(screen,"Заметки");
        click(screen,"Плитками");
        card("04-notes","Заметки","плитками и списком",0xffefecff,0xffbfaefc,0xff6139d9,null);
        click(screen,"Задачи"); click(screen,"Настройки");
        Dialog prefs=ShadowDialog.getLatestDialog();
        assertNull(find(dialog(),"Проверка доставки"));
        assertNull(find(dialog(),"Голосовой ввод"));
        assertNotNull(find(dialog(),"Точное время"));
        assertNotNull(find(dialog(),"Уведомления"));
        for(String label:new String[]{"Уведомления","Точное время"}) {
            View tile=(View)find(dialog(),label).getParent();
            assertTrue(tile.getHeight()>=a.dp(80));
            assertTrue(tile.isClickable());
        }
        card("test-settings","Настройки","напоминаний",0xffe0faf6,0xff8bd5cf,0xff096e65,dialog());
        click(dialog(),"Мелодия напоминания");
        card("05-sound","Выбирайте звук","напоминаний",0xffe0faf6,0xff8bd5cf,0xff096e65,dialog());
        Dialog tone=ShadowDialog.getLatestDialog();
        click(dialog(),"Назад");
        assertFalse(tone.isShowing()); assertTrue(prefs.isShowing());
        click(prefs.getWindow().getDecorView(),"Мелодия напоминания");
        click(dialog(),"Выбрать мелодию");
        a.onActivityResult(ReminderSound.PICK,Activity.RESULT_CANCELED,null); idle();
        Dialog afterPicker=ShadowDialog.getLatestDialog();
        assertNotNull(find(dialog(),"Выбрать мелодию"));
        afterPicker.onBackPressed(); idle();
        assertFalse(afterPicker.isShowing());
        assertTrue(prefs.isShowing());
        click(prefs.getWindow().getDecorView(),Cloud.LABEL);
        Dialog disk=ShadowDialog.getLatestDialog();
        assertNotNull(find(dialog(),"Подключить Яндекс Диск"));
        assertNull(find(dialog(),"Подключить Google Диск"));
        assertNull(find(dialog(),"Резервные копии и VK ID"));
        card("test-disk","Синхронизация","с Яндекс Диском",0xffe6f4ff,0xff88b7ff,0xff095bbd,dialog());
        click(dialog(),"Резервные копии");
        assertNotNull(find(dialog(),"Только на телефоне"));
        card("test-backup","Резервные","копии",0xffe0faf6,0xff8bd5cf,0xff096e65,dialog());
        click(dialog(),"Назад"); disk.dismiss(); prefs.dismiss(); idle();
        click(screen,"Готово");
        card("06-done","Проверяйте, что","уже сделано",0xfffff3e8,0xffffbc9a,0xffad461e,null);
        click(screen,"Настройки"); click(dialog(),"О приложении и данных");
        click(dialog(),"Политика конфиденциальности"); idle();
        assertTrue(new String(a.getAssets().open("privacy.txt").readAllBytes(),"UTF-8").contains("ranedell@yandex.ru"));
    }
}
