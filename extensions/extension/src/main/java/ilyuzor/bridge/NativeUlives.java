package ilyuzor.bridge;

import android.content.Context;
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
    static String themeMode(){
        try{return (String)call(field(field(repo("n51"),"a"),"a"),"h",ts(String.class,String.class),"themeMode","SYSTEM");}catch(Throwable ignored){return "SYSTEM";}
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
    /**
     * All bridge reads must use the app's own pooled SQL driver. A second Android SQLite
     * connection to its bundled SQLite WAL caused process-level native SIGBUS failures.
     * This method only receives constant read-only SQL from bridge code, never remote SQL.
     */
    static JSONArray query(Context ctx,String sql,String...args)throws Exception{
        if(sql==null||!sql.trim().startsWith("SELECT ")||sql.indexOf(';')>=0)
            throw new IllegalArgumentException("bridge_query_must_be_read_only");
        Object repository=repo("ys"),db=call(repository,"q",ts());
        // SQLDelight queries from the same existing application database/connection pool.
        Object queryGroup=field(field(db,"q"),"t"),driver=field(queryGroup,"q");
        Class<?> fn=c("t55"), nativeType=c("androidx.sqlite.driver.bundled.BundledSQLiteStatementKt");
        if(!c("s4b").isInstance(driver))throw new IllegalStateException("native_sql_driver_unavailable");
        Method columnName=nativeType.getDeclaredMethod("nativeGetColumnName",long.class,int.class);
        columnName.setAccessible(true);
        Method columnCount=nativeType.getDeclaredMethod("nativeGetColumnCount",long.class);
        columnCount.setAccessible(true);
        Method columnType=nativeType.getDeclaredMethod("nativeGetColumnType",long.class,int.class);
        columnType.setAccessible(true);
        Object mapper=Proxy.newProxyInstance(fn.getClassLoader(),new Class<?>[]{fn},(self,m,values)->{
            if(!"f".equals(m.getName()))return callbackObjectMethod(self,m,values,"Read-only bridge mapper");
            Object cursor=values[0],statement=field(cursor,"a");
            // Column metadata and types are read from the same native statement while the
            // SQLDelight driver owns it; the bridge does not close or retain the statement.
            call(statement,"j",ts());
            long pointer=n(field(statement,"q"));
            int columns=((Number)columnCount.invoke(null,pointer)).intValue();
            if(columns<0||columns>100)throw new IllegalStateException("unsupported_column_count");
            String[] names=new String[columns];
            for(int i=0;i<columns;i++)names[i]=(String)columnName.invoke(null,pointer,i);
            JSONArray rows=new JSONArray();
            while(rows.length()<100&&Boolean.TRUE.equals(call(call(cursor,"e",ts()),"getValue",ts()))){
                JSONObject row=new JSONObject();
                for(int i=0;i<columns;i++){
                    int type=((Number)columnType.invoke(null,pointer,i)).intValue();
                    Object value;
                    switch(type){
                        case 5: value=JSONObject.NULL;break;
                        case 1: value=call(cursor,"c",ts(int.class),i);break;
                        case 2: value=call(cursor,"b",ts(int.class),i);break;
                        case 3: value=call(cursor,"d",ts(int.class),i);break;
                        default: throw new IllegalStateException("unsupported_column_type");
                    }
                    row.put(names[i],value==null?JSONObject.NULL:value);
                }
                if(rows.toString().length()+row.toString().length()>30000)break;
                rows.put(row);
            }
            return create("x99",ts(Object.class),rows);
        });
        Object binder=Proxy.newProxyInstance(fn.getClassLoader(),new Class<?>[]{fn},(self,m,values)->{
            if(!"f".equals(m.getName()))return callbackObjectMethod(self,m,values,"Read-only bridge binder");
            for(int i=0;i<args.length;i++)call(values[0],"b",ts(int.class,String.class),i,args[i]);
            return field(c("bsd"),"a");
        });
        Object answer=call(driver,"R",ts(Integer.class,String.class,"t55",int.class,"t55"),null,sql,mapper,args.length,binder);
        Object result=call(answer,"getValue",ts());
        if(!(result instanceof JSONArray))throw new IllegalStateException("unexpected_native_query_result");
        return (JSONArray)result;
    }
    private static Object callbackObjectMethod(Object self,Method method,Object[] args,String name){
        if("toString".equals(method.getName()))return name;
        if("hashCode".equals(method.getName()))return System.identityHashCode(self);
        if("equals".equals(method.getName()))return self==args[0];
        throw new UnsupportedOperationException();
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
    private static int rewardN(JSONObject j,String key,int fallback)throws Exception {
        if(!j.has(key))return fallback;Object v=j.get(key);if(!(v instanceof Number))throw new IllegalArgumentException("invalid_reward_number");
        long n=((Number)v).longValue();if(n<(key.equals("amount")?-1000000:0)||n>1000000||((Number)v).doubleValue()!=n)throw new IllegalArgumentException("invalid_reward_number");return (int)n;
    }
    private static Object rewardModel(Context ctx,long profile,JSONArray specs,boolean achievement,long sourceId,long entityId,String description)throws Exception {
        if(specs==null||specs.length()>32)throw new IllegalArgumentException("invalid_rewards");
        List<Object> exp=new ArrayList<>(),items=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<specs.length();i++){
            JSONObject v=specs.getJSONObject(i);String type=v.getString("type");long id=parseId(v,"id");
            int amount=rewardN(v,"amount",0),variance=rewardN(v,"variance",0);
            if(amount==0||variance>Math.abs(amount)||!seen.add(type+":"+id))throw new IllegalArgumentException("invalid_or_duplicate_reward");
            if("ITEM".equals(type)){
                row(ctx,"Item",profile,id);Object item=call(repo("gi6"),"y",ts(Long.class,long.class,boolean.class,boolean.class),profile,id,false,false);
                if(item==null||n(field(item,"b"))!=profile)throw new IllegalArgumentException("reward_item_not_found");
                items.add(create("tl6",ts("hd6",int.class,int.class,String.class),item,amount,variance,"item"));
            }else if("EXPERIENCE".equals(type)){
                row(ctx,"Attribute",profile,id);Map<?,?> attr=(Map<?,?>)call(repo("hf1"),"e",ts(long.class,Set.class),profile,Collections.singleton(id));Object x=attr.get(id);
                if(x==null||n(field(x,"a"))!=id)throw new IllegalArgumentException("reward_attribute_not_found");
                exp.add(create("tc4",ts("x91",int.class,int.class,String.class),x,amount,variance,"exp"));
            }else throw new IllegalArgumentException("invalid_reward_type");
        }
        return create("rt9",ts(long.class,"iv9",long.class,String.class,"ng7",List.class,List.class),sourceId,field(c("iv9"),achievement?"v":"t"),entityId,description==null?"":description,call(c("t1g"),"n",ts()),exp,items);
    }
    private static JSONArray readRewardSpecs(Context ctx,long entityId,boolean achievement)throws Exception {
        return query(ctx,"SELECT r.reward_type AS type,CASE WHEN r.reward_type='ITEM' THEN r.item_id ELSE r.attribute_id END AS id,r.quantity AS amount,r.quantity_variance AS variance FROM RewardSource s JOIN Reward r ON r.reward_source_id=s.id WHERE s.source_type=? AND s.source_id=? ORDER BY r.id LIMIT 100",achievement?"ACHIEVEMENT":"TASK",String.valueOf(entityId));
    }
    private static boolean checkRewardSpecs(Context ctx,long entityId,boolean achievement,JSONArray requested)throws Exception {
        JSONArray actual=readRewardSpecs(ctx,entityId,achievement);if(actual.length()!=requested.length())return false;
        Map<String,String> wanted=new HashMap<>();for(int i=0;i<requested.length();i++){JSONObject j=requested.getJSONObject(i);wanted.put(j.getString("type")+":"+parseId(j,"id"),rewardN(j,"amount",0)+":"+rewardN(j,"variance",0));}
        for(int i=0;i<actual.length();i++){JSONObject j=actual.getJSONObject(i);String key=j.getString("type")+":"+j.getLong("id");if(!Objects.equals(wanted.remove(key),j.getLong("amount")+":"+j.getLong("variance")))return false;}return wanted.isEmpty();
    }
    private static JSONObject setTaskRewards(Context ctx,long profile,JSONObject p,boolean achievement)throws Exception {
        long taskId=parseId(p,"id");row(ctx,achievement?"Achievement":"Task",profile,taskId);
        Object r=repo(achievement?"ys":"ypb");
        if(!achievement){Object task=call(r,"U",ts(long.class,boolean.class),taskId,true);if(task==null||n(field(task,"b"))!=profile)return error("not_found");if(field(task,"y")!=null)return error("counted_task_reward_edit_not_supported");}
        JSONArray requested=p.getJSONArray("rewards");if(requested.length()>32)return error("too_many_rewards");
        JSONArray sources=query(ctx,"SELECT id,description FROM RewardSource WHERE source_type=? AND source_id=? LIMIT 2",achievement?"ACHIEVEMENT":"TASK",String.valueOf(taskId));
        if(sources.length()>1)return error("native_reward_source_ambiguous");long sourceId=sources.length()==0?0L:sources.getJSONObject(0).getLong("id");
        if(sourceId==0&&requested.length()==0)return id(taskId).put("rewards",new JSONArray());
        String description=sources.length()==0?"":(sources.getJSONObject(0).isNull("description")?"":sources.getJSONObject(0).getString("description"));
        Object model=rewardModel(ctx,profile,requested,achievement,sourceId,taskId,description),rewardRepo=repo("hv9");
        transaction(r,achievement?"q":"O",()->{if(sourceId==0)call(rewardRepo,achievement?"l":"o",ts(long.class,"rt9"),taskId,model);else call(rewardRepo,"J",ts("rt9"),model);return null;});
        if(!achievement)call(r,"u0",ts(long.class,String.class),taskId,"Bridge reward update");else call(r,"A",ts());
        if(!checkRewardSpecs(ctx,taskId,achievement,requested))return error("reward_update_not_verified");
        return id(taskId).put("rewards",readRewardSpecs(ctx,taskId,achievement));
    }
    private static Object taskModel(long profile,String title,String description,Long list,boolean reflect,Object rewards)throws Exception{
        return call(c("z0c"),"a",ts(long.class,String.class,String.class,String.class,Long.class,double.class,"qe9","rt9","hpb",boolean.class,String.class,"rhb"),
                profile,title,description,null,list,0d,null,rewards,null,reflect,null,null);
    }
    private static Object taskCopy(Object old,String title,String desc,Long list,boolean reflect,boolean changeList,boolean changeReflection)throws Exception{
        // Native model copy: all defaults retained except title and description.
        return call(c("a1c"),"a",ts("a1c",long.class,String.class,String.class,String.class,List.class,"ng7","ng7",Long.class,Long.class,List.class,"qe9","q3c",List.class,List.class,"rt9",int.class,int.class,int.class,"hpb",boolean.class,String.class,"rhb",int.class),
                old,0L,title,desc,null,null,null,null,null,list,null,null,null,null,null,null,0,0,0,null,reflect,null,null,268435455 & ~(4|8|(changeList?1024:0)|(changeReflection?33554432:0)));
    }
    private static JSONObject adjustInventory(Context ctx,long profile,JSONObject p)throws Exception {
        long iid=parseId(p,"id"),expected=p.getLong("expected_quantity"),delta=p.getLong("delta");
        if(!p.optBoolean("confirmed",false)||expected<0||delta==0||delta < -1000000||delta > 1000000||p.getString("reason").trim().isEmpty())return error("explicit_adjustment_confirmation_required");
        if(expected>Long.MAX_VALUE-1000000L||expected+delta<0)return error("insufficient_balance_or_overflow");
        row(ctx,"Item",profile,iid);Object r=repo("gi6");Object db=call(r,"t",ts());Object q=field(field(db,"q"),"D");
        Object[] nativeResult=new Object[1];
        transaction(r,"t",()->{
            Object found=call(call(q,"z0",ts(long.class,long.class),profile,iid),"P",ts());
            long current=found==null?0:n(found);if(current!=expected)throw new IllegalStateException("balance_changed");
            Object result=call(r,"h",ts(long.class,long.class,long.class,"y36","z36"),profile,iid,delta,field(c("y36"),delta>0?"y":"A"),field(c("z36"),"q"));
            if(n(field(result,"c"))!=delta||n(field(result,"h"))!=expected||n(field(result,"i"))!=expected+delta)throw new IllegalStateException("native_limit_rejected");nativeResult[0]=result;return null;
        });
        call(field(r,"m"),"i",ts(Object.class),field(c("bsd"),"a"));
        long actual=count(ctx,"SELECT COALESCE(SUM(quantity),0) AS n FROM UserInventory WHERE profile_id=? AND item_id=?",String.valueOf(profile),String.valueOf(iid));
        if(actual!=expected+delta)return error("inventory_change_not_verified");
        return id(iid).put("before",expected).put("delta",delta).put("after",actual).put("reason",p.getString("reason"));
    }
    private static Long achievementList(Context ctx,long profile,JSONObject p,boolean creating,Long existing)throws Exception {
        if(p.has("list_id")){
            long lid=parseId(p,"list_id");
            if(query(ctx,"SELECT id FROM AchievementList WHERE id=? AND profile_id=?",String.valueOf(lid),String.valueOf(profile)).length()!=1)
                throw new IllegalArgumentException("achievement_category_not_found");
            return lid;
        }
        if(!creating)return existing;
        JSONArray lists=query(ctx,"SELECT id FROM AchievementList WHERE profile_id=? ORDER BY order_index,id LIMIT 2",String.valueOf(profile));
        if(lists.length()!=1)return null;
        return lists.getJSONObject(0).getLong("id");
    }
    private static JSONObject achievementCategoryCreate(Context ctx,long profile,JSONObject p)throws Exception {
        String title=text(p,"title",null,200),description=text(p,"description",null,2000);
        if(title==null)return error("title_required");
        Long group=null;
        if(p.has("group_id")){
            group=parseId(p,"group_id");
            if(query(ctx,"SELECT id FROM AchievementListGroup WHERE id=? AND profile_id=?",String.valueOf(group),String.valueOf(profile)).length()!=1)return error("achievement_group_not_found");
        }
        Object r;
        try{r=repo("uh");}catch(Throwable ex){r=repo("mn");}
        String display=p.optString("display_mode","CARD");
        if(!"CARD".equals(display)&&!"COUNTDOWN".equals(display)&&!"CHECKLIST".equals(display))return error("unsupported_achievement_display_mode");
        long id=n(call(r,"a",ts(long.class,String.class,String.class,String.class,String.class,Long.class,"xe7","vh"),profile,title,description,"🏆",null,group,field(c("xe7"),"q"),field(c("vh"),"COUNTDOWN".equals(display)?"u":"CHECKLIST".equals(display)?"t":"q")));
        if(id<=0||query(ctx,"SELECT id FROM AchievementList WHERE profile_id=? AND id=? AND name=? AND display_mode=?",String.valueOf(profile),String.valueOf(id),title,display).length()!=1)return error("achievement_category_save_not_verified");
        return id(id);
    }
    private static JSONObject achievementRead(Context ctx,long profile,JSONObject payload)throws Exception {
        String pid=String.valueOf(profile);
        String sql="SELECT a.id,a.name AS title,a.description,a.list_id,a.is_custom,a.is_hidden,a.icon,a.cycle_type,a.is_auto_unlock,a.needs_reflection,p.current_value,p.is_unlocked,p.is_claimed,p.target_at FROM Achievement a LEFT JOIN AchievementProgress p ON p.achievement_id=a.id AND p.profile_id=a.profile_id WHERE a.profile_id=?";
        JSONArray records;
        Long listId=payload.has("list_id")?parseId(payload,"list_id"):null;
        if(listId==null)records=query(ctx,sql+" ORDER BY a.id DESC LIMIT 100",pid);
        else records=query(ctx,sql+" AND a.list_id=? ORDER BY a.id DESC LIMIT 100",pid,String.valueOf(listId));
        JSONObject out=new JSONObject().put("achievements",records)
            .put("categories",query(ctx,"SELECT id,name AS title,group_id,display_mode FROM AchievementList WHERE profile_id=? ORDER BY order_index,id LIMIT 100",pid))
            .put("groups",query(ctx,"SELECT id,title FROM AchievementListGroup WHERE profile_id=? ORDER BY order_index,id LIMIT 100",pid));
        try{
            Object r=repo("ys");
            JSONArray nativeIds=new JSONArray(), categories=out.getJSONArray("categories");
            for(int i=0;i<categories.length()&&nativeIds.length()<100;i++){
                long lid=categories.getJSONObject(i).getLong("id");
                if(listId!=null&&listId.longValue()!=lid)continue;
                List<?> nativeRecords=(List<?>)call(r,"p",ts(long.class,long.class),profile,lid);
                for(Object entry:nativeRecords){if(nativeIds.length()>=100)break;nativeIds.put(n(field(entry,"a")));}
            }
            out.put("native_list_ids",nativeIds);
        }catch(Throwable failure){out.put("native_list_error",failure.getClass().getSimpleName());}
        return out;
    }
    private static JSONObject achievementCategoryBatch(Context ctx,long profile,JSONObject p)throws Exception{
        long group=parseId(p,"group_id");JSONArray specs=p.getJSONArray("entries"), result=new JSONArray();
        if(specs.length()<1||specs.length()>15)return error("invalid_list_batch_size");
        if(query(ctx,"SELECT id FROM AchievementListGroup WHERE id=? AND profile_id=?",String.valueOf(group),String.valueOf(profile)).length()!=1)return error("achievement_group_not_found");
        for(int i=0;i<specs.length();i++){
            if(NativeUlives.profile()!=profile)return error("profile_changed").put("created",result);
            JSONObject spec=specs.getJSONObject(i);String title=text(spec,"title",null,200), mode=spec.optString("display_mode","CARD");
            if(title==null||!("CARD".equals(mode)||"CHECKLIST".equals(mode)||"COUNTDOWN".equals(mode)))return error("invalid_category").put("created",result);
            String desc=text(spec,"description",null,2000);
            JSONArray existing=query(ctx,"SELECT id,description,display_mode FROM AchievementList WHERE profile_id=? AND group_id=? AND name=?",String.valueOf(profile),String.valueOf(group),title);
            JSONObject item;
            if(existing.length()==1){
                JSONObject e=existing.getJSONObject(0);
                if(!mode.equals(e.getString("display_mode"))||!java.util.Objects.equals(desc,nullable(e,"description")))return error("existing_category_conflict").put("created",result).put("index",i);
                item=id(e.getLong("id")).put("existing",true);
            }else if(existing.length()>1)return error("ambiguous_category").put("created",result).put("index",i);
            else {spec.put("group_id",String.valueOf(group));item=achievementCategoryCreate(ctx,profile,spec);if(item.has("error"))return error("category_batch_partial").put("index",i).put("created",result).put("detail",item);}
            result.put(item.put("title",title));
        }
        return new JSONObject().put("created",result);
    }
    private static JSONObject achievementCreateBatch(Context ctx,long profile,JSONObject p,String requestId)throws Exception{
        long lid=parseId(p,"list_id");JSONArray specs=p.getJSONArray("entries"),result=new JSONArray();
        if(specs.length()<1||specs.length()>15)return error("invalid_achievement_batch_size");
        JSONArray category=query(ctx,"SELECT display_mode FROM AchievementList WHERE profile_id=? AND id=?",String.valueOf(profile),String.valueOf(lid));
        if(category.length()!=1||"COUNTDOWN".equals(category.getJSONObject(0).getString("display_mode")))return error("batch_requires_manual_achievement_list");
        for(int i=0;i<specs.length();i++){
            if(NativeUlives.profile()!=profile)return error("profile_changed").put("created",result);
            JSONObject spec=specs.getJSONObject(i);String title=text(spec,"title",null,200),desc=text(spec,"description",null,2000);
            if(title==null)return error("invalid_achievement").put("created",result);
            JSONArray existing=query(ctx,"SELECT id,description FROM Achievement WHERE profile_id=? AND list_id=? AND name=?",String.valueOf(profile),String.valueOf(lid),title);
            JSONObject item;
            if(existing.length()==1){
                JSONObject e=existing.getJSONObject(0);
                if(!java.util.Objects.equals(desc,nullable(e,"description")))return error("existing_achievement_conflict").put("created",result).put("index",i);
                item=id(e.getLong("id")).put("existing",true);
            }else if(existing.length()>1)return error("ambiguous_achievement").put("created",result).put("index",i);
            else {
                JSONObject one=new JSONObject().put("list_id",String.valueOf(lid)).put("title",title);
                if(desc!=null)one.put("description",desc);
                item=execute(ctx,profile,"achievements.create",one,requestId);
                if(item.has("error"))return error("achievement_batch_partial").put("index",i).put("created",result).put("detail",item);
            }
            result.put(item.put("title",title));
        }
        return new JSONObject().put("created",result);
    }
    private static boolean nativeAchievementVisible(long profile,long id,long lid)throws Exception{
        List<?> nativeRecords=(List<?>)call(repo("ys"),"p",ts(long.class,long.class),profile,lid);
        for(Object entry:nativeRecords)if(n(field(entry,"a"))==id)return true;
        return false;
    }
    private static Object achievementTarget(Context ctx,long profile,long lid,JSONObject p,Object previous)throws Exception{
        JSONArray list=query(ctx,"SELECT display_mode FROM AchievementList WHERE profile_id=? AND id=?",String.valueOf(profile),String.valueOf(lid));
        if(list.length()!=1)throw new IllegalArgumentException("achievement_category_not_found");
        boolean countdown="COUNTDOWN".equals(list.getJSONObject(0).getString("display_mode"));
        if(!countdown){
            if(p.has("target_date"))throw new IllegalArgumentException("target_requires_countdown_category");
            return null;
        }
        if(!p.has("target_date")){
            if(previous==null)throw new IllegalArgumentException("countdown_target_date_required");
            return previous;
        }
        String v=p.getString("target_date");
        java.time.LocalDate date=java.time.LocalDate.parse(v);
        if(date.isBefore(java.time.LocalDate.now())||date.isAfter(java.time.LocalDate.now().plusYears(10)))throw new IllegalArgumentException("target_date_outside_range");
        return create("ng7",ts(int.class,int.class,int.class,int.class,int.class,int.class,int.class),date.getYear(),date.getMonthValue(),date.getDayOfMonth(),23,59,59,999000000);
    }
    private static boolean achievementTargetVerified(Context ctx,long profile,long id,Object nativeTarget)throws Exception{
        JSONArray rows=query(ctx,"SELECT target_at FROM AchievementProgress WHERE profile_id=? AND achievement_id=?",String.valueOf(profile),String.valueOf(id));
        if(rows.length()!=1)return false;
        JSONObject row=rows.getJSONObject(0);
        if(nativeTarget==null)return row.isNull("target_at");
        return !row.isNull("target_at")&&row.getLong("target_at")==n(call(c("t1g"),"c",ts("ng7"),nativeTarget));
    }
    private static JSONObject completeAchievement(Context ctx,long profile,JSONObject p)throws Exception {
        long aid=parseId(p,"id");String pid=String.valueOf(profile),a=String.valueOf(aid);
        JSONArray data=query(ctx,"SELECT is_auto_unlock,cycle_type,needs_reflection FROM Achievement WHERE profile_id=? AND id=?",pid,a);
        if(data.length()!=1)return error("not_found");JSONObject row=data.getJSONObject(0);
        if(row.optInt("is_auto_unlock")!=0||!"NONE".equals(row.getString("cycle_type"))||row.optInt("needs_reflection")!=0)return error("complex_achievement_requires_manual_app_flow");
        Object r=repo("ys"),old=call(r,"B",ts(long.class,boolean.class),aid,true);
        if(old==null||n(field(old,"b"))!=profile)return error("not_found");
        if(Boolean.TRUE.equals(field(old,"l")))return error("already_completed");
        if(!((List<?>)field(old,"s")).isEmpty())return error("achievement_conditions_require_native_completion");
        Object tx=create("tr",ts("ys",long.class,long.class,int.class),r,aid,profile,1);
        Object result=call(call(r,"q",ts()),"n",ts("t55"),tx);
        if(!"COMPLETED".equals(((Enum<?>)field(result,"a")).name()))return error("native_achievement_not_completed");
        if(query(ctx,"SELECT id FROM AchievementProgress WHERE profile_id=? AND achievement_id=? AND is_unlocked=1",pid,a).length()!=1)return error("achievement_completion_not_verified");
        call(r,"A",ts());return id(aid).put("completed",true);
    }
    private static long count(Context ctx,String sql,String...args)throws Exception{return query(ctx,sql,args).getJSONObject(0).getLong("n");}
    private static String entityTable(String kind){
        switch(kind){case "task":return "Task";case "achievement":return "Achievement";case "attribute":return "Attribute";case "item":return "Item";default:throw new IllegalArgumentException("Unsupported entity");}
    }
    private static JSONObject deletionPreview(Context ctx,long profile,String kind,long id)throws Exception{
        String table=entityTable(kind),idStr=String.valueOf(id),pid=String.valueOf(profile),name=kind.equals("task")?"title":"name";
        JSONArray data=query(ctx,"SELECT id,"+name+" AS title,updated_at FROM "+table+" WHERE profile_id=? AND id=?",pid,idStr);
        if(data.length()!=1)return error("not_found");
        JSONObject out=data.getJSONObject(0);out.put("kind",kind);JSONObject references=new JSONObject();
        if(kind.equals("task")){
            references.put("periods",count(ctx,"SELECT COUNT(*) AS n FROM TaskPeriod WHERE task_id=?",idStr));
            references.put("subtasks",count(ctx,"SELECT COUNT(*) AS n FROM SubTaskSetting WHERE task_id=?",idStr));
            references.put("achievement_conditions",count(ctx,"SELECT COUNT(*) AS n FROM AchievementCondition WHERE related_task_id=?",idStr));
        }else if(kind.equals("attribute")){
            references=AttributeDependencies.deletionCounts(ctx,profile,id);
            out.put("deletion_allowed",AttributeDependencies.deletionAllowed(references));
        }else if(kind.equals("achievement")){
            references.put("cycles",count(ctx,"SELECT COUNT(*) AS n FROM AchievementCycle WHERE achievement_id=?",idStr));
            references.put("dependent_achievements",count(ctx,"SELECT COUNT(*) AS n FROM AchievementCondition WHERE related_achievement_id=?",idStr));
        }else{
            references.put("reward_rules",count(ctx,"SELECT COUNT(*) AS n FROM Reward WHERE item_id=?",idStr));
            references.put("inventory_quantity",count(ctx,"SELECT COALESCE(SUM(quantity),0) AS n FROM UserInventory WHERE profile_id=? AND item_id=?",pid,idStr));
            references.put("costs",count(ctx,"SELECT COUNT(*) AS n FROM InputGroupItem WHERE item_id=?",idStr));
            references.put("outputs",count(ctx,"SELECT COUNT(*) AS n FROM PathOutput WHERE item_id=?",idStr));
            references.put("history",count(ctx,"SELECT COUNT(*) AS n FROM ItemHistory WHERE profile_id=? AND item_id=?",pid,idStr));
            references.put("achievement_conditions",count(ctx,"SELECT COUNT(*) AS n FROM AchievementCondition WHERE related_item_id=?",idStr));
        }
        out.put("references",references);return out;
    }
    private static JSONObject deleteEntity(Context ctx,long profile,JSONObject p)throws Exception{
        String kind=p.getString("kind");long id=parseId(p,"id");
        if(!p.optBoolean("confirmed",false))return error("explicit_confirmation_required");
        JSONObject preview=deletionPreview(ctx,profile,kind,id);
        if(preview.has("error"))return preview;
        if(!preview.getString("title").equals(p.getString("expected_title"))||preview.getLong("updated_at")!=p.getLong("expected_updated_at"))return error("entity_changed_since_confirmation");
        JSONObject refs=preview.getJSONObject("references"),expected=p.optJSONObject("expected_references");
        if(expected==null||expected.length()!=refs.length())return error("fresh_deletion_preview_required");
        Iterator<String> keys=refs.keys();while(keys.hasNext()){String key=keys.next();if(!expected.has(key)||expected.getLong(key)!=refs.getLong(key))return error("entity_dependencies_changed");}
        switch(kind){
            case "task":
                // The native deletion removes periods, subtasks and task links. Refuse external achievement references.
                if(refs.getLong("achievement_conditions")>0)return error("referenced_by_achievement_use_app_to_review");
                call(repo("ypb"),"D",ts(long.class),id);break;
            case "achievement":
                if(refs.getLong("cycles")>0||refs.getLong("dependent_achievements")>0)return error("achievement_history_or_dependency_requires_manual_review");
                call(repo("ys"),"m",ts(long.class,long.class),profile,id);break;
            case "attribute":
                if(!Boolean.TRUE.equals(p.opt("confirmed")))return error("explicit_confirmation_required");
                if(!AttributeDependencies.deletionAllowed(refs))return error("attribute_has_dependent_or_unverified_data").put("references",refs);
                Object ar=repo("hf1"),db=call(ar,"g",ts());
                // Recheck target identity, timestamp, and every count under the native deletion transaction.
                // The native callback may remove current attribute experience; it never receives any dependency cleanup command.
                transaction(ar,"g",()->{
                    if(profile()!=profile)throw new IllegalStateException("active_profile_changed");
                    JSONObject fresh=deletionPreview(ctx,profile,"attribute",id);
                    if(fresh.has("error")||!fresh.getString("title").equals(p.getString("expected_title"))||fresh.getLong("updated_at")!=p.getLong("expected_updated_at"))throw new IllegalStateException("attribute_changed_since_confirmation");
                    JSONObject current=fresh.getJSONObject("references");
                    if(!AttributeDependencies.deletionAllowed(current)||current.length()!=expected.length())throw new IllegalStateException("attribute_dependencies_changed");
                    Iterator<String> fields=current.keys();while(fields.hasNext()){String key=fields.next();if(!expected.has(key)||expected.getLong(key)!=current.getLong(key))throw new IllegalStateException("attribute_dependencies_changed");}
                    call(db,"z",ts("t55"),create("we1",ts("hf1",long.class,int.class),ar,id,1));return null;
                });call(ar,"o",ts());break;
            case "item":
                for(String key:Arrays.asList("reward_rules","inventory_quantity","costs","history","achievement_conditions"))if(refs.getLong(key)!=0)return error("item_has_dependent_data").put("references",refs);
                if(!Boolean.TRUE.equals(call(repo("gi6"),"p",ts(long.class,Long.class,boolean.class),id,profile,true)))return error("native_app_rejected_deletion");break;
            default:return error("unsupported_entity");
        }
        if(query(ctx,"SELECT id FROM "+entityTable(kind)+" WHERE profile_id=? AND id=?",String.valueOf(profile),String.valueOf(id)).length()!=0)return error("deletion_not_verified");
        return id(id).put("deleted",true).put("kind",kind);
    }
    private static Long selectedList(Context ctx,long profile,JSONObject payload,String table)throws Exception {
        if(!payload.has("list_id"))return null;
        long value=parseId(payload,"list_id");
        if(query(ctx,"SELECT id FROM "+table+" WHERE profile_id=? AND id=?",String.valueOf(profile),String.valueOf(value)).length()!=1)throw new IllegalArgumentException("List not found");
        return value;
    }
    private static JSONObject groupCreate(Context ctx,long profile,JSONObject p)throws Exception {
        String kind=p.getString("kind"),table,queryField,method,name;
        switch(kind){case "task":table="TaskListGroup";queryField="O";method="H0";name="title";break;case "shop":table="ItemListGroup";queryField="F";method="y0";name="name";break;case "attribute":table="AttributeGroup";queryField="w";method="F0";name="name";break;case "achievement":table="AchievementListGroup";queryField="u";method="B0";name="title";break;default:return error("unsupported_group_kind");}
        String pid=String.valueOf(profile),title=text(p,"title",null,200),desc=text(p,"description",null,2000);
        if(title==null||(("task".equals(kind)||"achievement".equals(kind))&&p.has("description")))return error("invalid_group_fields");
        if(query(ctx,"SELECT id FROM "+table+" WHERE profile_id=? AND "+name+"=?",pid,title).length()!=0)return error("group_already_exists");
        long order=query(ctx,"SELECT COALESCE(MAX(order_index),0) AS max_order FROM "+table+" WHERE profile_id=?",pid).getJSONObject(0).getLong("max_order")+1000;
        Object db=call(repo("hf1"),"g",ts()),q=field(field(db,"q"),queryField),now=call(c("t1g"),"n",ts());
        Object callback=Proxy.newProxyInstance(c("t55").getClassLoader(),new Class<?>[]{c("t55")},(o,m,args)->{
            if("f".equals(m.getName())){
                if(kind.equals("task")||kind.equals("achievement"))call(q,method,ts(long.class,long.class,"ng7","ng7",String.class),profile,order,now,now,title);
                else call(q,method,ts(long.class,long.class,"ng7","ng7",String.class,String.class),profile,order,now,now,title,desc);
                return field(c("bsd"),"a");
            }
            if("toString".equals(m.getName()))return "Create group";if("hashCode".equals(m.getName()))return System.identityHashCode(o);if("equals".equals(m.getName()))return o==args[0];throw new UnsupportedOperationException();
        });
        long result=n(call(c("tuf"),"f",ts("ac3","t55"),db,callback));
        if(query(ctx,"SELECT id FROM "+table+" WHERE id=? AND profile_id=? AND "+name+"=?",String.valueOf(result),pid,title).length()!=1)return error("group_save_not_verified");
        if(kind.equals("attribute"))call(repo("hf1"),"o",ts());return id(result);
    }
    private static JSONObject categoryCreate(Context ctx,long profile,JSONObject p,boolean shop)throws Exception {
        String title=text(p,"title",null,200);if(title==null)return error("title_required");
        String desc=text(p,"description",null,2000),table=shop?"ItemList":"TaskList",pid=String.valueOf(profile);
        Long group=p.has("group_id")?parseId(p,"group_id"):null;
        if(group!=null&&query(ctx,"SELECT id FROM "+(shop?"ItemListGroup":"TaskListGroup")+" WHERE id=? AND profile_id=?",String.valueOf(group),pid).length()!=1)return error("group_not_found");
        if(!shop&&p.has("description"))return error("task_list_has_no_description");
        JSONArray old=query(ctx,"SELECT id FROM "+table+" WHERE profile_id=? AND "+(shop?"name":"title")+"=?",pid,title);
        if(old.length()!=0)return error("category_already_exists");
        long order=query(ctx,"SELECT COALESCE(MAX(order_index),0) AS max_order FROM "+table+" WHERE profile_id=?",pid).getJSONObject(0).getLong("max_order")+1000;
        Object db=call(repo("hf1"),"g",ts());Object q=field(field(db,"q"),shop?"F":"O"),now=call(c("t1g"),"n",ts());
        Object callback=Proxy.newProxyInstance(c("t55").getClassLoader(),new Class<?>[]{c("t55")},(o,m,args)->{
            if("f".equals(m.getName())){
                if(shop)call(q,"x0",ts(long.class,String.class,String.class,Long.class,long.class,"ng7","ng7"),profile,title,desc,group,order,now,now);
                else call(q,"G0",ts(long.class,String.class,Long.class,long.class,"ng7","ng7"),profile,title,group,order,now,now);
                return field(c("bsd"),"a");
            }
            if("toString".equals(m.getName()))return "Create category";
            if("hashCode".equals(m.getName()))return System.identityHashCode(o);
            if("equals".equals(m.getName()))return o==args[0];throw new UnsupportedOperationException();
        });
        long result=n(call(c("tuf"),"f",ts("ac3","t55"),db,callback));
        JSONArray verified=query(ctx,"SELECT id FROM "+table+" WHERE id=? AND profile_id=? AND "+(shop?"name":"title")+"=?",String.valueOf(result),pid,title);
        if(verified.length()!=1)return error("category_save_not_verified");return id(result);
    }
    private static String nullable(JSONObject row,String key)throws Exception {
        return row.isNull(key)?null:row.getString(key);
    }
    private static JSONObject attributeSave(Context ctx,long profile,JSONObject payload,boolean updating)throws Exception {
        Long id=updating?parseId(payload,"id"):null;
        String pid=String.valueOf(profile);
        JSONObject old=null;
        if(updating){
            JSONArray rows=query(ctx,"SELECT id,name AS title,description,icon,color,group_id FROM Attribute WHERE profile_id=? AND id=?",pid,String.valueOf(id));
            if(rows.length()!=1)return error("not_found");old=rows.getJSONObject(0);
        }
        String title=text(payload,"title",old==null?null:old.getString("title"),200);
        if(title==null)return error("title_required");
        String description=text(payload,"description",old==null?null:nullable(old,"description"),2000);
        String icon=text(payload,"icon",old==null?"⭐️":old.getString("icon"),64);
        if(icon==null||icon.trim().isEmpty())return error("invalid_icon");
        String color=text(payload,"color",old==null?null:nullable(old,"color"),32);
        if(payload.has("color")&&!color.matches("#[0-9a-fA-F]{6,8}"))return error("invalid_color");
        Long group=old!=null&&!old.isNull("group_id")?old.getLong("group_id"):null;
        if(payload.has("group_id")){
            long g=parseId(payload,"group_id");
            if(query(ctx,"SELECT id FROM AttributeGroup WHERE id=? AND profile_id=?",String.valueOf(g),pid).length()!=1)return error("group_not_found");
            group=g;
        }
        // Call the app's own form-save transaction, with KEEP for its existing reset policy.
        Object reset=repo("pi1"),attributes=repo("hf1");
        Object active=call(field(reset,"a"),"d",ts());
        long generation=n(field(active,"a"));
        Object form=create("pg1",ts(long.class,long.class,Long.class),profile,generation,id);
        Object dbContext=call(reset,"l",ts("pg1"),form);
        Object binding=null;
        if(payload.has("level_model_id")){
            long mid=parseId(payload,"level_model_id");
            if(query(ctx,"SELECT id FROM LevelModel WHERE profile_id=? AND id=?",pid,String.valueOf(mid)).length()!=1)return error("level_model_not_found");
            binding=create("sb1",ts(boolean.class,Long.class),false,mid);
        }
        Object draft=create("mf1",ts(String.class,String.class,String.class,String.class,Long.class,"sb1"),title,description,icon,color,group,binding);
        Object now=call(c("dl2"),"r",ts(long.class),System.currentTimeMillis());
        Object transaction=create("fq0",ts(Object.class,Object.class,Object.class,Object.class,Object.class,Object.class,Object.class,Object.class,int.class),reset,dbContext,form,draft,attributes,field(c("ig1"),"q"),null,now,1);
        Object result=call(field(dbContext,"b"),"n",ts("t55"),transaction);
        Object out=field(result,"a");if(out==null||field(result,"b")!=null)return error("attribute_save_rejected");
        long saved=n(out);
        if(updating&&saved!=id)return error("attribute_id_mismatch");
        verify(ctx,"Attribute",profile,saved,title,description);
        if(payload.has("level_model_id")&&query(ctx,"SELECT attribute_id FROM UserAttributeExperience WHERE profile_id=? AND attribute_id=? AND level_model_id=?",pid,String.valueOf(saved),payload.getString("level_model_id")).length()!=1)return error("model_binding_not_verified");
        return id(saved);
    }
    private static JSONObject offerPrice(Context ctx,long profile,JSONObject p)throws Exception{
        long offer=parseId(p,"offer_id"),price=p.getLong("price");if(price<1||price>1000000)return error("positive_price_required");
        String pid=String.valueOf(profile),oid=String.valueOf(offer);
        JSONArray rows=query(ctx,"SELECT a.id,a.name AS title,a.description,a.input_group_id,i.item_id AS currency_id,i.quantity AS old_price,g.probability,o.item_id AS item_id,o.quantity AS quantity FROM AcquisitionPath a JOIN OutputGroup g ON g.acquisition_path_id=a.id JOIN PathOutput o ON o.output_group_id=g.id LEFT JOIN InputGroupItem i ON i.group_id=a.input_group_id WHERE a.profile_id=? AND a.id=? AND a.path_type='SHOP'",pid,oid);
        if(rows.length()!=1)return error("complex_offer_requires_manual_edit");JSONObject row=rows.getJSONObject(0);
        if(row.getLong("quantity")!=1||row.getDouble("probability")!=1||row.isNull("currency_id")||(!row.isNull("description")&&!row.getString("description").isEmpty()))return error("simple_paid_offer_required");
        // A shared input group may be referenced by other offers: refuse instead of changing them.
        if(query(ctx,"SELECT id FROM AcquisitionPath WHERE input_group_id=?",row.getString("input_group_id")).length()!=1)return error("shared_input_group_requires_manual_edit");
        long item=row.getLong("item_id"),currency=row.getLong("currency_id");
        row(ctx,"Item",profile,item);row(ctx,"Item",profile,currency);
        Object r=repo("gi6");
        List<?> paths=(List<?>)call(r,"F",ts(long.class,Long.class),item,profile);
        if(paths.size()!=1||!paths.contains(offer))return error("offer_not_verified");
        // The native edit-form supports simple single-output offers and preserves item data.
        List<?> costs=price==0?Collections.emptyList():Collections.singletonList(create("wy5",ts(long.class,long.class,"hd6"),currency,price,null));
        Object oldIn=create("lf9",ts()),oldOut=create("lf9",ts()),newOut=create("lf9",ts());
        for(Object ref:new Object[]{oldIn,oldOut,newOut})ref.getClass().getField("q").set(ref,Collections.emptyList());
        Object clock=call(c("t1g"),"n",ts());
        Object tx=create("vl",ts("gi6",long.class,long.class,Long.class,"lf9","lf9",String.class,"ng7",List.class,"lf9"),r,item,profile,offer,oldIn,oldOut,row.getString("title"),clock,costs,newOut);
        Object saved=call(call(r,"t",ts()),"n",ts("t55"),tx);
        if(n(saved)!=offer)return error("offer_update_uncertain");
        ArrayList<Object> inputs=new ArrayList<>((Collection<?>)field(oldIn,"q"));inputs.addAll(costs);
        ArrayList<Object> outputs=new ArrayList<>((Collection<?>)field(oldOut,"q"));outputs.addAll((Collection<?>)field(newOut,"q"));
        call(c("gi6"),"J",ts(long.class,List.class,List.class),profile,inputs,outputs);
        call(field(r,"m"),"i",ts(Object.class),field(c("bsd"),"a"));
        JSONArray verified=query(ctx,"SELECT i.quantity AS price FROM AcquisitionPath a LEFT JOIN InputGroupItem i ON i.group_id=a.input_group_id WHERE a.profile_id=? AND a.id=?",pid,oid);
        if(verified.length()!=1||(!verified.getJSONObject(0).isNull("price")?verified.getJSONObject(0).getLong("price"):0L)!=price)return error("offer_price_not_verified");
        return id(offer).put("price",price);
    }
    private static String reflectionText(JSONObject p)throws Exception {
        if(!p.has("reflection") || p.isNull("reflection")) return null;
        String s=p.getString("reflection");
        if(s.trim().isEmpty() || s.length()>12000)throw new IllegalArgumentException("invalid_reflection");
        return s;
    }
    private static Long reflectionMood(Context ctx,long profile,JSONObject p)throws Exception {
        if(!p.has("mood_option_id"))return null;
        long mood=parseId(p,"mood_option_id");
        if(query(ctx,"SELECT m.id FROM MoodOption m JOIN MoodGroup g ON g.id=m.group_id AND g.profile_id=m.profile_id WHERE m.profile_id=? AND m.id=? AND m.is_archived=0 AND g.is_archived=0",String.valueOf(profile),String.valueOf(mood)).length()!=1)throw new IllegalArgumentException("invalid_mood_option");
        return mood;
    }
    private static JSONObject saveTaskReflection(Context ctx,long profile,long taskId,String taskTitle,String requestId,String content,Long mood)throws Exception {
        if(profile()!=profile)throw new IllegalStateException("profile_changed");
        String cmd=UUID.fromString(requestId).toString()+"-reflection";
        Object ns=repo("ef8");Object runtime=call(field(ns,"a"),"d",ts());long generation=n(field(runtime,"a"));
        Object display=create("qp3",ts(String.class,String.class,String.class),"✅",taskTitle,null);
        Object note=create("pe8",ts(String.class,Long.class,List.class,"qp3","ie8",Long.class,"ng7",List.class,String.class,List.class),content,mood,Collections.emptyList(),display,field(c("ie8"),"u"),taskId,null,Collections.emptyList(),null,Collections.emptyList());
        Object block=create("cf8",ts("ef8","r55",String.class,long.class,Long.class,List.class,Map.class,boolean.class,"sx2"),ns,null,cmd,profile,generation,Collections.singletonList(note),Collections.emptyMap(),false,null);
        Object result=call(c("fmf"),"f",ts("iz2","g65"),field(ns,"e"),block);List<?> notes=(List<?>)field(result,"c");
        if(notes.size()!=1||n(field(result,"b"))!=profile)throw new IllegalStateException("note_result_invalid");
        long nid=n(field(notes.get(0),"a"));
        JSONArray saved=query(ctx,"SELECT id,content,mood_option_id FROM Note WHERE profile_id=? AND id=? AND related_type='TASK' AND related_id=?",String.valueOf(profile),String.valueOf(nid),String.valueOf(taskId));
        if(saved.length()!=1||!content.equals(saved.getJSONObject(0).getString("content"))||(mood==null?!saved.getJSONObject(0).isNull("mood_option_id"):saved.getJSONObject(0).optLong("mood_option_id",-1)!=mood.longValue()))throw new IllegalStateException("reflection_not_verified");
        return new JSONObject().put("note_id",String.valueOf(nid)).put("task_id",String.valueOf(taskId));
    }
    private static Object requirePendingTask(Context ctx,long profile,long tid,long pid)throws Exception{
        Object r=repo("ypb"),t=call(r,"U",ts(long.class,boolean.class),tid,true);
        if(t==null||n(field(t,"b"))!=profile||field(t,"r")==null||n(field(field(t,"r"),"a"))!=pid||
            query(ctx,"SELECT p.id FROM TaskPeriod p JOIN Task t ON t.id=p.task_id WHERE t.id=? AND t.profile_id=? AND p.id=? AND t.status='ACTIVE' AND p.status='PENDING'",String.valueOf(tid),String.valueOf(profile),String.valueOf(pid)).length()!=1)
            throw new IllegalArgumentException("task_period_changed_or_not_pending");
        return t;
    }
    private static Object nativeDate(String value)throws Exception{
        if(!value.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(:\\d{2})?"))throw new IllegalArgumentException("local_datetime_required");
        java.time.LocalDateTime dt=java.time.LocalDateTime.parse(value);
        if(dt.getYear()<2000||dt.getYear()>2100)throw new IllegalArgumentException("date_out_of_range");
        return create("ng7",ts(int.class,int.class,int.class,int.class,int.class,int.class,int.class),dt.getYear(),dt.getMonthValue(),dt.getDayOfMonth(),dt.getHour(),dt.getMinute(),dt.getSecond(),0);
    }
    private static long dateMillis(Object date)throws Exception{return n(call(c("t1g"),"c",ts("ng7"),date));}
    private static JSONArray typedWeekdays(String raw)throws Exception{
        JSONArray a=new JSONArray();if(raw==null||raw.isEmpty())return a;
        Set<Integer> seen=new TreeSet<>();
        for(String d:raw.split(",",-1)){if(!d.matches("[1-7]"))throw new IllegalArgumentException("unsupported_native_weekdays");if(!seen.add(Integer.parseInt(d)))throw new IllegalArgumentException("unsupported_native_weekdays");}
        for(int d:seen)a.put(d);return a;
    }
    private static JSONObject scheduleRead(Context ctx,long profile,JSONObject p)throws Exception{
        long tid=parseId(p,"id");row(ctx,"Task",profile,tid);
        JSONArray rec=query(ctx,"SELECT t.id,r.id AS recurrence_id,r.type,r.task_type,r.interval,r.baseline_start,r.baseline_end,r.end_date,r.end_times,r.days_of_week,CASE WHEN r.baseline_reminders IS NULL OR r.baseline_reminders='' OR r.baseline_reminders='[]' THEN 0 ELSE 1 END AS has_reminders,CASE WHEN r.extended_config IS NULL OR r.extended_config='' THEN 0 ELSE 1 END AS has_extended_config,CASE WHEN r.start_days_of_month IS NULL AND r.end_days_of_month IS NULL AND r.months_of_year IS NULL THEN 0 ELSE 1 END AS has_calendar_constraints FROM Task t LEFT JOIN RecurrenceRuleV2 r ON r.id=t.recurrence_rule_v2_id WHERE t.id=? AND t.profile_id=?",String.valueOf(tid),String.valueOf(profile));
        if(rec.length()!=1)return error("not_found");JSONObject recurrence=rec.getJSONObject(0);
        String days=nullable(recurrence,"days_of_week");recurrence.remove("days_of_week");
        try{recurrence.put("weekdays",typedWeekdays(days));}catch(Exception e){recurrence.put("weekdays_unavailable",true);}
        Object task=call(repo("ypb"),"U",ts(long.class,boolean.class),tid,true);
        if(task==null||n(field(task,"b"))!=profile||NativeUlives.profile()!=profile)return error("not_found");
        Long pid=p.has("period_id")?Long.valueOf(parseId(p,"period_id")):field(task,"r")==null?null:Long.valueOf(n(field(field(task,"r"),"a")));
        JSONObject out=id(tid).put("recurrence",recurrence);
        if(pid!=null){
            JSONArray per=query(ctx,"SELECT p.id,p.status,p.period_start_time,p.period_end_time,p.completed_time,CASE WHEN p.reminders IS NULL OR p.reminders='' OR p.reminders='[]' THEN 0 ELSE 1 END AS has_reminders FROM TaskPeriod p JOIN Task t ON t.id=p.task_id WHERE t.profile_id=? AND t.id=? AND p.id=?",String.valueOf(profile),String.valueOf(tid),String.valueOf(pid));
            if(per.length()!=1)return error("period_not_found");out.put("period",per.getJSONObject(0));
        }
        return out;
    }
    private static Object recurrenceModel(Context ctx,long profile,JSONObject p,Object base)throws Exception{
        if(p.has("template_task_id")){
            long src=parseId(p,"template_task_id");Object t=call(repo("ypb"),"U",ts(long.class,boolean.class),src,true);
            if(t==null||n(field(t,"b"))!=profile)throw new IllegalArgumentException("repeat_template_not_found");base=field(t,"q");
        }
        if(base==null)base=call(c("pe9"),"b",ts());
        Object start=p.has("baseline_start")?nativeDate(p.getString("baseline_start")):field(base,"d"),end=p.has("baseline_end")?(p.isNull("baseline_end")?null:nativeDate(p.getString("baseline_end"))):field(base,"e");
        if(start==null||end!=null&&dateMillis(end)<=dateMillis(start))throw new IllegalArgumentException("invalid_period_window");
        String rem=(String)field(base,"f");if((p.has("baseline_start")||p.has("baseline_end"))&&rem!=null&&!rem.isEmpty()&&!"[]".equals(rem))throw new IllegalArgumentException("existing_reminders_require_native_editor");
        Object type=field(base,"a"),mode=field(base,"b");int interval=(int)n(field(base,"c"));String ext=(String)field(base,"m"),days=(String)field(base,"i");
        Object startDay=field(base,"j"),endDay=field(base,"k"),months=field(base,"l");
        if("INSTANT".equals(String.valueOf(type)))throw new IllegalArgumentException("instant_task_schedule_not_supported");
        if(ext!=null&&!ext.trim().isEmpty()&&(p.has("repeat_type")||p.has("task_type")||p.has("interval")||p.has("weekdays")))throw new IllegalArgumentException("complex_repeat_requires_template");
        if(p.has("repeat_type")){
            String t=p.getString("repeat_type");if(!Arrays.asList("NONE","DAILY","WEEKLY").contains(t))throw new IllegalArgumentException("use_native_repeat_template_for_complex_type");
            type=call(c("df9"),"valueOf",ts(String.class),t);if(!"WEEKLY".equals(t))days=null;startDay=endDay=months=null;
        }
        if(p.has("task_type")){
            String tt=p.getString("task_type");if(!Arrays.asList("ACCUMULATIVE","AUTO_ADVANCE").contains(tt))throw new IllegalArgumentException("unsupported_task_type");mode=call(c("kfc"),"valueOf",ts(String.class),tt);
        }
        if(p.has("interval")){interval=p.getInt("interval");if(interval<1||interval>365)throw new IllegalArgumentException("invalid_repeat_interval");}
        if(p.has("weekdays")){
            if(!"WEEKLY".equals(String.valueOf(type)))throw new IllegalArgumentException("weekday_requires_weekly");JSONArray w=p.getJSONArray("weekdays");TreeSet<Integer> set=new TreeSet<>();
            for(int i=0;i<w.length();i++){Object raw=w.get(i);if(!(raw instanceof Number))throw new IllegalArgumentException("invalid_weekday");int d=w.getInt(i);if(((Number)raw).doubleValue()!=d||d<1||d>7||!set.add(d))throw new IllegalArgumentException("invalid_weekday");}
            if(set.isEmpty())throw new IllegalArgumentException("weekday_required");StringBuilder s=new StringBuilder();for(int d:set){if(s.length()>0)s.append(',');s.append(d);}days=s.toString();
        }
        if("WEEKLY".equals(String.valueOf(type))&&typedWeekdays(days).length()==0)throw new IllegalArgumentException("weekday_required");
        if("NONE".equals(String.valueOf(type))&&interval!=1)throw new IllegalArgumentException("once_interval_must_be_one");
        return create("qe9",ts("df9","kfc",int.class,"ng7","ng7",String.class,"fg7",Integer.class,String.class,Integer.class,Integer.class,String.class,String.class),type,mode,interval,start,end,rem,field(base,"g"),field(base,"h"),days,startDay,endDay,months,ext);
    }
    /** Exact bounded pre/post snapshot of completed/nonpending periods and child history. */
    private static String taskHistoricalState(Context ctx,long profile,long tid)throws Exception{
        String a=String.valueOf(profile),b=String.valueOf(tid);
        JSONArray counts=query(ctx,"SELECT (SELECT COUNT(*) FROM TaskPeriod p JOIN Task t ON t.id=p.task_id WHERE t.profile_id=? AND t.id=? AND p.status!='PENDING') AS periods,(SELECT COUNT(*) FROM SubTaskPeriod sp JOIN TaskPeriod p ON p.id=sp.task_period_id JOIN Task t ON t.id=p.task_id WHERE t.profile_id=? AND t.id=? AND (p.status!='PENDING' OR sp.status!='PENDING')) AS children",a,b,a,b);
        if(counts.length()!=1)throw new IllegalStateException("history_unavailable");JSONObject c0=counts.getJSONObject(0);
        long pc=c0.getLong("periods"),sc=c0.getLong("children");if(pc>100||sc>100)throw new IllegalStateException("history_requires_native_editor");
        JSONArray past=query(ctx,"SELECT p.id,p.status,p.period_start_time,p.period_end_time,p.completed_time FROM TaskPeriod p JOIN Task t ON t.id=p.task_id WHERE t.profile_id=? AND t.id=? AND p.status!='PENDING' ORDER BY p.id",a,b);
        JSONArray sub=query(ctx,"SELECT sp.id,sp.task_period_id,sp.subtask_setting_id,sp.status,sp.removed_at,sp.title_snapshot FROM SubTaskPeriod sp JOIN TaskPeriod p ON p.id=sp.task_period_id JOIN Task t ON t.id=p.task_id WHERE t.profile_id=? AND t.id=? AND (p.status!='PENDING' OR sp.status!='PENDING') ORDER BY sp.id",a,b);
        if(past.length()!=pc||sub.length()!=sc)throw new IllegalStateException("history_unavailable");
        return past.toString()+"\n"+sub.toString();
    }
    private static void requireNoTaskProgress(Context ctx,long tid)throws Exception{
        if(query(ctx,"SELECT sp.id FROM SubTaskPeriod sp JOIN TaskPeriod tp ON tp.id=sp.task_period_id WHERE tp.task_id=? AND tp.status='PENDING' AND sp.removed_at IS NULL AND sp.status!='PENDING' LIMIT 1",String.valueOf(tid)).length()!=0||query(ctx,"SELECT c.period_id FROM TaskPeriodCount c JOIN TaskPeriod tp ON tp.id=c.period_id WHERE tp.task_id=? AND tp.status='PENDING' AND c.current_count>0 LIMIT 1",String.valueOf(tid)).length()!=0)
            throw new IllegalArgumentException("pending_period_progress_requires_native_editor");
    }
    private static boolean recurrenceVerified(JSONObject actual,Object config)throws Exception{
        JSONObject rec=actual.getJSONObject("recurrence");Object e=field(config,"e");
        return rec.getLong("baseline_start")==dateMillis(field(config,"d"))&&(e==null?rec.isNull("baseline_end"):rec.getLong("baseline_end")==dateMillis(e))&&String.valueOf(field(config,"a")).equals(rec.getString("type"))&&String.valueOf(field(config,"b")).equals(rec.getString("task_type"))&&rec.getInt("interval")==n(field(config,"c"))&&typedWeekdays((String)field(config,"i")).toString().equals(rec.getJSONArray("weekdays").toString());
    }
    private static JSONObject scheduleSet(Context ctx,long profile,JSONObject p)throws Exception{
        long tid=parseId(p,"id"),pid=parseId(p,"period_id");Object r=repo("ypb");
        if(!p.has("baseline_start"))return error("baseline_start_required");
        final JSONObject[] result=new JSONObject[1];
        transaction(r,"O",()->{
            if(NativeUlives.profile()!=profile)throw new IllegalStateException("profile_changed");
            Object old=requirePendingTask(ctx,profile,tid,pid);if(field(old,"y")!=null)throw new IllegalArgumentException("counted_task_editor_not_supported");
            requireNoTaskProgress(ctx,tid);String history=taskHistoricalState(ctx,profile,tid);
            Object config=recurrenceModel(ctx,profile,p,field(old,"q"));
            Object updated=call(c("a1c"),"a",ts("a1c",long.class,String.class,String.class,String.class,List.class,"ng7","ng7",Long.class,Long.class,List.class,"qe9","q3c",List.class,List.class,"rt9",int.class,int.class,int.class,"hpb",boolean.class,String.class,"rhb",int.class),old,0L,null,null,null,null,null,null,null,null,null,config,null,null,null,null,0,0,0,null,false,null,null,268435455 & ~65536);
            if(NativeUlives.profile()!=profile)throw new IllegalStateException("profile_changed");requirePendingTask(ctx,profile,tid,pid);requireNoTaskProgress(ctx,tid);
            call(r,"l1",ts("a1c"),updated);
            if(!history.equals(taskHistoricalState(ctx,profile,tid)))throw new IllegalStateException("historical_period_changed");
            JSONObject actual=scheduleRead(ctx,profile,id(tid));if(actual.has("error")||!recurrenceVerified(actual,config))throw new IllegalStateException("native_schedule_normalized_or_not_verified");
            result[0]=actual;return null;
        });
        call(r,"u0",ts(long.class,String.class),tid,"Bridge schedule update");
        JSONObject actual=scheduleRead(ctx,profile,id(tid));
        if(result[0]==null||!actual.getJSONObject("recurrence").toString().equals(result[0].getJSONObject("recurrence").toString()))
            return actual.put("error","native_schedule_readback_changed");
        return actual;
    }
    private static List<Object> templates(Context ctx,long profile,long tid,Object r)throws Exception{
        List<?> originals=(List<?>)call(c("qfb"),"b",ts("qfb",long.class,Long.class,int.class),field(r,"b"),tid,null,14);
        JSONArray rows=query(ctx,"SELECT s.id FROM SubTaskSetting s JOIN Task t ON t.id=s.task_id WHERE t.profile_id=? AND t.id=? AND s.deleted_at IS NULL ORDER BY s.order_index,s.id",String.valueOf(profile),String.valueOf(tid));
        if(rows.length()!=originals.size()||rows.length()>=100)throw new IllegalStateException("native_subtask_templates_mismatch");
        Set<Long> ids=new HashSet<>();for(int i=0;i<rows.length();i++)ids.add(rows.getJSONObject(i).getLong("id"));List<Object> out=new ArrayList<>();
        for(Object s:originals){
            long id=n(field(s,"a"));if(n(field(s,"b"))!=tid||!ids.remove(id))throw new IllegalStateException("native_subtask_template_mismatch");
            if(field(s,"h")==null){Object rew=call(repo("hv9"),"u",ts("iv9",long.class),field(c("iv9"),"u"),id);if(rew!=null)s=call(c("tfb"),"a",ts("tfb",long.class,long.class,String.class,String.class,long.class,"xfb",List.class,"rt9",int.class),s,0L,0L,null,null,0L,null,null,rew,127);}
            out.add(s);
        }
        return out;
    }
    private static Object subtaskCopy(Object old,String title,String desc)throws Exception{
        return call(c("tfb"),"a",ts("tfb",long.class,long.class,String.class,String.class,long.class,"xfb",List.class,"rt9",int.class),old,0L,0L,title,desc,0L,null,null,null,255 & ~(4|8));
    }
    private static JSONArray subtaskTemplateRows(Context ctx,long profile,long tid)throws Exception{
        return query(ctx,"SELECT s.id AS subtask_setting_id,s.title,s.description,s.order_index FROM SubTaskSetting s JOIN Task t ON t.id=s.task_id WHERE t.profile_id=? AND t.id=? AND s.deleted_at IS NULL ORDER BY s.order_index,s.id",String.valueOf(profile),String.valueOf(tid));
    }
    private static String childRewardState(Context ctx,long profile,long tid)throws Exception{
        JSONArray count=query(ctx,"SELECT COUNT(*) AS n FROM RewardSource rs JOIN SubTaskSetting s ON s.id=rs.source_id JOIN Task t ON t.id=s.task_id JOIN Reward r ON r.reward_source_id=rs.id WHERE rs.source_type='SUBTASK' AND t.profile_id=? AND t.id=?",String.valueOf(profile),String.valueOf(tid));
        if(count.length()!=1||count.getJSONObject(0).getLong("n")>100)throw new IllegalStateException("subtask_rewards_require_native_editor");
        JSONArray state=query(ctx,"SELECT rs.id AS source_row_id,rs.source_id,r.id AS reward_id,r.reward_type,r.item_id,r.attribute_id,r.quantity,r.quantity_variance FROM RewardSource rs JOIN SubTaskSetting s ON s.id=rs.source_id JOIN Task t ON t.id=s.task_id JOIN Reward r ON r.reward_source_id=rs.id WHERE rs.source_type='SUBTASK' AND t.profile_id=? AND t.id=? ORDER BY rs.id,r.id",String.valueOf(profile),String.valueOf(tid));
        if(state.length()!=count.getJSONObject(0).getLong("n"))throw new IllegalStateException("subtask_rewards_unavailable");return state.toString();
    }
    private static JSONObject editSubtask(Context ctx,long profile,JSONObject p,boolean creating)throws Exception{
        long tid=parseId(p,"id"),pid=parseId(p,"period_id"),requested=creating?0:parseId(p,"subtask_setting_id");Object r=repo("ypb");
        if(p.has("rewards"))return error("subtask_reward_edit_not_supported");
        if(!creating&&!p.has("title")&&!p.has("description"))return error("subtask_fields_required");
        final JSONObject[] result=new JSONObject[1];
        Object callback=Proxy.newProxyInstance(c("t55").getClassLoader(),new Class<?>[]{c("t55")},(o,m,args)->{
            if(!"f".equals(m.getName()))return callbackObjectMethod(o,m,args,"Subtask edit transaction");
            if(args==null||args.length!=1||args[0]==null||NativeUlives.profile()!=profile)throw new IllegalStateException("profile_or_transaction_changed");
            Object task=requirePendingTask(ctx,profile,tid,pid);if(field(task,"y")!=null)throw new IllegalArgumentException("counted_task_editor_not_supported");
            String history=taskHistoricalState(ctx,profile,tid),rewards=childRewardState(ctx,profile,tid);
            JSONArray before=subtaskTemplateRows(ctx,profile,tid);
            List<Object> want=templates(ctx,profile,tid,r);if(want.size()>=60&&creating)throw new IllegalArgumentException("too_many_subtasks");
            String title=null,desc=null;Set<Long> oldIds=new HashSet<>();Map<Long,JSONObject> beforeMap=new HashMap<>();boolean found=false;
            for(int i=0;i<before.length();i++){JSONObject v=before.getJSONObject(i);beforeMap.put(v.getLong("subtask_setting_id"),v);}
            for(int i=0;i<want.size();i++){
                Object old=want.get(i);long oid=n(field(old,"a"));oldIds.add(oid);
                if(!creating&&oid==requested){
                    found=true;if(query(ctx,"SELECT id FROM SubTaskPeriod WHERE task_period_id=? AND subtask_setting_id=? AND removed_at IS NULL AND status='PENDING'",String.valueOf(pid),String.valueOf(requested)).length()!=1)throw new IllegalArgumentException("subtask_not_pending");
                    title=text(p,"title",(String)field(old,"c"),200);desc=text(p,"description",(String)field(old,"d"),2000);want.set(i,subtaskCopy(old,title,desc));
                }
            }
            if(creating){title=text(p,"title",null,200);desc=text(p,"description",null,2000);if(title==null)throw new IllegalArgumentException("title_required");want.add(create("tfb",ts(long.class,long.class,String.class,String.class,long.class,"xfb",List.class,"rt9"),-1L,tid,title,desc,0L,null,Collections.emptyList(),null));}
            else if(!found)throw new IllegalArgumentException("subtask_not_found");
            if(NativeUlives.profile()!=profile)throw new IllegalStateException("profile_changed");requirePendingTask(ctx,profile,tid,pid);
            Object tx=create("tz9",ts(Object.class,Object.class,Object.class,int.class),r,task,want,19);
            call(tx,"f",ts(Object.class),args[0]); // pass the actual native transaction context, not a fabricated value
            requirePendingTask(ctx,profile,tid,pid);
            if(!history.equals(taskHistoricalState(ctx,profile,tid))||!rewards.equals(childRewardState(ctx,profile,tid)))throw new IllegalStateException("subtask_history_or_rewards_changed");
            JSONArray after=subtaskTemplateRows(ctx,profile,tid);if(after.length()!=want.size())throw new IllegalStateException("subtask_edit_not_verified");
            int matched=0;long savedId=0;Set<Long> retained=new HashSet<>();
            for(int i=0;i<after.length();i++){
                JSONObject obj=after.getJSONObject(i);long aid=obj.getLong("subtask_setting_id");
                if(oldIds.contains(aid))retained.add(aid);
                if((creating&&!oldIds.contains(aid))||(!creating&&aid==requested)){savedId=aid;if(title.equals(obj.getString("title"))&&Objects.equals(desc,nullable(obj,"description")))matched++;}
                else{
                    JSONObject prior=beforeMap.get(aid);
                    if(prior==null||!prior.getString("title").equals(obj.getString("title"))||!Objects.equals(nullable(prior,"description"),nullable(obj,"description"))||prior.getLong("order_index")!=obj.getLong("order_index"))throw new IllegalStateException("unrelated_subtask_changed");
                }
            }
            if(matched!=1||savedId<=0||!retained.equals(oldIds))throw new IllegalStateException("subtask_edit_not_verified");
            JSONArray period=query(ctx,"SELECT sp.id,COALESCE(sp.title_snapshot,s.title) AS title FROM SubTaskPeriod sp JOIN SubTaskSetting s ON s.id=sp.subtask_setting_id WHERE sp.task_period_id=? AND s.task_id=? AND s.id=? AND s.deleted_at IS NULL AND sp.removed_at IS NULL AND sp.status='PENDING'",String.valueOf(pid),String.valueOf(tid),String.valueOf(savedId));
            if(period.length()!=1||!title.equals(period.getJSONObject(0).getString("title")))throw new IllegalStateException("subtask_period_snapshot_not_verified");
            result[0]=id(tid).put("subtask_setting_id",String.valueOf(savedId)).put("period_id",String.valueOf(pid)).put("subtask_period_id",String.valueOf(period.getJSONObject(0).getLong("id"))).put("subtasks",after);
            return field(c("bsd"),"a");
        });
        call(call(r,"O",ts()),"z",ts("t55"),callback);call(r,"u0",ts(long.class,String.class),tid,"Bridge subtask edit");
        if(result[0]==null||!subtaskTemplateRows(ctx,profile,tid).toString().equals(result[0].getJSONArray("subtasks").toString()))return error("subtask_edit_not_verified");
        return result[0];
    }
    private static String stableReflectionId(long profile,long tid,long pid){
        return UUID.nameUUIDFromBytes(("ulives-task-reflection-v2:"+profile+":"+tid+":"+pid).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }
    private static JSONObject savePeriodReflection(Context ctx,long profile,long tid,long pid,String title,String content,Long mood)throws Exception{
        if(NativeUlives.profile()!=profile)throw new IllegalStateException("profile_changed");
        String prof=String.valueOf(profile),task=String.valueOf(tid),period=String.valueOf(pid),stable=stableReflectionId(profile,tid,pid);
        JSONArray rows=query(ctx,"SELECT p.completed_time FROM TaskPeriod p JOIN Task t ON t.id=p.task_id WHERE t.profile_id=? AND t.id=? AND p.id=? AND p.status='COMPLETED' AND p.completed_time IS NOT NULL",prof,task,period);
        if(rows.length()!=1)return error("completed_period_required");
        long completed=rows.getJSONObject(0).getLong("completed_time");
        JSONArray receipt=query(ctx,"SELECT primary_note_id FROM NoteSaveReceipt WHERE profile_id=? AND command_id=?",prof,stable+"-reflection");
        if(receipt.length()>1)return error("reflection_receipt_unverified");
        if(receipt.length()==0){
            JSONArray after=query(ctx,"SELECT MIN(p.completed_time) AS next_time FROM TaskPeriod p JOIN Task t ON t.id=p.task_id WHERE t.profile_id=? AND t.id=? AND p.status='COMPLETED' AND p.completed_time>?",prof,task,String.valueOf(completed));
            if(after.length()!=1)return error("reflection_history_unverified");
            String stop=after.getJSONObject(0).isNull("next_time")?String.valueOf(Long.MAX_VALUE):String.valueOf(after.getJSONObject(0).getLong("next_time"));
            if(query(ctx,"SELECT id FROM Note WHERE profile_id=? AND related_type='TASK' AND related_id=? AND created_at>=? AND created_at<? LIMIT 1",prof,task,String.valueOf(completed),stop).length()!=0)
                return error("possible_existing_reflection_requires_review");
        }
        JSONObject note=saveTaskReflection(ctx,profile,tid,title,stable,content,mood);
        return note.put("period_id",period);
    }
    private static JSONObject subtaskBatchReadback(Context ctx,long profile,long tid,long pid,Set<Long> wanted,JSONArray done,JSONArray already,String code,Long failed)throws Exception{
        if(NativeUlives.profile()!=profile)return id(tid).put("error","profile_changed").put("completed_ids",done).put("already_completed_ids",already);
        JSONArray states=new JSONArray(),remaining=new JSONArray();
        for(long sid:wanted){
            JSONArray rows=query(ctx,"SELECT sp.status FROM SubTaskPeriod sp JOIN SubTaskSetting s ON s.id=sp.subtask_setting_id JOIN TaskPeriod tp ON tp.id=sp.task_period_id JOIN Task t ON t.id=tp.task_id WHERE t.profile_id=? AND t.id=? AND tp.id=? AND sp.id=? AND s.task_id=t.id AND sp.removed_at IS NULL AND s.deleted_at IS NULL",String.valueOf(profile),String.valueOf(tid),String.valueOf(pid),String.valueOf(sid));
            String state=rows.length()==1?rows.getJSONObject(0).getString("status"):"unknown";states.put(new JSONObject().put("subtask_period_id",String.valueOf(sid)).put("status",state));if("PENDING".equals(state))remaining.put(String.valueOf(sid));
        }
        JSONArray parent=query(ctx,"SELECT p.status FROM TaskPeriod p JOIN Task t ON t.id=p.task_id WHERE t.profile_id=? AND t.id=? AND p.id=?",String.valueOf(profile),String.valueOf(tid),String.valueOf(pid));
        JSONObject out=id(tid).put("period_id",String.valueOf(pid)).put("completed_ids",done).put("already_completed_ids",already).put("remaining_ids",remaining).put("states",states).put("parent_completed",parent.length()==1&&"COMPLETED".equals(parent.getJSONObject(0).getString("status")));
        if(code!=null)out.put("error",code);if(failed!=null)out.put("failed_id",String.valueOf(failed));return out;
    }
    private static JSONObject completeSubtasksBatch(Context ctx,long profile,JSONObject p,String requestId)throws Exception{
        long tid=parseId(p,"id"),pid=parseId(p,"period_id");requirePendingTask(ctx,profile,tid,pid);
        JSONArray ids=p.getJSONArray("subtask_period_ids");if(ids.length()<1||ids.length()>30)return error("invalid_batch_size");
        LinkedHashSet<Long> wanted=new LinkedHashSet<>();Map<Long,String> prior=new LinkedHashMap<>();String pt=String.valueOf(pid),tt=String.valueOf(tid);
        for(int i=0;i<ids.length();i++){
            if(!(ids.get(i) instanceof String))return error("invalid_subtask_id");
            long sid=parseId(new JSONObject().put("sid",ids.get(i)),"sid");if(!wanted.add(sid))return error("duplicate_subtask_id");
            JSONArray rows=query(ctx,"SELECT sp.status FROM SubTaskPeriod sp JOIN SubTaskSetting s ON s.id=sp.subtask_setting_id JOIN TaskPeriod tp ON tp.id=sp.task_period_id JOIN Task t ON t.id=tp.task_id WHERE t.profile_id=? AND t.id=? AND tp.id=? AND sp.id=? AND s.task_id=t.id AND sp.removed_at IS NULL AND s.deleted_at IS NULL",String.valueOf(profile),tt,pt,String.valueOf(sid));
            if(rows.length()!=1)return error("subtask_not_found");String s=rows.getJSONObject(0).getString("status");if(!"PENDING".equals(s)&&!"COMPLETED".equals(s))return error("subtask_not_pending");prior.put(sid,s);
        }
        String reflection=reflectionText(p);Long mood=reflectionMood(ctx,profile,p);if(mood!=null&&reflection==null)return error("reflection_text_required");
        JSONArray done=new JSONArray(),already=new JSONArray();boolean parent=false;
        for(long sid:wanted){
            if("COMPLETED".equals(prior.get(sid))){already.put(String.valueOf(sid));continue;}
            if(parent)return subtaskBatchReadback(ctx,profile,tid,pid,wanted,done,already,"parent_completed_before_batch_end",sid);
            if(NativeUlives.profile()!=profile)return id(tid).put("error","profile_changed").put("completed_ids",done).put("already_completed_ids",already);
            try{
                JSONObject one=execute(ctx,profile,"subtasks.complete",id(tid).put("period_id",pt).put("subtask_period_id",String.valueOf(sid)),requestId);
                if(one.has("error")||!one.optBoolean("completed",false))return subtaskBatchReadback(ctx,profile,tid,pid,wanted,done,already,"batch_partial",sid);
                done.put(String.valueOf(sid));parent=one.optBoolean("parent_completed",false);
            }catch(Throwable e){if(NativeUlives.profile()!=profile)return id(tid).put("error","profile_changed").put("completed_ids",done).put("already_completed_ids",already);return subtaskBatchReadback(ctx,profile,tid,pid,wanted,done,already,"batch_partial_or_verification_required",sid);}
        }
        JSONObject out=subtaskBatchReadback(ctx,profile,tid,pid,wanted,done,already,null,null);
        if(out.optBoolean("parent_completed",false)){
            JSONObject task=row(ctx,"Task",profile,tid);
            if(reflection!=null){try{JSONObject note=savePeriodReflection(ctx,profile,tid,pid,task.getString("title"),reflection,mood);if(note.has("error"))out.put("error",note.getString("error"));else out.put("note_id",note.getString("note_id"));}catch(Throwable e){out.put("error","completed_but_reflection_not_verified");}}
            else out.put("reflection_requested",query(ctx,"SELECT id FROM Task WHERE id=? AND profile_id=? AND needs_reflection=1",tt,String.valueOf(profile)).length()==1);
        } else if(reflection!=null)out.put("reflection_state","not_saved_parent_pending");
        return out;
    }
    static JSONObject execute(Context ctx,long profile,String op,JSONObject p,String requestId)throws Exception{
        if(profile!=profile())return error("active_profile_changed");
        if(!"1.14.6".equals(ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName))return error("unsupported_app_version");
        if(!ModuleCapabilities.allows(op,p))return error("module_not_installed_or_unsupported_operation");
        if(p.optLong("points",0)!=0||p.has("due_date"))return error("rewards_and_scheduling_not_supported_in_beta");
        String profileId=String.valueOf(profile);
        switch(op){
            case "backup.ready":
            case "backup.status":
            case "backup.start":
            case "backup.media_start": return NativeBackup.execute(ctx,profile,op,p,requestId);
            case "images.list":
            case "images.preview":
            case "images.snapshot":
            case "images.attach":
                return ImagesHelper.execute(ctx,profile,op,p,(targetId,safeRef)->attributeSave(ctx,profile,new JSONObject().put("id",String.valueOf(targetId)).put("icon",safeRef),true));
            case "entities.delete_preview": return deletionPreview(ctx,profile,p.getString("kind"),parseId(p,"id"));
            case "entities.delete": return deleteEntity(ctx,profile,p);
            case "groups.create": return groupCreate(ctx,profile,p);
            case "categories.list": {
                JSONObject categories=new JSONObject();
                if(ModuleCapabilities.hasTasks())categories
                   .put("tasks",query(ctx,"SELECT id,title,group_id FROM TaskList WHERE profile_id=? ORDER BY order_index,id LIMIT 100",profileId))
                   .put("task_groups",query(ctx,"SELECT id,title FROM TaskListGroup WHERE profile_id=? ORDER BY order_index,id LIMIT 100",profileId));
                if(ModuleCapabilities.hasShop())categories
                   .put("shop",query(ctx,"SELECT id,name AS title,description,group_id FROM ItemList WHERE profile_id=? ORDER BY order_index,id LIMIT 100",profileId))
                   .put("shop_groups",query(ctx,"SELECT id,name AS title,description FROM ItemListGroup WHERE profile_id=? ORDER BY order_index,id LIMIT 100",profileId));
                if(ModuleCapabilities.hasAchievements())categories
                   .put("achievements",query(ctx,"SELECT id,name AS title,description,group_id,display_mode FROM AchievementList WHERE profile_id=? ORDER BY order_index,id LIMIT 100",profileId))
                   .put("achievement_groups",query(ctx,"SELECT id,title FROM AchievementListGroup WHERE profile_id=? ORDER BY order_index,id LIMIT 100",profileId));
                return categories;
            }
            case "categories.task_create": return categoryCreate(ctx,profile,p,false);
            case "categories.shop_create": return categoryCreate(ctx,profile,p,true);
            case "categories.achievement_create": return achievementCategoryCreate(ctx,profile,p);
            case "categories.achievement_create_batch": return achievementCategoryBatch(ctx,profile,p);
            case "achievements.create_batch": return achievementCreateBatch(ctx,profile,p,requestId);
            case "attributes.dependencies": return AttributeDependencies.execute(ctx,profile,p);
            case "attributes.list": {
                JSONArray models=query(ctx,"SELECT id,name AS title,is_default,model_kind,prevent_negative_experience,per_level_gradients_json AS internal_config FROM LevelModel WHERE profile_id=? ORDER BY order_index,id LIMIT 100",profileId);
                for(int i=0;i<models.length();i++){JSONObject model=models.getJSONObject(i);String nativeConfig=nullable(model,"internal_config");model.remove("internal_config");if(model.optInt("model_kind")==1){try{Object bounds=call(c("kw8"),"c",ts(String.class),nativeConfig);model.put("minimum",n(field(bounds,"a"))).put("maximum",n(field(bounds,"b")));}catch(Throwable ignored){}}}
                return new JSONObject().put("attributes",query(ctx,"SELECT a.id,a.name AS title,a.description,a.icon,a.color,a.group_id,e.experience,e.level_model_id,e.follows_default,l.model_kind,l.name AS level_model_name,r.user_enabled AS reset_enabled FROM Attribute a LEFT JOIN UserAttributeExperience e ON a.id=e.attribute_id AND a.profile_id=e.profile_id LEFT JOIN LevelModel l ON e.level_model_id=l.id AND e.profile_id=l.profile_id LEFT JOIN AttributeResetRuleRecord r ON r.profile_id=a.profile_id AND r.attribute_id=a.id WHERE a.profile_id=? ORDER BY a.order_index,a.id LIMIT 100",profileId))
                  .put("groups",query(ctx,"SELECT id,name AS title,description FROM AttributeGroup WHERE profile_id=? ORDER BY order_index,id LIMIT 100",profileId))
                  .put("level_models",models);
            }
            case "attributes.create": if(p.has("icon")&&!ImagesHelper.plainIcon(p.getString("icon")))return error("use_images_attach_for_icons");return attributeSave(ctx,profile,p,false);
            case "attributes.update": if(p.has("icon")&&!ImagesHelper.plainIcon(p.getString("icon")))return error("use_images_attach_for_icons");return attributeSave(ctx,profile,p,true);
            case "inventory.normalize_negative":
            case "categories.shop_info":
            case "categories.shop_group_info":
            case "categories.shop_update":
            case "categories.shop_group_update":
            case "categories.shop_delete":
            case "categories.shop_group_delete": return ShopModule.execute(ctx,profile,op,p);
            case "shop.effects_list":
            case "shop.effect_edit": return ShopEffects.execute(ctx,profile,op,p);
            case "inventory.adjust": return adjustInventory(ctx,profile,p);
            case "achievements.complete": return completeAchievement(ctx,profile,p);
            case "inventory.list":
                return new JSONObject().put("items",query(ctx,"SELECT i.id,i.name AS title,COALESCE(u.quantity,0) AS quantity FROM Item i LEFT JOIN UserInventory u ON i.id=u.item_id AND i.profile_id=u.profile_id WHERE i.profile_id=? ORDER BY i.id LIMIT 100",profileId));
            case "shop.price": return offerPrice(ctx,profile,p);
            case "tasks.rewards_list": {long tid=parseId(p,"id");row(ctx,"Task",profile,tid);return id(tid).put("rewards",readRewardSpecs(ctx,tid,false));}
            case "tasks.rewards_set": return setTaskRewards(ctx,profile,p,false);
            case "achievements.rewards_list": {long aid=parseId(p,"id");row(ctx,"Achievement",profile,aid);return id(aid).put("rewards",readRewardSpecs(ctx,aid,true));}
            case "achievements.rewards_set": return setTaskRewards(ctx,profile,p,true);
            case "tasks.list":
                JSONArray taskRows=query(ctx,"SELECT id,title,description,status,list_id,needs_reflection FROM Task WHERE profile_id=? ORDER BY id DESC LIMIT 100",profileId);
                Object taskRepo=repo("ypb");
                for(int index=0;index<taskRows.length();index++){
                    JSONObject item=taskRows.getJSONObject(index);
                    try{Object task=call(taskRepo,"U",ts(long.class,boolean.class),item.getLong("id"),true);Object period=task==null?null:field(task,"r");if(period!=null)item.put("period_id",String.valueOf(n(field(period,"a"))));}catch(Exception ignored){}
                }
                return new JSONObject().put("tasks",taskRows);
            case "achievements.list":
                return achievementRead(ctx,profile,p);
            case "shop.list":
                return new JSONObject().put("items",query(ctx,"SELECT id,name AS title,description,list_id FROM Item WHERE profile_id=? ORDER BY id DESC LIMIT 100",profileId))
                  .put("offers",query(ctx,"SELECT a.id,a.name AS title,a.description, i.item_id AS cost_item_id,i.quantity AS price,o.item_id AS reward_item_id FROM AcquisitionPath a LEFT JOIN InputGroupItem i ON a.input_group_id=i.group_id LEFT JOIN OutputGroup g ON g.acquisition_path_id=a.id LEFT JOIN PathOutput o ON o.output_group_id=g.id WHERE a.profile_id=? AND a.path_type='SHOP' ORDER BY a.id DESC LIMIT 100",profileId));
            case "tasks.schedule_get": return scheduleRead(ctx,profile,p);
            case "tasks.schedule_set": return scheduleSet(ctx,profile,p);
            case "tasks.create": {
                String title=text(p,"title",null,200),desc=text(p,"description",null,2000);
                if(title==null)return error("title_required");
                Object r=repo("ypb");
                Object intended=p.has("rewards")?rewardModel(ctx,profile,p.getJSONArray("rewards"),false,0L,0L,""):reward(false);
                long id=n(call(r,"B",ts("a1c",List.class),taskModel(profile,title,desc,selectedList(ctx,profile,p,"TaskList"),p.optBoolean("needs_reflection",false),intended),Collections.emptyList()));
                verify(ctx,"Task",profile,id,title,desc);if(p.has("rewards")&&!checkRewardSpecs(ctx,id,false,p.getJSONArray("rewards")))return error("created_task_reward_not_verified").put("created_task_id",String.valueOf(id));return id(id);
            }
            case "tasks.update": {
                long id=parseId(p,"id"); Object r=repo("ypb");
                JSONObject existing=row(ctx,"Task",profile,id);
                String title=text(p,"title",existing.getString("title"),200),desc=text(p,"description",existing.optString("description",null),2000);
                Object old=call(r,"U",ts(long.class,boolean.class),id,true);
                if(old==null||n(field(old,"b"))!=profile)return error("not_found");
                // Do not touch task periods, subtasks, reward values, or recurrence data.
                if(!((List<?>)field(old,"p")).isEmpty())return error("complex_task_edit_not_supported_in_beta");
                Object updated=taskCopy(old,title,desc,selectedList(ctx,profile,p,"TaskList"),p.optBoolean("needs_reflection",false),p.has("list_id"),p.has("needs_reflection"));
                transaction(r,"O",()->call(r,"l1",ts("a1c"),updated));
                call(r,"u0",ts(long.class,String.class),id,"Bridge update");
                verify(ctx,"Task",profile,id,title,desc);return id(id);
            }
            case "subtasks.create": return editSubtask(ctx,profile,p,true);
            case "subtasks.update": return editSubtask(ctx,profile,p,false);
            case "subtasks.complete_batch": return completeSubtasksBatch(ctx,profile,p,requestId);
            case "subtasks.list": {
                long taskId=parseId(p,"id");row(ctx,"Task",profile,taskId);Object r=repo("ypb"),task=call(r,"U",ts(long.class,boolean.class),taskId,true);
                if(task==null||n(field(task,"b"))!=profile)return error("not_found");Object period=field(task,"r");if(period==null)return error("no_active_period");long pid=n(field(period,"a"));
                JSONArray sub=query(ctx,"SELECT sp.id AS subtask_period_id,sp.subtask_setting_id,sp.task_period_id AS period_id,COALESCE(sp.title_snapshot,s.title) AS title,sp.status FROM SubTaskPeriod sp JOIN SubTaskSetting s ON s.id=sp.subtask_setting_id JOIN TaskPeriod tp ON tp.id=sp.task_period_id JOIN Task t ON t.id=tp.task_id WHERE t.id=? AND t.profile_id=? AND tp.id=? AND s.task_id=t.id AND sp.removed_at IS NULL AND s.deleted_at IS NULL ORDER BY COALESCE(sp.order_snapshot,s.order_index),sp.id LIMIT 100",String.valueOf(taskId),String.valueOf(profile),String.valueOf(pid));
                return id(taskId).put("period_id",String.valueOf(pid)).put("subtasks",sub);
            }
            case "subtasks.complete": {
                long taskId=parseId(p,"id"),pid=parseId(p,"period_id"),sid=parseId(p,"subtask_period_id");
                Object r=repo("ypb"),task=call(r,"U",ts(long.class,boolean.class),taskId,true);if(task==null||n(field(task,"b"))!=profile)return error("not_found");
                Object period=field(task,"r");if(period==null||n(field(period,"a"))!=pid)return error("task_period_changed");
                String tid=String.valueOf(taskId),prof=String.valueOf(profile),spid=String.valueOf(pid),ssid=String.valueOf(sid);
                JSONArray valid=query(ctx,"SELECT sp.status,tp.status AS parent_status,t.status AS task_status,t.needs_reflection FROM SubTaskPeriod sp JOIN SubTaskSetting s ON s.id=sp.subtask_setting_id JOIN TaskPeriod tp ON tp.id=sp.task_period_id JOIN Task t ON t.id=tp.task_id WHERE t.id=? AND t.profile_id=? AND tp.id=? AND sp.id=? AND s.task_id=t.id AND sp.removed_at IS NULL AND s.deleted_at IS NULL",tid,prof,spid,ssid);
                if(valid.length()!=1)return error("subtask_not_found");JSONObject prior=valid.getJSONObject(0);
                if(!"PENDING".equals(prior.getString("status"))||!"PENDING".equals(prior.getString("parent_status"))||!"ACTIVE".equals(prior.getString("task_status")))return error("subtask_not_pending");
                if(NativeUlives.profile()!=profile)return error("profile_changed");requirePendingTask(ctx,profile,taskId,pid);
                Object response=call(c("ypb"),"d",ts("ypb",long.class),r,sid);
                JSONArray after=query(ctx,"SELECT sp.status,tp.status AS parent_status FROM SubTaskPeriod sp JOIN TaskPeriod tp ON tp.id=sp.task_period_id WHERE sp.id=? AND tp.id=? AND tp.task_id=?",ssid,spid,tid);
                if(!Boolean.TRUE.equals(call(response,"a",ts()))||after.length()!=1||!"COMPLETED".equals(after.getJSONObject(0).getString("status")))return error("subtask_completion_not_verified");
                boolean parentCompleted="COMPLETED".equals(after.getJSONObject(0).getString("parent_status"));
                return id(taskId).put("period_id",spid).put("subtask_period_id",ssid).put("completed",true).put("parent_completed",parentCompleted).put("reflection_requested",parentCompleted&&prior.optInt("needs_reflection",0)==1);
            }
            case "moods.list":
                return new JSONObject().put("moods",query(ctx,"SELECT m.id,m.group_id,m.name_override,m.built_in_key,m.fallback_built_in_key,m.icon_override,m.color,m.is_group_default,g.name_override AS group_name,g.built_in_key AS group_key,g.fallback_built_in_key AS group_fallback_key,g.is_profile_default FROM MoodOption m JOIN MoodGroup g ON g.id=m.group_id AND g.profile_id=m.profile_id WHERE m.profile_id=? AND m.is_archived=0 AND g.is_archived=0 ORDER BY g.order_index,g.id,m.order_index,m.id LIMIT 100",profileId));
            case "tasks.reflect": {
                long taskId=parseId(p,"id");JSONObject existing=row(ctx,"Task",profile,taskId);
                String note=reflectionText(p);if(note==null)return error("reflection_text_required");
                if(!p.has("period_id"))return error("completed_period_id_required");
                return savePeriodReflection(ctx,profile,taskId,parseId(p,"period_id"),existing.getString("title"),note,reflectionMood(ctx,profile,p));
            }
            case "tasks.complete": {
                long taskId=parseId(p,"id");Object r=repo("ypb");JSONObject existing=row(ctx,"Task",profile,taskId);Object task=call(r,"U",ts(long.class,boolean.class),taskId,true);
                if(task==null||n(field(task,"b"))!=profile)return error("not_found");
                if(field(task,"y")!=null)return error("counted_task_requires_progress");
                String reflection=reflectionText(p);Long mood=reflectionMood(ctx,profile,p);
                if(Boolean.TRUE.equals(field(task,"z"))&&reflection==null)return error("reflection_text_required");
                if(mood!=null&&reflection==null)return error("reflection_text_required");
                Object period=field(task,"r");if(period==null)return error("no_active_period");long pid=n(field(period,"a"));
                if(p.has("period_id")&&pid!=parseId(p,"period_id"))return error("task_period_changed");
                JSONArray state=query(ctx,"SELECT status FROM TaskPeriod WHERE id=? AND task_id=?",String.valueOf(pid),String.valueOf(taskId));
                if(state.length()!=1||!"PENDING".equals(state.getJSONObject(0).getString("status")))return error("not_pending");
                if(!((List<?>)field(task,"p")).isEmpty()&&query(ctx,"SELECT id FROM SubTaskPeriod WHERE task_period_id=? AND removed_at IS NULL AND status!='COMPLETED' LIMIT 1",String.valueOf(pid)).length()!=0)return error("pending_subtasks_require_native_completion");
                Object response=call(c("ypb"),"a",ts("ypb","a1c",long.class,boolean.class,int.class),r,task,pid,false,28);
                if(!Boolean.TRUE.equals(call(response,"a",ts())))return error("native_app_rejected_completion");
                JSONArray after=query(ctx,"SELECT status FROM TaskPeriod WHERE id=? AND task_id=?",String.valueOf(pid),String.valueOf(taskId));
                if(after.length()!=1||!"COMPLETED".equals(after.getJSONObject(0).getString("status")))return error("completion_not_verified");
                JSONObject out=id(taskId).put("period_id",String.valueOf(pid)).put("completed",true);
                if(reflection!=null){try{JSONObject note=savePeriodReflection(ctx,profile,taskId,pid,existing.getString("title"),reflection,mood);if(note.has("error"))out.put("error",note.getString("error"));else out.put("note_id",note.getString("note_id"));}catch(Throwable e){return out.put("error","completed_but_reflection_not_verified");}}
                return out;
            }
            case "achievements.create":{
                String title=text(p,"title",null,200),desc=text(p,"description",null,2000);if(title==null)return error("title_required");
                Object r=repo("ys");
                Long lid=achievementList(ctx,profile,p,true,null);if(lid==null)return error("achievement_category_required");Object target=achievementTarget(ctx,profile,lid,p,null);
                Object intended=p.has("rewards")?rewardModel(ctx,profile,p.getJSONArray("rewards"),true,0L,0L,""):reward(true);
                long id=n(call(r,"j",ts(long.class,Long.class,String.class,String.class,String.class,boolean.class,boolean.class,"jb",List.class,"rt9","ng7",boolean.class,String.class,boolean.class),
                    profile,lid,title,desc,"🏆",false,true,field(c("jb"),"t"),Collections.emptyList(),intended,target,false,null,false));
                verify(ctx,"Achievement",profile,id,title,desc);if(p.has("rewards")&&!checkRewardSpecs(ctx,id,true,p.getJSONArray("rewards")))return error("created_achievement_reward_not_verified").put("created_achievement_id",String.valueOf(id));if(!achievementTargetVerified(ctx,profile,id,target))return error("created_but_target_not_verified").put("created_achievement_id",String.valueOf(id));if(!nativeAchievementVisible(profile,id,lid))return error("created_but_native_list_not_verified").put("created_achievement_id",String.valueOf(id));return id(id).put("list_id",lid).put("target_date",p.optString("target_date",null));
            }
            case "achievements.update":{
                long id=parseId(p,"id");JSONObject existing=row(ctx,"Achievement",profile,id);
                String title=text(p,"title",existing.getString("title"),200),desc=text(p,"description",existing.optString("description",null),2000);
                Object r=repo("ys"),old=call(r,"B",ts(long.class,boolean.class),id,true);
                if(old==null||n(field(old,"b"))!=profile)return error("not_found");
                if(Boolean.TRUE.equals(field(old,"g"))||Boolean.TRUE.equals(field(old,"j"))||!((List<?>)field(old,"s")).isEmpty()||!"NONE".equals(((Enum<?>)field(old,"u")).name()))
                    return error("complex_achievement_edit_not_supported_in_beta");
                Long lid=achievementList(ctx,profile,p,false,(Long)field(old,"c"));if(lid==null)return error("achievement_category_required");Object target=achievementTarget(ctx,profile,lid,p,field(old,"i"));
                long out=n(call(r,"H",ts(long.class,long.class,Long.class,String.class,String.class,String.class,boolean.class,"jb",List.class,"rt9","ng7",boolean.class,boolean.class,String.class,boolean.class),
                    profile,id,lid,title,desc,field(old,"f")!=null?field(old,"f"):"🏆",false,field(old,"u"),field(old,"s"),field(old,"t"),target,false,false,null,Boolean.TRUE.equals(field(old,"x"))));
                if(out<=0)return error("native_app_rejected_update");verify(ctx,"Achievement",profile,id,title,desc);if(query(ctx,"SELECT id FROM Achievement WHERE profile_id=? AND id=? AND list_id=?",profileId,String.valueOf(id),String.valueOf(lid)).length()!=1)return error("achievement_category_not_verified");if(!achievementTargetVerified(ctx,profile,id,target))return error("updated_but_target_not_verified").put("updated_achievement_id",String.valueOf(id));if(!nativeAchievementVisible(profile,id,lid))return error("updated_but_native_list_not_verified").put("updated_achievement_id",String.valueOf(id));return id(id).put("list_id",lid);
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
                    profile,title,desc,"📦",selectedList(ctx,profile,p,"ItemList"),null,field(c("um6"),"INSTANCE"),null));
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
                if(p.has("price"))return error("use_shop_price_with_offer_id");
                long id=parseId(p,"id");JSONObject existing=row(ctx,"Item",profile,id);
                Object r=repo("gi6"),item=call(r,"y",ts(Long.class,long.class,boolean.class,boolean.class),profile,id,true,false);
                if(item==null||n(field(item,"b"))!=profile)return error("not_found");
                String title=text(p,"title",existing.getString("title"),200),desc=text(p,"description",existing.optString("description",null),2000);
                Object nativeUpdate=create("vl",ts("gi6",long.class,long.class,"qi6",String.class,String.class,String.class,String.class,Long.class,"vm6"),
                    r,profile,id,field(item,"m"),title,desc,field(item,"e"),field(item,"f"),p.has("list_id")?selectedList(ctx,profile,p,"ItemList"):field(item,"i"),field(item,"l"));
                call(call(r,"t",ts()),"z",ts("t55"),nativeUpdate);
                verify(ctx,"Item",profile,id,title,desc);return id(id);
            }
            default:return error("unsupported_operation");
        }
    }
}
