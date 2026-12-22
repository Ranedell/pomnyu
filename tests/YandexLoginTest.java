package ru.pomnyu.local;

import android.app.Activity;
import android.content.Intent;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.widget.ImageView;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.robolectric.Shadows.shadowOf;
import com.yandex.authsdk.YandexAuthOptions;
import com.yandex.authsdk.YandexAuthToken;
import java.util.ArrayList;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class YandexLoginTest {
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void profileFromYandexIsLocalAndRemovedOnDisconnect() throws Exception {
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        ByteArrayOutputStream photo=new ByteArrayOutputStream();
        Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG,100,photo);
        DiskApi api=new DiskApi(false,"test-token","test-device",(method,url,auth,type,data)->{
            assertEquals("GET",method);
            if(url.startsWith("https://login.yandex.ru/")) {
                assertEquals("OAuth test-token",auth);
                return "{\"login\":\"sample-user\",\"first_name\":\"Алёна\",\"is_avatar_empty\":false,\"default_avatar_id\":\"123/456-abc\"}".getBytes(StandardCharsets.UTF_8);
            }
            assertNull(auth);
            assertEquals("https://avatars.yandex.net/get-yapic/123/456-abc/islands-retina-50",url);
            return photo.toByteArray();
        });
        DriveProfile user=api.yandexProfile();
        assertEquals("Алёна",user.name); assertEquals("sample-user",user.account);
        assertFalse(user.photo.isEmpty());
        new DriveAuth(a).confirmAccount(false,user,"fake");
        org.robolectric.shadows.ShadowDialog.getLatestDialog().cancel();
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertFalse(Cloud.syncing(a));
        assertFalse(DriveSync.prefs(a).contains("profilePhoto"));
        android.content.SharedPreferences.Editor e=DriveSync.prefs(a).edit().putString("provider","yandex");
        user.save(e); e.apply();
        assertEquals("Яндекс Диск · Алёна · sample-user",Cloud.summary(a));
        assertTrue(Cloud.portrait(a,new ImageView(a)));
        assertFalse(new String(SyncState.local(a).bytes(),StandardCharsets.UTF_8).contains("sample-user"));
        assertFalse(new String(Backup.encode(Item.prefs(a).getAll()),StandardCharsets.UTF_8).contains(user.photo));
        DriveSync.disconnect(a);
        assertFalse(DriveSync.prefs(a).contains("profileName"));
        assertFalse(DriveSync.prefs(a).contains("profilePhoto"));
        assertFalse(Cloud.portrait(a,new ImageView(a)));
    }
    @Test public void optionalProfileFieldsAndUnavailableAvatar() throws Exception {
        DriveProfile user=new DiskApi(false,"test-token","test-device",(method,url,auth,type,data)->{
            if(url.startsWith("https://login.yandex.ru/"))
                return "{\"login\":\"example\",\"display_name\":\"Саша\",\"default_avatar_id\":\"123\"}".getBytes(StandardCharsets.UTF_8);
            assertNull(auth); throw new java.io.IOException();
        }).yandexProfile();
        assertEquals("Саша",user.name); assertEquals("example",user.account); assertTrue(user.photo.isEmpty());
        DriveProfile fallback=new DiskApi(false,"test-token","test-device",(method,url,auth,type,data)->{
            if(url.startsWith("https://login.yandex.ru/")) throw new DiskApi.Error(403);
            return "{\"user\":{\"login\":\"disk-login\"}}".getBytes(StandardCharsets.UTF_8);
        }).yandexProfile();
        assertEquals("disk-login",fallback.account);
    }
    @Test public void receivesTokenWithoutCopyingCode() {
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        assertEquals(a.getString(R.string.ya_client),new YandexAuthOptions(a).getClientId());
        YandexLogin flow=new YandexLogin(a);
        ArrayList<String> values=new ArrayList<>();
        Intent reply=new Intent().putExtra("com.yandex.authsdk.EXTRA_TOKEN",new YandexAuthToken("test-only",3600L));
        flow.handle(Activity.RESULT_CANCELED,reply,values::add);
        flow.handle(Activity.RESULT_OK,null,values::add);
        flow.handle(Activity.RESULT_OK,new Intent(),values::add);
        assertTrue(values.isEmpty());
        flow.handle(Activity.RESULT_OK,reply,values::add);
        assertEquals(java.util.Collections.singletonList("test-only"),values);
        assertFalse(Cloud.syncing(a));
        assertFalse(DriveSync.prefs(a).contains("sealed"));
    }
}
