package ru.pomnyu.local;

import android.content.Context;
import android.media.*;
import android.os.*;
import android.util.Log;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.*;
import java.util.concurrent.*;
import java.util.zip.*;

final class Voice {
    interface Listener {
        void update(String message,String text,boolean finished);
    }
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private static Model model;
    private static final Handler ui=new Handler(Looper.getMainLooper());
    private volatile boolean stopped,cancelled;
    private final Listener listener;
    interface Meter { void level(float amplitude); }
    private final Meter meter;
    Voice(Context c,Listener callback,Meter meter) {
        listener=callback;
        this.meter=meter;
        Context app=c.getApplicationContext();
        worker.execute(()->listen(app));
    }
    void stop() { stopped=true; }
    void cancel() { cancelled=true; stopped=true; }
    static float amplitude(short[] samples,int n) {
        if(n<=0) return 0;
        double energy=0;
        for(int k=0;k<n;k++) energy+=(double)samples[k]*samples[k];
        double db=10*Math.log10(Math.max(1,energy/n)/(32768d*32768d));
        return (float)Math.min(1,Math.max(0,(db+58)/44));
    }
    private void post(String message,String text,boolean finished) {
        ui.post(()->{ if(!cancelled) listener.update(message,text,finished); });
    }
    static File unpack(Context c) throws IOException {
        File root=new File(c.getNoBackupFilesDir(),"ru-0.22");
        File ready=new File(root,"complete");
        if(!ready.exists()) {
            try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(c.getAssets().open("ru.zip")))) {
                byte[] buffer=new byte[65536];
                ZipEntry entry;
                while((entry=zip.getNextEntry())!=null) {
                    if(entry.isDirectory()) continue;
                    String path=entry.getName();
                    File dest=new File(root,path.substring(path.indexOf('/')+1));
                    if(!dest.getCanonicalPath().startsWith(root.getCanonicalPath()+File.separator)) throw new IOException("Invalid model path");
                    File folder=dest.getParentFile();
                    if(!folder.isDirectory()&&!folder.mkdirs()) throw new IOException("Cannot create model directory");
                    try(OutputStream stream=new BufferedOutputStream(new FileOutputStream(dest))) {
                        int n;
                        while((n=zip.read(buffer))!=-1) stream.write(buffer,0,n);
                    }
                }
            }
        }
        return root;
    }
    private static Model load(Context c) throws IOException {
        File root=unpack(c);
        Model result=new Model(root.getAbsolutePath());
        new File(root,"complete").createNewFile();
        return result;
    }
    private void listen(Context c) {
        AudioRecord mic=null;
        String text="";
        try {
            if(model==null) model=load(c);
            if(stopped) { post("Запись остановлена","",true); return; }
            int rate=16000, mono=AudioFormat.CHANNEL_IN_MONO, pcm=AudioFormat.ENCODING_PCM_16BIT;
            int size=AudioRecord.getMinBufferSize(rate,mono,pcm);
            if(size<=0) throw new IOException("No PCM input");
            try(Recognizer rec=new Recognizer(model,rate)) {
                mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,rate,mono,pcm,Math.max(size,16000));
                if(stopped) { post("Запись остановлена","",true); return; }
                mic.startRecording();
                if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IOException("Microphone busy");
                post("Слушаю…","",false);
                short[] samples=new short[1600];
                long start=SystemClock.elapsedRealtime();
                String partial="";
                while(!stopped && SystemClock.elapsedRealtime()-start<45000) {
                    int n=mic.read(samples,0,samples.length);
                    if(n<=0) throw new IOException("Microphone read failed");
                    float level=amplitude(samples,n);
                    ui.post(()->{ if(!stopped) meter.level(level); });
                    if(rec.acceptWaveForm(samples,n)) {
                        text=new JSONObject(rec.getResult()).optString("text").trim();
                        if(!text.isEmpty()) break;
                    } else {
                        String p=new JSONObject(rec.getPartialResult()).optString("partial");
                        if(!p.equals(partial)) { partial=p; post("Слушаю…",p,false); }
                    }
                    if(partial.isEmpty() && SystemClock.elapsedRealtime()-start>10000) break;
                }
                if(text.isEmpty()) text=new JSONObject(rec.getFinalResult()).optString("text").trim();
                if(text.isEmpty()) text=partial;
            }
            post(text.isEmpty()?"Не расслышал. Попробуйте ещё раз":"Проверьте запись",text,true);
        } catch(Exception|LinkageError e) {
            Log.e("Voice","Offline recognition unavailable",e);
            post(model==null?"Не удалось открыть модель. Проверьте свободное место":"Микрофон недоступен. Попробуйте ещё раз","",true);
        } finally {
            if(mic!=null) mic.release();
        }
    }
}
