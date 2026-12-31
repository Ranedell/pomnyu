package ru.pomnyu.local;

import android.Manifest;
import android.app.*;
import android.content.pm.PackageManager;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.time.*;
import java.util.Objects;
import java.util.TreeSet;
import static ru.pomnyu.local.Ui.*;

final class Editor {
    private final MainActivity a;
    final NoteTools tools;
    private final Item item;
    final Dialog dialog;
    private final EditText input,headingField;
    private TextView normalMode,alarmMode,alarmHint;
    private boolean alarm;
    private final ExitGuard guard;
    private final TextView tagButton;
    private final Item draft=new Item();
    private final TextView dateButton,timeButton,repeatButton,hint,saveButton;
    private final ImageView mic,clear;
    private Voice voice;
    private final SpeechWave wave;
    private LocalDateTime due;
    private int repeat,days;
    private boolean manual,manualRepeat,stripTime,muted;
    private String before="";
    private When parsed;
    Editor(MainActivity activity,Item i) {
        a=activity; item=i;
        due=i.due; repeat=i.repeat; days=i.days;
        manual=manualRepeat=i.id!=0;
        LinearLayout container=a.box(false);
        dialog=a.sheet(container,()->requestClose(null)); alarm=i.alarm;
        LinearLayout l=a.box(false);
        guard=new ExitGuard(a,dialog,container,l,"Сохранить изменения перед выходом?",this::save);
        LinearLayout top=a.box(true);
        String heading=i.id!=0?(i.note?"Заметка":"Задача"):(i.note?"Новая заметка":"Новая задача");
        a.add(top,a.label(heading,21,a.INK,true),0,WRAP,1);
        if(i.id!=0) a.add(top,a.icon(R.drawable.trash,"Удалить",a.RED,0,12,this::delete),46,46);
        a.add(top,a.icon(R.drawable.close,"Закрыть",a.SUB,a.SOFT,12,dialog::cancel),42,42);
        a.add(l,top,FILL,48); a.gap(l,14);
        headingField=i.note?a.field("Заголовок",21):null;
        if(i.note) {
            headingField.setSingleLine(true); headingField.setText(i.heading);
            headingField.setContentDescription("Заголовок");
            headingField.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            a.add(l,headingField,FILL,WRAP);
        }
        input=a.field(i.note?"Текст заметки":"О чём напомнить?",i.note?17:19);
        if(i.note) input.setContentDescription("Текст заметки");
        input.setMinLines(2); input.setMaxLines(i.note?8:4); input.setText(i.title); input.setSelection(i.title.length());
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        a.add(l,input,FILL,WRAP);
        LinearLayout status=a.box(true);
        hint=a.label("",14,a.SUB,false); a.add(status,hint,WRAP,WRAP);
        wave=new SpeechWave(a);
        a.add(status,wave,0,36,1);
        a.add(l,status,FILL,WRAP);
        a.gap(l,12);
        dateButton=a.button("",a.PURPLE,a.PALE,this::pickDate);
        timeButton=a.button("",a.PURPLE,a.PALE,this::pickTime);
        repeatButton=a.button("",a.SUB,a.SOFT,this::pickRepeat);
        clear=a.icon(R.drawable.close,"Убрать дату и повтор",a.SUB,a.SOFT,13,()->{
            feedback(input,false); manual=manualRepeat=true; due=null; repeat=0; days=0; alarm=false; stripTime=false; update();
        });
        if(!i.note) {
            LinearLayout attrs=a.box(true);
            a.add(attrs,dateButton,0,WRAP,1); a.gap(attrs,6);
            a.add(attrs,timeButton,WRAP,WRAP); a.gap(attrs,6); a.add(attrs,clear,44,44);
            a.add(l,attrs,FILL,WRAP); a.gap(l,9);
            HorizontalScrollView hs=new HorizontalScrollView(a); hs.setHorizontalScrollBarEnabled(false);
            LinearLayout quick=a.box(true); hs.addView(quick);
            a.add(quick,repeatButton,WRAP,WRAP);
            chip(quick,"+15 мин",()->set(LocalDateTime.now().plusMinutes(15).withNano(0)));
            chip(quick,"+1 час",()->set(LocalDateTime.now().plusHours(1).withNano(0)));
            chip(quick,"Завтра",()->set(LocalDate.now().plusDays(1).atTime(9,0)));
            a.add(l,hs,FILL,WRAP); a.gap(l,12);
            LinearLayout modes=a.box(true); a.pill(modes,a.SOFT,18); a.pad(modes,4,4);
            normalMode=mode(modes,"Уведомление",false);
            alarmMode=mode(modes,"Будильник",true);
            a.add(l,modes,FILL,WRAP);
            alarmHint=a.label("Звук и вибрация до нажатия на уведомление или кнопку. Громкость — как у будильника.",13,a.SUB,false);
            a.pad(alarmHint,2,6); a.add(l,alarmHint,FILL,WRAP);
        }
        tools=i.note?new NoteTools(a,i,dialog,l):null;
        draft.tags.addAll(i.tags);
        tagButton=a.button("",a.PURPLE,0,this::editTags);
        tagButton.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        a.pad(tagButton,2,4);
        displayTags();
        a.add(l,tagButton,FILL,WRAP); a.gap(l,8);
        LinearLayout bottom=a.box(true);
        mic=a.icon(R.drawable.mic,"Голосовой ввод",a.PURPLE,a.PALE,14,()->{ if(voice==null) startVoice(); else voice.stop(); });
        a.add(bottom,mic,54,54); a.gap(bottom,12);
        saveButton=a.button("Сохранить",a.ON_ACCENT,a.PURPLE,this::save);
        a.add(bottom,saveButton,0,54,1);
        a.add(l,bottom,FILL,WRAP);
        a.watch(input,()->{ if(!muted) parse(); });
        parse();
    }
    private TextView mode(LinearLayout row,String text,boolean value) {
        TextView v=a.button(text,a.INK,0,()->{alarm=value; update(); feedback(row,false);});
        a.pad(v,6,6); v.setTextSize(14); v.setCompoundDrawablePadding(a.dp(4));
        a.add(row,v,0,WRAP,1); return v;
    }
    private void paintMode(TextView v,boolean selected,int icon) {
        v.setSelected(selected); a.pill(v,selected?a.SURFACE:0,14);
        int color=selected?a.PURPLE:a.SUB;
        v.setTextColor(color);
        android.graphics.drawable.Drawable d=a.getDrawable(icon).mutate();
        d.setTint(color); d.setBounds(0,0,a.dp(19),a.dp(19));
        v.setCompoundDrawablesRelative(d,null,null,null);
    }
    private String heading() { return headingField==null?"":headingField.getText().toString().trim(); }
    private boolean dirty() {
        if(!raw().equals(item.title.trim())||!heading().equals(item.heading)||alarm!=item.alarm||
            !Objects.equals(due,item.due)||days!=item.days||repeat!=item.repeat||!draft.tags.equals(item.tags)) return true;
        if(tools==null) return false;
        java.util.List<Item.Line> list=tools.list(false);
        if(tools.loading||!tools.photos.equals(tools.original)||list.size()!=item.list.size()) return true;
        for(int n=0;n<list.size();n++) {
            Item.Line x=list.get(n),y=item.list.get(n);
            if(x.checked!=y.checked||!x.text.equals(y.text)) return true;
        }
        return false;
    }
    void requestClose(Runnable next) {
        stopVoice();
        guard.requestClose(dirty(),next);
    }
    // Hold only data, without Activity or View references, across a system theme change.
    static final class Draft {
        final Item item;
        final android.os.Bundle contents;
        final String text,tags,heading;
        final boolean alarm;
        final LocalDateTime due;
        final int repeat,days,caret;
        final boolean manual,manualRepeat,stripTime;
        Draft(Editor e) {
            contents=e.tools==null?null:e.tools.snapshot();
            heading=e.heading(); alarm=e.alarm;
            item=e.item; text=e.input.getText().toString(); tags=e.draft.tagLine();
            due=e.due; repeat=e.repeat; days=e.days; caret=e.input.getSelectionStart();
            manual=e.manual; manualRepeat=e.manualRepeat; stripTime=e.stripTime;
        }
    }
    void restore(Draft saved) {
        if(tools!=null&&saved.contents!=null) tools.restore(saved.contents);
        if(headingField!=null) headingField.setText(saved.heading);
        alarm=saved.alarm;
        input.setText(saved.text); input.setSelection(Math.max(0,saved.caret));
        draft.setTags(saved.tags); displayTags();
        manual=saved.manual; manualRepeat=saved.manualRepeat; stripTime=saved.stripTime;
        due=saved.due; repeat=saved.repeat; days=saved.days; update();
    }
    // The camera or document picker can outlive the Activity process. Save text and filenames only.
    void saveNoteState(android.os.Bundle out) {
        if(tools==null) return;
        android.os.Bundle b=tools.snapshot();
        b.putString("heading",heading()); b.putString("text",input.getText().toString()); b.putString("tags",draft.tagLine());
        b.putString("item",item.encode().toString()); b.putInt("id",item.id);
        out.putBundle("noteDraft",b);
    }
    void restoreNote(android.os.Bundle b) {
        headingField.setText(b.getString("heading",""));
        input.setText(b.getString("text","")); input.setSelection(input.length());
        draft.setTags(b.getString("tags","")); displayTags(); tools.restore(b);
    }
    void show(boolean start) {
        dialog.show();
        if(start) startVoice();
        else if(item.id==0) a.keyboard(input);
    }
    private void chip(LinearLayout l,String text,Runnable run) {
        a.gap(l,6);
        a.add(l,a.button(text,a.SUB,a.SOFT,()->{feedback(l,false);run.run();}),WRAP,WRAP);
    }
    private String raw() { return input.getText().toString().trim(); }
    private void parse() {
        if(!item.note && item.id==0) {
            parsed=When.parse(raw(),LocalDateTime.now());
            if(!manualRepeat) { repeat=parsed.repeat; days=parsed.days; }
            if(!manual) {
                if(parsed.due!=null || !manualRepeat || repeat==0) due=parsed.due;
                stripTime=parsed.due!=null;
            }
            if(repeat==When.CUSTOM && due!=null) due=When.selected(due,days);
        }
        update();
    }
    private String title() {
        return stripTime && parsed!=null && parsed.due!=null?parsed.text:raw();
    }
    private void update() {
        if(!item.note) {
            paintMode(normalMode,!alarm,R.drawable.bell); paintMode(alarmMode,alarm,R.drawable.alarm);
            alarmHint.setVisibility(alarm?View.VISIBLE:View.GONE);
        }
        dateButton.setText(due==null?"Выбрать дату":date(due));
        timeButton.setText(due==null?"Время":format(due,"HH:mm"));
        boolean repeating=repeat!=0;
        repeatButton.setText(When.repeatLabel(repeat,days));
        if(repeatButton.isSelected()!=repeating) {
            repeatButton.setSelected(repeating);
            repeatButton.setTextColor(repeating?a.ON_ACCENT:a.SUB);
            a.pill(repeatButton,repeating?a.PURPLE:a.SOFT,15);
            android.graphics.drawable.Drawable check=repeating?a.getDrawable(R.drawable.check).mutate():null;
            if(check!=null) {
                check.setTint(a.ON_ACCENT);
                check.setBounds(0,0,a.dp(18),a.dp(18));
            }
            repeatButton.setCompoundDrawablePadding(a.dp(5));
            repeatButton.setCompoundDrawablesRelative(check,null,null,null);
        }
        clear.setVisibility(due==null?View.GONE:View.VISIBLE);
        if(voice==null) {
            hint.setTextColor(a.SUB);
            String msg=item.note?(Cloud.syncing(a)?"Текст и список синхронизируются с Диском":"Сохранится на устройстве"):due==null?
                (raw().isEmpty()?"Например, «Завтра в 10 забрать заказ»":"Задача без уведомления"):
                title().isEmpty()?"Добавьте название задачи":stripTime?"Задача · "+title():"Напомню в указанное время";
            if(due!=null&&!due.isAfter(LocalDateTime.now()) && item.id==0) {
                msg="Это время уже прошло. Уточните дату или время"; hint.setTextColor(a.RED);
            }
            if(item.snooze>0 && Objects.equals(due,item.due)) msg="Отложено до "+format(Item.local(item.snooze),"d MMM, HH:mm");
            hint.setText(msg);
        }
    }
    private void set(LocalDateTime t) {
        manual=true; due=repeat==When.CUSTOM?When.selected(t,days):t; update();
    }
    private void pickDate() {
        LocalDateTime base=due==null||due.toLocalDate().isBefore(LocalDate.now())?LocalDateTime.now().plusHours(1):due;
        new SchedulePicker(a,base,false,false,this::set).show();
    }
    private void pickTime() {
        LocalDateTime base=due==null?LocalDateTime.now().plusHours(1):due;
        new SchedulePicker(a,base,true,false,value->{
            if(due==null) {
                value=LocalDate.now().atTime(value.toLocalTime());
                if(!value.isAfter(LocalDateTime.now())) value=value.plusDays(1);
            }
            set(value);
        }).show();
    }
    private void pickRepeat() {
        new Prompt(a).setTitle("Повторять").setSingleChoiceItems(When.REPEATS,repeat,(d,n)->{
            d.dismiss();
            if(n==When.CUSTOM) SchedulePicker.days(a,days,mask->chooseRepeat(n,mask));
            else chooseRepeat(n,0);
        }).show();
    }
    private void chooseRepeat(int n,int mask) {
        if(repeat!=n || days!=mask) feedback(repeatButton,false);
        manualRepeat=true; repeat=n; days=mask;
        if(n==0) { update(); return; }
        LocalDateTime first=due==null?LocalDateTime.now().plusHours(1).withSecond(0).withNano(0):due;
        if(n==When.CUSTOM&&!first.isAfter(LocalDateTime.now())) {
            first=LocalDate.now().atTime(first.toLocalTime());
            if(!first.isAfter(LocalDateTime.now())) first=first.plusDays(1);
        }
        due=n==When.CUSTOM?When.selected(first,days):first;
        update();
    }
    private void displayTags() {
        tagButton.setText(draft.tags.isEmpty()?"+  Теги":draft.tagLine());
    }
    private void editTags() {
        LinearLayout l=a.box(false); a.pad(l,0,4);
        EditText field=a.field("дом, работа, покупки",17);
        field.setText(String.join(", ",draft.tags)); field.setSelection(field.length());
        a.add(l,field,FILL,WRAP);
        a.add(l,a.label("Разделяйте теги пробелами или запятыми",13,a.SUB,false),FILL,WRAP);
        TreeSet<String> options=new TreeSet<>();
        for(Item i:Item.all(a)) options.addAll(i.tags);
        options.addAll(draft.tags);
        if(!options.isEmpty()) {
            HorizontalScrollView hs=new HorizontalScrollView(a);
            LinearLayout row=a.box(true); hs.addView(row);
            for(String tag:options) chip(row,"#"+tag,()->{
                Item temp=new Item(); temp.setTags(field.getText().toString());
                if(!temp.tags.remove(tag)) temp.tags.add(tag);
                field.setText(String.join(", ",temp.tags)); field.setSelection(field.length());
            });
            a.gap(l,12); a.add(l,hs,FILL,WRAP);
        }
        new Prompt(a).setTitle("Теги").setView(l)
            .setPositiveButton("Применить",(d,n)->{
                draft.setTags(field.getText().toString()); displayTags(); feedback(tagButton,true);
            }).setNegativeButton("Отмена",null).show();
        a.keyboard(field);
    }
    private void delete() {
        new Prompt(a).setTitle(item.note?"Удалить заметку?":"Удалить задачу?")
            .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(d,n)->{
                feedback(input,true); item.delete(a); dialog.dismiss(); a.saved(item);
            }).show();
    }
    private void save() {
        if(voice!=null) return;
        if(item.id!=0) {
            Item current=Item.get(a,item.id);
            if(current==null || current.changed!=item.changed) {
                a.toast("Запись изменилась. Скопируйте правки и откройте её заново"); return;
            }
        }
        if(alarm&&due==null) { reject(input); a.toast("Для будильника выберите дату и время"); pickDate(); return; }
        String t=title();
        if(tools!=null) {
            if(tools.loading) { a.toast("Дождитесь загрузки изображения"); return; }
            java.util.List<Item.Line> list=tools.list(false);
            if(heading().isEmpty()&&t.isEmpty()&&!list.isEmpty()) t="Список";
            if(heading().isEmpty()&&t.isEmpty()&&!tools.photos.isEmpty()) t="Изображение";
            if(!t.isEmpty()||!heading().isEmpty()) {
                try { Pictures.commit(a,tools.original,tools.photos); }
                catch(java.io.IOException e) { a.toast("Не удалось сохранить изображение. Проверьте свободное место");return; }
                item.list.clear(); item.list.addAll(list);
            }
        }
        if(t.isEmpty()&&heading().isEmpty()) { reject(input); hint.setTextColor(a.RED); hint.setText("Введите текст"); input.requestFocus(); return; }
        boolean changed=!Objects.equals(item.due,due)||item.repeat!=repeat||item.days!=days;
        if(due!=null && changed) {
            if(repeat==2 && due.getDayOfWeek().getValue()>5) {
                set(When.next(due,2,due.getDayOfMonth(),LocalDateTime.now()));
                reject(input); a.toast("Первый повтор перенесён на будний день"); return;
            }
            if(!due.isAfter(LocalDateTime.now())) { reject(input); hint.setTextColor(a.RED); hint.setText("Это время уже прошло. Уточните дату или время"); hint.requestRectangleOnScreen(new android.graphics.Rect(0,0,hint.getWidth(),hint.getHeight())); return; }
        }
        if(changed) {
            if(item.id!=0) Alarms.clear(a,item.id);
            item.anchor=due==null?0:due.getDayOfMonth(); item.snooze=0; item.fired=false;
            item.done=false;
        }
        if(item.id!=0 && (alarm!=item.alarm||!item.title.equals(t))) Alarms.clear(a,item.id);
        item.heading=heading(); item.alarm=alarm;
        item.title=t; item.due=due; item.days=repeat==When.CUSTOM?days:0; item.repeat=due==null?0:repeat;
        item.tags.clear(); item.tags.addAll(draft.tags);
        item.save(a); feedback(saveButton,true);
        dialog.dismiss(); a.saved(item);
    }
    void startVoice() {
        if(a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1); return;
        }
        if(voice!=null || !dialog.isShowing()) return;
        a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
        before=raw();
        recording(true); hint.setText("Подготовка распознавания…"); hint.setTextColor(a.PURPLE);
        voice=new Voice(a,(status,text,finished)->{
            if(!dialog.isShowing()) return;
            if(finished) {
                voice=null; recording(false); acceptSpeech(before,text);
                if(text.isEmpty()) { hint.setText(status); hint.setTextColor(a.RED); }
            } else listening(status,text);
        },wave::level);
    }
    void listening(String status,String text) {
        replaceInput(joinSpeech(before,text)); hint.setText(status); hint.setTextColor(a.PURPLE);
        if(wave.getVisibility()!=View.VISIBLE) {
            recording(true);
            wave.level(0);
        }
    }
    private String joinSpeech(String prefix,String text) {
        return prefix.isEmpty()?When.capital(text):prefix+(text.isEmpty()?"":" "+text);
    }
    private void replaceInput(String text) {
        muted=true;
        input.setText(text); input.setSelection(text.length());
        muted=false;
    }
    void acceptSpeech(String prefix,String text) {
        String value=joinSpeech(prefix,text);
        if(!item.note && !text.isEmpty()) {
            if(Voice.tiny(a)) value=value.replaceFirst("(?<![.])\\.$","");
            When speech=When.parse(value,LocalDateTime.now());
            if(speech.due!=null) {
                if(!manual || due==null) due=speech.due;
                if(!manualRepeat || speech.repeat!=0) { repeat=speech.repeat; days=speech.days; }
                if(repeat==When.CUSTOM) due=When.selected(due,days);
                // Once the spoken schedule has its own fields, editing the title must not reset it.
                manual=manualRepeat=true; stripTime=false;
                value=speech.text;
            }
        }
        replaceInput(value); parse();
    }
    private void recording(boolean on) {
        wave.reset();
        mic.setImageResource(on?R.drawable.stop:R.drawable.mic); mic.setColorFilter(on?a.RED:a.PURPLE);
        mic.setContentDescription(on?"Завершить запись":"Голосовой ввод");
        input.setEnabled(!on); saveButton.setEnabled(!on); saveButton.setAlpha(on?.5f:1f);
    }
    void stopVoice() {
        if(voice!=null) {
            voice.cancel(); voice=null; recording(false);
            String partial=raw();
            acceptSpeech(before,partial.substring(Math.min(before.length(),partial.length())).trim());
        }
    }
}
