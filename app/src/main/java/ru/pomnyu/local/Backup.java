package ru.pomnyu.local;

import android.app.job.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

public final class Backup extends JobService {
    static final ExecutorService io=Executors.newSingleThreadExecutor();
    static final Handler ui=new Handler(Looper.getMainLooper());
    static final int JOB=402;
    static final int MAX_BYTES=8*1024*1024;
    static SharedPreferences config(Context c) { return c.getSharedPreferences("backup",0); }
    static String target(Context c) { return config(c).getString("file",""); }
    static void changed(Context c,SharedPreferences.Editor transaction) {
        transaction.putLong("revision",Item.prefs(c).getLong("revision",0)+1).apply();
        enqueue(c);
        Cloud.changed(c);
    }
    static void enqueue(Context c) {
        if(target(c).isEmpty()) return;
        JobScheduler js=c.getSystemService(JobScheduler.class);
        if(js.getPendingJob(JOB)!=null) return;
        JobInfo job=new JobInfo.Builder(JOB,new ComponentName(c,Backup.class))
            .setPersisted(true).setMinimumLatency(5000).setOverrideDeadline(60000)
            .setBackoffCriteria(60000,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build();
        js.schedule(job);
    }
    static boolean dirty(Context c) {
        return !target(c).isEmpty() && Item.prefs(c).getLong("revision",0)!=config(c).getLong("revision",-1);
    }
    static byte[] encode(Map<String,?> snapshot) throws JSONException,IOException {
        JSONArray array=new JSONArray();
        for(Map.Entry<String,?> e:snapshot.entrySet()) if(e.getKey().startsWith("i")) {
            JSONObject record=new JSONObject((String)e.getValue());
            if(!record.has("uid")) throw new IOException("Migration required");
            array.put(record);
        }
        byte[] bytes=new JSONObject().put("format","pomnyu-1").put("created",System.currentTimeMillis())
            .put("entries",array).toString().getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_BYTES) throw new IOException("Backup too large");
        return bytes;
    }
    static List<Item> decode(InputStream in) throws IOException,JSONException {
        if(in==null) throw new IOException("No input");
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] buffer=new byte[16384];
        int n;
        while((n=in.read(buffer))!=-1) {
            if(data.size()+n>MAX_BYTES) throw new IOException("Backup too large");
            data.write(buffer,0,n);
        }
        JSONObject root=new JSONObject(data.toString("UTF-8"));
        if(!"pomnyu-1".equals(root.getString("format"))) throw new IOException("Unknown format");
        JSONArray array=root.getJSONArray("entries");
        List<Item> rows=new ArrayList<>();
        HashSet<String> ids=new HashSet<>();
        for(int k=0;k<array.length();k++) {
            JSONObject j=array.getJSONObject(k);
            Item i=Item.decode(j);
            if(!j.has("uid")||!UUID.fromString(i.uid).toString().equals(i.uid)||!ids.add(i.uid)
                ||(i.title.trim().isEmpty()&&i.heading.trim().isEmpty())||i.repeat<0||i.repeat>=When.REPEATS.length
                ||(i.repeat>0&&(i.due==null||i.anchor<1||i.anchor>31))||(i.note&&i.due!=null)
                ||(i.due!=null&&(i.due.getYear()<1900||i.due.getYear()>9999))
                ||i.snooze<0||i.snooze>253402300799999L||(i.snooze!=0&&i.due==null))
                throw new IOException("Invalid entry");
            rows.add(i);
        }
        return rows;
    }
    // Restoration is additive. A local edit always wins over a copy with the same stable ID.
    static int merge(Context c,List<Item> rows) {
        Set<String> existing=new HashSet<>();
        for(Item i:Item.all(c)) existing.add(i.uid);
        SharedPreferences p=Item.prefs(c);
        SharedPreferences.Editor transaction=p.edit();
        int id=p.getInt("next",1), count=0;
        LocalDateTime now=LocalDateTime.now();
        for(Item i:rows) {
            if(!existing.add(i.uid)) continue;
            i.id=id++;
            if(i.due!=null && !i.due.isAfter(now)) {
                if(i.repeat==0) i.fired=true;
                else i.due=i.next(now);
            }
            if(i.snooze<=System.currentTimeMillis()) i.snooze=0;
            i.changed=Math.max(System.currentTimeMillis(),p.getLong("del:"+i.uid,0)+1);
            transaction.remove("del:"+i.uid).putString("i"+i.id,i.encode().toString());
            count++;
        }
        if(count>0) {
            changed(c,transaction.putInt("next",id));
            Alarms.restore(c);
        }
        return count;
    }
    static void disconnect(Context c) {
        String old=target(c);
        c.getSystemService(JobScheduler.class).cancel(JOB);
        config(c).edit().clear().apply();
        release(c,old);
    }
    static void release(Context c,String old) {
        if(old.isEmpty()) return;
        try { c.getContentResolver().releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_WRITE_URI_PERMISSION); }
        catch(SecurityException ignored) {}
    }
    static void export(Context c,Uri file,Map<String,?> snapshot) throws IOException,JSONException {
        byte[] data=encode(snapshot);
        try(OutputStream out=c.getContentResolver().openOutputStream(file,"wt")) {
            if(out==null) throw new IOException("Provider unavailable");
            out.write(data);
        }
    }
    // Only the Android document provider talks to the network.
    static boolean write(Context c,Uri file,boolean connect) {
        Map<String,?> snapshot=Item.prefs(c).getAll();
        String previous=target(c);
        if(!connect&&!previous.equals(file.toString())) return false;
        try {
            export(c,file,snapshot);
            if(connect || previous.equals(target(c))) {
                long rev=snapshot.containsKey("revision")?(Long)snapshot.get("revision"):0;
                SharedPreferences.Editor settings=config(c).edit();
                if(connect&&!previous.equals(file.toString())) settings.remove("accountLabel");
                settings.putString("file",file.toString()).putLong("revision",rev)
                    .putLong("time",System.currentTimeMillis()).remove("failed").apply();
                if(connect&&!previous.equals(file.toString())) release(c,previous);
            }
            return true;
        } catch(Exception e) {
            if(!connect&&previous.equals(target(c))) config(c).edit().putBoolean("failed",true).apply();
            return false;
        }
    }
    private volatile JobParameters running;
    @Override public boolean onStartJob(JobParameters params) {
        if(!dirty(this)) return false;
        running=params;
        Uri uri=Uri.parse(target(this));
        io.execute(()->{
            boolean ok=write(this,uri,false);
            ui.post(()->{
                if(running!=params) return;
                running=null;
                jobFinished(params,!ok||dirty(this));
            });
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        running=null;
        return dirty(this);
    }
}
