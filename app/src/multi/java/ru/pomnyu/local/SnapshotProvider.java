package ru.pomnyu.local;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;

// A grant is valid for one immutable backup only. Never expose the live database or a later backup.
public final class SnapshotProvider extends ContentProvider {
    private static final long LIFE=24L*60*60*1000;

    static Uri create(Context c) throws Exception {
        File dir=new File(c.getCacheDir(),"snapshots");
        if(!dir.isDirectory()&&!dir.mkdirs()) throw new IOException("Cache unavailable");
        File[] old=dir.listFiles();
        if(old!=null) for(File f:old) if(System.currentTimeMillis()-f.lastModified()>LIFE) f.delete();
        String name="Pomnyu-"+UUID.randomUUID()+".json";
        byte[] data=Backup.encode(Item.prefs(c).getAll());
        try(OutputStream out=new FileOutputStream(new File(dir,name))) { out.write(data); }
        return new Uri.Builder().scheme("content").authority(c.getPackageName()+".snapshots").appendPath(name).build();
    }
    private File resolve(Uri uri) {
        String name=uri.getLastPathSegment();
        if(!(getContext().getPackageName()+".snapshots").equals(uri.getAuthority())||uri.getPathSegments().size()!=1
            ||name==null||!name.matches("Pomnyu-[0-9a-f-]{36}[.]json")) return null;
        File file=new File(new File(getContext().getCacheDir(),"snapshots"),name);
        return file.isFile()&&System.currentTimeMillis()-file.lastModified()<LIFE?file:null;
    }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return "application/json"; }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        File file=resolve(uri);
        if(file==null||!"r".equals(mode)) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] fields,String selection,String[] args,String sort) {
        File file=resolve(uri);
        if(file==null) return null;
        if(fields==null) fields=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor cursor=new MatrixCursor(fields);
        MatrixCursor.RowBuilder row=cursor.newRow();
        for(String field:fields) {
            if(OpenableColumns.DISPLAY_NAME.equals(field))
                row.add("Pomnyu-"+Ui.format(Item.local(file.lastModified()),"yyyy-MM-dd-HHmmss")+".json");
            else if(OpenableColumns.SIZE.equals(field)) row.add(file.length());
            else row.add(null);
        }
        return cursor;
    }
    @Override public Uri insert(Uri uri,ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri,String selection,String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args) { throw new UnsupportedOperationException(); }
}
