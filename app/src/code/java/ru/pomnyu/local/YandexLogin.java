package ru.pomnyu.local;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Base64;
import org.json.JSONObject;

final class YandexLogin {
    static final boolean NATIVE=false;
    static final String MESSAGE="Войдите в Яндекс, разрешите доступ и скопируйте одноразовый код. Вернитесь в «Помню» и вставьте код.";
    private static final String REDIRECT="https://oauth.yandex.ru/verification_code";
    private final MainActivity a;
    private final SharedPreferences p;
    YandexLogin(MainActivity activity) { a=activity; p=DriveSync.prefs(a); }
    void result(int result,Intent data) {}
    void start() {
        String registered=a.getString(R.string.ya_client);
        if(!"unset".equals(registered)) { openYandex(registered); return; }
        EditText field=a.field("Client ID",16); a.pad(field,24,12); field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setText(p.getString("client",""));
        new AlertDialog.Builder(a).setTitle("Яндекс OAuth")
            .setMessage("Укажите публичный Client ID приложения «Помню». Используйте один и тот же ID на всех телефонах.")
            .setView(field).setNegativeButton("Отмена",null).setPositiveButton("Войти",(d,n)->{
                String id=field.getText().toString().trim();
                if(!id.matches("[A-Za-z0-9_-]{16,80}")) { a.toast("Проверьте Client ID"); return; }
                openYandex(id);
            }).show();
    }
    private void openYandex(String id) {
        try {
            byte[] random=new byte[48]; new SecureRandom().nextBytes(random);
            String verifier=Base64.getUrlEncoder().withoutPadding().encodeToString(random);
            String challenge=Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256")
                .digest(verifier.getBytes(StandardCharsets.US_ASCII)));
            Uri uri=Uri.parse("https://oauth.yandex.ru/authorize").buildUpon()
                .appendQueryParameter("response_type","code").appendQueryParameter("client_id",id)
                .appendQueryParameter("redirect_uri",REDIRECT).appendQueryParameter("scope",DriveAuth.YA_SCOPE)
                .appendQueryParameter("force_confirm","yes").appendQueryParameter("code_challenge",challenge)
                .appendQueryParameter("code_challenge_method","S256")
                .appendQueryParameter("device_id",DriveSync.device(a)).appendQueryParameter("device_name","Помню Android").build();
            p.edit().putString("client",id).apply();
            a.startActivity(new Intent(Intent.ACTION_VIEW,uri));
            enterCode(id,verifier);
        } catch(Exception ex) { a.toast("Не удалось открыть вход Яндекса"); }
    }
    private void enterCode(String client,String verifier) {
        EditText field=a.field("Одноразовый код",18); field.setSingleLine(true); a.pad(field,24,12);
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        new AlertDialog.Builder(a).setTitle("Код Яндекса").setMessage("Вставьте одноразовый код со страницы Яндекса. Он действует 10 минут.")
            .setView(field).setNegativeButton("Отмена",null).setPositiveButton("Подключить",(d,n)->{
                String code=field.getText().toString().trim();
                if(code.isEmpty()) return;
                String body="grant_type=authorization_code&client_id="+Uri.encode(client)+"&code="+Uri.encode(code)
                    +"&code_verifier="+verifier+"&device_id="+DriveSync.device(a)+"&device_name=Pomnyu%20Android";
                a.toast("Подключаю Яндекс Диск…");
                Backup.io.execute(()->{
                    try {
                        byte[] bytes=DiskApi.request("POST","https://oauth.yandex.ru/token",null,
                            "application/x-www-form-urlencoded",body.getBytes(StandardCharsets.UTF_8));
                        JSONObject data=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
                        new DriveAuth(a).acceptYandex(data.getString("access_token"));
                    } catch(DiskApi.Error ex) {
                        String message=ex.status==400?"Код Яндекса не принят. Войдите ещё раз и используйте новый код":
                            ex.status==401||ex.status==403?"Яндекс не разрешил доступ. Проверьте права на папку приложения и информацию о Диске":
                            "Ошибка Яндекс Диска ("+ex.status+"). Попробуйте позже";
                        Backup.ui.post(()->a.toast(message));
                    } catch(Exception ex) { Backup.ui.post(()->a.toast("Не удалось проверить аккаунт Яндекса. Проверьте интернет и повторите вход")); }
                });
            }).show();
    }
}
