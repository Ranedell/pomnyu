package ru.pomnyu.local;

import android.net.Uri;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import java.util.*;
import org.json.*;

final class DiskApi {
    static final String GOOGLE=Cloud.MULTI?"https://www.googleapis.com/drive/v3/files":"";
    static final String UPLOAD=Cloud.MULTI?"https://www.googleapis.com/upload/drive/v3/files":"";
    static final String YANDEX="https://cloud-api.yandex.net/v1/disk/resources";
    static final String JSON="application/json";
    static final class Error extends IOException {
        final int status;
        Error(int code) { super("HTTP "+code); status=code; }
    }
    interface Transport {
        byte[] send(String method,String url,String auth,String type,byte[] body) throws Exception;
    }
    static byte[] request(String method,String url,String auth,String type,byte[] body) throws IOException {
        for(int hops=0;hops<4;hops++) {
            URL target=new URL(url);
            if(!"https".equals(target.getProtocol())) throw new IOException("HTTPS required");
            HttpsURLConnection http=(HttpsURLConnection)target.openConnection();
            try {
                boolean thumbnail="avatars.yandex.net".equals(target.getHost());
                http.setConnectTimeout(thumbnail?2500:15000); http.setReadTimeout(thumbnail?2500:30000);
                http.setInstanceFollowRedirects(false); http.setUseCaches(false);
                http.setRequestMethod(method);
                if(auth!=null) http.setRequestProperty("Authorization",auth);
                if(body!=null) {
                    http.setDoOutput(true); http.setRequestProperty("Content-Type",type);
                    http.setFixedLengthStreamingMode(body.length);
                    try(OutputStream out=http.getOutputStream()) { out.write(body); }
                }
                int status=http.getResponseCode();
                if(status>=300&&status<400&&auth==null&&method.equals("GET")&&http.getHeaderField("Location")!=null) {
                    url=new URL(target,http.getHeaderField("Location")).toString(); continue;
                }
                if(status<200||status>=300) throw new Error(status);
                try(InputStream input=http.getInputStream(); ByteArrayOutputStream data=new ByteArrayOutputStream()) {
                    byte[] buf=new byte[16384];
                    int n;
                    while((n=input.read(buf))!=-1) {
                        if(data.size()+n>(thumbnail?128*1024:Backup.MAX_BYTES)) throw new IOException("Oversized response");
                        data.write(buf,0,n);
                    }
                    return data.toByteArray();
                }
            } finally { http.disconnect(); }
        }
        throw new IOException("Redirect loop");
    }

    final Set<String> pictures=new HashSet<>(),deletedPictures=new HashSet<>();
    private final boolean google;
    private final String auth,filename;
    private final Transport transport;
    private String myId;
    private byte[] mine;
    DiskApi(boolean google,String token,String device,Transport transport) {
        this.google=Cloud.MULTI&&google; this.auth=(Cloud.MULTI&&google?"Bearer ":"OAuth ")+token;
        filename="pomnyu-v1-"+device+".json"; this.transport=transport;
    }
    private JSONObject metadata(String url) throws Exception {
        return new JSONObject(new String(transport.send("GET",url,auth,null,null),StandardCharsets.UTF_8));
    }
    DriveProfile yandexProfile() throws Exception {
        if(google) throw new IllegalStateException("Wrong provider");
        if(YandexLogin.NATIVE) {
            try {
                DriveProfile profile=DriveProfile.fromId(metadata("https://login.yandex.ru/info?format=json"),transport);
                if(!profile.account.isEmpty()) return profile;
            } catch(Exception ignored) { /* Use the Disk login when profile access is unavailable. */ }
        }
        return DriveProfile.plain(yandexLogin());
    }
    String yandexLogin() throws Exception {
        if(google) throw new IllegalStateException("Wrong provider");
        JSONObject user=metadata("https://cloud-api.yandex.net/v1/disk?fields=user.login").getJSONObject("user");
        String login=user.isNull("login")?"":user.getString("login").trim();
        if(login.isEmpty()) throw new IOException("Missing Yandex login");
        return login;
    }
    private String link(String name,boolean upload) throws Exception {
        String path=Uri.encode("app:/"+name);
        return metadata(YANDEX+(upload?"/upload?overwrite=true&path=":"/download?path=")+path).getString("href");
    }
    SyncState read() throws Exception {
        SyncState state=new SyncState();
        String page="";
        int offset=0;
        do {
            JSONObject data=Cloud.MULTI&&google?metadata(GOOGLE+"?spaces=appDataFolder&fields=nextPageToken,files(id,name)"
                +"&q="+Uri.encode("trashed=false and name contains 'pomnyu-v1-'")+"&pageSize=100"
                +(page.isEmpty()?"":"&pageToken="+Uri.encode(page)))
                :metadata(YANDEX+"?path=app%3A%2F&limit=100&offset="+offset).getJSONObject("_embedded");
            JSONArray files=data.getJSONArray(Cloud.MULTI&&google?"files":"items");
            for(int i=0;i<files.length();i++) {
                JSONObject file=files.getJSONObject(i);
                String name=file.getString("name");
                if(!google&&name.startsWith("pomnyu-img-")) {
                    if(Pictures.FILE.matcher(name).matches()) pictures.add(name);
                    if(name.endsWith(".gone")&&Pictures.FILE.matcher(name.substring(0,name.length()-5)).matches())
                        deletedPictures.add(name.substring(0,name.length()-5));
                    continue;
                }
                if(!name.matches("pomnyu-v1-[0-9a-f-]{36}[.]json")) continue;
                String id=Cloud.MULTI&&google?file.getString("id"):name;
                byte[] content=Cloud.MULTI&&google?transport.send("GET",GOOGLE+"/"+Uri.encode(id)+"?alt=media",auth,null,null):
                    transport.send("GET",link(name,false),null,null,null);
                state.merge(SyncState.read(content));
                if(name.equals(filename)) { myId=id; mine=content; }
            }
            offset+=files.length();
            page=Cloud.MULTI&&google?data.optString("nextPageToken"):(files.length()>0&&offset<data.getInt("total")?"more":"");
        } while(!page.isEmpty());
        return state;
    }
    void uploadPicture(String name,byte[] data,Runnable check) throws Exception {
        String url=link(name,true);
        check.run();
        transport.send("PUT",url,null,name.endsWith(".gone")?"text/plain":"image/jpeg",data);
    }
    byte[] downloadPicture(String name,Runnable check) throws Exception {
        String url=link(name,false);
        check.run();
        return transport.send("GET",url,null,null,null);
    }
    void deletePicture(String name) throws Exception {
        try {
            transport.send("DELETE",YANDEX+"?path="+Uri.encode("app:/"+name),auth,null,null);
        } catch(Error ex) { if(ex.status!=404) throw ex; }
    }
    void publish(byte[] bytes) throws Exception {
        if(Arrays.equals(mine,bytes)) return;
        if(!Cloud.MULTI||!google) {
            transport.send("PUT",link(filename,true),null,JSON,bytes);
        } else if(myId!=null) {
            transport.send("PATCH",UPLOAD+"/"+Uri.encode(myId)+"?uploadType=media",auth,JSON,bytes);
        } else {
            String boundary=UUID.randomUUID().toString();
            String meta=new JSONObject().put("name",filename).put("parents",new JSONArray().put("appDataFolder"))
                .put("mimeType",JSON).toString();
            String first="--"+boundary+"\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"+meta
                +"\r\n--"+boundary+"\r\nContent-Type: application/json\r\n\r\n";
            ByteArrayOutputStream body=new ByteArrayOutputStream();
            body.write(first.getBytes(StandardCharsets.UTF_8)); body.write(bytes);
            body.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
            transport.send("POST",UPLOAD+"?uploadType=multipart",auth,"multipart/related; boundary="+boundary,body.toByteArray());
        }
    }
}
