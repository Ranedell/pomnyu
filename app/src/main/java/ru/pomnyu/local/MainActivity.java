package ru.pomnyu.local;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.time.*;
import java.util.*;

public final class MainActivity extends Ui {
    private int tab;
    private LinearLayout list,tabs,toolbar,footer;
    private ScrollView scroll;
    private EditText search;
    private TextView today;
    private Editor editor;
    private PreferencesSheet preferences;
    private ImageView storage,viewMode;
    private boolean tiles;
    private final Set<String> expandedTasks=new HashSet<>();
    private final SharedPreferences.OnSharedPreferenceChangeListener backupChanges=(p,key)->refreshStorage();
    private String selectedTag="";
    private HorizontalScrollView tagScroll;
    private LinearLayout filters;
    private final BroadcastReceiver changes=new BroadcastReceiver() {
        public void onReceive(Context c,Intent i) { render(); }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Alarms.channel(this);
        if(state!=null) tab=state.getInt("tab");
        LinearLayout root=box(false);
        root.setBackgroundColor(BG);
        root.setPadding(dp(18),dp(12),dp(18),dp(16));
        toolbar=box(true);
        ImageView logo=new ImageView(this); logo.setImageResource(R.drawable.logo);
        logo.setBackground(rounded(PURPLE,13)); logo.setClipToOutline(true);
        add(toolbar,logo,43,43); gap(toolbar,11);
        LinearLayout title=box(false);
        TextView name=label("Помню",26,INK,true); name.setTypeface(Typeface.DEFAULT_BOLD);
        add(title,name,FILL,WRAP);
        today=label("",13,SUB,false); add(title,today,FILL,WRAP);
        add(toolbar,title,0,WRAP,1);
        tiles=getSharedPreferences("appearance",0).getBoolean("tiles",false);
        viewMode=icon(R.drawable.tiles,"Плитками",PURPLE,0,10,()->{
            tiles=!tiles; getSharedPreferences("appearance",0).edit().putBoolean("tiles",tiles).apply();
            feedback(toolbar,false); render();
        });
        storage=icon(R.drawable.cloud,Cloud.LABEL,PURPLE,0,11,()->new Cloud(this).show());
        add(toolbar,storage,44,46);
        refreshStorage();
        add(toolbar,icon(R.drawable.search,"Поиск",INK,0,11,()->search(true)),46,46);
        add(toolbar,icon(R.drawable.tune,"Настройки",INK,0,11,this::settings),46,46);
        add(root,toolbar,FILL,62);
        LinearLayout find=box(true); pill(find,SURFACE,20); find.setVisibility(View.GONE);
        search=field("Найти запись",17); search.setSingleLine(true); pad(search,16,10);
        add(find,search,0,WRAP,1);
        add(find,icon(R.drawable.close,"Закрыть поиск",SUB,0,13,()->search(false)),48,48);
        add(root,find,FILL,56);
        gap(root,16);
        tabs=box(true); pad(tabs,4,4); pill(tabs,dark?0xff191923:0xffeaeaf3,18);
        add(root,tabs,FILL,52);
        tagScroll=new HorizontalScrollView(this);
        tagScroll.setHorizontalScrollBarEnabled(false);
        filters=box(true); tagScroll.addView(filters);
        filters.setPadding(0,dp(9),0,0);
        LinearLayout filterBar=box(true);
        add(filterBar,tagScroll,0,WRAP,1);
        add(filterBar,viewMode,44,44);
        add(root,filterBar,FILL,WRAP);
        scroll=new ScrollView(this); list=box(false); scroll.addView(list);
        scroll.setFillViewport(true); scroll.setVerticalScrollBarEnabled(false);
        add(root,scroll,FILL,0,1);
        footer=box(true); add(root,footer,FILL,70);
        setContentView(root);
        watch(search,this::render);
        open(getIntent());
        Object retained=getLastNonConfigurationInstance();
        if(editor==null && retained instanceof Editor.Draft) {
            Editor.Draft draft=(Editor.Draft)retained;
            edit(draft.item,false); editor.restore(draft);
        } else if(editor==null && state!=null && state.containsKey("noteDraft")) {
            Bundle draft=state.getBundle("noteDraft");
            try {
                Item note=Item.decode(new org.json.JSONObject(draft.getString("item")));
                note.id=draft.getInt("id"); edit(note,false); editor.restoreNote(draft);
            } catch(org.json.JSONException e) { toast("Не удалось восстановить черновик"); }
        } else if(state!=null && state.getBoolean("settings")) settings();
    }
    private void search(boolean show) {
        toolbar.setVisibility(show?View.GONE:View.VISIBLE);
        ((View)search.getParent()).setVisibility(show?View.VISIBLE:View.GONE);
        if(show) keyboard(search);
        else { search.setText(""); getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0); }
    }
    @Override public void onBackPressed() {
        if(toolbar.getVisibility()==View.GONE) search(false);
        else super.onBackPressed();
    }
    @Override public Object onRetainNonConfigurationInstance() {
        return editor!=null && editor.dialog.isShowing()?new Editor.Draft(editor):null;
    }
    @Override public void onSaveInstanceState(Bundle b) { if(editor!=null) editor.saveNoteState(b); b.putInt("tab",tab); b.putBoolean("settings",preferences!=null); super.onSaveInstanceState(b); }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent); open(intent); }
    private void open(Intent intent) {
        if(Cloud.diagnostics(this) && "ru.pomnyu.local.TEST_RESULT".equals(intent.getAction())) {
            intent.setAction(null); Delivery.show(this); return;
        }
        int id=intent.getIntExtra("id",0); intent.removeExtra("id");
        if(id!=0) {
            Item item=Item.get(this,id);
            if(item!=null) edit(item,false);
        }
    }
    @Override protected void onStart() {
        super.onStart();
        Backup.config(this).registerOnSharedPreferenceChangeListener(backupChanges);
        getSharedPreferences("drive",0).registerOnSharedPreferenceChangeListener(backupChanges);
        IntentFilter filter=new IntentFilter(Alarms.REFRESH);
        filter.addAction(Intent.ACTION_DATE_CHANGED); filter.addAction(Intent.ACTION_TIME_TICK);
        if(Build.VERSION.SDK_INT>=33) registerReceiver(changes,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(changes,filter);
    }
    @Override protected void onResume() {
        super.onResume(); Alarms.restore(this); render();
        if(Backup.dirty(this)) Backup.enqueue(this);
        Cloud.resume(this);
        refreshStorage();
        if(editor==null) Delivery.offer(this);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==NoteTools.PICK||request==NoteTools.CAMERA) {
            if(editor!=null&&editor.tools!=null) editor.tools.result(request,result,data);
            return;
        }
        if(request==ReminderSound.PICK) { ReminderSound.result(this,result,data); return; }
        Cloud.authorization(this,request,result,data);
        if((request==Cloud.OPEN||request==Cloud.CREATE||request==Cloud.EXPORT)&&result==RESULT_OK&&data!=null&&data.getData()!=null)
            new Cloud(this).result(request,data.getData());
    }
    void refreshAfterRestore() { search(false); select(0); }
    @Override protected void onStop() {
        if(editor!=null) editor.stopVoice();
        Backup.config(this).unregisterOnSharedPreferenceChangeListener(backupChanges);
        getSharedPreferences("drive",0).unregisterOnSharedPreferenceChangeListener(backupChanges);
        unregisterReceiver(changes); super.onStop();
    }
    @Override protected void onDestroy() {
        if(editor!=null) editor.dialog.dismiss();
        if(preferences!=null) preferences.dismiss();
        super.onDestroy();
    }
    private void select(int n) { tab=n; selectedTag=""; tagScroll.scrollTo(0,0); scroll.scrollTo(0,0); render(); }
    private void addFilter(String tag) {
        boolean active=tag.equals(selectedTag);
        TextView chip=button(tag.isEmpty()?"Все":"#"+tag,active?ON_ACCENT:PURPLE,active?PURPLE:PALE,()->{
            feedback(filters,false); selectedTag=active?"":tag; scroll.scrollTo(0,0); render();
        });
        chip.setTextSize(14); chip.setMinHeight(dp(38)); pad(chip,13,6);
        add(filters,chip,WRAP,WRAP); gap(filters,6);
    }
    private void edit(Item i,boolean mic) {
        if(editor!=null&&editor.dialog.isShowing()) {
            Editor old=editor;
            old.requestClose(()->{if(editor==old) editor=null;edit(i,mic);});
            return;
        }
        Editor next=new Editor(this,i);
        editor=next;
        next.dialog.setOnDismissListener(d->{next.stopVoice(); if(next.tools!=null) next.tools.cleanup(); if(editor==next) editor=null;});
        next.show(mic);
    }
    private void create(boolean mic) {
        Item i=new Item(); i.note=tab==1;
        if(!selectedTag.isEmpty()) i.tags.add(selectedTag);
        edit(i,mic);
    }
    void saved(Item i) {
        expandedTasks.remove(i.uid);
        search(false);
        select(i.note?1:i.done?2:0);
        if(i.due!=null&&!i.done&&Item.get(this,i.id)!=null&&!Alarms.allowed(this)) notifications(false);
        else Delivery.offer(this);
    }
    private void render() {
        today.setText(When.capital(format(LocalDateTime.now(),"EEEE, d MMMM")));
        viewMode.setVisibility(tab==1?View.VISIBLE:View.GONE);
        viewMode.setImageResource(tiles?R.drawable.rows:R.drawable.tiles);
        viewMode.setContentDescription(tiles?"Списком":"Плитками");
        tabs.removeAllViews(); footer.removeAllViews(); list.removeAllViews();
        String[] names={"Задачи","Заметки","Готово"};
        for(int n=0;n<3;n++) {
            int index=n;
            TextView t=button(names[n],n==tab?PURPLE:SUB,n==tab?SURFACE:0,()->{if(tab!=index) feedback(tabs,false);select(index);});
            pad(t,1,1); t.setTextSize(14); t.setSelected(n==tab);
            add(tabs,t,0,FILL,1);
        }
        LinearLayout compose=box(true); pill(compose,SURFACE,28);
        compose.setElevation(dp(2)); compose.setOnClickListener(v->create(false));
        add(compose,icon(R.drawable.add,null,PURPLE,0,13,null),52,52);
        add(compose,label(tab==1?"Новая заметка":"Новая задача",16,INK,true),0,WRAP,1);
        add(footer,compose,0,56,1); gap(footer,12);
        ImageView voice=icon(R.drawable.mic,"Голосовой ввод",ON_ACCENT,PURPLE,16,()->create(true));
        voice.setElevation(dp(3)); add(footer,voice,60,60);
        List<Item> items=new ArrayList<>();
        String q=search.getText().toString().trim().toLowerCase(RU);
        boolean scheduled=false;
        Set<String> tags=new TreeSet<>();
        for(Item i:Item.all(this)) {
            if(i.due!=null&&!i.done) scheduled=true;
            if((i.note?1:i.done?2:0)!=tab) continue;
            tags.addAll(i.tags);
            if(i.matches(q)) items.add(i);
        }
        filters.removeAllViews();
        tagScroll.setVisibility(tags.isEmpty()&&tab!=1?View.GONE:View.VISIBLE);
        if(tab==1&&tags.isEmpty()) add(filters,label("Заметки · "+items.size(),15,SUB,true),WRAP,38);
        if(!tags.contains(selectedTag)) selectedTag="";
        if(!tags.isEmpty()) { addFilter(""); for(String tag:tags) addFilter(tag); }
        if(!selectedTag.isEmpty()) items.removeIf(i->!i.tags.contains(selectedTag));
        if(items.isEmpty()) { empty(!q.isEmpty()); return; }
        list.setGravity(Gravity.TOP); gap(list,12);
        if(tab==0 && scheduled && (!Alarms.allowed(this)||!Alarms.exact(this))) {
            TextView warning=button(!Alarms.allowed(this)?"Включить уведомления":"Разрешить точное время",PURPLE,PALE,()->{
                if(!Alarms.allowed(this)) notifications(true); else Delivery.exactSettings(this);
            });
            add(list,warning,FILL,WRAP); gap(list,6);
        }
        items.sort((a,b)->{
            if(tab!=2 && a.star!=b.star) return a.star?-1:1;
            if(tab==0) {
                int cmp=Long.compare(order(a),order(b));
                if(cmp!=0) return cmp;
            }
            return Long.compare(b.changed,a.changed);
        });
        Map<String,List<String>> attachments=new HashMap<>();
        if(tab==1) for(String name:Pictures.all(this,null))
            attachments.computeIfAbsent(Pictures.uid(name),key->new ArrayList<>()).add(name);
        LinearLayout pair=null;
        String prev="";
        for(Item i:items) {
            String group=tab==1&&tiles?"":tab==2?"Выполнено":i.star?"Закреплённые":i.note?"Все заметки":i.due==null?"Без даты":
                order(i)<System.currentTimeMillis()?"Просрочено":date(Item.local(order(i)));
            if(!group.equals(prev)) {
                TextView h=label(group,15,group.equals("Просрочено")?RED:SUB,true); pad(h,4,9);
                add(list,h,FILL,WRAP); prev=group; pair=null;
            }
            View v=card(i,attachments.getOrDefault(i.uid,Collections.emptyList()));
            if(tab==1&&tiles) {
                if(pair==null) {
                    pair=box(true); pair.setGravity(Gravity.TOP);
                    add(pair,v,0,WRAP,1); gap(pair,9); add(pair,new Space(this),0,WRAP,1);
                    add(list,pair,FILL,WRAP); gap(list,9);
                } else {
                    pair.removeViewAt(2); add(pair,v,0,WRAP,1); pair=null;
                }
            } else { add(list,v,FILL,WRAP); gap(list,9); }
        }
    }
    private long order(Item i) {
        return i.snooze>0?i.alarmTime():i.due==null?Long.MAX_VALUE:Item.millis(i.due);
    }
    private View card(Item i,List<String> names) {
        boolean tile=i.note&&tiles;
        LinearLayout row=tile?new LinearLayout(this) {
            @Override protected void onMeasure(int widthSpec,int heightSpec) {
                int side=MeasureSpec.getSize(widthSpec);
                super.onMeasure(widthSpec,MeasureSpec.makeMeasureSpec(side,MeasureSpec.EXACTLY));
            }
        }:box(true);
        if(tile) row.setOrientation(LinearLayout.VERTICAL);
        pill(row,SURFACE,tile?17:21); pad(row,tile?12:4,tile?8:10);
        ImageView pin=icon(i.star?R.drawable.pinned:R.drawable.pin,i.star?"Открепить":"Закрепить",i.star?PURPLE:SUB,0,10,()->{
            Item current=Item.get(this,i.id);
            if(current!=null) { current.star=!current.star; current.save(this); }
            render();
        });
        row.setMinimumHeight(dp(74)); row.setOnClickListener(v->edit(i,false));
        if(tile) {
            tileContents(row,pin,i,names);
            return row;
        }
        boolean expanded=!i.note&&expandedTasks.contains(i.uid);
        LinearLayout controls=row;
        if(expanded) {
            row.setOrientation(LinearLayout.VERTICAL);
            controls=box(true);
            add(row,controls,FILL,WRAP);
        }
        if(!i.note) {
            ImageView tick=icon(i.done?R.drawable.check:R.drawable.circle,i.done?"Вернуть":"Выполнить",i.done?GREEN:0xffaaa5c0,0,12,()->{
                if(i.done) { i.toggle(this); render(); }
                else { feedback(list,false); ConfirmActivity.ask(this,i,false,this::render); }
            });
            add(controls,tick,48,48);
            if(expanded) add(controls,expansionLink(i,true),0,WRAP,1);
        } else gap(row,14);
        TextView body=label(i.title,i.note?16:17,i.done?SUB:INK,!i.note);
        TextView more=i.note||expanded?null:expansionLink(i,false);
        LinearLayout text=more==null?box(false):collapsibleColumn(body,more);
        if(!i.heading.isEmpty()) {
            TextView head=preview(i.heading,17,INK,true,2);
            PhoneLinks.bind(this,head);
            add(text,head,FILL,WRAP);
        }
        if(!expanded) {
            body.setMaxLines(i.note?6:3);
            body.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        if(i.done) body.setPaintFlags(body.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
        PhoneLinks.bind(this,body);
        if(!i.title.isEmpty()) add(text,body,FILL,WRAP);
        if(more!=null) add(text,more,FILL,WRAP);
        if(i.note&&!i.list.isEmpty()) {
            int complete=0;
            for(int n=0;n<i.list.size();n++) {
                Item.Line line=i.list.get(n);
                if(line.checked) complete++;
                if(n<3) {
                    TextView preview=label((line.checked?"✓  ":"○  ")+line.text,14,line.checked?SUB:INK,false);
                    preview.setSingleLine(true); preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    if(line.checked) preview.setPaintFlags(preview.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
                    PhoneLinks.bind(this,preview);
                    gap(text,3); add(text,preview,FILL,WRAP);
                }
            }
            gap(text,4); add(text,label("Готово "+complete+" из "+i.list.size(),13,PURPLE,true),FILL,WRAP);
        }
        if(i.note) {
            if(!names.isEmpty()) {
                LinearLayout strip=box(true); gap(text,7);
                for(int n=0;n<Math.min(3,names.size());n++) {
                    ImageView preview=NoteTools.picture(this,names.get(n),180);
                    preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    add(strip,preview,0,66,1); gap(strip,4);
                }
                add(text,strip,FILL,WRAP);
            }
        }
        if(i.due!=null || i.note) {
            LocalDateTime t=i.note?Item.local(i.changed):Item.local(order(i));
            String detail=i.note?date(t)+" · "+format(t,"HH:mm"):
                (i.alarm?"Будильник · ":"")+(i.snooze>0?"Отложено · ":"")+(i.star||i.done||order(i)<System.currentTimeMillis()?date(t)+" · ":"")+format(t,"HH:mm")
                +(i.repeat==0?"":" · "+(i.repeat==1?"Ежедневно":When.repeatLabel(i.repeat,i.days)));
            gap(text,4);
            TextView schedule=label(detail,13,!i.note&&!i.done&&order(i)<System.currentTimeMillis()?RED:SUB,false);
            if(!i.note && i.repeat!=0) {
                android.graphics.drawable.Drawable repeat=getDrawable(R.drawable.repeat).mutate();
                repeat.setTint(i.done?SUB:PURPLE);
                repeat.setBounds(0,0,dp(17),dp(17));
                schedule.setCompoundDrawablePadding(dp(5));
                schedule.setCompoundDrawablesRelative(repeat,null,null,null);
            }
            add(text,schedule,FILL,WRAP);
        }
        if(!i.tags.isEmpty()) {
            gap(text,4); add(text,label(i.tagLine(),13,PURPLE,true),FILL,WRAP);
        }
        if(expanded) {
            pad(text,14,4);
            add(row,text,FILL,WRAP);
        } else add(row,text,0,WRAP,1);
        if(!i.done) {
            if(!i.note) {
                LinearLayout actions=box(true);
                if(i.due!=null) add(actions,icon(R.drawable.mute,"Снять напоминание",SUB,0,11,()->cancelAlarm(i)),42,44);
                add(actions,icon(R.drawable.calendar,"Перенести",PURPLE,0,11,()->reschedule(i)),42,44);
                add(actions,pin,42,44);
                add(controls,actions,WRAP,WRAP);
            } else add(row,pin,44,44);
        } else gap(controls,12);
        return row;
    }
    private LinearLayout collapsibleColumn(TextView body,TextView more) {
        more.setVisibility(View.GONE);
        // Decide from the actual line breaks before laying out the card, including
        // text with clickable spans, where the layout can contain extra lines.
        LinearLayout column=new LinearLayout(this) {
            @Override protected void onMeasure(int widthSpec,int heightSpec) {
                super.onMeasure(widthSpec,heightSpec);
                android.text.Layout layout=body.getLayout();
                if(layout==null) return;
                int last=Math.min(body.getMaxLines(),layout.getLineCount())-1;
                boolean clipped=last>=0&&(layout.getEllipsisCount(last)>0||layout.getLineEnd(last)<body.length());
                int visibility=clipped?View.VISIBLE:View.GONE;
                if(more.getVisibility()!=visibility) {
                    more.setVisibility(visibility);
                    super.onMeasure(widthSpec,heightSpec);
                }
            }
        };
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }
    private TextView expansionLink(Item i,boolean expanded) {
        TextView link=label(expanded?"Свернуть":"Показать полностью",14,PURPLE,true);
        link.setMinHeight(dp(38));
        link.setOnClickListener(v->{
            feedback(v,false);
            if(expanded) expandedTasks.remove(i.uid); else expandedTasks.add(i.uid);
            render();
        });
        return link;
    }
    private TextView preview(String text,int size,int color,boolean bold,int lines) {
        TextView v=label(text,size,color,bold);
        v.setMaxLines(lines); v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return v;
    }
    private void tileContents(LinearLayout row,ImageView pin,Item item,List<String> pictures) {
        LinearLayout header=box(true);
        String title=item.heading.isEmpty()?item.title:item.heading;
        TextView head=preview(title,16,INK,true,2);
        PhoneLinks.bind(this,head);
        add(header,head,0,WRAP,1); add(header,pin,38,38);
        add(row,header,FILL,WRAP);
        LinearLayout content=box(false);
        add(row,content,FILL,0,1);
        if(!pictures.isEmpty()) {
            ImageView image=NoteTools.picture(this,pictures.get(0),450);
            add(content,image,FILL,0,1); gap(content,4);
        } else if(!item.list.isEmpty()) {
            for(int n=0;n<Math.min(3,item.list.size());n++) {
                Item.Line line=item.list.get(n);
                TextView v=preview((line.checked?"✓  ":"○  ")+line.text,14,line.checked?SUB:INK,false,1);
                if(line.checked) v.setPaintFlags(v.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
                PhoneLinks.bind(this,v);
                add(content,v,FILL,0,1);
            }
            content.setWeightSum(3);
        } else if(!item.heading.isEmpty()&&!item.title.isEmpty()) {
            TextView desc=preview(item.title,15,INK,false,4);
            desc.setGravity(Gravity.TOP|Gravity.START);
            PhoneLinks.bind(this,desc);
            add(content,desc,FILL,FILL);
        }
        String info=!item.tags.isEmpty()?item.tagLine():date(Item.local(item.changed));
        add(row,preview(info,12,item.tags.isEmpty()?SUB:PURPLE,true,1),FILL,22);
    }
    private Item current(Item i) {
        Item latest=Item.get(this,i.id);
        if(latest==null||latest.changed!=i.changed||latest.done) {
            toast("Задача уже изменилась"); render(); return null;
        }
        return latest;
    }
    private void cancelAlarm(Item i) {
        new Prompt(this).setTitle("Снять напоминание?")
            .setMessage(i.title+"\n\nЗадача останется в списке без даты, сигнала и повторов.")
            .setNegativeButton("Отмена",null).setPositiveButton("Снять",(d,n)->{
                Item latest=current(i); if(latest==null) return;
                Alarms.clear(this,i.id);
                latest.due=null; latest.repeat=latest.days=latest.anchor=0;
                latest.alarm=latest.fired=false; latest.snooze=0; latest.save(this);
                feedback(list,true); render();
            }).show();
    }
    private void reschedule(Item i) {
        LocalDateTime now=LocalDateTime.now();
        LocalDateTime initial=i.due!=null&&order(i)>System.currentTimeMillis()?Item.local(order(i)):now.plusHours(1);
        new SchedulePicker(this,initial,false,true,t->{
            Item latest=current(i); if(latest==null) return;
            long posted=Delivery.prefs(this).getLong("posted"+i.id,0);
            if(posted!=0) Alarms.move(this,latest,posted,Item.millis(t));
            else {
                if(latest.repeat>0) {
                    if(!latest.due.isAfter(t)) latest.due=latest.next(t);
                    else if(latest.snooze==0) latest.due=latest.next(latest.due);
                    latest.snooze=Item.millis(t);
                } else { latest.due=t; latest.anchor=t.getDayOfMonth(); latest.snooze=0; }
                latest.fired=false; latest.save(this);
            }
            feedback(list,true); render();
            if(!Alarms.allowed(this)) notifications(false);
        }).show();
    }
    private void empty(boolean filtered) {
        list.setGravity(Gravity.CENTER); gap(list,14);
        ImageView art=new ImageView(this); art.setImageResource(R.drawable.empty);
        add(list,art,200,158); gap(list,14);
        String[] titles={"Пока всё свободно","Пока нет заметок","Здесь будут готовые задачи"};
        String[] hints={"Нажмите на микрофон и скажите\n«Завтра в семь вечера позвонить маме»",
            "Добавьте текст, список, фото или рисунок","Нажмите на кружок рядом с задачей,\nкогда закончите её"};
        TextView h=label(filtered?"Ничего не найдено":titles[tab],22,INK,true); h.setGravity(Gravity.CENTER);
        add(list,h,FILL,WRAP); gap(list,8);
        TextView p=label(filtered?"Попробуйте другое слово":hints[tab],15,SUB,false);
        p.setGravity(Gravity.CENTER); p.setLineSpacing(dp(3),1); add(list,p,FILL,WRAP); gap(list,34);
    }
    private void refreshStorage() {
        boolean sync=Cloud.syncing(this);
        boolean connected=sync||!Backup.target(this).isEmpty();
        storage.setVisibility(connected?View.VISIBLE:View.GONE);
        boolean failed=Cloud.failed(this)||Backup.config(this).getBoolean("failed",false);
        if(sync && !failed && Cloud.portrait(this,storage)) pad(storage,5,5);
        else {
            storage.setTag(null); pad(storage,11,11);
            storage.setImageResource(sync?R.drawable.cloud:BackupLocation.icon(this));
            storage.setColorFilter(failed?RED:PURPLE);
        }
        String summary=sync?Cloud.summary(this):connected?BackupLocation.summary(this):null;
        storage.setContentDescription(connected?Cloud.LABEL+" · "+summary:null);
        storage.setTooltipText(summary);
        if(preferences!=null) preferences.refresh();
    }
    private void settings() {
        preferences=new PreferencesSheet(this);
        preferences.show();
    }
    void preferencesClosed(PreferencesSheet sheet) {
        if(preferences==sheet) preferences=null;
    }
    void appSettings() { launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))); }
    private void launch(Intent i) {
        try { startActivity(i); } catch(ActivityNotFoundException e) { toast("Откройте настройки приложения в Android"); }
    }
    void notifications(boolean explicit) {
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
            && (!getPreferences(0).getBoolean("asked",false)||shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
            getPreferences(0).edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},2);
        } else if(explicit) launch(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
        else toast("Задача сохранена. Уведомления отключены");
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] results) {
        super.onRequestPermissionsResult(code,p,results);
        boolean ok=results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED;
        if(code==1 && editor!=null) {
            if(ok) editor.startVoice();
            else new Prompt(this).setMessage("Для диктовки разрешите доступ к микрофону. Текст можно ввести вручную.")
                .setPositiveButton("Настройки",(dialog,which)->appSettings()).setNegativeButton("Закрыть",null).show();
        }
        if(code==2) { if(ok) { Alarms.restore(this); Delivery.offer(this); } else toast("Уведомления отключены"); render(); refreshStorage(); }
    }
}
