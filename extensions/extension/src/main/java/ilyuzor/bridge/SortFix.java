package ilyuzor.bridge;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Only changes the sorting of a single, date-bearing countdown list. */
public final class SortFix {
    public static List<?> countdown(List<?> entries,Object sort,boolean ascending,boolean completedLast) {
        try {
            if(entries==null||entries.isEmpty()||!(sort instanceof Enum)||!"COMPLETION_TIME".equals(((Enum<?>)sort).name()))return null;
            Class<?> type=entries.get(0).getClass();
            Field deadline=type.getField("i"),unlocked=type.getField("l"),id=type.getField("a"),category=type.getField("c"),cycle=type.getField("u");
            Object group=category.get(entries.get(0));
            if(group==null)return null;
            ArrayList<Row> rows=new ArrayList<>(entries.size());
            for(Object entry:entries){
                if(entry==null||entry.getClass()!=type||!group.equals(category.get(entry)))return null;
                Object end=deadline.get(entry), c=cycle.get(entry);
                if(!(end instanceof Comparable)||!(c instanceof Enum)||!"NONE".equals(((Enum<?>)c).name()))return null;
                rows.add(new Row(entry,(Comparable<Object>)end,unlocked.getBoolean(entry),id.getLong(entry)));
            }
            rows.sort((a,b)->{
                if(completedLast&&a.completed!=b.completed)return a.completed?1:-1;
                int order=ascending?a.date.compareTo(b.date):b.date.compareTo(a.date);
                return order!=0?order:Long.compare(a.id,b.id);
            });
            ArrayList<Object> result=new ArrayList<>(rows.size());
            for(Row r:rows)result.add(r.entry);
            return result;
        }catch(Throwable ignored){return null;}
    }
    private static final class Row {
        final Object entry;final Comparable<Object> date;final boolean completed;final long id;
        Row(Object entry,Comparable<Object> date,boolean completed,long id){this.entry=entry;this.date=date;this.completed=completed;this.id=id;}
    }
}
