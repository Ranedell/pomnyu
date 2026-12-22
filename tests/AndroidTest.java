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
public class AndroidTest {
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
    @Test public void repeatHighlightAndRestore() {
        Item i=new Item(); Editor e=new Editor(a,i); e.show(false);
        View d=dialog(); input(d).setText("Полить цветы");
        assertFalse(find(d,"Без повтора").isSelected());
        click(d,"Без повтора");
        click(dialog(),"Каждый день"); idle();
        TextView repeat=(TextView)find(d,"Каждый день");
        assertTrue(repeat.isSelected());
        assertEquals(a.ON_ACCENT,repeat.getCurrentTextColor());
        assertNotNull(repeat.getCompoundDrawablesRelative()[0]);
        Editor.Draft draft=new Editor.Draft(e);
        e.dialog.dismiss();
        Editor reopened=new Editor(a,draft.item); reopened.show(false); reopened.restore(draft);
        d=dialog(); assertEquals("Полить цветы",input(d).getText().toString());
        assertTrue(find(d,"Каждый день").isSelected());
        click(d,"Убрать дату и повтор");
        assertFalse(find(d,"Без повтора").isSelected());
        assertNull(((TextView)find(d,"Без повтора")).getCompoundDrawablesRelative()[0]);
    }
    @Test @Config(qualifiers="ru-rRU-night") public void systemAndExplicitTheme() {
        assertTrue(a.dark);
        click(screen,"Настройки");
        assertNotNull(find(dialog(),"Системная"));
        click(dialog(),"Тема");
        for(String choice:Ui.THEMES) assertNotNull(find(dialog(),choice));
        click(dialog(),"Светлая"); idle();
        assertEquals(1,Ui.mode(a)); assertFalse(Ui.night(a));
        MainActivity light=Robolectric.buildActivity(MainActivity.class).setup().get();
        assertFalse(light.dark); assertNotEquals(a.SURFACE,light.SURFACE);
    }
    @Test public void draftSurvivesRecreation() {
        org.robolectric.android.controller.ActivityController<MainActivity> controller=
            Robolectric.buildActivity(MainActivity.class).setup();
        click(controller.get().getWindow().getDecorView(),"Новая задача");
        input(dialog()).setText("Полить цветы");
        click(dialog(),"Без повтора");
        click(dialog(),"Каждую неделю"); idle();
        controller.recreate(); idle();
        assertEquals("Полить цветы",input(dialog()).getText().toString());
        assertTrue(find(dialog(),"Каждую неделю").isSelected());
        controller.pause().stop().destroy();
    }
    @Test public void task() {
        assertNotNull(find(screen,"Голосовой ввод"));
        click(screen,"Новая задача");
        View d=dialog(); input(d).setText("Напомни завтра в семь вечера позвонить маме");
        assertNotNull(find(d,"19:00"));
        click(d,"Сохранить");
        Item item=Item.all(a).get(0);
        assertEquals("Позвонить маме",item.title);
        assertEquals(19,item.due.getHour());
        assertNotNull(find(screen,item.title));
        click(screen,"Выполнить");
        assertFalse(Item.get(a,item.id).done);
        click(dialog(),"Отмена"); idle();
        assertFalse(Item.get(a,item.id).done);
        click(screen,"Выполнить");
        click(dialog(),"Выполнено"); idle();
        assertTrue(Item.get(a,item.id).done);
        click(screen,"Готово");
        assertNotNull(find(screen,item.title));
        click(screen,"Вернуть");
        assertFalse(Item.get(a,item.id).done);
    }
    private void idle() { shadowOf(android.os.Looper.getMainLooper()).idle(); }
    @Test public void speechAndTags() {
        Editor e=new Editor(a,new Item()); e.show(false);
        e.acceptSpeech("","в восемь вечера выпить таблетку");
        View d=dialog();
        assertEquals("Выпить таблетку",input(d).getText().toString());
        assertNotNull(find(d,"20:00"));
        input(d).append(" дома");
        click(d,"+  Теги"); input(dialog()).setText("#Дом, дом Здоровье");
        click(dialog(),"Применить"); idle(); click(d,"Сохранить");
        Item i=Item.all(a).get(0);
        assertEquals("Выпить таблетку дома",i.title);
        assertEquals(20,i.due.getHour());
        assertEquals("#дом  #здоровье",i.tagLine());
        Item other=new Item(); other.title="Конференция"; other.save(a);
        click(screen,"Задачи");
        click(screen,"#дом");
        assertNull(find(screen,other.title));
        assertNotNull(find(screen,i.title));
        click(screen,"Все");
        assertNotNull(find(screen,other.title));
    }
    @Test public void speechForNoteAndRepeat() {
        Item note=new Item(); note.note=true;
        Editor e=new Editor(a,note); e.show(false);
        e.acceptSpeech("","в восемь вечера выпить таблетку");
        assertEquals("В восемь вечера выпить таблетку",input(dialog()).getText().toString());
        e.dialog.dismiss();
        e=new Editor(a,new Item()); e.show(false);
        e.acceptSpeech("","каждый день в восемь вечера выпить таблетку");
        assertNotNull(find(dialog(),"Каждый день"));
        assertEquals("Выпить таблетку",input(dialog()).getText().toString());
        click(dialog(),"Сохранить");
        Item item=Item.all(a).get(0);
        click(screen,"Выполнить"); click(dialog(),"Отмена"); idle();
        assertEquals(item.due,Item.get(a,item.id).due);
        click(screen,"Выполнить"); click(dialog(),"Выполнено"); idle();
        assertEquals(item.due.plusDays(1),Item.get(a,item.id).due);
    }
    @Test public void embeddedRussianModel() throws Exception {
        java.io.File root=Voice.unpack(a);
        for(String file:new String[]{"am/final.mdl","graph/Gr.fst","graph/HCLr.fst","conf/mfcc.conf","ivector/final.ie"})
            assertTrue(file,new java.io.File(root,file).length()>0);
    }
    @Test public void migrateAndRestore() throws Exception {
        Item.prefs(a).edit().putString("i1","{\"title\":\"Старая задача\",\"star\":true}").putInt("next",2).commit();
        Item legacy=Item.get(a,1);
        assertTrue(legacy.star);
        assertEquals(legacy.uid,Item.get(a,1).uid);
        Item note=new Item(); note.note=true; note.title="Заметка"; note.setTags("дом");
        note.save(a);
        Item repeating=new Item(); repeating.title="Повтор"; repeating.due=LocalDateTime.now().plusDays(1);
        repeating.anchor=repeating.due.getDayOfMonth(); repeating.repeat=1; repeating.save(a);
        byte[] file=Backup.encode(Item.prefs(a).getAll());
        java.util.List<Item> rows=Backup.decode(new java.io.ByteArrayInputStream(file));
        assertEquals(3,rows.size()); note.delete(a); repeating.delete(a);
        legacy.title="Обновлено"; legacy.save(a);
        assertEquals(2,Backup.merge(a,rows)); assertEquals(0,Backup.merge(a,rows));
        assertEquals("Обновлено",Item.get(a,1).title);
        assertEquals(3,Item.all(a).size());
        for(Item i:Item.all(a)) {
            if(i.note) assertEquals("#дом",i.tagLine());
            if(i.repeat==1) assertEquals(repeating.due,i.due);
        }
        try { Backup.decode(new java.io.ByteArrayInputStream(new byte[]{1,2})); fail(); }
        catch(org.json.JSONException expected) { assertEquals(3,Item.all(a).size()); }
    }
    @Test public void backupAndShare() throws Exception {
        Item item=new Item(); item.title="Тест копии"; item.save(a);
        android.net.Uri uri=android.net.Uri.parse("content://test/files/Pomnyu.json");
        java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
        shadowOf(a.getContentResolver()).registerOutputStream(uri,data);
        assertTrue(Backup.write(a,uri,true));
        assertEquals("Тест копии",Backup.decode(new java.io.ByteArrayInputStream(data.toByteArray())).get(0).title);
        assertFalse(Backup.dirty(a));
        item.title="Исправлено"; item.save(a); assertTrue(Backup.dirty(a));
        assertNotNull(a.getSystemService(android.app.job.JobScheduler.class).getPendingJob(Backup.JOB));
        Backup.disconnect(a); assertEquals("",Backup.target(a));
    }
    @Test public void note() {
        click(screen,"Заметки"); click(screen,"Новая заметка");
        String text="завтра в 10 на встречу";
        View d=dialog(); input(d).setText(text); click(d,"Сохранить");
        assertEquals(text,Item.all(a).get(0).title);
        assertNull(Item.all(a).get(0).due);
        click(screen,text); click(dialog(),"Удалить"); click(dialog(),"Удалить");
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue(Item.all(a).isEmpty());
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) public void layout() throws Exception {
        snapshot(screen,"home");
        Editor editor=new Editor(a,new Item()); editor.show(false);
        View d=dialog(); editor.acceptSpeech("","в восемь вечера выпить таблетку");
        click(d,"+  Теги"); input(dialog()).setText("здоровье"); click(dialog(),"Применить"); idle();
        snapshot(d,"editor");
        click(d,"Сохранить");
        snapshot(screen,"tasks");
        click(screen,"Выполнить"); snapshot(dialog(),"confirm");
        click(dialog(),"Отмена"); idle();
        click(screen,"Настройки"); click(dialog(),Cloud.LABEL); snapshot(dialog(),"cloud");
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
    private Item ring(boolean repeat) {
        Item i=new Item(); i.title="Забрать заказ"; i.due=LocalDateTime.now().minusMinutes(1).withSecond(0).withNano(0);
        if(repeat) { i.repeat=1; i.anchor=i.due.getDayOfMonth(); }
        i.save(a);
        new Alarms().onReceive(a,new Intent("ring").putExtra("id",i.id));
        return Item.get(a,i.id);
    }
    private Notification posted(Item i) {
        return shadowOf(a.getSystemService(NotificationManager.class)).getNotification(i.id);
    }
    private View expanded(Item i) {
        Notification n=posted(i); assertNotNull(n);
        RemoteViews big=n.bigContentView;
        if(big==null) big=Notification.Builder.recoverBuilder(a,n).createBigContentView();
        return big.apply(a,new FrameLayout(a));
    }
    private void press(Item i,String label) {
        View v=expanded(i); View control=find(v,label); assertNotNull(label,control);
        assertEquals(View.VISIBLE,control.getVisibility());
        control.performClick(); idle();
    }
    @Test public void notification() {
        Item i=ring(false);
        assertNotNull(posted(i).publicVersion);
        press(i,"Выполнить");
        assertFalse(Item.get(a,i.id).done);
        assertEquals(View.VISIBLE,expanded(i).findViewById(R.id.confirm_row).getVisibility());
        press(i,"Отмена");
        assertFalse(Item.get(a,i.id).done);
        press(i,"Выполнить"); press(i,"✓ Да, выполнено");
        assertTrue(Item.get(a,i.id).done); assertNull(posted(i));
    }
    @Test public void snoozeChoices() {
        for(int minutes:new int[]{10,60}) {
            Item i=ring(false); long start=System.currentTimeMillis();
            press(i,"+"+minutes);
            assertEquals(start+minutes*60000L,Item.get(a,i.id).alarmTime(),1000);
            assertNull(posted(i));
        }
        Item i=ring(false); press(i,"Завтра");
        assertEquals(LocalDate.now().plusDays(1).atTime(i.due.toLocalTime()),Item.local(Item.get(a,i.id).alarmTime()));
    }
    @Test public void repeatConfirm() {
        Item i=ring(true); press(i,"Выполнить"); press(i,"✓ Да, выполнено");
        assertEquals(i.due,Item.get(a,i.id).due); assertFalse(Item.get(a,i.id).done);
    }
    @Test public void idleDelivery() throws Exception {
        AlarmManager m=a.getSystemService(AlarmManager.class);
        ShadowPowerManager power=shadowOf(a.getSystemService(android.os.PowerManager.class));
        shadowOf(a.getSystemService(KeyguardManager.class)).setKeyguardLocked(true);
        power.setIsInteractive(false); power.setIsDeviceIdleMode(true);
        Item i=new Item(); i.title="Контроль"; i.due=Item.local(System.currentTimeMillis()+1500); i.save(a);
        assertEquals(i.alarmTime(),m.getNextAlarmClock().getTriggerTime());
        ShadowAlarmManager.ScheduledAlarm first=shadowOf(m).peekNextScheduledAlarm();
        assertNotNull(first.getAlarmClockInfo());
        // The JVM wall clock used by RTC alarms is independent of the test Looper clock.
        Thread.sleep(Math.max(0,i.alarmTime()-System.currentTimeMillis()+5));
        shadowOf(m).fireAlarm(first); idle();
        assertNotNull(posted(i));
        assertTrue(Delivery.prefs(a).getBoolean("alarmlocked",false));
        assertTrue(Delivery.prefs(a).getBoolean("alarmoff",false));
        assertTrue(Item.get(a,i.id).fired);
    }
    @Test public void diagnostic() throws Exception {
        long t=System.currentTimeMillis()+60000;
        Delivery.scheduleTest(a,t);
        AlarmManager m=a.getSystemService(AlarmManager.class);
        assertEquals(t,m.getNextAlarmClock().getTriggerTime());
        ShadowAlarmManager.ScheduledAlarm first=shadowOf(m).peekNextScheduledAlarm();
        shadowOf(a.getSystemService(KeyguardManager.class)).setKeyguardLocked(true);
        first.operation.send(); idle();
        assertTrue(Delivery.report(a,true).contains("заблокирован"));
        assertNotNull(shadowOf(a.getSystemService(NotificationManager.class)).getNotification(-20));
    }
    @Test public void alarmPermissionRecovery() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false);
        Item i=new Item(); i.title="Тест"; i.due=LocalDateTime.now().plusMinutes(4); i.save(a);
        AlarmManager m=a.getSystemService(AlarmManager.class);
        assertNull(m.getNextAlarmClock());
        assertTrue(shadowOf(m).peekNextScheduledAlarm().isAllowWhileIdle());
        ShadowAlarmManager.setCanScheduleExactAlarms(true);
        new Alarms().onReceive(a,new Intent(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED));
        assertEquals(i.alarmTime(),m.getNextAlarmClock().getTriggerTime());
    }
    @Test public void storageStatus() {
        assertTrue(BackupLocation.summary(a).contains("выключена"));
        assertEquals("На устройстве",BackupLocation.provider(a,"com.android.externalstorage.documents"));
        if(Cloud.MULTI) assertEquals("Google Диск",BackupLocation.provider(a,"com.google.android.apps.docs.storage"));
        assertEquals("Яндекс Диск",BackupLocation.provider(a,"ru.yandex.disk.documents"));
        Backup.config(a).edit().putString("file","content://ru.yandex.disk.documents/document/demo").apply(); idle();
        click(screen,Cloud.LABEL+" · "+BackupLocation.summary(a));
        if(find(dialog(),"Резервные копии и VK ID")!=null) click(dialog(),"Резервные копии и VK ID");
        else if(!Cloud.MULTI) click(dialog(),"Резервные копии");
        click(dialog(),"Подписать аккаунт");
        input(dialog()).setText("Рабочий");
        click(dialog(),"Сохранить"); idle();
        assertEquals("Яндекс Диск · Рабочий · Автокопия",BackupLocation.summary(a));
        Backup.disconnect(a); idle();
        assertFalse(Backup.config(a).contains("accountLabel"));
        assertTrue(BackupLocation.summary(a).contains("выключена"));
    }
    @Test public void microphoneLevel() {
        assertEquals(0,Voice.amplitude(new short[]{0,0,32767},2),0);
        assertEquals(1,Voice.amplitude(new short[]{-32768,32767},2),0);
        assertTrue(Voice.amplitude(new short[]{1000},1)>Voice.amplitude(new short[]{100},1));
        SpeechWave wave=new SpeechWave(a);
        assertEquals(View.GONE,wave.getVisibility());
        wave.level(.5f); assertEquals(View.VISIBLE,wave.getVisibility());
        wave.reset(); assertEquals(View.GONE,wave.getVisibility());
    }
    @Test public void sound() {
        android.net.Uri uri=android.net.Uri.parse("content://media/internal/audio/media/9");
        assertTrue(ReminderSound.select(a,uri));
        Item i=ring(false);
        assertEquals(ReminderSound.id(a),posted(i).getChannelId());
        NotificationManager nm=a.getSystemService(NotificationManager.class);
        assertEquals(uri,nm.getNotificationChannel(ReminderSound.id(a)).getSound());
        Alarms.clear(a,i.id);
        assertTrue(ReminderSound.select(a,null)); assertEquals("Без звука",ReminderSound.title(a));
        assertTrue(ReminderSound.select(a,android.provider.Settings.System.DEFAULT_NOTIFICATION_URI));
        assertEquals("Системная",ReminderSound.title(a));
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) public void selectedDays() throws Exception {
        click(screen,"Новая задача"); View sheet=dialog();
        input(sheet).setText("Плавание");
        click(sheet,"Без повтора"); click(dialog(),"По дням недели");
        assertFalse(find(dialog(),"Применить").isEnabled());
        click(dialog(),"Пн"); click(dialog(),"Ср"); click(dialog(),"Пт");
        snapshot(dialog(),"days"); click(dialog(),"Применить"); idle();
        assertTrue(find(sheet,"Пн, Ср, Пт").isSelected());
        click(sheet,"Сохранить");
        Item i=Item.all(a).get(0);
        assertEquals(21,i.days); assertEquals(When.CUSTOM,i.repeat);
        assertNotEquals(0,i.days&When.bit(i.due));
        Item copy=Backup.decode(new java.io.ByteArrayInputStream(Backup.encode(Item.prefs(a).getAll()))).get(0);
        assertEquals(21,copy.days);
        assertEquals(21,SyncState.read(SyncState.local(a).bytes()).items.get(i.uid).days);
        LocalDateTime before=i.due;
        i.toggle(a);
        assertTrue(i.due.isAfter(before)); assertNotEquals(0,i.days&When.bit(i.due));
    }
    @Test public void speechWeekdays() {
        Editor e=new Editor(a,new Item()); e.show(false);
        e.acceptSpeech("","по понедельникам средам и пятницам в восемь вечера бассейн");
        assertNotNull(find(dialog(),"Пн, Ср, Пт")); assertNotNull(find(dialog(),"20:00"));
        assertEquals("Бассейн",input(dialog()).getText().toString());
        click(dialog(),"Сохранить");
        Item i=Item.all(a).get(0);
        assertEquals(21,i.days); assertNotEquals(0,i.days&When.bit(i.due));
    }
    @Test public void speechWithoutPreposition() {
        Editor e=new Editor(a,new Item()); e.show(false);
        e.acceptSpeech("","восемь вечера картошка");
        assertNotNull(find(dialog(),"Сегодня")); assertNotNull(find(dialog(),"20:00"));
        assertEquals("Картошка",input(dialog()).getText().toString());
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) public void pickNewAlarm() throws Exception {
        Item i=ring(false); long postedAt=i.due.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        Notification notification=posted(i);
        assertNotNull(notification.contentView); assertNotNull(notification.headsUpContentView);
        View compact=notification.contentView.apply(a,new FrameLayout(a));
        int width=a.dp(260);
        compact.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(a.dp(48),View.MeasureSpec.AT_MOST));
        compact.layout(0,0,width,compact.getMeasuredHeight());
        assertTrue(compact.getHeight()<=a.dp(48));
        for(int id:new int[]{R.id.finish_task,R.id.plus_ten,R.id.plus_hour,R.id.tomorrow,R.id.move_task}) {
            View button=compact.findViewById(id);
            assertTrue(button.getWidth()>a.dp(36)); assertTrue(button.getHeight()>=a.dp(26));
        }
        snapshot(compact,"compact");
        compact.findViewById(R.id.move_task).performClick(); idle();
        Intent open=shadowOf(a).getNextStartedActivity();
        assertEquals("move",open.getAction()); assertEquals(postedAt,open.getLongExtra("at",0));
        ConfirmActivity picker=Robolectric.buildActivity(ConfirmActivity.class,open).setup().get();
        snapshot(dialog(),"reschedule"); click(dialog(),"Завтра");
        ((EditText)find(dialog(),"Часы")).setText("14"); ((EditText)find(dialog(),"Минуты")).setText("07");
        click(dialog(),"Перенести"); idle();
        assertTrue(picker.isFinishing());
        assertNull(posted(i)); Item updated=Item.get(a,i.id);
        assertEquals(LocalDate.now().plusDays(1).atTime(14,7),updated.due);
        assertEquals(Item.millis(updated.due),updated.alarmTime());
        assertFalse(Alarms.move(a,i,postedAt,System.currentTimeMillis()+900000));
    }
    @Test public void moveRecurring() {
        Item i=ring(true); long at=Delivery.prefs(a).getLong("posted"+i.id,0);
        LocalDateTime next=i.due,target=next.plusHours(5);
        assertTrue(Alarms.move(a,i,at,Item.millis(target)));
        assertEquals(Item.millis(target),i.alarmTime());
        assertEquals(next.plusDays(1),Item.get(a,i.id).due);
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) public void noteChecklistAndArt() throws Exception {
        Item note=new Item(); note.note=true;
        Editor e=new Editor(a,note); e.show(false);
        View sheet=dialog(); input(sheet).setText("В дорогу");
        click(sheet,"Список"); idle();
        e.tools.lines.removeAllViews();
        e.tools.addLine("Билеты",false,false); e.tools.addLine("Термос",false,false); e.tools.addLine("Зарядка",false,false);
        click(sheet,"Отметить пункт");
        click(sheet,"Рисунок"); idle();
        View board=find(dialog(),"Полотно для рисунка"); assertNotNull(board);
        assertTrue(board.getWidth()>0);
        float w=board.getWidth();
        for(int j=0;j<3;j++) {
            click(dialog(),new String[]{"Фиолетовый","Синий","Оранжевый"}[j]);
            for(int k=0;k<70;k++) {
                float x=(.12f+.76f*k/70)*w, y=(float)(.36+.14*j+.08*Math.sin(k*.115))*w;
                board.onTouchEvent(MotionEvent.obtain(0,k,k==0?0:k==69?1:2,x,y,0));
            }
        }
        snapshot(dialog(),"draw");
        click(dialog(),"Готово"); Backup.io.submit(()->{}).get();idle();
        assertEquals(1,e.tools.photos.size());
        String name=e.tools.photos.get(0); Backup.io.submit(()->{}).get(); idle();
        snapshot(sheet,"rich-note"); click(sheet,"Сохранить"); idle();
        assertTrue("saved id="+note.id+" draft="+Pictures.source(a,name).length()+" "+ShadowToast.getTextOfLatestToast(),Pictures.location(a,name,false).exists());
        Item saved=Item.get(a,note.id);
        assertTrue(saved.matches("термос")); assertTrue(saved.list.get(0).checked);
        assertEquals(3,saved.list.size());
        byte[] backup=Backup.encode(Item.prefs(a).getAll());
        assertFalse(new String(backup,"UTF-8").contains(name));
        assertEquals(3,Backup.decode(new java.io.ByteArrayInputStream(backup)).get(0).list.size());
        assertTrue(SyncState.read(SyncState.local(a).bytes()).items.get(note.uid).list.get(0).checked);
        click(screen,"В дорогу"); assertNotNull(find(dialog(),"Вернуть пункт"));
        click(dialog(),"Убрать изображение"); click(dialog(),"Закрыть"); idle();
        assertTrue(Pictures.location(a,name,false).exists());
        saved.delete(a); assertFalse(Pictures.location(a,name,false).exists());
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) public void cameraAndPicker() throws Exception {
        click(screen,"Заметки");click(screen,"Новая заметка");
        View d=dialog(); click(d,"Фото");
        Intent camera=shadowOf(a).getNextStartedActivity(); assertNotNull(camera);
        assertEquals(android.provider.MediaStore.ACTION_IMAGE_CAPTURE,camera.getAction());
        android.net.Uri out=camera.getParcelableExtra(android.provider.MediaStore.EXTRA_OUTPUT);
        assertEquals("content",out.getScheme()); assertEquals(a.getPackageName()+".camera",out.getAuthority());
        a.onActivityResult(NoteTools.CAMERA,Activity.RESULT_CANCELED,null);
        click(d,"Картинка"); Intent open=shadowOf(a).getNextStartedActivity();
        assertEquals(Intent.ACTION_OPEN_DOCUMENT,open.getAction());
        android.net.Uri uri=android.net.Uri.parse("content://example/image/3");
        java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
        android.graphics.Bitmap.createBitmap(96,96,android.graphics.Bitmap.Config.ARGB_8888)
            .compress(android.graphics.Bitmap.CompressFormat.PNG,100,data);
        shadowOf(a.getContentResolver()).registerInputStream(uri,new java.io.ByteArrayInputStream(data.toByteArray()));
        a.onActivityResult(NoteTools.PICK,Activity.RESULT_OK,new Intent().setData(uri));
        Backup.io.submit(()->{}).get(); idle();
        click(d,"Сохранить"); idle();
        assertEquals(String.valueOf(ShadowToast.getTextOfLatestToast()),1,Item.all(a).size());
        Item note=Item.all(a).get(0); assertEquals(1,Pictures.all(a,note.uid).size());
    }
}
