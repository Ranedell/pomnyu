package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.widget.*;
import static ru.pomnyu.local.Ui.*;

final class Cloud extends FilesUi {
    static final boolean MULTI=false;
    static final String LABEL="Аккаунт и облако";
    static boolean diagnostics(Context c) { return false; }
    static boolean syncing(Context c) { return "yandex".equals(DriveSync.active(c)); }
    static boolean failed(Context c) { return syncing(c)&&DriveSync.prefs(c).contains("error"); }
    static boolean portrait(Context c,ImageView icon) {
        return syncing(c)&&DriveProfile.current(c).portrait(icon);
    }
    static String summary(Context c) {
        if(!syncing(c)) return "Яндекс Диск · Не подключён";
        DriveProfile profile=DriveProfile.current(c);
        return "Яндекс Диск · "+(profile.name.isEmpty()?"":profile.name+" · ")+
            (profile.account.isEmpty()?"Подключите заново":profile.account);
    }
    Cloud(MainActivity a) { super(a); }
    static void changed(Context c) { DriveSync.changed(c); }
    static void resume(Context c) {
        if(!syncing(c) && DriveSync.prefs(c).contains("provider")) DriveSync.disconnect(c);
        DriveSync.resume(c);
    }
    static void authorization(MainActivity a,int code,int result,Intent data) {
        if(code==DriveAuth.YANDEX) new YandexLogin(a).result(result,data);
    }
    void show() {
        LinearLayout l=a.box(false); Dialog d=a.sheet(l);
        a.sheetTitle(l,d,LABEL); a.gap(l,18);
        if(!syncing(a)) {
            a.add(l,a.label("Подключите один аккаунт на всех устройствах, чтобы задачи, заметки и теги обновлялись автоматически.",15,a.SUB,false),FILL,WRAP);
            a.gap(l,16);
            LinearLayout button=a.box(true);
            a.pill(button,a.dark?0xff1d3554:0xffe7f2ff,20); a.pad(button,14,14);
            a.add(button,a.icon(R.drawable.yandex_disk,null,0,android.graphics.Color.WHITE,4,null),48,48);
            a.gap(button,12);
            LinearLayout text=a.box(false);
            a.add(text,a.label("Яндекс Диск",18,a.INK,true),FILL,WRAP); a.gap(text,2);
            int blue=a.dark?0xff93c7ff:0xff095bbd;
            a.add(text,a.label("Подключить",15,blue,true),FILL,WRAP);
            a.add(button,text,0,WRAP,1);
            a.add(button,a.icon(R.drawable.forward,null,blue,0,2,null),24,24);
            button.setContentDescription("Подключить Яндекс Диск");
            button.setOnClickListener(v->{ d.dismiss(); new DriveAuth(a).begin(false); });
            a.add(l,button,FILL,WRAP); a.gap(l,14);
            a.add(l,a.label("Тексты и списки сохраняются в папке приложения на Диске. Изображения подключаются отдельно.",14,a.SUB,false),FILL,WRAP);
        } else {
            SharedPreferences sync=DriveSync.prefs(a);
            a.add(l,DriveProfile.current(a).card(a,false),FILL,WRAP); a.gap(l,12);
            if(!a.getString(R.string.ya_client).equals(sync.getString("client",""))) {
                a.add(l,a.label("Подключён прежний клиент Яндекса. Чтобы обновить вход и загрузить профиль, сохраните копию, отключите диск и войдите снова. У нового клиента может быть другая папка.",14,a.SUB,false),FILL,WRAP);
                a.gap(l,10);
            }
            long last=sync.getLong("last",0);
            String status=last==0?"Первая синхронизация ещё не завершена":"Последняя синхронизация · "+format(Item.local(last),"d MMM, HH:mm");
            a.add(l,a.label(sync.getString("error",status),14,sync.contains("error")?a.RED:a.SUB,false),FILL,WRAP);
            a.gap(l,12);
            boolean images=PictureSync.enabled(a);
            String session=sync.getString("session","");
            LinearLayout option=a.box(true); a.pill(option,a.SOFT,16); a.pad(option,12,12);
            a.add(option,a.icon(R.drawable.picture,null,a.PURPLE,a.PALE,8,null),40,40); a.gap(option,10);
            LinearLayout caption=a.box(false);
            a.add(caption,a.label("Изображения заметок",15,a.INK,true),FILL,WRAP);
            a.add(caption,a.label(images?"Синхронизация включена":"Только на устройстве",13,images?a.GREEN:a.SUB,false),FILL,WRAP);
            a.add(option,caption,0,WRAP,1);
            a.add(option,a.icon(images?R.drawable.check:R.drawable.circle,null,images?a.GREEN:a.SUB,0,2,null),24,24);
            option.setOnClickListener(v->new Prompt(a)
                .setTitle(images?"Отключить изображения?":"Синхронизировать изображения?")
                .setMessage(images?"Файлы останутся на телефоне и Яндекс Диске. Синхронизация текста и списков продолжится.":
                    "Все уже добавленные и будущие картинки, фото и рисунки заметок будут переданы на Яндекс Диск аккаунта "+
                    DriveProfile.current(a).account+" без дополнительного пароля. Изображения с Диска загрузятся на телефон. Удаления также синхронизируются. На каждом устройстве это включается отдельно.")
                .setNegativeButton("Отмена",null).setPositiveButton(images?"Отключить":"Включить",(prompt,n)->{
                    if(session.isEmpty()||!session.equals(sync.getString("session",""))) { a.toast("Аккаунт изменился");return; }
                    PictureSync.enable(a,!images); d.dismiss(); show();
                    if(!images) DriveSync.now(a);
                }).show());
            a.add(l,option,FILL,WRAP); a.gap(l,14);
            action(l,d,"Синхронизировать сейчас",true,()->DriveSync.now(a));
            action(l,d,"Отключить диск",false,()->new Prompt(a).setTitle("Отключить диск?")
                .setMessage("Записи останутся на этом телефоне и в облаке. Если вы подключите другой аккаунт, записи с телефона будут переданы в него.")
                .setNegativeButton("Отмена",null).setPositiveButton("Отключить",(dialog,n)->{ DriveSync.disconnect(a); show(); }).show());
        }
        a.gap(l,18);
        a.add(l,a.button("Резервные копии",a.PURPLE,a.PALE,this::copies),FILL,WRAP);
        d.show();
    }
}
