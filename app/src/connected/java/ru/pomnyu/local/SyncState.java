package ru.pomnyu.local;

import android.content.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

// Each installation writes only its own file. Versioned deletions survive other devices being offline.
final class SyncState {
    final Map<String,Item> items=new TreeMap<>();
    final Map<String,Long> removed=new TreeMap<>();

    static SyncState local(Context c) {
        SyncState state=new SyncState();
        for(Item i:Item.all(c)) state.items.put(i.uid,i);
        for(Map.Entry<String,?> entry:Item.prefs(c).getAll().entrySet()) {
            if(entry.getKey().startsWith("del:"))
                state.removed.put(entry.getKey().substring(4),(Long)entry.getValue());
        }
        return state;
    }
    static SyncState read(byte[] bytes) throws Exception {
        if(bytes.length>Backup.MAX_BYTES) throw new IOException("Too large");
        JSONObject doc=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
        if(doc.getInt("sync")!=1) throw new IOException("Unknown schema");
        SyncState state=new SyncState();
        for(Item i:Backup.decode(new ByteArrayInputStream(bytes))) {
            if(i.changed<0 || i.changed>253402300799999L) throw new IOException("Invalid timestamp");
            state.items.put(i.uid,i);
        }
        JSONObject tombstones=doc.getJSONObject("deleted");
        Iterator<String> keys=tombstones.keys();
        while(keys.hasNext()) {
            String uid=keys.next();
            long time=tombstones.getLong(uid);
            if(!UUID.fromString(uid).toString().equals(uid)||state.items.containsKey(uid)
                ||time<=0||time>253402300799999L) throw new IOException("Invalid deletion");
            state.removed.put(uid,time);
        }
        return state;
    }
    byte[] bytes() throws Exception {
        JSONArray entries=new JSONArray();
        for(Item i:items.values()) entries.put(i.encode());
        byte[] data=new JSONObject().put("format","pomnyu-1").put("sync",1)
            .put("entries",entries).put("deleted",new JSONObject(removed)).toString().getBytes(StandardCharsets.UTF_8);
        if(data.length>Backup.MAX_BYTES) throw new IOException("Too large");
        return data;
    }
    private boolean newer(Item next,Item old) {
        if(old==null) return true;
        if(next.changed!=old.changed) return next.changed>old.changed;
        // A tie must produce the same result regardless of download order.
        return next.encode().toString().compareTo(old.encode().toString())>0;
    }
    void merge(SyncState incoming) {
        for(Map.Entry<String,Long> e:incoming.removed.entrySet()) {
            String uid=e.getKey();
            Item current=items.get(uid);
            if(current!=null && current.changed>e.getValue()) continue;
            items.remove(uid);
            removed.put(uid,Math.max(removed.getOrDefault(uid,0L),e.getValue()));
        }
        for(Item i:incoming.items.values()) {
            if(removed.getOrDefault(i.uid,-1L)>=i.changed || !newer(i,items.get(i.uid))) continue;
            removed.remove(i.uid);
            items.put(i.uid,i);
        }
    }

    // Called on the main thread after network I/O. Include all changes made during download.
    static SyncState apply(Context c,SyncState cloud) {
        SyncState local=local(c), result=new SyncState();
        result.merge(local); result.merge(cloud);
        SharedPreferences p=Item.prefs(c);
        SharedPreferences.Editor tx=p.edit();
        int next=p.getInt("next",1);
        boolean changed=false;
        List<Item> schedule=new ArrayList<>();
        List<Integer> clear=new ArrayList<>();
        for(Map.Entry<String,Long> e:result.removed.entrySet()) {
            String key=e.getKey();
            if(e.getValue().equals(local.removed.get(key))) continue;
            Item old=local.items.get(key);
            if(old!=null) { if(old.note) Pictures.removeNote(c,old.uid); tx.remove("i"+old.id); clear.add(old.id); }
            tx.putLong("del:"+key,e.getValue());
            changed=true;
        }
        for(Item item:result.items.values()) {
            Item old=local.items.get(item.uid);
            if(old==item) continue;
            item.id=old==null?next++:old.id;
            tx.remove("del:"+item.uid).putString("i"+item.id,item.encode().toString());
            if(old!=null) clear.add(old.id);
            schedule.add(item);
            changed=true;
        }
        if(changed) {
            tx.putInt("next",next).putLong("revision",p.getLong("revision",0)+1).apply();
            for(int id:clear) { Alarms.cancel(c,id); Alarms.clear(c,id); }
            for(Item i:schedule) Alarms.schedule(c,i);
            Backup.enqueue(c);
            c.sendBroadcast(new Intent(Alarms.REFRESH).setPackage(c.getPackageName()));
        }
        return result;
    }
}
