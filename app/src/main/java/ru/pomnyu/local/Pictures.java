package ru.pomnyu.local;

import android.content.*;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.widget.ImageView;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;

final class Pictures {
    static final Pattern FILE=Pattern.compile("pomnyu-img-[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}-[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}[.]jpg");
    static final int LIMIT=4*1024*1024;
    static String uid(String name) { return name.substring(11,47); }
    static String fresh(String uid) { return "pomnyu-img-"+uid+"-"+UUID.randomUUID()+".jpg"; }
    static File location(Context c,String name,boolean draft) {
        if(!FILE.matcher(name).matches()) throw new IllegalArgumentException("Invalid attachment");
        File dir=new File(draft?c.getCacheDir():c.getFilesDir(),draft?"pending-pictures":"pictures");
        if(!dir.exists()) dir.mkdirs();
        return new File(dir,name);
    }
    static File source(Context c,String name) {
        File saved=location(c,name,false);
        return saved.exists()?saved:location(c,name,true);
    }
    static List<String> all(Context c,String uid) {
        File dir=new File(c.getFilesDir(),"pictures");
        File[] list=dir.listFiles(f->FILE.matcher(f.getName()).matches()&&(uid==null||uid.equals(uid(f.getName()))));
        List<String> names=new ArrayList<>();
        if(list!=null) {
            Arrays.sort(list,Comparator.comparingLong(File::lastModified));
            for(File f:list) names.add(f.getName());
        }
        return names;
    }
    static void remove(Context c,String name) {
        File file=location(c,name,false);
        if(file.exists()) {
            PictureSync.removed(c,name);
            file.delete();
        }
    }
    static void removeNote(Context c,String uid) {
        for(String name:all(c,uid)) remove(c,name);
    }
    static void commit(Context c,List<String> before,List<String> after) throws IOException {
        for(String name:after) if(!source(c,name).isFile()) throw new IOException("Missing image");
        List<String> moved=new ArrayList<>();
        for(String name:after) if(!before.contains(name)) {
            try { java.nio.file.Files.move(location(c,name,true).toPath(),location(c,name,false).toPath()); }
            catch(IOException ex) {
                for(String f:moved) location(c,f,false).renameTo(location(c,f,true));
                throw ex;
            }
            moved.add(name);
        }
        for(String name:before) if(!after.contains(name)) remove(c,name);
    }
    static File camera(Context c,String token) {
        File dir=new File(c.getCacheDir(),"capture"); dir.mkdirs();
        return new File(dir,UUID.fromString(token)+".jpg");
    }
    private static Bitmap readBitmap(File file,BitmapFactory.Options opts) throws IOException {
        try(InputStream in=new BufferedInputStream(new FileInputStream(file))) {
            return BitmapFactory.decodeStream(in,null,opts);
        }
    }
    static Bitmap decode(File file,int size) throws IOException {
        BitmapFactory.Options opts=new BitmapFactory.Options(); opts.inJustDecodeBounds=true;
        readBitmap(file,opts);
        if(opts.outWidth<1||opts.outHeight<1||opts.outWidth>50000||opts.outHeight>50000) throw new IOException("Invalid size");
        opts.inJustDecodeBounds=false;
        int edge=Math.max(opts.outWidth,opts.outHeight);
        opts.inSampleSize=1;
        while(edge/opts.inSampleSize>size*3/2) opts.inSampleSize*=2;
        Bitmap bitmap=readBitmap(file,opts);
        if(bitmap==null) throw new IOException("Invalid image");
        if(Math.max(bitmap.getWidth(),bitmap.getHeight())>size) {
            float scale=(float)size/Math.max(bitmap.getWidth(),bitmap.getHeight());
            bitmap=Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(bitmap.getWidth()*scale)),Math.max(1,Math.round(bitmap.getHeight()*scale)),true);
        }
        return bitmap;
    }
    static void thumbnail(ImageView view,String name,int size) {
        Context c=view.getContext().getApplicationContext();
        view.setTag(name);
        Backup.io.execute(()->{
            try {
                Bitmap bitmap=decode(source(c,name),size);
                Backup.ui.post(()->{if(name.equals(view.getTag())) view.setImageBitmap(bitmap);});
            } catch(IOException ignored) {}
        });
    }
    static void store(Context c,String name,Bitmap image) throws IOException {
        File pending=location(c,name,true);
        try(FileOutputStream out=new FileOutputStream(pending)) {
            if(!image.compress(Bitmap.CompressFormat.JPEG,89,out) || pending.length()>LIMIT) throw new IOException("Image too large");
        } catch(IOException e) { pending.delete(); throw e; }
    }
    static void importPhoto(Context c,String name,Uri content,File camera) throws IOException {
        File file=camera!=null?camera:File.createTempFile("photo",".source",c.getCacheDir());
        try {
            if(camera==null) {
                if(content==null||!"content".equals(content.getScheme())) throw new IOException("Invalid URI");
                try(InputStream in=c.getContentResolver().openInputStream(content);OutputStream out=new FileOutputStream(file)) {
                    if(in==null) throw new IOException("Missing image");
                    byte[] data=new byte[32768]; int count,total=0;
                    while((count=in.read(data))!=-1) {
                        total+=count;
                        if(total>64*1024*1024) throw new IOException("Image too large");
                        out.write(data,0,count);
                    }
                }
            }
            Bitmap image=decode(file,1600);
            int orientation=1;
            try { orientation=new ExifInterface(file.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,1); }
            catch(IOException ignored) {}
            Matrix matrix=new Matrix();
            if(orientation==3||orientation==4) matrix.setRotate(180);
            if(orientation==5||orientation==6) matrix.setRotate(90);
            if(orientation==7||orientation==8) matrix.setRotate(-90);
            if(orientation==2||orientation==4||orientation==5||orientation==7) matrix.postScale(-1,1);
            if(!matrix.isIdentity()) image=Bitmap.createBitmap(image,0,0,image.getWidth(),image.getHeight(),matrix,true);
            if(image.hasAlpha()) {
                Bitmap opaque=Bitmap.createBitmap(image.getWidth(),image.getHeight(),Bitmap.Config.ARGB_8888);
                Canvas canvas=new Canvas(opaque); canvas.drawColor(Color.WHITE); canvas.drawBitmap(image,0,0,null);
                image=opaque;
            }
            store(c,name,image);
        } finally { file.delete(); }
    }
}
