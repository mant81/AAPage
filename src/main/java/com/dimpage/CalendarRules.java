package com.dimpage;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class CalendarRules {
    private CalendarRules() {}
    static void bad(String text){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,text);}
    static String text(Object value,int length,boolean required){if(!(value instanceof String s)||s.length()>length||(required&&s.isBlank()))bad("일정 입력을 확인하세요.");return ((String)value).strip();}
    static int number(Object value,int min,int max){if(!(value instanceof Number n)||n.doubleValue()!=n.intValue()||n.intValue()<min||n.intValue()>max)bad("숫자 범위를 확인하세요.");return ((Number)value).intValue();}
    static ZoneId zone(Object value){String name=text(value,100,true);if(!ZoneId.getAvailableZoneIds().contains(name))bad("IANA 시간대를 선택하세요.");return ZoneId.of(name);}
    static LocalDate date(Object value){try{LocalDate d=LocalDate.parse(text(value,10,true));if(d.getYear()<1900||d.getYear()>2100)bad("날짜는 1900~2100년 범위입니다.");return d;}catch(DateTimeException e){bad("날짜 형식을 확인하세요.");return null;}}
    static LocalDateTime local(Object value){try{var dt=LocalDateTime.parse(text(value,30,true));date(dt.toLocalDate().toString());if(dt.getNano()!=0)bad("초 단위까지 입력하세요.");return dt;}catch(DateTimeException e){bad("시각 형식을 확인하세요.");return null;}}
    static ZonedDateTime direct(LocalDateTime value,ZoneId zone){if(zone.getRules().getValidOffsets(value).isEmpty())bad("선택한 시간대에 존재하지 않는 시각입니다. 다른 시각을 선택하세요.");return value.atZone(zone);}
    static Map<String,Object> normalize(Map<String,Object> input) {
        var value=new LinkedHashMap<>(input);ZoneId zone=zone(input.getOrDefault("timezone","Asia/Seoul"));
        boolean allDay=Boolean.TRUE.equals(input.get("allDay"));
        LocalDateTime start,end;
        if(allDay){start=date(input.get("startDate")).atStartOfDay();end=date(input.get("endDate")).atStartOfDay();}
        else{start=local(input.get("localStart"));end=local(input.get("localEnd"));}
        if(!end.isAfter(start)||Duration.between(start,end).compareTo(Duration.ofDays(31))>0)bad("종료는 시작 이후, 기간은 31일 이하여야 합니다.");
        var zonedStart=allDay?start.atZone(zone):direct(start,zone);var zonedEnd=allDay?end.atZone(zone):direct(end,zone);
        if(!zonedEnd.toInstant().isAfter(zonedStart.toInstant()))bad("종료 시각을 확인하세요.");
        value.put("title",text(input.getOrDefault("title","새 일정"),200,true));value.put("page",PageContent.id(input.get("page")));
        value.put("timezone",zone.getId());value.put("allDay",allDay);value.put("localStart",start.toString());value.put("localEnd",end.toString());
        value.put("startDate",start.toLocalDate().toString());value.put("endDate",end.toLocalDate().toString());value.put("start",zonedStart.toInstant().toString());value.put("end",zonedEnd.toInstant().toString());
        value.put("date",start.toLocalDate().toString());value.put("time",allDay?"":start.toLocalTime().toString());
        String frequency=text(input.getOrDefault("frequency","NONE"),10,true);if(!Set.of("NONE","DAILY","WEEKLY","MONTHLY").contains(frequency))bad("반복 유형을 확인하세요.");
        value.put("frequency",frequency);value.put("interval",number(input.getOrDefault("interval",1),1,365));
        int count=number(input.getOrDefault("count",0),0,1000);String until=text(input.getOrDefault("until",""),10,false);
        if(count>0&&!until.isEmpty())bad("반복 종료일과 횟수 중 하나만 선택하세요.");
        if(!until.isEmpty()&&date(until).isBefore(start.toLocalDate()))bad("반복 종료일은 시작 이후여야 합니다.");
        String first=text(input.getOrDefault("firstOccurrence",start.toLocalDate().toString()),10,true);
        if(period(value,date(first))<0||(!until.isEmpty()&&date(until).isBefore(date(first))))bad("반복 구간의 시작 발생을 확인하세요.");
        value.put("firstOccurrence",first);value.put("count",count);value.put("until",until);value.put("remindMinutes",number(input.getOrDefault("remindMinutes",-1),-1,10080));
        value.putIfAbsent("exceptions",new LinkedHashMap<String,Object>());return value;
    }
    static long period(Map<String,Object> event,LocalDate day) {
        LocalDate anchor=LocalDateTime.parse(event.get("localStart").toString()).toLocalDate();int interval=((Number)event.get("interval")).intValue();
        long amount=switch(event.get("frequency").toString()){case "DAILY"->ChronoUnit.DAYS.between(anchor,day);case "WEEKLY"->ChronoUnit.DAYS.between(anchor,day);case "MONTHLY"->ChronoUnit.MONTHS.between(YearMonth.from(anchor),YearMonth.from(day));default->day.equals(anchor)?0:-1;};
        if("WEEKLY".equals(event.get("frequency")))interval*=7;
        if(amount<0||amount%interval!=0)return -1;long index=amount/interval;
        return occurrenceDate(event,index).equals(day)?index:-1;
    }
    static LocalDate occurrenceDate(Map<String,Object> event,long index){LocalDate anchor=LocalDateTime.parse(event.get("localStart").toString()).toLocalDate();long steps=index*((Number)event.get("interval")).intValue();return switch(event.get("frequency").toString()){case "DAILY"->anchor.plusDays(steps);case "WEEKLY"->anchor.plusWeeks(steps);case "MONTHLY"->anchor.plusMonths(steps);default->anchor;};}
    static boolean member(Map<String,Object> event,LocalDate day) {
        long index=period(event,day);if(index<0||("NONE".equals(event.get("frequency"))&&index!=0))return false;
        int count=((Number)event.get("count")).intValue();String until=event.get("until").toString();
        long first=period(event,LocalDate.parse(Objects.toString(event.getOrDefault("firstOccurrence",event.get("startDate")))));
        return index>=first&&(count==0||index-first<count)&&(until.isEmpty()||!day.isAfter(LocalDate.parse(until)));
    }
    @SuppressWarnings("unchecked")
    static Map<String,Object> occurrence(Map<String,Object> event,LocalDate day) {
        if(!member(event,day))return null;
        var exceptions=(Map<String,Object>)event.getOrDefault("exceptions",Map.of());Object raw=exceptions.get(day.toString());
        Map<String,Object> source=event;
        if(raw instanceof Map<?,?> exception){if(Boolean.TRUE.equals(exception.get("cancelled")))return null;source=(Map<String,Object>)exception;}
        ZoneId zone=ZoneId.of(source.get("timezone").toString());LocalDateTime original=LocalDateTime.parse(event.get("localStart").toString());
        LocalDateTime start=LocalDateTime.parse(source.get("localStart").toString()),end=LocalDateTime.parse(source.get("localEnd").toString());
        if(source==event){long delta=ChronoUnit.DAYS.between(original.toLocalDate(),day);start=start.plusDays(delta);end=end.plusDays(delta);}
        ZonedDateTime a=start.atZone(zone),b=end.atZone(zone);if(!b.toInstant().isAfter(a.toInstant()))b=a.plus(Duration.between(start,end));
        var result=new LinkedHashMap<String,Object>(source);result.remove("exceptions");result.put("id",event.get("id"));result.put("revision",event.get("revision"));
        result.put("occurrence",day.toString());result.put("start",a.toInstant().toString());result.put("end",b.toInstant().toString());result.put("localStart",a.toLocalDateTime().toString());result.put("localEnd",b.toLocalDateTime().toString());
        result.put("startDate",a.toLocalDate().toString());result.put("endDate",b.toLocalDate().toString());return result;
    }
    static List<Map<String,Object>> expand(Map<String,Object> event,Instant from,Instant to) {
        ZoneId zone=ZoneId.of(event.get("timezone").toString());LocalDate anchor=LocalDateTime.parse(event.get("localStart").toString()).toLocalDate();LocalDate first=from.atZone(zone).toLocalDate().minusDays(32),last=to.atZone(zone).toLocalDate().plusDays(1);
        long amount=switch(event.get("frequency").toString()){case "DAILY"->ChronoUnit.DAYS.between(anchor,first);case "WEEKLY"->ChronoUnit.DAYS.between(anchor,first)/7;case "MONTHLY"->ChronoUnit.MONTHS.between(YearMonth.from(anchor),YearMonth.from(first));default->0;};
        long start=Math.max(0,amount/((Number)event.get("interval")).intValue()-1);var dates=new LinkedHashSet<LocalDate>();
        for(long i=start;i<start+500;i++){LocalDate day=occurrenceDate(event,i);if(day.isAfter(last))break;dates.add(day);if("NONE".equals(event.get("frequency")))break;}
        if(event.get("exceptions") instanceof Map<?,?> exceptions)for(Object key:exceptions.keySet())dates.add(LocalDate.parse(key.toString()));
        var result=new ArrayList<Map<String,Object>>();
        for(LocalDate day:dates){var occurrence=occurrence(event,day);if(occurrence!=null&&Instant.parse(occurrence.get("start").toString()).isBefore(to)&&Instant.parse(occurrence.get("end").toString()).isAfter(from))result.add(occurrence);}
        result.sort(Comparator.comparing(o->o.get("start").toString()));return result;
    }
}
