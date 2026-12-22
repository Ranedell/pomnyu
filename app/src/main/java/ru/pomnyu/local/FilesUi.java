package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.provider.Settings;
import android.widget.*;
import java.io.*;
import java.util.List;
import static ru.pomnyu.local.Ui.*;

class FilesUi {
    static final int CREATE=51, OPEN=52, EXPORT=53;
    protected final MainActivity a;
    FilesUi(MainActivity activity) { a=activity; }
    protected void providers(LinearLayout l,Dialog d) {
        action(l,d,"Сохранить копию в файл",true,()->choose(false,true));
    }
    protected void copies() {
        LinearLayout l=a.box(false); Dialog d=a.sheet(l);
        a.sheetTitle(l,d,"Резервные копии"); a.gap(l,14);
        BackupLocation.show(a,l);
        SharedPreferences p=Backup.config(a);
        boolean connected=!Backup.target(a).isEmpty();
        if(connected) {
            boolean failed=p.getBoolean("failed",false);
            String status=failed?"Не удалось обновить файл":Backup.dirty(a)?"Есть несохранённые изменения":"Автокопия включена";
            a.add(l,a.label(status,16,failed?a.RED:a.GREEN,true),FILL,WRAP);
            a.gap(l,4);
            a.add(l,a.label("Последняя запись в файл · "+format(Item.local(p.getLong("time",0)),"d MMM, HH:mm"),14,a.SUB,false),FILL,WRAP);
            a.gap(l,10);
            action(l,d,"Обновить сейчас",true,()->save(Uri.parse(Backup.target(a)),false));
        }
        providers(l,d);
        a.gap(l,8);
        a.add(l,a.label("Автокопия",17,a.INK,true),FILL,WRAP);
        a.gap(l,5);
        a.add(l,a.label("После изменений обновляется один файл. В файл без пароля входят записи и списки. Изображения в JSON не входят. Выберите личную папку.",14,a.SUB,false),FILL,WRAP);
        a.gap(l,12);
        action(l,d,connected?"Сменить файл автокопии":"Настроить автокопию",!connected,()->choose(true));
        action(l,d,"Восстановить из файла",false,()->choose(false));
        if(connected) action(l,d,"Отключить автокопию",false,()->{
            Backup.disconnect(a); a.toast("Автокопия отключена. Файл сохранён");
        });
        d.show();
    }
    protected void action(LinearLayout l,Dialog d,String text,boolean primary,Runnable work) {
        a.add(l,a.button(text,primary?a.ON_ACCENT:a.PURPLE,primary?a.PURPLE:a.PALE,()->{d.dismiss();work.run();}),FILL,WRAP);
        a.gap(l,9);
    }
    protected void choose(boolean create) {
        choose(create,false);
    }
    protected void choose(boolean create,boolean once) {
        Intent pick=new Intent(create||once?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(create||once?"application/json":"*/*");
        if(create||once) pick.putExtra(Intent.EXTRA_TITLE,"Pomnyu.json");
        if(create) pick.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { a.startActivityForResult(pick,once?EXPORT:create?CREATE:OPEN); }
        catch(ActivityNotFoundException e) { a.toast("На устройстве нет приложения для выбора файлов"); }
    }
    protected boolean alive() { return !a.isFinishing()&&!a.isDestroyed(); }
    void result(int request,Uri uri) {
        if(!"content".equals(uri.getScheme())) { a.toast("Выберите документ в хранилище Android"); return; }
        if(request==EXPORT) {
            Context c=a.getApplicationContext();
            Backup.io.execute(()->{
                try {
                    Backup.export(c,uri,Item.prefs(c).getAll());
                    Backup.ui.post(()->{ if(alive()) a.toast("Копия сохранена"); });
                } catch(Exception e) { Backup.ui.post(()->{ if(alive()) a.toast("Не удалось записать копию"); }); }
            });
        } else if(request==CREATE) {
            try { a.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_WRITE_URI_PERMISSION); }
            catch(SecurityException e) {
                a.toast("Хранилище не разрешает автокопирование. Выберите другое место"); return;
            }
            save(uri,true);
        } else if(request==OPEN) {
            a.toast("Проверяю копию…");
            Context c=a.getApplicationContext();
            Backup.io.execute(()->{
                try(InputStream in=c.getContentResolver().openInputStream(uri)) {
                    List<Item> items=Backup.decode(in);
                    Backup.ui.post(()->{ if(alive()) confirm(items); });
                } catch(Exception e) {
                    Backup.ui.post(()->{ if(alive()) a.toast("Не удалось прочитать копию «Помню». Записи не изменены"); });
                }
            });
        }
    }
    protected void save(Uri uri,boolean connect) {
        Context c=a.getApplicationContext();
        a.toast("Записываю копию…");
        Backup.io.execute(()->{
            boolean ok=Backup.write(c,uri,connect);
            if(!ok && connect && !uri.toString().equals(Backup.target(c))) Backup.release(c,uri.toString());
            Backup.ui.post(()->{
                if(Backup.dirty(c)) Backup.enqueue(c);
                if(alive()) a.toast(ok?"Файл обновлён. Автокопия включена":"Ошибка записи. Проверьте доступ к файлу");
            });
        });
    }
    protected void confirm(List<Item> items) {
        int notes=0;
        for(Item i:items) if(i.note) notes++;
        String msg="Задач — "+(items.size()-notes)+", заметок — "+notes+". Уже имеющиеся записи останутся без изменений.";
        if(!Backup.target(a).isEmpty()) msg+=" Новые записи также попадут в подключённую автокопию.";
        new Prompt(a).setTitle("Добавить записи из копии?").setMessage(msg)
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Добавить",(dialog,n)->{
                int count=Backup.merge(a,items);
                a.refreshAfterRestore();
                a.toast(count==0?"Нет новых записей":"Добавлено записей — "+count);
            }).show();
    }
}
