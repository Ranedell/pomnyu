package ru.pomnyu.local;

import android.app.job.*;
import android.content.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class DriveSync extends JobService {
    private static final int CHANGES=403, PERIODIC=404;
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("drive",0); }
    static String device(Context c) {
        SharedPreferences p=prefs(c);
        String id=p.getString("device","");
        if(id.isEmpty()) { id=UUID.randomUUID().toString(); p.edit().putString("device",id).apply(); }
        return id;
    }
    static String active(Context c) {
        String id=prefs(c).getString("provider","");
        return Cloud.MULTI || "yandex".equals(id) ? id : "";
    }
    static void connect(MainActivity a,boolean google,DriveProfile profile,String sealed) {
        SharedPreferences p=prefs(a);
        device(a);
        SharedPreferences.Editor editor=p.edit();
        profile.save(editor);
        if(!google&&YandexLogin.NATIVE) editor.putString("client",a.getString(R.string.ya_client));
        editor.putString("session",UUID.randomUUID().toString()).putString("provider",Cloud.MULTI&&google?"google":"yandex")
            .putString("sealed",sealed).remove("pendingAccount")
            .remove("error").remove("last").apply();
        ensurePeriodic(a);
        now(a);
    }
    static void disconnect(Context c) {
        SharedPreferences.Editor cleanup=prefs(c).edit().remove("pictureSession");
        for(String key:prefs(c).getAll().keySet()) if(key.startsWith("drop:")) cleanup.remove(key);
        cleanup.remove("provider").remove("session").remove("account").remove("sealed")
            .remove("profileName").remove("profilePhoto")
            .remove("pendingAccount").remove("error").remove("last").apply();
        JobScheduler js=c.getSystemService(JobScheduler.class);
        js.cancel(CHANGES); js.cancel(PERIODIC);
    }
    private static JobInfo.Builder job(Context c,int id) {
        return new JobInfo.Builder(id,new ComponentName(c,DriveSync.class))
            .setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
    }
    static void ensurePeriodic(Context c) {
        if(active(c).isEmpty()) return;
        JobScheduler js=c.getSystemService(JobScheduler.class);
        if(js.getPendingJob(PERIODIC)==null) js.schedule(job(c,PERIODIC).setPeriodic(15*60000L).build());
    }
    static void changed(Context c) {
        if(active(c).isEmpty()) return;
        JobScheduler js=c.getSystemService(JobScheduler.class);
        if(js.getPendingJob(CHANGES)==null) js.schedule(job(c,CHANGES).setMinimumLatency(3000)
            .setBackoffCriteria(60000,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build());
    }
    static void resume(Context c) {
        if(active(c).isEmpty()) return;
        ensurePeriodic(c);
        if(System.currentTimeMillis()-prefs(c).getLong("last",0)>60000L) changed(c);
    }
    static void now(MainActivity a) {
        a.toast("Синхронизация…");
        Context c=a.getApplicationContext();
        execute(c,new AtomicBoolean(),ok->{
            if(!a.isDestroyed()&&!a.isFinishing()) a.toast(ok?"Данные синхронизированы":prefs(c).getString("error","Синхронизация остановлена"));
        });
    }
    private interface Result { void finish(boolean ok); }
    private static void execute(Context c,AtomicBoolean stopped,Result callback) {
        SharedPreferences p=prefs(c);
        String session=p.getString("session","");
        boolean google=Cloud.MULTI&&active(c).equals("google");
        String device=device(c);
        worker.execute(()->{
            String error="";
            long[] revision={-1};
            try {
                check(p,session,stopped);
                String token=DriveAuth.token(c,google);
                check(p,session,stopped);
                DiskApi api=new DiskApi(google,token,device,DiskApi::request);
                SyncState cloud=api.read();
                FutureTask<SyncState> combine=new FutureTask<>(()->{
                    check(p,session,stopped);
                    SyncState merged=SyncState.apply(c,cloud);
                    revision[0]=Item.prefs(c).getLong("revision",0);
                    return merged;
                });
                Backup.ui.post(combine);
                SyncState merged=combine.get(30,TimeUnit.SECONDS);
                byte[] bytes=merged.bytes();
                check(p,session,stopped);
                api.publish(bytes);
                check(p,session,stopped);
                if(!google && PictureSync.enabled(c))
                    PictureSync.exchange(c,api,merged,()->!stopped.get()&&session.equals(p.getString("session","")));
            } catch(DiskApi.Error ex) {
                error=(ex.status==401||ex.status==403)?"Проверьте доступ к диску и подключите аккаунт заново":
                    "Ошибка диска ("+ex.status+"). Повторим позже";
            } catch(Exception ex) { error="Синхронизация не завершена. Проверьте сеть и доступ к диску"; }
            String message=error;
            Backup.ui.post(()->{
                if(stopped.get()||!session.equals(p.getString("session",""))) { callback.finish(false); return; }
                boolean ok=message.isEmpty();
                if(ok) p.edit().putLong("last",System.currentTimeMillis()).remove("error").apply();
                else p.edit().putString("error",message).apply();
                callback.finish(ok);
                if(ok&&revision[0]!=Item.prefs(c).getLong("revision",0)) Backup.ui.postDelayed(()->changed(c),1000);
            });
        });
    }
    private static void check(SharedPreferences p,String session,AtomicBoolean stopped) {
        if(session.isEmpty()||stopped.get()||!session.equals(p.getString("session",""))) throw new CancellationException();
    }

    private final Map<Integer,AtomicBoolean> jobs=new HashMap<>();
    @Override public boolean onStartJob(JobParameters params) {
        if(active(this).isEmpty()) return false;
        AtomicBoolean stopped=new AtomicBoolean();
        jobs.put(params.getJobId(),stopped);
        execute(getApplicationContext(),stopped,ok->{
            if(stopped.get()) return;
            jobs.remove(params.getJobId());
            jobFinished(params,!ok&&params.getJobId()==CHANGES&&!active(this).isEmpty());
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        AtomicBoolean stop=jobs.remove(params.getJobId());
        if(stop!=null) stop.set(true);
        return !active(this).isEmpty();
    }
}
