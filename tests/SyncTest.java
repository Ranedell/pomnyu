package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="ru-rRU-w393dp-h850dp-xxhdpi")
public class SyncTest {
    private MainActivity a;
    @Before public void setup() { a=Robolectric.buildActivity(MainActivity.class).setup().get(); }
    @Test public void twoOfflineDevices() throws Exception {
        Item first=new Item(); first.title="Первая"; first.save(a);
        Item second=new Item(); second.title="Вторая"; second.save(a);
        SyncState remote=SyncState.read(SyncState.local(a).bytes());
        Item changed=remote.items.get(first.uid);
        changed.title="Новая"; changed.setTags("семья"); changed.changed+=2000;
        second.delete(a);
        SyncState result=SyncState.apply(a,remote);
        assertEquals(1,Item.all(a).size());
        assertEquals("Новая",Item.get(a,first.id).title);
        assertEquals("#семья",Item.get(a,first.id).tagLine());
        assertNull(Item.get(a,second.id));
        remote.merge(SyncState.read(result.bytes()));
        assertArrayEquals(result.bytes(),remote.bytes());
        assertTrue(remote.removed.containsKey(second.uid));
        assertEquals(1,SyncState.apply(a,remote).items.size());
    }
    @Test public void parallelEditsConverge() throws Exception {
        Item item=new Item(); item.title="Тест"; item.save(a);
        SyncState left=SyncState.local(a),right=SyncState.read(left.bytes());
        left.items.get(item.uid).title="Правка 1"; right.items.get(item.uid).title="Правка 2";
        SyncState one=new SyncState(),two=new SyncState();
        one.merge(left); one.merge(right); two.merge(right); two.merge(left);
        assertArrayEquals(one.bytes(),two.bytes());
        SyncState deletion=new SyncState(); deletion.removed.put(item.uid,item.changed);
        one.merge(deletion); one.merge(right); assertTrue(one.items.isEmpty());
        right.items.get(item.uid).changed++;
        one.merge(right); assertEquals(1,one.items.size());
        assertTrue(one.removed.isEmpty());
    }
    private static byte[] utf(String text) { return text.getBytes(java.nio.charset.StandardCharsets.UTF_8); }
    @Test(expected=java.io.IOException.class) public void rejectMissingLogin() throws Exception {
        new DiskApi(false,"fake","test",(m,url,auth,t,b)->utf("{\"user\":{}}")).yandexLogin();
    }
    @Test public void yandexProtocol() throws Exception {
        String device=DriveSync.device(a);
        java.util.List<String> log=new java.util.ArrayList<>();
        DiskApi api=new DiskApi(false,"fake",device,(method,url,auth,type,data)->{
            log.add(method);
            if(url.startsWith(DiskApi.YANDEX)) {
                assertEquals("OAuth fake",auth);
                assertTrue(url.contains("app%3A%2F"));
                if(url.contains("offset=")) return utf("{\"_embedded\":{\"total\":1,\"items\":[{\"name\":\"pomnyu-v1-"+device+".json\"}]}}");
                return utf("{\"href\":\"https://example.invalid/signed\"}");
            }
            assertNull(auth);
            assertEquals("https://example.invalid/signed",url);
            return new SyncState().bytes();
        });
        api.read();
        Item item=new Item(); item.title="Запись"; item.save(a);
        api.publish(SyncState.local(a).bytes());
        assertEquals("[GET, GET, GET, GET, PUT]",log.toString());
    }
    @Test public void automaticJobs() {
        DriveSync.prefs(a).edit().putString("provider","yandex").apply();
        DriveSync.ensurePeriodic(a);
        Item item=new Item(); item.title="Новая"; item.save(a);
        android.app.job.JobScheduler js=a.getSystemService(android.app.job.JobScheduler.class);
        assertNotNull(js.getPendingJob(403));
        assertTrue(js.getPendingJob(404).isPeriodic());
        DriveSync.disconnect(a);
        assertNull(js.getPendingJob(403)); assertNull(js.getPendingJob(404));
        assertEquals(1,Item.all(a).size());
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) public void consentAndImages() throws Exception {
        Item note=new Item(); note.note=true;note.title="Пейзаж";note.save(a);
        String name=Pictures.fresh(note.uid);
        Pictures.store(a,name,android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888));
        Pictures.commit(a,java.util.Collections.emptyList(),java.util.Collections.singletonList(name));
        DriveSync.prefs(a).edit().putString("provider","yandex").putString("session","first").apply();
        java.util.List<String> log=new java.util.ArrayList<>();
        byte[][] data={null};
        boolean[] revoke={false};
        DiskApi api=new DiskApi(false,"fake",DriveSync.device(a),(m,url,auth,type,b)->{
            log.add(m);
            if(url.startsWith(DiskApi.YANDEX)) {
                if(revoke[0]) PictureSync.enable(a,false);
                if(url.contains("offset=")) return utf("{\"_embedded\":{\"total\":1,\"items\":[{\"name\":\""+name+"\"}]}}");
                return utf("{\"href\":\"https://example.invalid/signed\"}");
            }
            assertNull(auth);
            if("PUT".equals(m)) data[0]=b;
            return data[0];
        });
        SyncState notes=SyncState.local(a);
        assertFalse(new String(notes.bytes(),"UTF-8").contains(name));
        assertFalse(PictureSync.enabled(a));
        PictureSync.exchange(a,api,notes,()->true);
        assertTrue(log.isEmpty());
        PictureSync.enable(a,true); revoke[0]=true;
        assertThrows(java.util.concurrent.CancellationException.class,()->PictureSync.exchange(a,api,notes,()->true));
        assertEquals("[GET]",log.toString()); log.clear();
        revoke[0]=false; PictureSync.enable(a,true);
        PictureSync.exchange(a,api,notes,()->true);
        assertEquals("[GET, PUT]",log.toString()); log.clear();
        java.io.File file=Pictures.location(a,name,false);
        assertArrayEquals(java.nio.file.Files.readAllBytes(file.toPath()),data[0]);
        assertTrue(file.delete()); api.read(); assertTrue(api.pictures.contains(name)); log.clear();
        PictureSync.exchange(a,api,notes,()->true); assertEquals("[GET, GET]",log.toString()); log.clear();
        assertArrayEquals(java.nio.file.Files.readAllBytes(file.toPath()),data[0]);
        Pictures.remove(a,name);
        PictureSync.exchange(a,api,notes,()->true);
        assertEquals("[GET, PUT, DELETE]",log.toString());
        DriveSync.disconnect(a);
        DriveSync.prefs(a).edit().putString("provider","yandex").putString("session","second").apply();
        assertFalse(PictureSync.enabled(a));
    }
}
