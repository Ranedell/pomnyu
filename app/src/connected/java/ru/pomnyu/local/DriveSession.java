package ru.pomnyu.local;

import android.content.*;
import android.security.keystore.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

class DriveSession {
    static final int YANDEX=72;
    private static final String KEY="pomnyu.drive.yandex";
    final MainActivity a;
    DriveSession(MainActivity activity) { a=activity; }

    private static SecretKey key() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore"); store.load(null);
        if(store.containsAlias(KEY)) return (SecretKey)store.getKey(KEY,null);
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return gen.generateKey();
    }
    private static String seal(String token) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key());
        return Base64.getEncoder().encodeToString(cipher.getIV())+"."+
            Base64.getEncoder().encodeToString(cipher.doFinal(token.getBytes(StandardCharsets.UTF_8)));
    }
    static String yandexToken(Context c) throws Exception {
        SharedPreferences p=DriveSync.prefs(c);
        String value=p.getString("sealed","");
        int dot=value.indexOf('.');
        if(dot<0) throw new DiskApi.Error(401);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.getDecoder().decode(value.substring(0,dot))));
        return new String(cipher.doFinal(Base64.getDecoder().decode(value.substring(dot+1))),StandardCharsets.UTF_8);
    }

    void confirmAccount(boolean google,DriveProfile profile,String sealed) {
        if(a.isDestroyed()||a.isFinishing()||!DriveSync.active(a).isEmpty()) return;
        String extra=Backup.target(a).isEmpty()?"":"\n\nАвтокопия в ранее выбранный файл также останется включена.";
        android.widget.LinearLayout body=a.box(false); a.pad(body,20,12);
        a.add(body,profile.card(a,google),Ui.FILL,Ui.WRAP);
        a.gap(body,14);
        a.add(body,a.label("Задачи, заметки и списки будут объединены с записями этого аккаунта. Для изображений нужно отдельное согласие. Изменения и удаления передаются между устройствами. Файлы на диске хранятся без пароля."+extra,15,a.INK,false),Ui.FILL,Ui.WRAP);
        new Prompt(a).setTitle("Включить синхронизацию?")
            .setView(body)
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Включить",(d,n)->{
                if(DriveSync.active(a).isEmpty()) DriveSync.connect(a,google,profile,sealed);
            }).show();
    }
    // Called on the I/O executor. No upload until the user confirms the account.
    void acceptYandex(String token) {
        try {
            DriveProfile profile=new DiskApi(false,token,DriveSync.device(a),DiskApi::request).yandexProfile();
            String sealed=seal(token);
            Backup.ui.post(()->confirmAccount(false,profile,sealed));
        } catch(DiskApi.Error ex) {
            Backup.ui.post(()->a.toast(ex.status==401||ex.status==403?
                "Нет доступа к информации о Яндекс Диске. Проверьте разрешения":
                "Ошибка Яндекс Диска ("+ex.status+"). Попробуйте позже"));
        } catch(Exception ex) {
            Backup.ui.post(()->a.toast("Не удалось проверить аккаунт Яндекса. Проверьте интернет и повторите вход"));
        }
    }
}
