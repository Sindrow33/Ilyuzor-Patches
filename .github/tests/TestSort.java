import java.util.*;
import ilyuzor.bridge.SortFix;
public class TestSort {
 enum Sort{NAME,COMPLETION_TIME} enum Cycle{NONE,REPEAT}
 public static class Row {
  public final Long c; public final long a; public final Integer i; public final boolean l; public final Cycle u;
  Row(long id,int date,boolean done){a=id;i=date;l=done;c=9L;u=Cycle.NONE;}
 }
 public static void main(String[] args) {
  Row jan=new Row(47,1,false),apr=new Row(48,4,false),feb=new Row(49,2,false),mar=new Row(50,3,false),done=new Row(51,0,true);
  List<Row> rows=Arrays.asList(jan,apr,feb,mar);
  if(!SortFix.countdown(rows,Sort.COMPLETION_TIME,true,false).equals(Arrays.asList(jan,feb,mar,apr)))throw new AssertionError("ascending");
  if(!SortFix.countdown(rows,Sort.COMPLETION_TIME,false,false).equals(Arrays.asList(apr,mar,feb,jan)))throw new AssertionError("descending");
  if(!SortFix.countdown(Arrays.asList(done,apr,jan),Sort.COMPLETION_TIME,true,true).equals(Arrays.asList(jan,apr,done)))throw new AssertionError("completed-last");
  if(SortFix.countdown(rows,Sort.NAME,true,false)!=null)throw new AssertionError("other mode");
  System.out.println("PASS: ascending, descending, completed last, untouched other modes");
 }
}
