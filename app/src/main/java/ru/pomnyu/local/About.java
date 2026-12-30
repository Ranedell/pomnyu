package ru.pomnyu.local;

import android.app.Dialog;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static ru.pomnyu.local.Ui.*;

final class About {
    static final String EMAIL="ranedell@yandex.ru";
    static void show(MainActivity a) {
        LinearLayout l=a.box(false); Dialog d=a.sheet(l);
        String version="";
        try { version=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName; }
        catch(android.content.pm.PackageManager.NameNotFoundException ignored) {}
        a.sheetTitle(l,d,"Помню · "+version);
        if(Voice.bundled(a)) a.add(l,a.label("Голосовой ввод · Только на устройстве\nTinyASR · Apache 2.0 · github.com/dkaraush/tinyasr\nSilero VAD · MIT",14,a.SUB,false),FILL,WRAP);
        a.gap(l,14);
        a.add(l,a.button("Политика конфиденциальности",a.PURPLE,a.PALE,()->read(a,"privacy.txt")),FILL,WRAP);
        a.gap(l,8);
        a.add(l,a.button("Лицензии",a.PURPLE,a.PALE,()->read(a,Voice.bundled(a)?new String[]{"NOTICE.txt","NOTICE-YANDEX.txt","LICENSE.txt","SILERO-LICENSE.txt","Apache-TinyASR.txt"}:Cloud.MULTI?new String[]{"NOTICE.txt","LICENSE.txt"}:new String[]{"NOTICE.txt","NOTICE-YANDEX.txt","LICENSE.txt"})),FILL,WRAP);
        a.gap(l,16); a.add(l,a.label("Поддержка",15,a.SUB,false),FILL,WRAP);
        TextView email=a.label(EMAIL,18,a.PURPLE,true);
        email.setTextIsSelectable(true); a.add(l,email,FILL,48);
        a.add(l,a.button("Написать разработчику",a.PURPLE,a.PALE,()->{
            try { a.startActivity(new Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:"+EMAIL))); }
            catch(ActivityNotFoundException e) { a.toast("Скопируйте адрес и откройте свою почту"); }
        }),FILL,WRAP);
        a.gap(l,14); a.add(l,a.button("Закрыть",a.ON_ACCENT,a.PURPLE,d::dismiss),FILL,WRAP); d.show();
    }
    private static void read(MainActivity a,String... names) {
        StringBuilder text=new StringBuilder();
        try {
            for(String file:names) try(BufferedReader reader=new BufferedReader(new InputStreamReader(
                    a.getAssets().open(file),StandardCharsets.UTF_8))) {
                String line;
                while((line=reader.readLine())!=null) text.append(line).append('\n');
                text.append('\n');
            }
        } catch(IOException e) { a.toast("Не удалось открыть документ"); return; }
        LinearLayout l=a.box(false); Dialog d=a.sheet(l);
        TextView body=a.label(text.toString(),15,a.INK,false); body.setLineSpacing(a.dp(3),1);
        body.setTextIsSelectable(true); a.add(l,body,FILL,WRAP);
        a.add(l,a.button("Закрыть",a.ON_ACCENT,a.PURPLE,d::dismiss),FILL,WRAP); d.show();
    }
}
