package ru.pomnyu.local;

import android.content.Intent;
import com.yandex.authsdk.*;

final class YandexLogin {
    static final boolean NATIVE=true;
    static final String MESSAGE="Выберите аккаунт Яндекса и разрешите доступ к папке приложения и информации о Диске. Имя, логин и фото помогут проверить, какой аккаунт выбран.";
    private final MainActivity a;
    YandexLogin(MainActivity activity) { a=activity; }
    private YandexAuthSdkContract contract() {
        return YandexAuthSdk.create(new YandexAuthOptions(a)).getContract();
    }
    void start() {
        try {
            a.startActivityForResult(contract().createIntent(a,new YandexAuthLoginOptions()),DriveAuth.YANDEX);
        } catch(RuntimeException ex) {
            a.toast("Не удалось открыть вход в Яндекс. Проверьте браузер и приложения Яндекса");
        }
    }
    void result(int code,Intent data) {
        handle(code,data,token->{
            a.toast("Проверяю аккаунт Яндекса…");
            Backup.io.execute(()->new DriveAuth(a).acceptYandex(token));
        });
    }
    void handle(int code,Intent data,java.util.function.Consumer<String> verified) {
        try {
            YandexAuthResult result=contract().parseResult(code,data);
            if(result instanceof YandexAuthResult.Success) {
                String token=((YandexAuthResult.Success)result).getToken().getValue();
                if(token==null || token.isEmpty()) { failed(); return; }
                verified.accept(token);
            } else if(result instanceof YandexAuthResult.Failure) failed();
        } catch(RuntimeException ex) { failed(); }
    }
    private void failed() { a.toast("Яндекс не подтвердил вход. Повторите попытку"); }
}
