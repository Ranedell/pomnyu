package ru.pomnyu.local;

import android.content.Context;

final class DriveAuth extends DriveSession {
    DriveAuth(MainActivity activity) { super(activity); }
    void begin(boolean google) {
        if(google) throw new IllegalArgumentException();
        new YandexLogin(a).start();
    }
    static String token(Context c,boolean google) throws Exception {
        if(google || !"yandex".equals(DriveSync.active(c))) throw new DiskApi.Error(401);
        return yandexToken(c);
    }
}
