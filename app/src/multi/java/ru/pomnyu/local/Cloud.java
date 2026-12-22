package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.provider.Settings;
import android.widget.*;
import java.io.*;
import java.util.List;
import static ru.pomnyu.local.Ui.*;

final class Cloud extends FilesUi {
    static final boolean MULTI=true;
    static final String LABEL="Аккаунт и облако";
    static boolean diagnostics(Context c) { return "ru.pomnyu.local".equals(c.getPackageName()); }
    static boolean syncing(Context c) { return !DriveSync.active(c).isEmpty(); }
    static boolean failed(Context c) { return DriveSync.prefs(c).contains("error"); }
    static boolean portrait(Context c,ImageView icon) {
        return "yandex".equals(DriveSync.active(c))&&DriveProfile.current(c).portrait(icon);
    }
    static String summary(Context c) {
        String provider=DriveSync.active(c);
        if(provider.isEmpty()) return Backup.target(c).isEmpty()?"Синхронизация выключена":BackupLocation.summary(c);
        DriveProfile profile=DriveProfile.current(c);
        String account=profile.account;
        return ("google".equals(provider)?"Google Диск":"Яндекс Диск")+" · "+
            (profile.name.isEmpty()?"":profile.name+" · ")+(account.isEmpty()?"Подключите заново":account);
    }
    Cloud(MainActivity a) { super(a); }
    static void changed(Context c) { DriveSync.changed(c); }
    static void resume(Context c) { DriveSync.resume(c); }
    static void authorization(MainActivity a,int code,int result,Intent data) {
        if(code==DriveAuth.YANDEX) new YandexLogin(a).result(result,data);
        else if(result==Activity.RESULT_OK && data!=null && (code==DriveAuth.ACCOUNT||code==DriveAuth.CONSENT))
            new DriveAuth(a).result(code,data);
    }
    enum Drive {
        GOOGLE("Google Диск","com.google.android.apps.docs"),
        YANDEX("Яндекс Диск","ru.yandex.disk"),
        MAIL("Облако Mail · VK ID","ru.mail.cloud");
        final String name,pkg;
        Drive(String label,String id) { name=label; pkg=id; }
    }

    void show() {
        LinearLayout l=a.box(false); Dialog d=a.sheet(l);
        a.sheetTitle(l,d,"Аккаунт и облако");
        a.gap(l,10);
        String provider=DriveSync.active(a);
        if(provider.isEmpty()) {
            a.add(l,a.label("Автосинхронизация",17,a.INK,true),FILL,WRAP); a.gap(l,6);
            a.add(l,a.label("Выберите один диск для всех телефонов. Задачи, заметки и теги будут обновляться в обе стороны.",14,a.SUB,false),FILL,WRAP);
            a.gap(l,12);
            action(l,d,"Подключить Google Диск",true,()->new DriveAuth(a).begin(true));
            action(l,d,"Подключить Яндекс Диск",false,()->new DriveAuth(a).begin(false));
        } else {
            SharedPreferences sync=DriveSync.prefs(a);
            a.add(l,DriveProfile.current(a).card(a,provider.equals("google")),FILL,WRAP); a.gap(l,12);
            if(provider.equals("yandex") && YandexLogin.NATIVE &&
                    !a.getString(R.string.ya_client).equals(sync.getString("client",""))) {
                a.add(l,a.label("Подключён прежний клиент Яндекса. Чтобы обновить вход и загрузить профиль, сохраните копию, отключите диск и войдите снова. У нового клиента может быть другая папка.",14,a.SUB,false),FILL,WRAP);
                a.gap(l,10);
            }
            long last=sync.getLong("last",0);
            String status=last==0?"Первая синхронизация ещё не завершена":"Последняя синхронизация · "+format(Item.local(last),"d MMM, HH:mm");
            a.add(l,a.label(sync.getString("error",status),14,sync.contains("error")?a.RED:a.SUB,false),FILL,WRAP);
            a.gap(l,12);
            action(l,d,"Синхронизировать сейчас",true,()->DriveSync.now(a));
            action(l,d,"Отключить диск",false,()->new AlertDialog.Builder(a).setTitle("Отключить диск?")
                .setMessage("Записи останутся на этом телефоне и в облаке. При подключении другого диска они будут переданы туда.")
                .setNegativeButton("Отмена",null).setPositiveButton("Отключить",(dialog,n)->{ DriveSync.disconnect(a); show(); }).show());
        }
        action(l,d,"Резервные копии и VK ID",false,this::copies);
        d.show();
    }
    @Override protected void providers(LinearLayout l,Dialog d) {
        a.add(l,a.label("Войдите или создайте аккаунт в приложении облака. Туда можно отправить копию задач, заметок и тегов.",15,a.INK,false),FILL,WRAP);
        a.gap(l,12);
        for(Drive drive:Drive.values()) action(l,d,drive.name,false,()->provider(drive));
    }
    private void provider(Drive drive) {
        LinearLayout l=a.box(false); Dialog d=a.sheet(l);
        a.add(l,a.label(drive.name,22,a.INK,true),FILL,WRAP); a.gap(l,12);
        String login=drive==Drive.MAIL?"Для входа через VK ID используйте связанную с ним почту Mail. ":"";
        a.add(l,a.label(login+"Войдите в нужный аккаунт, затем вернитесь сюда и отправьте копию. Подтвердите сохранение в личной папке облака.",15,a.INK,false),FILL,WRAP);
        a.gap(l,10);
        a.add(l,a.label("Это разовая копия без пароля. Для восстановления скачайте JSON на телефон и выберите его в «Помню».",14,a.SUB,false),FILL,WRAP);
        a.gap(l,14);
        Intent launch=a.getPackageManager().getLaunchIntentForPackage(drive.pkg);
        action(l,d,launch==null?"Установить приложение":"Открыть для входа",false,()->open(drive));
        if(drive==Drive.GOOGLE) action(l,d,"Добавить аккаунт Google",false,()->{
            try {
                a.startActivity(new Intent(Settings.ACTION_ADD_ACCOUNT)
                    .putExtra(Settings.EXTRA_ACCOUNT_TYPES,new String[]{"com.google"}));
            } catch(ActivityNotFoundException|SecurityException ex) {
                a.toast("Добавьте аккаунт в настройках Android");
            }
        });
        if(launch!=null) action(l,d,"Отправить копию",true,()->send(drive));
        action(l,d,"Сохранить копию в файл",false,()->choose(false,true));
        action(l,d,"Восстановить из файла",false,()->choose(false));
        action(l,d,"Назад",false,this::show);
        d.show();
    }
    private void open(Drive drive) {
        Intent launch=a.getPackageManager().getLaunchIntentForPackage(drive.pkg);
        try {
            if(launch==null) launch=new Intent(Intent.ACTION_VIEW,Uri.parse("https://play.google.com/store/apps/details?id="+drive.pkg));
            a.startActivity(launch);
        } catch(ActivityNotFoundException|SecurityException ex) { a.toast("Установите приложение облака"); }
    }
    static Intent sendIntent(Drive drive,Uri file) {
        Intent send=new Intent(Intent.ACTION_SEND).setPackage(drive.pkg).setType("application/json")
            .putExtra(Intent.EXTRA_STREAM,file).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri("Pomnyu",file));
        return send;
    }
    private void send(Drive drive) {
        Context c=a.getApplicationContext();
        Backup.io.execute(()->{
            try {
                Uri file=SnapshotProvider.create(c);
                Backup.ui.post(()->{
                    if(!alive()) return;
                    try { a.startActivity(sendIntent(drive,file)); }
                    catch(ActivityNotFoundException|SecurityException ex) {
                        new AlertDialog.Builder(a).setTitle("Приложение не приняло файл")
                            .setMessage("Сохраните копию на телефоне и загрузите файл вручную через "+drive.name+".")
                            .setPositiveButton("Сохранить файл",(d,n)->choose(false,true))
                            .setNegativeButton("Отмена",null).show();
                    }
                });
            } catch(Exception e) { Backup.ui.post(()->{ if(alive()) a.toast("Не удалось создать файл"); }); }
        });
    }
}
