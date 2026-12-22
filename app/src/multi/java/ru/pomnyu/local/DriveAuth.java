package ru.pomnyu.local;

import android.accounts.*;
import android.app.*;
import android.content.*;
import android.security.keystore.*;
import com.google.android.gms.auth.api.identity.*;
import com.google.android.gms.common.api.Scope;
import com.google.android.gms.tasks.Tasks;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class DriveAuth extends DriveSession {
    static final int ACCOUNT=70, CONSENT=71;
    static final String APPDATA="https://www.googleapis.com/auth/drive.appdata";
    static final String YA_SCOPE="cloud_api:disk.app_folder cloud_api:disk.info";
    private final SharedPreferences p;
    DriveAuth(MainActivity activity) { super(activity); p=DriveSync.prefs(a); }

    void begin(boolean google) {
        new AlertDialog.Builder(a).setTitle(google?"Подключить Google Диск?":"Подключить Яндекс Диск?")
            .setMessage((google?"Выберите аккаунт Google.":YandexLogin.MESSAGE)+
                "\n\nПеред синхронизацией вы сможете проверить аккаунт. При конфликте сохраняется более поздняя правка.")
            .setNegativeButton("Отмена",null).setPositiveButton("Продолжить",(d,n)->{
                if(google) pickAccount(); else new YandexLogin(a).start();
            }).show();
    }
    private void pickAccount() {
        try {
            a.startActivityForResult(AccountManager.newChooseAccountIntent(null,null,new String[]{"com.google"},
                "Выберите аккаунт для «Помню»",null,null,null),ACCOUNT);
        } catch(Exception e) { a.toast("Для входа нужны сервисы Google Play"); }
    }
    static AuthorizationRequest request(String account) {
        return AuthorizationRequest.builder().setAccount(new Account(account,"com.google"))
            .setRequestedScopes(Collections.singletonList(new Scope(APPDATA))).build();
    }
    void result(int code,Intent data) {
        try {
            if(code==ACCOUNT) {
                String name=data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
                if(name==null || name.isEmpty()) return;
                p.edit().putString("pendingAccount",name).apply();
                Identity.getAuthorizationClient(a).authorize(request(name))
                    .addOnSuccessListener(this::check)
                    .addOnFailureListener(ex->googleError());
            } else if(code==CONSENT) {
                check(Identity.getAuthorizationClient(a).getAuthorizationResultFromIntent(data));
            }
        } catch(Exception e) { googleError(); }
    }
    private void googleError() {
        a.toast("Не удалось войти. Проверьте Google Play, доступ к Drive API и регистрацию Android-клиента");
    }
    private void check(AuthorizationResult result) {
        if(a.isFinishing()||a.isDestroyed()) return;
        try {
            if(result.hasResolution()) {
                a.startIntentSenderForResult(result.getPendingIntent().getIntentSender(),CONSENT,null,0,0,0);
                return;
            }
            String account=p.getString("pendingAccount","");
            if(account.isEmpty()||result.getAccessToken()==null||!result.getGrantedScopes().contains(APPDATA)) {
                googleError(); return;
            }
            confirmAccount(true,DriveProfile.plain(account),"");
        } catch(Exception e) { googleError(); }
    }

    static String token(Context c,boolean google) throws Exception {
        SharedPreferences p=DriveSync.prefs(c);
        if(google) {
            AuthorizationResult result=Tasks.await(Identity.getAuthorizationClient(c)
                .authorize(request(p.getString("account",""))),40,TimeUnit.SECONDS);
            if(result.hasResolution()||result.getAccessToken()==null||!result.getGrantedScopes().contains(APPDATA))
                throw new DiskApi.Error(401);
            return result.getAccessToken();
        }
        return yandexToken(c);
    }
}
