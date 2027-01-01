package ilyuzor.bridge;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.JSONArray;
import org.json.JSONObject;
import java.lang.reflect.*;
import java.util.*;

final class NativeUlives {
    private static Class<?> c(String name) throws Exception {return Class.forName(name);}
    private static Class<?>[] ts(Object... types) throws Exception {
        Class<?>[] result=new Class<?>[types.length];
        for(int i=0;i<types.length;i++)result[i]=types[i] instanceof Class?(Class<?>)types[i]:c((String)types[i]);
        return result;
    }
    private static Object call(Object target,String method,Class<?>[] sig,Object... args) throws Exception {
        Class<?> type=target instanceof Class?(Class<?>)target:target.getClass();
        Method m=type.getMethod(method,sig);m.setAccessible(true);
        return m.invoke(target instanceof Class?null:target,args);
    }
    private static Object field(Object target,String name) throws Exception {
        Class<?> type=target instanceof Class?(Class<?>)target:target.getClass(); Field f=type.getField(name);f.setAccessible(true);return f.get(target instanceof Class?null:target);
    }
    private static Object create(String cls,Class<?>[] sig,Object... args) throws Exception {
        Constructor<?> ctor=c(cls).getConstructor(sig);ctor.setAccessible(true);return ctor.newInstance(args);
    }
    private static Object repo(String type) throws Exception {
        Object koin=call(c("kof"),"b",ts()); Object scope=field(field(koin,"c"),"v");
        Object key=call(c("of9"),"a",ts(Class.class),c(type));
        return call(scope,"b",ts("vj2","peb","r55"),key,null,null);
    }
    static long profile() throws Exception {
        return ((Number)call(repo("b59"),"i",ts())).longValue();
    }
    static boolean ready() {
        try {
            return profile()>0 && repo("ypb")!=null && repo("ys")!=null && repo("gi6")!=null;
        }catch(Throwable ignored){return false;}
    }
    private static JSONObject error(String code)throws Exception{return new JSONObject().put("error",code);}
    private static JSONObject id(long id)throws Exception{return new JSONObject().put("id",String.valueOf(id));}
    private static long n(Object x){return ((Number)x).longValue();}
    private static long parseId(JSONObject p,String key)throws Exception{
        String raw=p.getString(key);if(!raw.matches("[1-9][0-9]{0,17}"))throw new IllegalArgumentException("Invalid id");return Long.parseLong(raw);
    }
    private static String text(JSONObject p,String name,String fallback,int max)throws Exception{
        if(!p.has(name))return fallback;
        String s=p.getString(name);if(s.length()>max||("title".equals(name)&&s.trim().isEmpty()))throw new IllegalArgumentException("Invalid text");
        return "title".equals(name)?s.trim():s;
    }
    private static JSONArray query(Context ctx,String sql,String...args)throws Exception{
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase(ctx.getDatabasePath("ulives.db").getPath(),null,SQLiteDatabase.OPEN_READONLY);
            Cursor cursor=db.rawQuery(sql,args)){
            JSONArray rows=new JSONArray();
            while(cursor.moveToNext()&&rows.length()<100){
                JSONObject row=new JSONObject();
                for(int i=0;i<cursor.getColumnCount();i++){
                    String k=cursor.getColumnName(i);
                    if(cursor.isNull(i))row.put(k,JSONObject.NULL);
                    else if(cursor.getType(i)==Cursor.FIELD_TYPE_INTEGER)row.put(k,cursor.getLong(i));
                    else if(cursor.getType(i)==Cursor.FIELD_TYPE_FLOAT)row.put(k,cursor.getDouble(i));
                    else row.put(k,cursor.getString(i));
                }
                // Refuse to return arbitrarily large personal data.
                if(rows.toString().length()+row.toString().length()>30000)break;
                rows.put(row);
            }
            return rows;
        }
    }
    private static JSONObject row(Context ctx,String table,long profile,long id)throws Exception{
        String name="Task".equals(table)?"title":"name";
        JSONArray out=query(ctx,"SELECT id,"+name+" AS title,description FROM "+table+" WHERE profile_id=? AND id=?",
                String.valueOf(profile),String.valueOf(id));
        if(out.length()!=1)throw new IllegalStateException("Not found");
        return out.getJSONObject(0);
    }
    private static void verify(Context ctx,String table,long profile,long id,String title,String desc)throws Exception{
        JSONObject r=row(ctx,table,profile,id);
        if(!title.equals(r.getString("title")) || (desc!=null&&!desc.equals(r.optString("description",null))))throw new IllegalStateException("Native save not verified");
    }
    private interface Transaction {Object execute()throws Exception;}
    private static void transaction(Object repo,String getter,Transaction txn)throws Exception{
        Object db=call(repo,getter,ts());
        Object callback=Proxy.newProxyInstance(c("t55").getClassLoader(),new Class<?>[]{c("t55")},(o,m,args)->{
            if("f".equals(m.getName())){txn.execute();return field(c("bsd"),"a");}
            if("toString".equals(m.getName()))return "ULives bridge transaction";
            if("hashCode".equals(m.getName()))return System.identityHashCode(o);
            if("equals".equals(m.getName()))return o==args[0];
            throw new UnsupportedOperationException();
        });
        call(db,"z",ts("t55"),callback);
    }
    private static Object reward(boolean achievement)throws Exception{
        return call(c("qt9"),achievement?"a":"d",ts("qt9",long.class,String.class,List.class,List.class,int.class),
                field(c("rt9"),"Companion"),0L,"",Collections.emptyList(),Collections.emptyList(),0);
    }
    private static Object taskModel(long profile,String title,String description)throws Exception{
        return call(c("z0c"),"a",ts(long.class,String.class,String.class,String.class,Long.class,double.class,"qe9","rt9","hpb",boolean.class,String.class,"rhb"),
                profile,title,description,null,null,0d,null,reward(false),null,false,null,null);
    }
    private static Object taskCopy(Object old,String title,String desc)throws Exception{
        // Native model copy: all defaults retained except title and description.
        return call(c("a1c"),"a",ts("a1c",long.class,String.class,String.class,String.class,List.class,"ng7","ng7",Long.class,Long.class,List.class,"qe9","q3c",List.class,List.class,"rt9",int.class,int.class,int.class,"hpb",boolean.class,String.class,"rhb",int.class),
                old,0L,title,desc,null,null,null,null,null,null,null,null,null,null,null,null,0,0,0,null,false,null,null,268435455 & ~(4|8));
    }
    static JSONObject execute(Context ctx,long profile,String op,JSONObject p)throws Exception{
        if(profile!=profile())return error("active_profile_changed");
        if(!"1.14.6".equals(ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName))return error("unsupported_app_version");
        if(p.optLong("points",0)!=0||p.has("due_date"))return error("rewards_and_scheduling_not_supported_in_beta");
        String profileId=String.valueOf(profile);
        switch(op){
            case "tasks.list":
                return new JSONObject().put("tasks",query(ctx,"SELECT id,title,description,status FROM Task WHERE profile_id=? ORDER BY id DESC LIMIT 100",profileId));
            case "achievements.list":
                return new JSONObject().put("achievements",query(ctx,"SELECT id,name AS title,description,cycle_type,is_auto_unlock FROM Achievement WHERE profile_id=? ORDER BY id DESC LIMIT 100",profileId));
            case "shop.list":
                return new JSONObject().put("items",query(ctx,"SELECT id,name AS title,description FROM Item WHERE profile_id=? ORDER BY id DESC LIMIT 100",profileId))
                  .put("offers",query(ctx,"SELECT a.id,a.name AS title,a.description, i.item_id AS cost_item_id,i.quantity AS price,o.item_id AS reward_item_id FROM AcquisitionPath a LEFT JOIN InputGroupItem i ON a.input_group_id=i.group_id LEFT JOIN OutputGroup g ON g.acquisition_path_id=a.id LEFT JOIN PathOutput o ON o.output_group_id=g.id WHERE a.profile_id=? AND a.path_type='SHOP' ORDER BY a.id DESC LIMIT 100",profileId));
            case "tasks.create": {
                String title=text(p,"title",null,200),desc=text(p,"description",null,2000);
                if(title==null)return error("title_required");
                Object r=repo("ypb");
                long id=n(call(r,"B",ts("a1c",List.class),taskModel(profile,title,desc),Collections.emptyList()));
                verify(ctx,"Task",profile,id,title,desc);return id(id);
            }
            case "tasks.update": {
                long id=parseId(p,"id"); Object r=repo("ypb");
                JSONObject existing=row(ctx,"Task",profile,id);
                String title=text(p,"title",existing.getString("title"),200),desc=text(p,"description",existing.optString("description",null),2000);
                Object old=call(r,"U",ts(long.class,boolean.class),id,true);
                if(old==null||n(field(old,"b"))!=profile)return error("not_found");
                // Do not touch task periods, subtasks, reward values, or recurrence data.
                if(!((List<?>)field(old,"p")).isEmpty())return error("complex_task_edit_not_supported_in_beta");
                Object updated=taskCopy(old,title,desc);
                transaction(r,"O",()->call(r,"l1",ts("a1c"),updated));
                call(r,"u0",ts(long.class,String.class),id,"Bridge update");
                verify(ctx,"Task",profile,id,title,desc);return id(id);
            }
            case "tasks.complete": {
                long id=parseId(p,"id");Object r=repo("ypb");
                row(ctx,"Task",profile,id);Object task=call(r,"U",ts(long.class,boolean.class),id,true);
                if(task==null||n(field(task,"b"))!=profile)return error("not_found");
                if(Boolean.TRUE.equals(field(task,"z"))||field(task,"y")!=null||!((List<?>)field(task,"p")).isEmpty())return error("manual_completion_required");
                Object period=field(task,"r");if(period==null)return error("no_active_period");
                long pid=n(field(period,"a"));
                JSONArray status=query(ctx,"SELECT status FROM TaskPeriod WHERE id=? AND task_id=?",String.valueOf(pid),String.valueOf(id));
                if(status.length()!=1||!"PENDING".equals(status.getJSONObject(0).getString("status")))return error("not_pending");
                Object response=call(c("ypb"),"a",ts("ypb","a1c",long.class,boolean.class,int.class),r,task,pid,false,28);
                if(!Boolean.TRUE.equals(call(response,"a",ts())))return error("native_app_rejected_completion");
                JSONArray after=query(ctx,"SELECT status FROM TaskPeriod WHERE id=? AND task_id=?",String.valueOf(pid),String.valueOf(id));
                if(after.length()!=1||!"COMPLETED".equals(after.getJSONObject(0).getString("status")))return error("completion_not_verified");
                return id(id).put("period_id",String.valueOf(pid));
            }
            case "achievements.create":{
                String title=text(p,"title",null,200),desc=text(p,"description",null,2000);if(title==null)return error("title_required");
                Object r=repo("ys");
                long id=n(call(r,"j",ts(long.class,Long.class,String.class,String.class,String.class,boolean.class,boolean.class,"jb",List.class,"rt9","ng7",boolean.class,String.class,boolean.class),
                    profile,null,title,desc,null,false,true,field(c("jb"),"t"),Collections.emptyList(),reward(true),null,false,null,false));
                verify(ctx,"Achievement",profile,id,title,desc);return id(id);
            }
            case "achievements.update":{
                long id=parseId(p,"id");JSONObject existing=row(ctx,"Achievement",profile,id);
                String title=text(p,"title",existing.getString("title"),200),desc=text(p,"description",existing.optString("description",null),2000);
                Object r=repo("ys"),old=call(r,"B",ts(long.class,boolean.class),id,true);
                if(old==null||n(field(old,"b"))!=profile)return error("not_found");
                if(Boolean.TRUE.equals(field(old,"g"))||Boolean.TRUE.equals(field(old,"j"))||!((List<?>)field(old,"s")).isEmpty()||!"NONE".equals(((Enum<?>)field(old,"u")).name()))
                    return error("complex_achievement_edit_not_supported_in_beta");
                long out=n(call(r,"H",ts(long.class,long.class,Long.class,String.class,String.class,String.class,boolean.class,"jb",List.class,"rt9","ng7",boolean.class,boolean.class,String.class,boolean.class),
                    profile,id,field(old,"c"),title,desc,field(old,"f"),false,field(old,"u"),field(old,"s"),field(old,"t"),field(old,"i"),false,false,null,false));
                if(out<=0)return error("native_app_rejected_update");verify(ctx,"Achievement",profile,id,title,desc);return id(id);
            }
            case "shop.create":{
                String title=text(p,"title",null,200),desc=text(p,"description",null,2000); if(title==null||!p.has("price"))return error("title_and_price_required");
                long price=p.getLong("price");if(price<0||price>1000000)return error("invalid_price");
                Object r=repo("gi6"); List<?> costs=Collections.emptyList();
                if(price>0){
                    if(!p.has("currency_id"))return error("currency_id_required_use_shop_list");
                    long currency=parseId(p,"currency_id");
                    row(ctx,"Item",profile,currency);
                    Object item=call(r,"y",ts(Long.class,long.class,boolean.class,boolean.class),profile,currency,false,false);
                    costs=Collections.singletonList(create("wy5",ts(long.class,long.class,"hd6"),currency,price,item));
                }
                long item=n(call(r,"m",ts(Long.class,String.class,String.class,String.class,Long.class,"qi6","vm6",String.class),
                    profile,title,desc,"📦",null,null,field(c("um6"),"INSTANCE"),null));
                verify(ctx,"Item",profile,item,title,desc);
                try{
                    Object output=create("xt8",ts(long.class,long.class),item,1L);
                    Object group=create("no8",ts(long.class,double.class,List.class),0L,1d,Collections.singletonList(output));
                    long offer=n(call(r,"l",ts(Long.class,String.class,String.class,List.class,List.class,"kv"),
                        profile,title,desc,costs,Collections.singletonList(group),field(c("kv"),"t")));
                    if(query(ctx,"SELECT id FROM AcquisitionPath WHERE id=? AND profile_id=? AND path_type='SHOP'",String.valueOf(offer),profileId).length()!=1)
                        return error("shop_offer_not_verified").put("created_item_id",String.valueOf(item));
                    return id(item).put("offer_id",String.valueOf(offer));
                }catch(Throwable e){return error("item_created_offer_uncertain").put("created_item_id",String.valueOf(item));}
            }
            case "shop.update":{
                if(p.has("price"))return error("editing_offer_price_not_supported_in_beta");
                long id=parseId(p,"id");JSONObject existing=row(ctx,"Item",profile,id);
                Object r=repo("gi6"),item=call(r,"y",ts(Long.class,long.class,boolean.class,boolean.class),profile,id,true,false);
                if(item==null||n(field(item,"b"))!=profile)return error("not_found");
                String title=text(p,"title",existing.getString("title"),200),desc=text(p,"description",existing.optString("description",null),2000);
                Object nativeUpdate=create("vl",ts("gi6",long.class,long.class,"qi6",String.class,String.class,String.class,String.class,Long.class,"vm6"),
                    r,profile,id,field(item,"m"),title,desc,field(item,"e"),field(item,"f"),field(item,"i"),field(item,"l"));
                call(call(r,"t",ts()),"z",ts("t55"),nativeUpdate);
                verify(ctx,"Item",profile,id,title,desc);return id(id);
            }
            default:return error("unsupported_operation");
        }
    }
}
