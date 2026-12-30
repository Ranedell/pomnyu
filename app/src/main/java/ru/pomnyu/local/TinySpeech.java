package ru.pomnyu.local;

import android.content.Context;
import com.sun.jna.*;
import java.io.*;
import java.util.zip.GZIPInputStream;
import org.json.*;

// Native handles and model cache belong exclusively to Voice.worker.
// The test variant packages only arm64-v8a, so C size_t is 64 bits.
final class TinySpeech implements AutoCloseable {
    interface Api extends Library {
        int tinyasr_version();
        Pointer tinyasr_load_file(String model,String vad,byte[] error,long len);
        void tinyasr_set_threads(Pointer model,int count);
        void tinyasr_free(Pointer model);
        Pointer tinyasr_session_new(Pointer model,String language,Pointer clock,int beam,int low,byte[] error,long len);
        Pointer tinyasr_session_push(Pointer session,float[] samples,long count);
        Pointer tinyasr_session_finish(Pointer session);
        void tinyasr_session_free(Pointer session);
    }
    private static Api api;
    private static Pointer model;
    private final Pointer session;
    private final float[] audio=new float[1600];
    final Transcript result=new Transcript();

    static String asset(Context c,String name) throws IOException {
        File file=new File(c.getNoBackupFilesDir(),"tiny-v10-"+name);
        if(!file.exists()) {
            File temp=new File(file+".part");
            try(InputStream in=new GZIPInputStream(new BufferedInputStream(c.getAssets().open(name+".pack")));
                OutputStream out=new FileOutputStream(temp)) {
                byte[] buffer=new byte[65536];
                int n;
                while((n=in.read(buffer))!=-1) out.write(buffer,0,n);
            }
            if(!temp.renameTo(file)) throw new IOException("Cannot install "+name);
        }
        return file.getAbsolutePath();
    }
    static TinySpeech open(Context c) throws IOException {
        return new TinySpeech(asset(c,"en-ru-uk.tzf"),asset(c,"silero_vad.onnx"));
    }
    TinySpeech(String path,String vad) throws IOException {
        if(api==null) api=Native.load("tinyasr",Api.class);
        if(api.tinyasr_version()!=10||Native.SIZE_T_SIZE!=8) throw new IOException("Incompatible TinyASR");
        byte[] error=new byte[512];
        if(model==null) {
            model=api.tinyasr_load_file(path,vad,error,error.length);
            if(model==null) throw new IOException(Native.toString(error));
            api.tinyasr_set_threads(model,3);
        }
        session=api.tinyasr_session_new(model,"ru",null,4,0,error,error.length);
        if(session==null) throw new IOException(Native.toString(error));
    }
    static void unload() {
        if(model!=null) { api.tinyasr_free(model); model=null; }
    }
    @Override public void close() { api.tinyasr_session_free(session); }
    boolean push(short[] samples,int n) throws JSONException {
        for(int i=0;i<n;i++) audio[i]=samples[i]/32768f;
        result.update(api.tinyasr_session_push(session,audio,n).getString(0,"UTF-8"));
        return result.end && !result.text().isEmpty();
    }
    String finish() throws JSONException {
        result.update(api.tinyasr_session_finish(session).getString(0,"UTF-8"));
        return result.finalText();
    }
    static final class Transcript {
        private final StringBuilder committed=new StringBuilder();
        private String partial="";
        boolean end;
        private static void append(StringBuilder out,JSONArray words) throws JSONException {
            for(int i=0;i<words.length();i++) {
                JSONObject word=words.getJSONObject(i);
                if(out.length()>0&&!word.optBoolean("join")) out.append(' ');
                out.append(word.getString("text"));
            }
        }
        void update(String json) throws JSONException {
            JSONArray events=new JSONArray(json);
            for(int i=0;i<events.length();i++) {
                JSONObject event=events.getJSONObject(i);
                switch(event.getString("type")) {
                    case "replace":
                    case "commit":
                        if(event.getString("type").equals("replace")) committed.setLength(0);
                        append(committed,event.getJSONArray("words"));
                        partial="";
                        break;
                    case "partial":
                        StringBuilder draft=new StringBuilder();
                        append(draft,event.getJSONArray("open"));
                        append(draft,event.getJSONArray("tail"));
                        partial=draft.toString();
                        break;
                    case "eou": end=event.optDouble("p",0)>.5; break;
                }
            }
        }
        String text() { return (committed+" "+partial).trim(); }
        String finalText() { return committed.length()>0?committed.toString():partial; }
    }
}
