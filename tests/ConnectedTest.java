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
public class ConnectedTest {
    private MainActivity a;
    @Before public void setup() { a=Robolectric.buildActivity(MainActivity.class).setup().get(); }
    @Test public void yandexSignInFromStoreBuild() {
        Assume.assumeTrue("ru.pomnyu.reminders".equals(a.getPackageName()));
        new DriveAuth(a).begin(false);
        AlertDialog confirm=ShadowAlertDialog.getLatestAlertDialog();
        confirm.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(android.os.Looper.getMainLooper()).idle();
        Intent launch=shadowOf(a).getNextStartedActivity();
        if(YandexLogin.NATIVE) {
            assertNotNull(launch);
            assertEquals("com.yandex.authsdk.internal.AuthSdkActivity",launch.getComponent().getClassName());
            assertFalse(ShadowAlertDialog.getLatestAlertDialog().isShowing());
            a.onActivityResult(DriveAuth.YANDEX,Activity.RESULT_CANCELED,null);
            assertFalse(Cloud.syncing(a));
            return;
        }
        assertNotNull("Expected browser, not manual Client ID entry",launch);
        assertEquals(Intent.ACTION_VIEW,launch.getAction());
        android.net.Uri page=launch.getData();
        assertEquals("https",page.getScheme());
        assertEquals("oauth.yandex.ru",page.getHost());
        assertEquals("/authorize",page.getPath());
        assertEquals("abe80d7ac4ea4bcb94245fc2126a746f",page.getQueryParameter("client_id"));
        assertEquals("code",page.getQueryParameter("response_type"));
        assertEquals("https://oauth.yandex.ru/verification_code",page.getQueryParameter("redirect_uri"));
        assertEquals("cloud_api:disk.app_folder cloud_api:disk.info",page.getQueryParameter("scope"));
        assertEquals("S256",page.getQueryParameter("code_challenge_method"));
        assertEquals(43,page.getQueryParameter("code_challenge").length());
        assertNull(page.getQueryParameter("client_secret"));
        assertNull(page.getQueryParameter("code_verifier"));
        assertFalse(Cloud.syncing(a));
        ShadowAlertDialog.getLatestAlertDialog().cancel();
        assertFalse(Cloud.syncing(a));
    }
    private static byte[] utf(String text) { return text.getBytes(java.nio.charset.StandardCharsets.UTF_8); }
    @Test public void googleProtocol() throws Exception {
        String device=DriveSync.device(a);
        byte[] empty=new SyncState().bytes();
        java.util.List<String> log=new java.util.ArrayList<>();
        DiskApi.Transport fake=(method,url,auth,type,data)->{
            assertEquals("Bearer fake",auth);
            log.add(method);
            if(method.equals("POST")) {
                assertTrue(type.startsWith("multipart/related"));
                assertTrue(new String(data,"UTF-8").contains("appDataFolder"));
            }
            if(url.contains("spaces=appDataFolder"))
                return utf("{\"files\":[{\"id\":\"file1\",\"name\":\"pomnyu-v1-"+device+".json\"}]}");
            if(method.equals("PATCH")) assertTrue(url.endsWith("/file1?uploadType=media"));
            return empty;
        };
        DiskApi api=new DiskApi(true,"fake",device,fake);
        api.read(); api.publish(empty);
        assertEquals("[GET, GET]",log.toString());
        Item item=new Item(); item.title="Запись"; item.save(a);
        api.publish(SyncState.local(a).bytes());
        new DiskApi(true,"fake","new",fake).publish(empty);
        assertEquals("[GET, GET, PATCH, POST]",log.toString());
    }
    @Test public void providerAndAccount() throws Exception {
        DiskApi api=new DiskApi(false,"fake",DriveSync.device(a),(method,url,auth,type,data)->{
            assertEquals("GET",method);
            assertEquals("OAuth fake",auth);
            assertEquals("https://cloud-api.yandex.net/v1/disk?fields=user.login",url);
            return utf("{\"user\":{\"login\":\"sample-user\"}}");
        });
        assertTrue(DriveAuth.YA_SCOPE.contains("cloud_api:disk.info"));
        assertEquals("Синхронизация выключена",Cloud.summary(a));
        DriveSync.prefs(a).edit().putString("provider","yandex").putString("account",api.yandexLogin()).apply();
        assertEquals("Яндекс Диск · sample-user",Cloud.summary(a));
        assertTrue(Cloud.syncing(a));
        DriveSync.prefs(a).edit().putString("provider","google").putString("account","test@example.org").apply();
        assertEquals("Google Диск · test@example.org",Cloud.summary(a));
        DriveSync.disconnect(a);
        assertFalse(Cloud.syncing(a));
        assertFalse(DriveSync.prefs(a).contains("account"));
    }
    @Test public void share() throws Exception {
        Item item=new Item(); item.title="Исправлено"; item.save(a);
        android.net.Uri file=SnapshotProvider.create(a);
        for(Cloud.Drive drive:Cloud.Drive.values()) {
            Intent intent=Cloud.sendIntent(drive,file);
            assertEquals(drive.pkg,intent.getPackage());
            assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,intent.getFlags());
            assertEquals(file,intent.getClipData().getItemAt(0).getUri());
        }
        try(java.io.InputStream in=a.getContentResolver().openInputStream(file)) {
            assertEquals("Исправлено",Backup.decode(in).get(0).title);
        }
    }
}
