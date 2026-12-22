package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import androidx.core.content.FileProvider;
import java.io.*;
import java.util.ArrayList;
import java.util.UUID;
import static ru.pomnyu.local.Ui.*;

final class NoteTools {
    static final int PICK=81, CAMERA=82;
    final MainActivity a;
    final Item note;
    final Dialog editor;
    final LinearLayout lines,thumbs;
    final ArrayList<String> original=new ArrayList<>(), photos=new ArrayList<>();
    final TextView privacy;
    final HorizontalScrollView gallery;
    String capture;
    boolean loading,picking;
    NoteTools(MainActivity a,Item note,Dialog editor,LinearLayout parent) {
        this.a=a; this.note=note; this.editor=editor;
        lines=a.box(false); a.add(parent,lines,FILL,WRAP);
        for(Item.Line line:note.list) addLine(line.text,line.checked,false);
        thumbs=a.box(true); gallery=new HorizontalScrollView(a);
        gallery.setHorizontalScrollBarEnabled(false); gallery.addView(thumbs); a.add(parent,gallery,FILL,WRAP);
        LinearLayout tools=a.box(true); a.pill(tools,a.SOFT,18); a.pad(tools,2,4);
        tool(tools,R.drawable.list_note,"Список",()->addLine("",false,true));
        tool(tools,R.drawable.picture,"Картинка",()->start(false));
        tool(tools,R.drawable.camera,"Фото",()->start(true));
        tool(tools,R.drawable.pen,"Рисунок",()->Sketch.open(a,this::drawing));
        a.add(parent,tools,FILL,WRAP);
        privacy=a.label("",13,a.SUB,false); a.pad(privacy,0,4); a.add(parent,privacy,FILL,WRAP);
        original.addAll(Pictures.all(a,note.uid)); photos.addAll(original); refresh();
    }
    private void tool(LinearLayout row,int icon,String title,Runnable run) {
        LinearLayout cell=a.box(false); cell.setGravity(Gravity.CENTER_HORIZONTAL); a.pill(cell,a.SOFT,15);
        a.add(cell,a.icon(icon,null,a.PURPLE,0,6,null),34,34);
        TextView text=a.label(title,12,a.INK,true); text.setGravity(Gravity.CENTER); text.setMaxLines(1);
        text.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        a.add(cell,text,FILL,20); cell.setOnClickListener(v->{if(!loading) run.run();});
        a.add(row,cell,0,WRAP,1);
    }
    void addLine(String value,boolean checked,boolean focus) {
        LinearLayout row=a.box(true);
        EditText text=a.field("Пункт списка",16);
        text.setSingleLine(true); text.setText(value); text.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        ImageView mark=a.icon(R.drawable.circle,null,a.SUB,0,9,null);
        Runnable paint=()->{
            boolean done=mark.isSelected();
            mark.setImageResource(done?R.drawable.check:R.drawable.circle); mark.setColorFilter(done?a.GREEN:a.SUB);
            mark.setContentDescription(done?"Вернуть пункт":"Отметить пункт");
            text.setTextColor(done?a.SUB:a.INK);
            text.setPaintFlags(done?text.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG:text.getPaintFlags()&~Paint.STRIKE_THRU_TEXT_FLAG);
        };
        mark.setSelected(checked); paint.run();
        mark.setOnClickListener(v->{mark.setSelected(!mark.isSelected()); feedback(v,false);paint.run();});
        a.add(row,mark,42,44); a.add(row,text,0,WRAP,1);
        a.add(row,a.icon(R.drawable.close,"Удалить пункт",a.SUB,0,12,()->lines.removeView(row)),40,44);
        text.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_NEXT) return false;
            int next=lines.indexOfChild(row)+1;
            if(next<lines.getChildCount()) ((ViewGroup)lines.getChildAt(next)).getChildAt(1).requestFocus();
            else addLine("",false,true);
            return true;
        });
        a.add(lines,row,FILL,WRAP);
        if(focus) a.keyboard(text);
    }
    ArrayList<Item.Line> list(boolean includeEmpty) {
        ArrayList<Item.Line> out=new ArrayList<>();
        for(int i=0;i<lines.getChildCount();i++) {
            ViewGroup row=(ViewGroup)lines.getChildAt(i);
            String value=((EditText)row.getChildAt(1)).getText().toString();
            if(includeEmpty||!value.trim().isEmpty()) out.add(new Item.Line(includeEmpty?value:value.trim(),row.getChildAt(0).isSelected()));
        }
        return out;
    }
    private void refresh() {
        thumbs.removeAllViews();
        for(String name:photos) {
            FrameLayout frame=new FrameLayout(a);
            ImageView image=picture(a,name,260);
            image.setOnClickListener(v->view(name));
            frame.addView(image,new FrameLayout.LayoutParams(a.dp(104),a.dp(98)));
            frame.addView(a.icon(R.drawable.close,"Убрать изображение",a.INK,a.SURFACE,8,()->{
                photos.remove(name); if(!original.contains(name)) Pictures.location(a,name,true).delete(); refresh();
            }),new FrameLayout.LayoutParams(a.dp(32),a.dp(32),Gravity.END|Gravity.TOP));
            a.add(thumbs,frame,108,108);
        }
        gallery.setVisibility(photos.isEmpty()?View.GONE:View.VISIBLE);
        privacy.setVisibility(photos.isEmpty()&&!loading?View.GONE:View.VISIBLE);
        privacy.setText(loading?"Добавляю изображение…":PictureSync.enabled(a)?"Изображения синхронизируются с Яндекс Диском":"Изображения хранятся на этом устройстве");
    }
    static ImageView picture(Ui a,String name,int size) {
        ImageView image=new ImageView(a);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP); image.setBackground(a.rounded(a.SOFT,14));
        image.setClipToOutline(true); image.setContentDescription("Открыть изображение");
        Pictures.thumbnail(image,name,size);
        return image;
    }
    private void view(String name) {
        LinearLayout l=a.box(false); Dialog d=a.sheet(l);
        a.sheetTitle(l,d,"Изображение"); a.gap(l,14);
        ImageView full=picture(a,name,1600); full.setScaleType(ImageView.ScaleType.FIT_CENTER);
        full.setAdjustViewBounds(true); full.setMaxHeight((int)(a.getResources().getDisplayMetrics().heightPixels*.73));
        a.add(l,full,FILL,WRAP); d.show();
    }
    private void start(boolean take) {
        try {
            Intent intent;
            if(take) {
                capture=UUID.randomUUID().toString();
                Uri uri=FileProvider.getUriForFile(a,a.getPackageName()+".camera",Pictures.camera(a,capture));
                intent=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,uri)
                    .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
                intent.setClipData(ClipData.newRawUri("Фото",uri));
            } else {
                intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
            }
            a.startActivityForResult(intent,take?CAMERA:PICK);
            picking=!take;
        } catch(RuntimeException e) { capture=null; a.toast(take?"Не удалось открыть камеру":"Не удалось открыть выбор картинки"); }
    }
    void result(int request,int result,Intent data) {
        if(request==PICK&&!picking || request==CAMERA&&capture==null) return;
        picking=false;
        File file=request==CAMERA&&capture!=null?Pictures.camera(a,capture):null;
        capture=null;
        if(result!=Activity.RESULT_OK) { if(file!=null) file.delete(); return; }
        Uri uri=request==PICK&&data!=null?data.getData():null;
        addAsync(name->Pictures.importPhoto(a,name,uri,file));
    }
    private void drawing(Bitmap bitmap) { addAsync(name->Pictures.store(a,name,bitmap)); }
    interface Writer { void write(String name) throws IOException; }
    private void addAsync(Writer writer) {
        String name=Pictures.fresh(note.uid);
        loading=true; refresh();
        Backup.io.execute(()->{
            boolean ok;
            try { writer.write(name); ok=true; }
            catch(Exception e) { ok=false; }
            boolean saved=ok;
            Backup.ui.post(()->{
                loading=false;
                if(!editor.isShowing()) { Pictures.location(a,name,true).delete(); return; }
                if(saved) photos.add(name);
                else a.toast("Не удалось открыть изображение. Выберите другой файл");
                refresh();
            });
        });
    }
    Bundle snapshot() {
        Bundle state=new Bundle();
        ArrayList<String> texts=new ArrayList<>(), marks=new ArrayList<>();
        for(Item.Line line:list(true)) { texts.add(line.text); marks.add(line.checked?"1":"0"); }
        state.putStringArrayList("lines",texts); state.putStringArrayList("marks",marks);
        state.putStringArrayList("photos",new ArrayList<>(photos)); state.putString("capture",capture); state.putBoolean("picking",picking);
        return state;
    }
    void restore(Bundle state) {
        lines.removeAllViews();
        ArrayList<String> texts=state.getStringArrayList("lines"),marks=state.getStringArrayList("marks");
        for(int n=0;n<texts.size();n++) addLine(texts.get(n),"1".equals(marks.get(n)),false);
        photos.clear(); photos.addAll(state.getStringArrayList("photos")); capture=state.getString("capture"); picking=state.getBoolean("picking"); refresh();
    }
    void cleanup() {
        if(a.isChangingConfigurations()) return;
        for(String name:photos) if(!original.contains(name)) Pictures.location(a,name,true).delete();
    }
}
