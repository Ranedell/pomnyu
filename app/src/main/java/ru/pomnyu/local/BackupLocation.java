package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.text.InputFilter;
import android.widget.*;
import static ru.pomnyu.local.Ui.*;

final class BackupLocation {
    static boolean local(String authority) {
        return "com.android.externalstorage.documents".equals(authority)
            || "com.android.providers.downloads.documents".equals(authority)
            || "com.android.providers.media.documents".equals(authority);
    }
    static int icon(Context c) {
        String target=Backup.target(c);
        if(target.isEmpty()) return R.drawable.cloud;
        return local(Uri.parse(target).getAuthority())?R.drawable.folder:R.drawable.cloud;
    }
    static String provider(Context c,String authority) {
        if(local(authority)) return "На устройстве";
        if(authority==null) return "Выбранное хранилище";
        PackageManager pm=c.getPackageManager();
        try {
            ProviderInfo info=pm.resolveContentProvider(authority,0);
            String pkg=info==null?authority:info.packageName;
            if(Cloud.MULTI&&(pkg.equals("com.google.android.apps.docs")||authority.equals("com.google.android.apps.docs.storage"))) return "Google Диск";
            if(pkg.equals("ru.yandex.disk")||authority.startsWith("ru.yandex.disk.")) return "Яндекс Диск";
            if(Cloud.MULTI&&(pkg.equals("ru.mail.cloud")||authority.startsWith("ru.mail.cloud."))) return "Облако Mail";
            if(info!=null && info.applicationInfo!=null) {
                CharSequence name=info.applicationInfo.loadLabel(pm);
                if(name!=null && name.length()>0) return name.toString();
            }
        } catch(RuntimeException ignored) {}
        return "Выбранное хранилище";
    }
    static String summary(Context c) {
        String target=Backup.target(c);
        if(target.isEmpty()) return "Только на телефоне · Автокопия выключена";
        String name=provider(c,Uri.parse(target).getAuthority());
        SharedPreferences p=Backup.config(c);
        String label=p.getString("accountLabel","");
        return name+(label.isEmpty()?"":" · "+label)+(p.getBoolean("failed",false)?" · Ошибка записи":" · Автокопия");
    }
    static void show(MainActivity a,LinearLayout l) {
        String file=Backup.target(a);
        boolean empty=file.isEmpty();
        String authority=empty?null:Uri.parse(file).getAuthority();
        LinearLayout panel=a.box(false); a.pad(panel,14,12); a.pill(panel,a.PALE,18);
        LinearLayout top=a.box(true);
        a.add(top,a.icon(empty?R.drawable.phone:icon(a),null,a.PURPLE,0,2,null),27,27);
        a.gap(top,9);
        String title=empty?(Cloud.syncing(a)?"Отдельная копия в файл":"Только на телефоне"):provider(a,authority);
        a.add(top,a.label(title,17,a.INK,true),0,WRAP,1);
        a.add(panel,top,FILL,WRAP); a.gap(panel,6);
        if(Cloud.syncing(a) && empty) {
            a.add(panel,a.label("Синхронизация включена через "+Cloud.summary(a)+". Дополнительно можно сохранить файл.",14,a.SUB,false),FILL,WRAP);
        } else if(empty || local(authority)) {
            a.add(panel,a.label(empty?"Облако не подключено. Для автокопии выберите файл на телефоне или в облачном приложении.":"Файл автокопии хранится на устройстве.",14,a.SUB,false),FILL,WRAP);
        } else {
            SharedPreferences p=Backup.config(a);
            TextView account=a.label("",15,a.INK,true);
            Runnable refresh=()->{
                String label=p.getString("accountLabel","");
                account.setText(label.isEmpty()?"Аккаунт выбран в хранилище":"Ваша подпись · "+label);
            };
            refresh.run(); a.add(panel,account,FILL,WRAP);
            a.gap(panel,4);
            a.add(panel,a.label("Android не сообщает логин. Подпись поможет отличить аккаунты и не изменит место сохранения.",14,a.SUB,false),FILL,WRAP);
            a.gap(panel,8);
            a.add(panel,a.button("Подписать аккаунт",a.PURPLE,a.SURFACE,()->{
                EditText field=a.field("Например, Рабочий",16);
                field.setSingleLine(true); field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64)});
                field.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
                field.setText(p.getString("accountLabel","")); field.setSelection(field.length());
                LinearLayout body=a.box(false); a.pad(body,24,8); a.add(body,field,FILL,WRAP);
                new Prompt(a).setTitle("Подпись аккаунта").setView(body)
                    .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(dialog,n)->{
                        if(!file.equals(Backup.target(a))) return;
                        p.edit().putString("accountLabel",field.getText().toString().trim()).apply();
                        refresh.run();
                    }).show();
            }),FILL,WRAP);
        }
        a.add(l,panel,FILL,WRAP); a.gap(l,14);
    }
}
