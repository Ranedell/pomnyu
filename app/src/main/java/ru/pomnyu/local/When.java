package ru.pomnyu.local;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.*;

final class When {
    static final String[] REPEATS = {"Без повтора","Каждый день","По будням","Каждую неделю","Каждый месяц","Каждый год","По дням недели"};
    static final int CUSTOM=6;
    static final String[] SHORT_DAYS={"Пн","Вт","Ср","Чт","Пт","Сб","Вс"};
    static String repeatLabel(int repeat,int days) {
        if(repeat!=CUSTOM || days==0) return REPEATS[repeat];
        StringJoiner names=new StringJoiner(", ");
        for(int n=0;n<7;n++) if((days & (1<<n))!=0) names.add(SHORT_DAYS[n]);
        return names.toString();
    }
    static int bit(LocalDateTime date) { return 1<<(date.getDayOfWeek().getValue()-1); }
    static LocalDateTime selected(LocalDateTime time,int days) {
        if(days<1||days>127) throw new IllegalArgumentException("Invalid days");
        while((bit(time)&days)==0) time=time.plusDays(1);
        return time;
    }
    private static final String[] DAYS = {"понедельник","вторник","среда","четверг","пятница","суббота","воскресенье"};
    private static final String[] PLURAL_DAYS={"понедельникам","вторникам","средам","четвергам","пятницам","субботам","воскресеньям"};
    private static final String WEEKDAY="(?:"+String.join("|",PLURAL_DAYS)+")";
    private static final Pattern WEEKDAYS=rule("по "+WEEKDAY+"(?:(?:, *| )(?:и )?(?:по )?"+WEEKDAY+"){0,6}");
    private static final String[] MONTHS = "января февраля марта апреля мая июня июля августа сентября октября ноября декабря".split(" ");
    private static final String[] SMALL = "ноль один два три четыре пять шесть семь восемь девять десять одиннадцать двенадцать тринадцать четырнадцать пятнадцать шестнадцать семнадцать восемнадцать девятнадцать".split(" ");
    private static final String[] TENS = {"двадцать","тридцать","сорок","пятьдесят"};
    private static final String NUM = "(?:\\d{1,2}|(?:"+String.join("|",TENS)+")(?: (?:"+String.join("|",SMALL)+"))?|"+String.join("|",SMALL)+"|одну|одна|две)";
    private static final String DAY = "(понедельник|вторник|сред[ау]|четверг|пятниц[ау]|суббот[ау]|воскресенье)";
    private static Pattern rule(String s) {
        return Pattern.compile("(?<![а-яёa-z0-9])(?:"+s+")(?![а-яёa-z0-9])", Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
    }
    private static final Pattern REPEAT = rule("каждый день|ежедневно|по будням|каждую неделю|еженедельно|каждый месяц|ежемесячно|каждый год|ежегодно");
    private static final Pattern OFFSET = rule("через (?:полчаса|полтора часа|(?:("+NUM+") )?(минут[ыуа]?|час(?:а|ов)?|день|дня|дней|недел[юиь]))");
    private static final Pattern DATE = rule("(?:на )?(?:сегодня|завтра|послезавтра)|(?:(в|во|на|каждую|каждый|каждое) )?"+DAY);
    private static final Pattern MONTH = rule("(?:на )?(\\d{1,2}) ("+String.join("|",MONTHS)+")");
    private static final Pattern HALF = rule("(?:в )?(?:пол(?:овина|овине)? ?)(первого|второго|третьего|четвертого|четвёртого|пятого|шестого|седьмого|восьмого|девятого|десятого|одиннадцатого|двенадцатого)(?: (утра|вечера|ночи|дня))?");
    private static final Pattern EXTRA_MINUTES = rule("^("+NUM+") минут[ыуа]?");
    private static final Pattern CLOCK = rule("(?:(?:в|на) )?([01]?\\d|2[0-3]):([0-5]\\d)|(?:в|на) ("+NUM+"|час)(?: (?:часа|часов))?(?: ("+NUM+")(?: минут[ыуа]?)?)?(?: (утра|вечера|ночи|дня))?");
    // Without a preposition require a time of day, so quantities remain in the title.
    private static final Pattern BARE_CLOCK = rule("("+NUM+"|час)(?: (?:часа|часов))?(?: ("+NUM+")(?: минут[ыуа]?)?)? (утра|вечера|ночи|дня)");
    private static final Pattern PERIOD = rule("утром|вечером|дн[её]м|ночью|в полдень|в полночь");
    private static final Pattern COMMAND = rule("^(?:пожалуйста[, ]+)?(?:напомни(?:ть)?|напоминай|поставь напоминание|создай задачу)(?: мне)?");
    String text;
    LocalDateTime due;
    int repeat,days;
    private static int number(String value) {
        if(value==null || value.equals("час") || value.equals("одну") || value.equals("одна")) return 1;
        if(value.equals("две")) return 2;
        if(Character.isDigit(value.charAt(0))) return Integer.parseInt(value);
        int space=value.indexOf(' ');
        if(space>0) return number(value.substring(0,space))+number(value.substring(space+1));
        int index=Arrays.asList(SMALL).indexOf(value);
        return index>=0?index:(Arrays.asList(TENS).indexOf(value)+2)*10;
    }
    private static String remove(String s, Matcher m) {
        return (s.substring(0,m.start())+" "+s.substring(m.end())).trim().replaceAll("\\s+"," ");
    }
    static String capital(String s) {
        return s.isEmpty()?s:Character.toUpperCase(s.charAt(0))+s.substring(1);
    }
    static When parse(String input, LocalDateTime now) {
        When out=new When();
        String s=COMMAND.matcher(input.trim().replaceAll("\\s+"," ")).replaceFirst("").trim();
        Matcher m=REPEAT.matcher(s);
        if(m.find()) {
            String r=m.group().toLowerCase(Locale.ROOT);
            out.repeat=r.contains("будням")?2:r.contains("недел")?3:r.contains("мес")?4:r.contains("год")?5:1;
            s=remove(s,m);
        }
        m=WEEKDAYS.matcher(s);
        if(out.repeat==0&&m.find()) {
            String spoken=lower(m.group());
            for(int n=0;n<7;n++) if(spoken.contains(PLURAL_DAYS[n])) out.days|=1<<n;
            out.repeat=CUSTOM;
            s=remove(s,m);
        }
        LocalDate day=now.toLocalDate();
        LocalTime time=null;
        boolean fixed=false, relative=false;
        int weekDay=0;
        m=OFFSET.matcher(s);
        if(m.find()) {
            int n=number(lower(m.group(1)));
            String unit=lower(m.group(2));
            if(unit==null || unit.startsWith("мин") || unit.startsWith("час")) {
                int minutes=unit==null?(lower(m.group()).endsWith("полчаса")?30:90):unit.startsWith("час")?60*n:n;
                if(unit!=null && unit.startsWith("час")) {
                    Matcher extra=EXTRA_MINUTES.matcher(s.substring(m.end()).trim());
                    if(extra.find()) {
                        minutes+=number(lower(extra.group(1)));
                        s=s.substring(0,m.end())+" "+extra.replaceFirst("");
                    }
                }
                out.due=now.plusMinutes(minutes).withNano(0);
                relative=true;
            } else {
                day=day.plusDays(unit.startsWith("нед")?7*n:n);
                fixed=true;
            }
            s=remove(s,m);
        }
        m=DATE.matcher(s);
        if(!relative && m.find()) {
            if(m.group(2)!=null) {
                String d=lower(m.group(2)).replaceFirst("у$","а");
                weekDay=Arrays.asList(DAYS).indexOf(d)+1;
                day=day.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(weekDay)));
                if(m.group(1)!=null && lower(m.group(1)).startsWith("кажд")) out.repeat=3;
            } else if(lower(m.group()).endsWith("завтра")) day=day.plusDays(lower(m.group()).contains("после")?2:1);
            fixed=true;
            s=remove(s,m);
        }
        m=MONTH.matcher(s);
        if(!relative && m.find()) {
            try {
                MonthDay md=MonthDay.of(Arrays.asList(MONTHS).indexOf(lower(m.group(2)))+1,number(m.group(1)));
                day=md.atYear(day.getYear());
                if(day.isBefore(now.toLocalDate())) day=md.atYear(day.getYear()+1);
                fixed=true;
                s=remove(s,m);
            } catch(DateTimeException ignored) {}
        }
        m=HALF.matcher(s);
        if(!relative && m.find()) {
            int h=Arrays.asList("первого второго третьего четвертого пятого шестого седьмого восьмого девятого десятого одиннадцатого двенадцатого".split(" ")).indexOf(lower(m.group(1)).replace('ё','е'));
            if("вечера".equals(lower(m.group(2)))||"дня".equals(lower(m.group(2)))) h+=12;
            time=LocalTime.of(h,30);
            s=remove(s,m);
        }
        m=CLOCK.matcher(s);
        if(!relative && time==null && m.find() && (m.end()==s.length() || s.charAt(m.end())!=':')) {
            int h=number(lower(m.group(1)!=null?m.group(1):m.group(3)));
            int min=m.group(2)!=null?number(m.group(2)):m.group(4)!=null?number(lower(m.group(4))):0;
            String part=lower(m.group(5));
            if(("вечера".equals(part)||"дня".equals(part)) && h<12) h+=12;
            if(("ночи".equals(part)||"утра".equals(part)) && h==12) h=0;
            if(h<24 && min<60) {
                time=LocalTime.of(h,min);
                s=remove(s,m);
            }
        }
        m=BARE_CLOCK.matcher(s);
        if(!relative && time==null && m.find()) {
            int hour=number(lower(m.group(1))), minute=m.group(2)==null?0:number(lower(m.group(2)));
            String part=lower(m.group(3));
            if(hour>=1 && hour<=12 && minute<60) {
                if(("вечера".equals(part)||"дня".equals(part)) && hour<12) hour+=12;
                if(("ночи".equals(part)||"утра".equals(part)) && hour==12) hour=0;
                time=LocalTime.of(hour,minute);
                s=remove(s,m);
                if(!fixed && out.repeat==0) fixed=true;
            }
        }
        m=PERIOD.matcher(s);
        if(!relative && m.find()) {
            String p=lower(m.group());
            if(time==null) time=LocalTime.of(p.startsWith("ут")?9:p.startsWith("веч")?19:p.startsWith("д")?14:p.endsWith("полдень")?12:0,0);
            else if((p.startsWith("веч")||p.startsWith("д")) && time.getHour()<12) time=time.plusHours(12);
            s=remove(s,m);
        }
        if(!relative && (time!=null||fixed||out.repeat>0)) {
            if(time==null) time=day.equals(now.toLocalDate())?now.plusHours(1).toLocalTime().withSecond(0).withNano(0):LocalTime.of(9,0);
            out.due=day.atTime(time);
            if(!out.due.isAfter(now) && (!fixed || weekDay>0)) out.due=out.due.plusDays(weekDay>0?7:1);
            if(out.repeat==2) out.due=weekday(out.due);
            if(out.repeat==CUSTOM) out.due=selected(out.due,out.days);
        }
        if(out.due!=null) s=s.replaceFirst("^[, .!–—-]*(?:и )?","").replaceFirst("[, –—-]+$","");
        out.text=capital(s.trim());
        return out;
    }
    private static String lower(String s) { return s==null?null:s.toLowerCase(Locale.ROOT); }
    private static LocalDateTime weekday(LocalDateTime t) {
        while(t.getDayOfWeek().getValue()>5) t=t.plusDays(1);
        return t;
    }
    static LocalDateTime next(LocalDateTime t,int repeat,int anchorDay,LocalDateTime now) {
        return next(t,repeat,anchorDay,0,now);
    }
    static LocalDateTime next(LocalDateTime t,int repeat,int anchorDay,int days,LocalDateTime now) {
        if(repeat==CUSTOM) {
            LocalDateTime candidate=t.plusDays(1);
            if(candidate.isBefore(now)) candidate=now.toLocalDate().atTime(t.toLocalTime());
            if(!candidate.isAfter(now)) candidate=candidate.plusDays(1);
            return selected(candidate,days);
        }
        do {
            switch(repeat) {
                case 1: t=t.plusDays(1); break;
                case 2: t=weekday(t.plusDays(1)); break;
                case 3: t=t.plusWeeks(1); break;
                case 4: case 5:
                    t=repeat==4?t.plusMonths(1):t.plusYears(1);
                    t=t.withDayOfMonth(Math.min(anchorDay,t.toLocalDate().lengthOfMonth()));
                    break;
                default: return null;
            }
        } while(!t.isAfter(now));
        return t;
    }
}
