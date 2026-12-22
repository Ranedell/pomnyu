package ru.pomnyu.local;

import android.content.*;
import android.graphics.*;
import android.widget.*;
import java.util.Base64;
import org.json.JSONObject;
import static ru.pomnyu.local.Ui.*;

final class DriveProfile {
    final String account,name,photo;
    DriveProfile(String account,String name,String photo) {
        this.account=account; this.name=name; this.photo=photo;
    }
    static DriveProfile plain(String account) { return new DriveProfile(account,"",""); }
    static DriveProfile current(Context c) {
        SharedPreferences p=DriveSync.prefs(c);
        String account=p.getString("account","");
        if(!"yandex".equals(DriveSync.active(c))) return plain(account);
        return new DriveProfile(account,p.getString("profileName",""),p.getString("profilePhoto",""));
    }
    void save(SharedPreferences.Editor editor) {
        editor.putString("account",account).putString("profileName",name).putString("profilePhoto",photo);
    }
    private static String value(JSONObject json,String key) {
        return json.isNull(key)?"":json.optString(key,"").trim();
    }
    static DriveProfile fromId(JSONObject info,DiskApi.Transport transport) {
        String account=value(info,"login");
        String name=value(info,"first_name");
        if(name.isEmpty()) name=value(info,"display_name");
        if(name.equalsIgnoreCase(account)) name="";
        String id=value(info,"default_avatar_id");
        String photo="";
        if(!account.isEmpty()&&!info.optBoolean("is_avatar_empty",false)
                &&id.matches("[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*")&&id.length()<=256) {
            // The public thumbnail endpoint never receives an OAuth credential.
            try {
                byte[] data=transport.send("GET","https://avatars.yandex.net/get-yapic/"+id+"/islands-retina-50",null,null,null);
                if(decode(data)!=null) photo=Base64.getEncoder().encodeToString(data);
            } catch(Exception ignored) { /* A missing photo must not prevent login. */ }
        }
        return new DriveProfile(account,name,photo);
    }
    private static Bitmap decode(byte[] bytes) {
        if(bytes==null||bytes.length==0||bytes.length>128*1024) return null;
        BitmapFactory.Options size=new BitmapFactory.Options(); size.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,size);
        if(size.outWidth<1||size.outHeight<1||size.outWidth>256||size.outHeight>256) return null;
        return BitmapFactory.decodeByteArray(bytes,0,bytes.length);
    }
    boolean portrait(ImageView view) {
        if(photo.isEmpty()) return false;
        if(photo.equals(view.getTag())) return true;
        try {
            Bitmap image=decode(Base64.getDecoder().decode(photo));
            if(image==null) return false;
            int side=Math.min(image.getWidth(),image.getHeight());
            Bitmap circle=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888);
            Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
            brush.setShader(new BitmapShader(image,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP));
            new Canvas(circle).drawCircle(side/2f,side/2f,side/2f,brush);
            view.clearColorFilter(); view.setImageBitmap(circle); view.setTag(photo);
            return true;
        } catch(IllegalArgumentException ex) { return false; }
    }
    LinearLayout card(MainActivity a,boolean google) {
        LinearLayout row=a.box(true); a.pill(row,a.PALE,18); a.pad(row,14,13);
        ImageView icon=a.icon(google?R.drawable.cloud:R.drawable.yandex_disk,null,a.PURPLE,Color.WHITE,google?11:4,null);
        if(portrait(icon)) a.pad(icon,0,0);
        a.add(row,icon,48,48); a.gap(row,12);
        LinearLayout text=a.box(false);
        String provider=Cloud.MULTI&&google?"Google Диск":"Яндекс Диск";
        a.add(text,a.label(name.isEmpty()?provider:name,17,a.INK,true),FILL,WRAP);
        a.gap(text,2);
        a.add(text,a.label((name.isEmpty()?"":provider+" · ")+(account.isEmpty()?"Подключите заново":account),14,a.PURPLE,false),FILL,WRAP);
        a.add(row,text,0,WRAP,1);
        return row;
    }
}
