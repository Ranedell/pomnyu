package ru.pomnyu.local;

import android.content.*;
import org.json.*;
import java.time.*;
import java.util.*;

final class Item {
    int id, repeat, anchor, days;
    static final class Line {
        final String text;
        final boolean checked;
        Line(String text,boolean checked) { this.text=text; this.checked=checked; }
    }
    final List<Line> list=new ArrayList<>();
    boolean matches(String query) {
        if(heading.toLowerCase(Locale.ROOT).contains(query)||title.toLowerCase(Locale.ROOT).contains(query)||tagLine().contains(query)) return true;
        for(Line line:list) if(line.text.toLowerCase(Locale.ROOT).contains(query)) return true;
        return false;
    }
    String title="",heading="";
    boolean alarm;
    String uid=UUID.randomUUID().toString();
    final Set<String> tags=new LinkedHashSet<>();
    void setTags(String source) {
        tags.clear();
        for(String word:source.split("[\\s,;#]+")) {
            String tag=word.toLowerCase(Locale.ROOT);
            if(!tag.isEmpty()) tags.add(tag);
        }
    }
    String tagLine() { return tags.isEmpty()?"":"#"+String.join("  #",tags); }
    boolean note,done,star,fired;
    long changed,snooze;
    LocalDateTime due;
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("entries",0); }
    static long millis(LocalDateTime t) { return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); }
    static LocalDateTime local(long t) { return LocalDateTime.ofInstant(Instant.ofEpochMilli(t),ZoneId.systemDefault()); }
    long alarmTime() {
        if(note || done || due==null) return 0;
        long normal=fired?0:millis(due);
        return snooze>0 && (normal==0 || snooze<normal)?snooze:normal;
    }
    static Item get(Context c,int id) {
        String data=prefs(c).getString("i"+id,null);
        if(data==null) return null;
        try {
            JSONObject j=new JSONObject(data);
            Item i=decode(j);
            i.id=id;
            if(!j.has("uid")) {
                prefs(c).edit().putString("i"+id,i.encode().toString()).apply();
            }
            return i;
        } catch(JSONException|DateTimeException e) { return null; }
    }
    static Item decode(JSONObject j) throws JSONException {
            Item i=new Item();
            i.uid=j.optString("uid",i.uid);
            i.title=j.getString("title");
            i.setTags(j.optString("tags"));
            i.note=j.optBoolean("note"); i.done=j.optBoolean("done"); i.star=j.optBoolean("star");
            if(i.note) {
                i.heading=j.optString("heading","");
                if(j.optBoolean("emptyBody")&&!i.heading.isEmpty()) i.title="";
            } else i.alarm=j.optBoolean("alarm");
            if(i.note && j.has("list")) {
                JSONArray entries=j.getJSONArray("list");
                for(int n=0;n<entries.length();n++) {
                    JSONObject line=entries.getJSONObject(n);
                    i.list.add(new Line(line.getString("text"),line.getBoolean("checked")));
                }
            }
            i.fired=j.optBoolean("fired"); i.changed=j.optLong("changed"); i.snooze=j.optLong("snooze");
            if(j.has("due")) i.due=LocalDateTime.parse(j.getString("due"));
            i.repeat=j.optInt("repeat"); i.anchor=j.optInt("anchor");
            i.days=j.optInt("days",0);
            if(i.days<0 || i.days>127 || (i.days!=0 && i.repeat!=3)) throw new JSONException("Invalid weekdays");
            if(i.days!=0) i.repeat=When.CUSTOM;
            else if(i.repeat==When.CUSTOM) throw new JSONException("Missing weekdays");
            return i;
    }
    LocalDateTime next(LocalDateTime now) { return When.next(due,repeat,anchor,days,now); }
    static List<Item> all(Context c) {
        List<Item> items=new ArrayList<>();
        for(String key:prefs(c).getAll().keySet()) if(key.startsWith("i")) {
            Item i=get(c,Integer.parseInt(key.substring(1)));
            if(i!=null) items.add(i);
        }
        return items;
    }
    JSONObject encode() {
        try {
            JSONObject j=new JSONObject().put("uid",uid).put("title",title).put("tags",tagLine()).put("note",note).put("done",done)
                .put("star",star).put("changed",changed).put("snooze",snooze).put("fired",fired)
                .put("repeat",repeat).put("anchor",anchor);
            // Older versions understand a weekly fallback, newer ones restore the exact days.
            if(repeat==When.CUSTOM) j.put("repeat",3).put("days",days);
            if(alarm) j.put("alarm",true);
            if(note&&!heading.isEmpty()) {
                j.put("heading",heading);
                if(title.isEmpty()) j.put("title",heading).put("emptyBody",true);
            }
            if(note&&!list.isEmpty()) {
                JSONArray entries=new JSONArray();
                for(Line line:list) entries.put(new JSONObject().put("text",line.text).put("checked",line.checked));
                j.put("list",entries);
            }
            if(due!=null) j.put("due",due.toString());
            return j;
        } catch(JSONException error) { throw new IllegalStateException(error); }
    }
    void save(Context c) {
        SharedPreferences p=prefs(c);
        SharedPreferences.Editor e=p.edit();
        if(id==0) { id=p.getInt("next",1); e.putInt("next",id+1); }
        changed=Math.max(changed+1,System.currentTimeMillis());
        Backup.changed(c,e.remove("del:"+uid).putString("i"+id,encode().toString()));
        Alarms.schedule(c,this);
    }
    void toggle(Context c) {
        Alarms.clear(c,id);
        snooze=0;
        if(!done && repeat>0 && due!=null) {
            due=next(LocalDateTime.now());
            fired=false;
        } else {
            done=!done;
            fired=due!=null && !due.isAfter(LocalDateTime.now());
        }
        save(c);
    }
    void delete(Context c) {
        Alarms.clear(c,id);
        if(note) Pictures.removeNote(c,uid);
        long deleted=Math.max(changed+1,System.currentTimeMillis());
        Backup.changed(c,prefs(c).edit().remove("i"+id).putLong("del:"+uid,deleted));
        Alarms.cancel(c,id);
    }
}
