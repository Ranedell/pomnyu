package ru.pomnyu.local;

import android.content.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Images never enter the text snapshot. Consent belongs only to the current Yandex connection. */
final class PictureSync {
    static boolean enabled(Context c) {
        SharedPreferences p=DriveSync.prefs(c);
        return "yandex".equals(DriveSync.active(c)) && !p.getString("session","").isEmpty()
            && p.getString("session","").equals(p.getString("pictureSession","disabled"));
    }
    static void enable(Context c,boolean on) {
        SharedPreferences p=DriveSync.prefs(c);
        if(on && "yandex".equals(DriveSync.active(c)) && !p.getString("session","").isEmpty())
            p.edit().putString("pictureSession",p.getString("session","")).apply();
        else p.edit().remove("pictureSession").apply();
    }
    static void removed(Context c,String name) {
        if(enabled(c)) DriveSync.prefs(c).edit().putBoolean("drop:"+name,true).apply();
    }
    private static void guard(Context c,BooleanSupplier live) {
        if(!live.getAsBoolean()||!enabled(c)) throw new CancellationException();
    }
    static void exchange(Context c,DiskApi api,SyncState notes,BooleanSupplier live) throws Exception {
        if(!enabled(c)) return;
        SharedPreferences prefs=DriveSync.prefs(c);
        Set<String> local=new HashSet<>(Pictures.all(c,null));
        Set<String> deleted=new HashSet<>(api.deletedPictures);
        for(String key:prefs.getAll().keySet()) if(key.startsWith("drop:")&&Pictures.FILE.matcher(key.substring(5)).matches())
            deleted.add(key.substring(5));
        for(String name:api.pictures) if(notes.removed.containsKey(Pictures.uid(name))) deleted.add(name);
        // Keep a small marker so another offline device cannot restore a deleted attachment.
        for(String name:deleted) {
            guard(c,live);
            if(local.contains(name)) {
                Pictures.location(c,name,false).delete();
                local.remove(name);
            }
            if(api.pictures.contains(name)) {
                if(!api.deletedPictures.contains(name)) api.uploadPicture(name+".gone",new byte[]{49},()->guard(c,live));
                guard(c,live);
                api.deletePicture(name);
            }
            prefs.edit().remove("drop:"+name).apply();
        }
        for(String name:local) {
            if(api.pictures.contains(name)) continue;
            Item item=notes.items.get(Pictures.uid(name));
            if(item==null||!item.note) continue;
            guard(c,live);
            File file=Pictures.location(c,name,false);
            if(!file.isFile()||file.length()>Pictures.LIMIT) continue;
            byte[] data=Files.readAllBytes(file.toPath());
            guard(c,live);
            if(!prefs.contains("drop:"+name)) api.uploadPicture(name,data,()->guard(c,live));
        }
        for(String name:api.pictures) {
            if(local.contains(name)||deleted.contains(name)) continue;
            Item item=notes.items.get(Pictures.uid(name));
            if(item==null||!item.note) continue;
            guard(c,live);
            byte[] data=api.downloadPicture(name,()->guard(c,live));
            if(data.length>Pictures.LIMIT) throw new IOException("Image too large");
            File tmp=File.createTempFile("incoming",".tmp",c.getCacheDir());
            try {
                Files.write(tmp.toPath(),data);
                Pictures.decode(tmp,96).recycle();
                guard(c,live);
                if(prefs.contains("drop:"+name)||Item.prefs(c).contains("del:"+item.uid)) continue;
                File dest=Pictures.location(c,name,false);
                if(!dest.exists()) Files.move(tmp.toPath(),dest.toPath());
            } finally { tmp.delete(); }
        }
        c.sendBroadcast(new Intent(Alarms.REFRESH).setPackage(c.getPackageName()));
    }
}
