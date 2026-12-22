package ru.pomnyu.local;

import java.time.*;

public class WhenTest {
    private static final LocalDateTime NOW=LocalDateTime.of(2026,12,15,16,30);
    private static int count;
    static void check(String input,String title,String date,int repeat) {
        When w=When.parse(input,NOW);
        if(!title.equals(w.text)||!date.equals(String.valueOf(w.due))||repeat!=w.repeat)
            throw new AssertionError(input+" -> "+w.text+" @ "+w.due+" x "+w.repeat);
        count++;
    }
    static void next(String from,int r,int anchor,String expected) {
        LocalDateTime d=LocalDateTime.parse(from);
        if(!When.next(d,r,anchor,d).toString().equals(expected)) throw new AssertionError(from);
        count++;
    }
    public static void main(String[] args) {
        check("напомни завтра в семь вечера позвонить маме","Позвонить маме","2026-12-16T19:00",0);
        check("через пятнадцать минут и выключить чайник","Выключить чайник","2026-12-15T16:45",0);
        check("каждый день в девять утра пить воду","Пить воду","2026-12-16T09:00",1);
        check("Через полчаса открыть окно","Открыть окно","2026-12-15T17:00",0);
        check("в пятницу в 10:15 купить билеты","Купить билеты","2026-12-18T10:15",0);
        check("встреча во вторник в восемь","Встреча","2026-12-22T08:00",0);
        check("купить два яблока","Купить два яблока","null",0);
        check("Завтра в восемнадцать тридцать заехать домой","Заехать домой","2026-12-16T18:30",0);
        check("Напомни мне через два часа сделать перерыв","Сделать перерыв","2026-12-15T18:30",0);
        check("каждую среду в 9 бассейн","Бассейн","2026-12-16T09:00",3);
        check("по будням в 07:30 зарядка","Зарядка","2026-12-16T07:30",2);
        check("15 января в 12 обед","Обед","2027-01-15T12:00",0);
        check("послезавтра вечером в семь кино","Кино","2026-12-17T19:00",0);
        check("в 25:99 ошибка","В 25:99 ошибка","null",0);
        check("в 21:00 сон","Сон","2026-12-15T21:00",0);
        check("через неделю в полдень обед","Обед","2026-12-22T12:00",0);
        check("напомни на завтра в полвосьмого вечера купить молоко","Купить молоко","2026-12-16T19:30",0);
        check("на послезавтра в половине четвёртого дня запись","Запись","2026-12-17T15:30",0);
        check("проверить почту через час двадцать минут","Проверить почту","2026-12-15T17:50",0);
        check("через полтора часа вернуться","Вернуться","2026-12-15T18:00",0);
        check("Восемь вечера картошка","Картошка","2026-12-15T20:00",0);
        check("8 вечера, картошка","Картошка","2026-12-15T20:00",0);
        check("пять тридцать вечера забрать заказ","Забрать заказ","2026-12-15T17:30",0);
        check("завтра восемь утра завтрак","Завтрак","2026-12-16T08:00",0);
        check("купить восемь картофелин","Купить восемь картофелин","null",0);
        check("восемь утра зарядка","Зарядка","2026-12-15T08:00",0);
        check("по понедельникам, средам и пятницам в восемь вечера бассейн","Бассейн","2026-12-16T20:00",6);
        check("по вторникам и четвергам в семь утра зарядка","Зарядка","2026-12-17T07:00",6);
        check("по воскресеньям в 12 обед","Обед","2026-12-20T12:00",6);
        int mwf=1|4|16;
        LocalDateTime fri=LocalDateTime.parse("2026-12-18T20:00");
        if(!When.next(fri,6,18,mwf,fri).equals(fri.plusDays(3))) throw new AssertionError("weekend");
        if(!When.next(fri,6,18,mwf,fri.plusDays(5)).equals(fri.plusDays(7))) throw new AssertionError("missed days");
        if(!When.selected(NOW,mwf).equals(NOW.plusDays(1))) throw new AssertionError("first day");
        count+=3;
        next("2026-12-18T09:00",2,18,"2026-12-21T09:00");
        next("2027-01-31T12:00",4,31,"2027-02-28T12:00");
        next("2027-02-28T12:00",4,31,"2027-03-31T12:00");
        next("2028-02-29T12:00",5,29,"2029-02-28T12:00");
        System.out.println("OK: "+count+" cases");
    }
}
