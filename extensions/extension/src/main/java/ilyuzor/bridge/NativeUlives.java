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
    private static Object newRewardEntry(Context ctx,long profile,String type,long id,RewardRange range)throws Exception {
        if("ITEM".equals(type)){row(ctx,"Item",profile,id);Object item=call(repo("gi6"),"y",ts(Long.class,long.class,boolean.class,boolean.class),profile,id,false,false);if(item==null||n(field(item,"b"))!=profile)throw new IllegalArgumentException("reward_item_not_found");return create("tl6",ts("hd6",int.class,int.class,int.class),item,range.amount,range.variance,0);}
        if("EXPERIENCE".equals(type)){row(ctx,"Attribute",profile,id);Map<?,?> attr=(Map<?,?>)call(repo("hf1"),"e",ts(long.class,Set.class),profile,Collections.singleton(id));Object x=attr.get(id);if(x==null||n(field(x,"a"))!=id)throw new IllegalArgumentException("reward_attribute_not_found");return create("tc4",ts("x91",int.class,int.class,int.class),x,range.amount,range.variance,0);}
        throw new IllegalArgumentException("invalid_reward_type");
    }
    private static Object rewardModel(Context ctx,long profile,JSONArray specs,boolean achievement,long sourceId,long entityId,String description)throws Exception {
        if(specs==null||specs.length()>32)throw new IllegalArgumentException("invalid_rewards");
        List<Object> exp=new ArrayList<>(),items=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<specs.length();i++){JSONObject v=specs.getJSONObject(i);String type=v.getString("type");long id=parseId(v,"id");RewardRange range=RewardRange.read(v);if(!seen.add(type+":"+id))throw new IllegalArgumentException("duplicate_reward");Object entry=newRewardEntry(ctx,profile,type,id,range);("ITEM".equals(type)?items:exp).add(entry);}
        return create("rt9",ts(long.class,"iv9",long.class,String.class,"ng7",List.class,List.class),sourceId,field(c("iv9"),achievement?"v":"t"),entityId,description==null?"":description,call(c("t1g"),"n",ts()),exp,items);
    }
    private static JSONArray readRewardSpecs(Context ctx,long entityId,boolean achievement)throws Exception {
        String type=achievement?"ACHIEVEMENT":"TASK";long total=count(ctx,"SELECT COUNT(*) AS n FROM RewardSource s JOIN Reward r ON r.reward_source_id=s.id WHERE s.source_type=? AND s.source_id=?",type,String.valueOf(entityId));
        if(total>100)throw new IllegalStateException("reward_list_requires_native_review");JSONArray rows=query(ctx,"SELECT r.id AS reward_id,r.reward_source_id AS source_row_id,r.reward_type AS type,CASE WHEN r.reward_type='ITEM' THEN r.item_id ELSE r.attribute_id END AS id,r.quantity AS amount,r.quantity_variance AS variance FROM RewardSource s JOIN Reward r ON r.reward_source_id=s.id WHERE s.source_type=? AND s.source_id=? ORDER BY r.id LIMIT 100",type,String.valueOf(entityId));
        if(rows.length()!=total)throw new IllegalStateException("reward_list_truncated");for(int i=0;i<rows.length();i++){JSONObject j=rows.getJSONObject(i);RewardRange.describe(j,j.getLong("amount"),j.getLong("variance"));}return rows;
    }
    private static String rewardKey(JSONObject j)throws Exception {String type=j.getString("type");if(!Arrays.asList("ITEM","EXPERIENCE").contains(type))throw new IllegalArgumentException("invalid_reward_type");return type+":"+parseId(j,"id");}
    private static Map<String,String> rewardRows(JSONArray rows,boolean exactIds)throws Exception {Map<String,String> out=new LinkedHashMap<>();for(int i=0;i<rows.length();i++){JSONObject j=rows.getJSONObject(i);String val=j.getLong("amount")+":"+j.getLong("variance");if(exactIds)val=parseId(j,"reward_id")+":"+parseId(j,"source_row_id")+":"+val;if(out.put(rewardKey(j),val)!=null)throw new IllegalStateException("duplicate_native_reward");}return out;}
    private static boolean checkRewardSpecs(Context ctx,long entityId,boolean achievement,JSONArray requested)throws Exception {
        Map<String,String> wanted=new HashMap<>();for(int i=0;i<requested.length();i++){JSONObject j=requested.getJSONObject(i);RewardRange v=RewardRange.read(j);if(wanted.put(rewardKey(j),v.amount+":"+v.variance)!=null)return false;}return wanted.equals(rewardRows(readRewardSpecs(ctx,entityId,achievement),false));
    }
    private static JSONObject rewardEntitySnapshot(Context ctx,long profile,long entityId,boolean achievement)throws Exception {
        String table=achievement?"Achievement":"Task",name=achievement?"name":"title";JSONArray rows=query(ctx,"SELECT id,"+name+" AS title,updated_at FROM "+table+" WHERE profile_id=? AND id=?",String.valueOf(profile),String.valueOf(entityId));if(rows.length()!=1)throw new IllegalArgumentException("reward_entity_not_found");return rows.getJSONObject(0);
    }
    private static JSONObject rewardSnapshot(Context ctx,long profile,long entityId,boolean achievement)throws Exception {JSONObject row=rewardEntitySnapshot(ctx,profile,entityId,achievement);row.put("rewards",readRewardSpecs(ctx,entityId,achievement));return row;}
    private static String nativeRewardKey(Object entry,boolean item)throws Exception {return (item?"ITEM":"EXPERIENCE")+":"+n(field(field(entry,"t"),"a"));}
    private static Map<String,Object> nativeRewardMap(Object model)throws Exception {Map<String,Object> out=new LinkedHashMap<>();if(model==null)return out;for(boolean item:new boolean[]{false,true})for(Object entry:(List<?>)field(model,item?"g":"f")){if(!c(item?"tl6":"tc4").isInstance(entry)||out.put(nativeRewardKey(entry,item),entry)!=null)throw new IllegalStateException("unknown_or_duplicate_native_reward");}return out;}
    private static Map<String,String> logicalNativeRewards(Map<String,Object> entries)throws Exception {Map<String,String> out=new LinkedHashMap<>();for(Map.Entry<String,Object> e:entries.entrySet())out.put(e.getKey(),n(field(e.getValue(),"u"))+":"+n(field(e.getValue(),"v")));return out;}
    // Match the native task editor's SQLDelight invalidation without submitting a full task edit.
    private static void invalidateTaskCard(Object repository)throws Exception {
        Object queries=field(field(call(repository,"O",ts()),"q"),"P");
        if(!c("hqc").isInstance(queries))throw new IllegalStateException("task_queries_unavailable");
        call(queries,"d0",ts(int.class,"t55"),369140680,create("fmc",ts(int.class),9));
    }
    private static JSONObject refreshTaskCard(Context ctx,long profile,JSONObject p)throws Exception {
        statusKeys(p,"id","expected_title","expected_updated_at","expected_rewards","confirmed");
        if(!Boolean.TRUE.equals(p.opt("confirmed")))return error("explicit_confirmation_required");
        long tid=statusId(p,"id"),updated=statusTimestamp(p,"expected_updated_at");
        String title=statusText(p,"expected_title",null,200);
        JSONArray expected=p.getJSONArray("expected_rewards");
        if(title==null||expected.length()==0||expected.length()>100)return error("configured_reward_required");
        Object r=repo("ypb");
        transaction(r,"O",()->{
            if(profile()!=profile)throw new IllegalStateException("profile_changed");
            JSONObject row=rewardEntitySnapshot(ctx,profile,tid,false);
            if(!title.equals(row.getString("title"))||updated!=row.getLong("updated_at"))
                throw new IllegalStateException("reward_entity_changed");
            JSONArray actual=readRewardSpecs(ctx,tid,false);
            if(!rewardRows(actual,true).equals(rewardRows(expected,true)))throw new IllegalStateException("reward_rules_changed");
            Object task=call(r,"U",ts(long.class,boolean.class),tid,true);
            if(task==null||n(field(task,"a"))!=tid||n(field(task,"b"))!=profile)
                throw new IllegalStateException("task_not_found");
            Object source=field(task,"u");
            if(source==null||n(field(source,"c"))!=tid||
               n(field(source,"a"))!=actual.getJSONObject(0).getLong("source_row_id")||
               !logicalNativeRewards(nativeRewardMap(source)).equals(rewardRows(actual,false)))
                throw new IllegalStateException("native_reward_model_mismatch");
            if(profile()!=profile)throw new IllegalStateException("profile_changed");
            invalidateTaskCard(r);
            return null;
        });
        return id(tid).put("native_rewards_verified",true).put("refresh_requested",true);
    }

    private static JSONObject setTaskRewards(Context ctx,long profile,JSONObject p,boolean achievement,boolean single)throws Exception {
        if(!Boolean.TRUE.equals(p.opt("confirmed")))return error("explicit_confirmation_required");long entityId=parseId(p,"id");Object r=repo(achievement?"ys":"ypb"),rewardRepo=repo("hv9");
        final Map<String,String> wanted=new LinkedHashMap<>();final boolean[] changedRule={false};
        transaction(r,achievement?"q":"O",()->{
            if(profile()!=profile)throw new IllegalStateException("active_profile_changed");JSONObject row=rewardEntitySnapshot(ctx,profile,entityId,achievement);if(!row.getString("title").equals(p.getString("expected_title"))||row.getLong("updated_at")!=p.getLong("expected_updated_at"))throw new IllegalStateException("reward_entity_changed");JSONArray actual=readRewardSpecs(ctx,entityId,achievement);if(!rewardRows(actual,true).equals(rewardRows(p.getJSONArray("expected_rewards"),true)))throw new IllegalStateException("reward_rules_changed");
            Object entity=call(r,achievement?"B":"U",ts(long.class,boolean.class),entityId,true);if(entity==null||n(field(entity,"b"))!=profile)throw new IllegalStateException("not_found");if(!achievement&&field(entity,"y")!=null)throw new IllegalStateException("counted_task_reward_edit_not_supported");Object source=field(entity,achievement?"t":"u");
            JSONArray sources=query(ctx,"SELECT id,description FROM RewardSource WHERE source_type=? AND source_id=? LIMIT 2",achievement?"ACHIEVEMENT":"TASK",String.valueOf(entityId));if(sources.length()>1)throw new IllegalStateException("native_reward_source_ambiguous");long sourceId=sources.length()==0?0L:sources.getJSONObject(0).getLong("id");if(sourceId>0&&(source==null||n(field(source,"a"))!=sourceId||n(field(source,"c"))!=entityId))throw new IllegalStateException("native_reward_source_mismatch");
            Map<String,Object> old=nativeRewardMap(source);if(!logicalNativeRewards(old).equals(rewardRows(actual,false)))throw new IllegalStateException("native_reward_model_mismatch");
            boolean replaceAll=!single&&Boolean.TRUE.equals(p.opt("replace_all"));Map<String,Object> edited=replaceAll?new LinkedHashMap<>():new LinkedHashMap<>(old);JSONArray requested=single?new JSONArray().put(p.getJSONObject("reward")):p.getJSONArray("rewards");if(requested.length()>32)throw new IllegalArgumentException("too_many_rewards");Set<String> seen=new HashSet<>();String action=single?p.getString("action"):"upsert";if(!Arrays.asList("upsert","remove").contains(action))throw new IllegalArgumentException("unsupported_reward_action");
            for(int j=0;j<requested.length();j++){JSONObject spec=requested.getJSONObject(j);String key=rewardKey(spec);if(!seen.add(key))throw new IllegalArgumentException("duplicate_reward");Object existing=old.get(key);if("remove".equals(action)){if(existing==null)throw new IllegalArgumentException("reward_not_found");edited.remove(key);continue;}RewardRange range=RewardRange.read(spec);String type=spec.getString("type");Object value=existing;if(existing==null)value=newRewardEntry(ctx,profile,type,parseId(spec,"id"),range);else if(n(field(existing,"u"))!=range.amount||n(field(existing,"v"))!=range.variance){boolean item="ITEM".equals(type);value=call(c(item?"tl6":"tc4"),"t0",ts(item?"tl6":"tc4",item?"hd6":"x91",int.class,int.class,int.class),existing,null,range.amount,range.variance,1);}edited.put(key,value);}
            if(edited.size()>32)throw new IllegalArgumentException("too_many_rewards");wanted.putAll(logicalNativeRewards(edited));if(wanted.equals(logicalNativeRewards(old)))return null;changedRule[0]=true;List<Object> exp=new ArrayList<>(),items=new ArrayList<>();for(Map.Entry<String,Object> e:edited.entrySet())(e.getKey().startsWith("ITEM:")?items:exp).add(e.getValue());
            Object changed=sourceId>0?call(c("rt9"),"a",ts("rt9",long.class,"iv9",long.class,"ng7",List.class,List.class,int.class),source,0L,null,0L,null,exp,items,23):create("rt9",ts(long.class,"iv9",long.class,String.class,"ng7",List.class,List.class),0L,field(c("iv9"),achievement?"v":"t"),entityId,"",call(c("t1g"),"n",ts()),exp,items);
            // Native editor recreates Reward rows, but keeps source id and exact unrelated model values/order/rand-key; never touches history.
            if(sourceId==0)call(rewardRepo,achievement?"l":"o",ts(long.class,"rt9"),entityId,changed);else call(rewardRepo,"J",ts("rt9"),changed);
            if(!wanted.equals(rewardRows(readRewardSpecs(ctx,entityId,achievement),false)))throw new IllegalStateException("reward_update_not_verified");
            if(!achievement)invalidateTaskCard(r);
            return null;
        });
        if(changedRule[0]){if(!achievement)call(r,"u0",ts(long.class,String.class),entityId,"Bridge reward update");else call(r,"A",ts());}JSONObject out=rewardSnapshot(ctx,profile,entityId,achievement);if(!wanted.equals(rewardRows(out.getJSONArray("rewards"),false)))return error("reward_update_not_verified");return out;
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
        if("item".equals(kind))return CurrencyModule.deletePreview(ctx,profile,id,false);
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
        }else{return error("unsupported_entity");}
        out.put("references",references);return out;
    }
    private static JSONObject deleteEntity(Context ctx,long profile,JSONObject p)throws Exception{
        String kind=p.getString("kind");long id=parseId(p,"id");
        if("item".equals(kind))return CurrencyModule.deleteItem(ctx,profile,p,false);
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
    // Native status-model configuration only; never edits experience/history directly.
    private static long statusBound(JSONObject p,String key)throws Exception {
        long x=statusInteger(p,key);
        if(x < -1000000000L || x > 1000000000L)throw new IllegalArgumentException("status_bound_outside_native_range");
        return x;
    }
    private static long statusInteger(JSONObject p,String key)throws Exception {
        Object v=p.get(key);
        if(!(v instanceof Number))throw new IllegalArgumentException("invalid_status_integer");
        try{return new java.math.BigDecimal(v.toString()).longValueExact();}
        catch(ArithmeticException|NumberFormatException e){throw new IllegalArgumentException("invalid_status_integer");}
    }
    private static long statusTimestamp(JSONObject p,String key)throws Exception {
        long value=statusInteger(p,key);
        if(value<0)throw new IllegalArgumentException("invalid_status_timestamp");
        return value;
    }
    private static void statusKeys(JSONObject p,String... names)throws Exception {
        Set<String> allowed=new HashSet<>(Arrays.asList(names));Iterator<String> keys=p.keys();
        while(keys.hasNext())if(!allowed.contains(keys.next()))throw new IllegalArgumentException("unknown_status_field");
    }
    private static long statusId(JSONObject p,String name)throws Exception {
        if(!(p.get(name) instanceof String))throw new IllegalArgumentException("invalid_status_id");
        return parseId(p,name);
    }
    private static String statusText(JSONObject p,String key,String fallback,int max)throws Exception {
        if(p.has(key)&&!(p.get(key) instanceof String))throw new IllegalArgumentException("invalid_status_text");
        return text(p,key,fallback,max);
    }
    private static JSONObject statusModelRow(Context ctx,long profile,long mid)throws Exception {
        JSONArray a=query(ctx,"SELECT id,name AS title,description,model_kind,is_default,updated_at,prevent_negative_experience,per_level_gradients_json AS config FROM LevelModel WHERE profile_id=? AND id=?",String.valueOf(profile),String.valueOf(mid));
        if(a.length()!=1)throw new IllegalArgumentException("model_not_found");JSONObject row=a.getJSONObject(0);
        return statusDecode(row,"config");
    }
    private static JSONObject statusDecode(JSONObject row,String key)throws Exception {
        if(row.getInt("model_kind")!=1||row.isNull(key))throw new IllegalArgumentException("not_status_model");
        Object config=call(c("kw8"),"a",ts(String.class),row.getString(key));
        if(config==null)throw new IllegalStateException("status_config_unverified");
        Object range=field(config,"c");
        if(range==null||call(range,"a",ts())!=null)throw new IllegalStateException("invalid_status_config");
        Object built=field(range,"c");
        if(!(built instanceof Boolean))throw new IllegalStateException("unknown_status_config");
        if(!Boolean.TRUE.equals(built)&&(n(field(config,"a"))!=2||!(field(config,"b") instanceof List)||!((List<?>)field(config,"b")).isEmpty()))
            throw new IllegalStateException("unknown_custom_status_config");
        row.remove(key);return row.put("status_config_verified",true).put("minimum",n(field(range,"a"))).put("maximum",n(field(range,"b"))).put("built_in",built);
    }
    private static String statusConfig(long min,long max)throws Exception {
        if(min>=max)throw new IllegalArgumentException("status_minimum_must_be_less_than_maximum");
        Object bounds=create("bdb",ts(long.class,long.class,boolean.class),min,max,false);
        if(call(bounds,"a",ts())!=null)throw new IllegalArgumentException("invalid_native_status_bounds");
        return (String)call(create("ow8",ts(int.class,List.class,"bdb"),2,Collections.emptyList(),bounds),"a",ts());
    }
    private static JSONObject verifyStatusCreation(Context ctx,long profile,long mid,String title,String desc,long min,long max)throws Exception {
        JSONObject out=statusModelRow(ctx,profile,mid);
        if(profile()!=profile||!title.equals(out.getString("title"))||!Objects.equals(desc,nullable(out,"description"))||
            out.getInt("is_default")!=0||out.optBoolean("built_in")||out.getLong("minimum")!=min||out.getLong("maximum")!=max||
            out.getInt("prevent_negative_experience")!=(min>=0?1:0))
            throw new IllegalStateException("status_model_creation_not_verified");
        JSONArray levels=query(ctx,"SELECT level,level_name,experience_required FROM LevelExperienceMap WHERE level_model_id=? ORDER BY level LIMIT 2",String.valueOf(mid));
        if(levels.length()!=1||levels.getJSONObject(0).getLong("level")!=1||levels.getJSONObject(0).getLong("experience_required")!=0)
            throw new IllegalStateException("status_model_level_map_not_verified");
        return out.put("levels",levels);
    }
    private static JSONObject statusModelCreate(Context ctx,long profile,JSONObject p)throws Exception {
        statusKeys(p,"title","description","minimum","maximum");
        String title=statusText(p,"title",null,200),desc=statusText(p,"description",null,2000);
        if(title==null)return error("title_required");
        if(desc!=null){desc=desc.trim();if(desc.isEmpty())desc=null;}
        final long min=statusBound(p,"minimum"),max=statusBound(p,"maximum");String config=statusConfig(min,max);String pid=String.valueOf(profile);
        Object ar=repo("hf1");if(profile()!=profile||n(call(ar,"t",ts(Long.class),(Object)null))!=profile)return error("profile_changed");
        Object db=call(ar,"g",ts());final String fdesc=desc;
        // Exact native status-creation callback (validates normal app entitlement and UI invariants).
        final Object nativeCb=create("fm",ts("hf1",long.class,String.class,String.class,String.class,long.class),ar,profile,title,desc,config,min);
        Class<?> fn=c("t55");Object cb=Proxy.newProxyInstance(fn.getClassLoader(),new Class<?>[]{fn},(self,m,values)->{
            if(!"f".equals(m.getName()))return callbackObjectMethod(self,m,values,"Status model create");
            if(profile()!=profile||n(call(ar,"t",ts(Long.class),(Object)null))!=profile)throw new IllegalStateException("profile_changed");
            JSONArray existing=query(ctx,"SELECT id FROM LevelModel WHERE profile_id=? AND name=? LIMIT 2",pid,title);
            if(existing.length()>1)throw new IllegalStateException("ambiguous_status_model_title");
            long mid;
            if(existing.length()==1){
                mid=existing.getJSONObject(0).getLong("id");
                verifyStatusCreation(ctx,profile,mid,title,fdesc,min,max);
            }else{
                mid=n(call(nativeCb,"f",ts(Object.class),values[0]));
                if(mid<=0)throw new IllegalStateException("native_status_model_creation_rejected");
                // Verify inside native transaction to roll back on unexpected result.
                verifyStatusCreation(ctx,profile,mid,title,fdesc,min,max);
            }
            return Long.valueOf(mid);
        });
        long mid=n(call(db,"n",ts("t55"),cb));
        if(mid<=0)return error("native_status_model_creation_rejected");
        call(ar,"o",ts());
        return verifyStatusCreation(ctx,profile,mid,title,desc,min,max);
    }
    private static boolean sameExpectedStatus(JSONObject row,long ts,String title,long min,long max)throws Exception {
        return !row.optBoolean("built_in")&&row.getInt("is_default")==0&&row.getLong("updated_at")==ts&&
            title.equals(row.getString("title"))&&row.getLong("minimum")==min&&row.getLong("maximum")==max;
    }
    private static JSONObject statusModelUpdate(Context ctx,long profile,JSONObject p)throws Exception {
        statusKeys(p,"id","confirmed","expected_updated_at","expected_title","expected_minimum","expected_maximum",
            "expected_bound_count","expected_bound_attribute_id","expected_experience","title","description","minimum","maximum");
        if(!Boolean.TRUE.equals(p.opt("confirmed")))return error("explicit_confirmation_required");
        long mid=statusId(p,"id");String pid=String.valueOf(profile),modelId=String.valueOf(mid);
        long expectedTs=statusTimestamp(p,"expected_updated_at"),expectedMin=statusBound(p,"expected_minimum"),expectedMax=statusBound(p,"expected_maximum");
        String expectedTitle=statusText(p,"expected_title",null,200);
        if(expectedTitle==null)return error("expected_title_required");
        long expectedCount=statusInteger(p,"expected_bound_count");
        if(expectedCount<0||expectedCount>1)return error("shared_or_changed_model_binding");
        if((expectedCount==1)!=p.has("expected_bound_attribute_id")||(expectedCount==1)!=p.has("expected_experience"))
            return error("expected_binding_state_required");
        long expectedAid=expectedCount==1?statusId(p,"expected_bound_attribute_id"):0,
            expectedXp=expectedCount==1?statusBound(p,"expected_experience"):0;
        JSONObject old=statusModelRow(ctx,profile,mid);
        if(old.optBoolean("built_in")||old.getInt("is_default")!=0)return error("built_in_or_default_model_not_editable");
        if(!sameExpectedStatus(old,expectedTs,expectedTitle,expectedMin,expectedMax))return error("model_changed_since_confirmation");
        String title=statusText(p,"title",old.getString("title"),200),desc=statusText(p,"description",nullable(old,"description"),2000);
        if(desc!=null){desc=desc.trim();if(desc.isEmpty())desc=null;}final String fdesc=desc;
        long min=p.has("minimum")?statusBound(p,"minimum"):old.getLong("minimum"),max=p.has("maximum")?statusBound(p,"maximum"):old.getLong("maximum");
        statusConfig(min,max);Object ar=repo("hf1"),db=call(ar,"g",ts());
        transaction(ar,"g",()->{
            if(profile()!=profile||n(call(ar,"t",ts(Long.class),(Object)null))!=profile)throw new IllegalStateException("profile_changed");
            JSONObject fresh=statusModelRow(ctx,profile,mid);
            if(!sameExpectedStatus(fresh,expectedTs,expectedTitle,expectedMin,expectedMax))throw new IllegalStateException("model_changed_since_confirmation");
            if(count(ctx,"SELECT COUNT(*) AS n FROM UserAttributeExperience WHERE level_model_id=? AND profile_id<>?",modelId,pid)!=0)
                throw new IllegalStateException("foreign_model_binding");
            JSONArray bound=query(ctx,"SELECT e.attribute_id AS id,e.experience FROM UserAttributeExperience e JOIN Attribute a ON a.id=e.attribute_id AND a.profile_id=e.profile_id WHERE e.profile_id=? AND e.level_model_id=? ORDER BY e.attribute_id LIMIT 2",pid,modelId);
            long total=count(ctx,"SELECT COUNT(*) AS n FROM UserAttributeExperience WHERE profile_id=? AND level_model_id=?",pid,modelId);
            if(total!=bound.length()||total>1||total!=expectedCount)throw new IllegalStateException("shared_or_changed_model_binding");
            if(total==1){
                JSONObject one=bound.getJSONObject(0);long aid=one.getLong("id"),xp=one.getLong("experience");
                if(aid!=expectedAid||xp!=expectedXp||xp<min||xp>max)throw new IllegalStateException("would_change_or_clamp_experience");
                if(count(ctx,"SELECT COUNT(*) AS n FROM AttributeResetRuleRecord WHERE attribute_id=?",String.valueOf(aid))!=0)
                    throw new IllegalStateException("reset_rule_requires_native_review");
            }
            if(count(ctx,"SELECT COUNT(*) AS n FROM LevelModel WHERE profile_id=? AND name=? AND id<>?",pid,title,modelId)!=0)
                throw new IllegalStateException("model_title_conflict");
            if(title.equals(fresh.getString("title"))&&Objects.equals(fdesc,nullable(fresh,"description"))&&min==expectedMin&&max==expectedMax)return null;
            // Native edit transaction enforces its own policy; prohibit every case that would clamp XP.
            call(db,"z",ts("t55"),create("te1",ts("hf1",long.class,long.class,long.class,long.class,String.class,String.class),ar,mid,min,max,profile,title,fdesc));
            JSONObject after=statusModelRow(ctx,profile,mid);
            if(profile()!=profile||!title.equals(after.getString("title"))||!Objects.equals(fdesc,nullable(after,"description"))||
                after.getLong("minimum")!=min||after.getLong("maximum")!=max||after.optBoolean("built_in")||after.getInt("is_default")!=0||
                after.getInt("prevent_negative_experience")!=(min>=0?1:0))throw new IllegalStateException("status_model_update_not_verified");
            JSONArray now=query(ctx,"SELECT e.attribute_id AS id,e.experience FROM UserAttributeExperience e WHERE e.profile_id=? AND e.level_model_id=? ORDER BY e.attribute_id LIMIT 2",pid,modelId);
            if(!bound.toString().equals(now.toString())||count(ctx,"SELECT COUNT(*) AS n FROM UserAttributeExperience WHERE level_model_id=? AND profile_id<>?",modelId,pid)!=0)
                throw new IllegalStateException("status_model_binding_or_experience_changed");
            return null;
        });
        call(ar,"o",ts());return statusModelRow(ctx,profile,mid);
    }
    private static JSONObject attributeBindingRow(Context ctx,long profile,long aid)throws Exception {
        JSONArray rows=query(ctx,"SELECT a.id,a.updated_at,a.name AS title,a.description,a.icon,a.color,a.group_id,e.experience,e.level_model_id,e.follows_default,l.model_kind FROM Attribute a JOIN UserAttributeExperience e ON e.attribute_id=a.id AND e.profile_id=a.profile_id JOIN LevelModel l ON l.id=e.level_model_id AND l.profile_id=a.profile_id WHERE a.profile_id=? AND a.id=?",String.valueOf(profile),String.valueOf(aid));
        if(rows.length()!=1)throw new IllegalArgumentException("attribute_binding_not_found");return rows.getJSONObject(0);
    }
    private static JSONObject setStatusValue(Context ctx,long profile,JSONObject p)throws Exception {
        statusKeys(p,"id","expected_title","expected_updated_at","expected_experience","expected_level_model_id",
            "expected_model_title","expected_model_updated_at","expected_model_minimum","expected_model_maximum",
            "experience","reason","confirmed");
        if(!Boolean.TRUE.equals(p.opt("confirmed")))return error("explicit_confirmation_required");
        long aid=statusId(p,"id"),mid=statusId(p,"expected_level_model_id");
        long before=statusBound(p,"expected_experience"),after=statusBound(p,"experience");
        long min=statusBound(p,"expected_model_minimum"),max=statusBound(p,"expected_model_maximum");
        long at=statusTimestamp(p,"expected_updated_at"),mt=statusTimestamp(p,"expected_model_updated_at");
        String title=statusText(p,"expected_title",null,200),modelTitle=statusText(p,"expected_model_title",null,200);
        String reason=statusText(p,"reason","",160).trim();
        if(title==null||modelTitle==null||reason.isEmpty()||reason.matches("(?s).*\\p{Cntrl}.*"))return error("invalid_value_confirmation");
        if(min>=max||before<min||before>max||after<min||after>max||before==after)return error("invalid_status_change");
        Object ar=repo("hf1"),history=repo("sw"),db=call(ar,"g",ts());
        String pid=String.valueOf(profile),id=String.valueOf(aid);
        long[] saved={0};
        transaction(ar,"g",()->{
            if(profile()!=profile||n(call(ar,"t",ts(Long.class),(Object)null))!=profile||
               db!=call(history,"h",ts())||db!=call(ar,"g",ts()))throw new IllegalStateException("profile_changed");
            JSONObject row=attributeBindingRow(ctx,profile,aid),model=statusModelRow(ctx,profile,mid);
            if(!title.equals(row.getString("title"))||at!=row.getLong("updated_at")||row.getLong("experience")!=before||
               row.getLong("level_model_id")!=mid||row.getInt("follows_default")!=0||row.getInt("model_kind")!=1||
               !sameExpectedStatus(model,mt,modelTitle,min,max))throw new IllegalStateException("status_snapshot_changed");
            // Absolute native writes check reset rules. History notifies the automatic achievement worker.
            if(count(ctx,"SELECT COUNT(*) AS n FROM AttributeResetRuleRecord WHERE profile_id=? AND attribute_id=?",pid,id)!=0||
               count(ctx,"SELECT COUNT(*) AS n FROM Achievement WHERE profile_id=? AND is_auto_unlock<>0",pid)!=0||
               count(ctx,"SELECT COUNT(*) AS n FROM AchievementCondition c JOIN Achievement a ON a.id=c.achievement_id WHERE a.profile_id=?",pid)!=0)
                throw new IllegalStateException("status_change_requires_manual_review");
            // Reject records for which the native setter would also repair a binding.
            Object queries=field(field(db,"q"),"w"),defaults=call(field(ar,"e"),"f",ts(long.class),profile);
            List<?> records=(List<?>)call(call(queries,"g1",ts(long.class),profile),"N",ts());
            Object target=null;
            for(Object entry:records)if(n(field(entry,"a"))==aid)target=entry;
            if(target==null||!Boolean.FALSE.equals(call(c("hf1"),"k",ts("c7a","ai3","ac3",Map.class),
                target,defaults,db,new LinkedHashMap<>())))throw new IllegalStateException("status_binding_repair_required");
            // Same absolute setter as the application's SET effect. No reward settlement.
            Object change=create("xc1",ts(Object.class,long.class,long.class,long.class,int.class),ar,profile,aid,after,1);
            call(db,"z",ts("t55"),change);
            String details=new JSONObject().put("isStatus","true").put("reason",reason).put("attributeName",title).toString();
            Object detail=call(c("d6g"),"g",ts("pw","rw",long.class,long.class,long.class,long.class,String.class),
                field(c("pw"),"v"),field(c("rw"),"w"),aid,after-before,before,after,details);
            Object event=call(c("ow"),"valueOf",ts(String.class),"SYSTEM_EVENT");
            Object user=call(c("qw"),"valueOf",ts(String.class),"USER");
            long hid=n(call(c("sw"),"a",ts("sw",long.class,"ow","qw",long.class,List.class,Map.class,"ng7",int.class),
                history,profile,event,user,profile,Collections.singletonList(detail),Collections.emptyMap(),call(c("t1g"),"n",ts()),0));
            JSONArray audit=query(ctx,"SELECT d.target_id,d.amount,d.previous_value,d.new_value,d.details FROM ActivityHistory h JOIN ActivityHistoryDetail d ON h.id=d.activity_history_id WHERE h.id=? AND h.profile_id=? AND h.activity_type='SYSTEM_EVENT' AND h.source_type='USER' AND h.source_id=? AND d.change_type='EXP' AND d.target_type='ATTRIBUTE'",String.valueOf(hid),pid,pid);
            if(hid<=0||audit.length()!=1)throw new IllegalStateException("status_history_missing");
            JSONObject entry=audit.getJSONObject(0);
            if(entry.getLong("target_id")!=aid||entry.getLong("amount")!=after-before||entry.getLong("previous_value")!=before||
               entry.getLong("new_value")!=after||!details.equals(entry.getString("details"))||profile()!=profile||
               !row.put("experience",after).toString().equals(attributeBindingRow(ctx,profile,aid).toString())||
               !model.toString().equals(statusModelRow(ctx,profile,mid).toString()))
                throw new IllegalStateException("status_change_not_verified");
            saved[0]=hid;
            return null;
        });
        if(saved[0]<=0)return error("status_change_not_verified");
        return new JSONObject().put("id",id).put("previous_value",before).put("experience",after).put("history_id",String.valueOf(saved[0]));
    }

    private static JSONObject statusModelBind(Context ctx,long profile,JSONObject p)throws Exception {
        statusKeys(p,"attribute_id","model_id","confirmed","expected_attribute_updated_at","expected_level_model_id","expected_experience",
            "expected_model_updated_at","expected_model_title","expected_model_minimum","expected_model_maximum");
        if(!Boolean.TRUE.equals(p.opt("confirmed")))return error("explicit_confirmation_required");
        long aid=statusId(p,"attribute_id"),mid=statusId(p,"model_id"),oldMid=statusId(p,"expected_level_model_id");
        long expectedTs=statusTimestamp(p,"expected_attribute_updated_at"),xp=statusBound(p,"expected_experience");
        long modelTs=statusTimestamp(p,"expected_model_updated_at"),modelMin=statusBound(p,"expected_model_minimum"),modelMax=statusBound(p,"expected_model_maximum");
        String modelTitle=statusText(p,"expected_model_title",null,200);if(modelTitle==null)return error("expected_model_title_required");
        String attrId=String.valueOf(aid);Object ar=repo("hf1");
        transaction(ar,"g",()->{
            if(profile()!=profile||n(call(ar,"t",ts(Long.class),(Object)null))!=profile)throw new IllegalStateException("profile_changed");
            JSONObject current=attributeBindingRow(ctx,profile,aid),target=statusModelRow(ctx,profile,mid);
            if(current.getLong("updated_at")!=expectedTs||current.getLong("level_model_id")!=oldMid||current.getLong("experience")!=xp)
                throw new IllegalStateException("attribute_binding_changed_since_confirmation");
            if(current.getInt("model_kind")!=1||target.optBoolean("built_in")||target.getInt("is_default")!=0)
                throw new IllegalStateException("custom_status_model_required");
            if(!sameExpectedStatus(target,modelTs,modelTitle,modelMin,modelMax))throw new IllegalStateException("model_changed_since_confirmation");
            if(xp<modelMin||xp>modelMax)throw new IllegalStateException("binding_would_clamp_experience");
            if(count(ctx,"SELECT COUNT(*) AS n FROM UserAttributeExperience WHERE level_model_id=? AND profile_id<>?",String.valueOf(mid),String.valueOf(profile))!=0)
                throw new IllegalStateException("foreign_model_binding");
            if(count(ctx,"SELECT COUNT(*) AS n FROM UserAttributeExperience WHERE attribute_id=? AND profile_id<>?",attrId,String.valueOf(profile))!=0)
                throw new IllegalStateException("foreign_attribute_binding");
            if(oldMid==mid&&current.getInt("follows_default")==0)return null;
            if(count(ctx,"SELECT COUNT(*) AS n FROM AttributeResetRuleRecord WHERE attribute_id=?",attrId)!=0)
                throw new IllegalStateException("reset_rule_requires_native_review");
            JSONObject r=attributeSave(ctx,profile,new JSONObject().put("id",attrId).put("level_model_id",String.valueOf(mid)),true);
            if(r.has("error"))throw new IllegalStateException("native_attribute_binding_rejected");
            JSONObject after=attributeBindingRow(ctx,profile,aid);
            for(String key:Arrays.asList("description","icon","color","group_id"))
                if(!Objects.equals(current.opt(key),after.opt(key)))throw new IllegalStateException("attribute_metadata_changed");
            if(profile()!=profile||after.getLong("level_model_id")!=mid||after.getInt("follows_default")!=0||
                after.getLong("experience")!=xp||!current.getString("title").equals(after.getString("title"))||
                !sameExpectedStatus(statusModelRow(ctx,profile,mid),modelTs,modelTitle,modelMin,modelMax))
                throw new IllegalStateException("attribute_binding_not_verified");
            return null;
        });
        call(ar,"o",ts());JSONObject out=attributeBindingRow(ctx,profile,aid);
        for(String key:Arrays.asList("description","icon","color","group_id"))out.remove(key);
        return out;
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
    // Native focus editor: e05.d/w, no direct database writes.
    private static final String[] FMODES={"POMODORO","COUNTDOWN","STOPWATCH"},FSOURCES={"FOCUS_TASK_POMODORO","FOCUS_TASK_COUNTDOWN","FOCUS_TASK_STOPWATCH"},FENUM={"y","z","A"},FREW={"r","s","t"};
    private static final String FSELECT="SELECT id,name AS title,description,icon,pomodoro_focus_duration AS work_seconds,pomodoro_break_duration AS break_seconds,pomodoro_long_break_duration AS long_break_seconds,pomodoro_long_break_interval AS long_break_interval,countdown_duration AS countdown_seconds,stopwatch_reward_interval_minutes,status,unclaimed_focus_seconds,updated_at FROM FocusTask WHERE profile_id=?";
    private static JSONObject focusRow(Context ctx,long profile,long fid)throws Exception{JSONArray a=query(ctx,FSELECT+" AND id=?",String.valueOf(profile),String.valueOf(fid));if(a.length()!=1)throw new IllegalArgumentException("focus_not_found");return a.getJSONObject(0);}
    private static Set<Long> focusLinks(Context ctx,long profile,long fid)throws Exception{
        String f=String.valueOf(fid),p=String.valueOf(profile);
        JSONArray count=query(ctx,"SELECT COUNT(*) AS n FROM FocusTaskTaskLink WHERE profile_id=? AND focus_task_id=?",p,f);
        JSONArray a=query(ctx,"SELECT l.task_id FROM FocusTaskTaskLink l JOIN Task t ON t.id=l.task_id AND t.profile_id=l.profile_id JOIN FocusTask f ON f.id=l.focus_task_id AND f.profile_id=l.profile_id WHERE l.profile_id=? AND l.focus_task_id=? ORDER BY l.task_id",p,f);
        if(count.length()!=1||a.length()!=count.getJSONObject(0).getLong("n")||a.length()>50)throw new IllegalStateException("focus_links_state_unavailable");
        Set<Long> s=new LinkedHashSet<>();for(int i=0;i<a.length();i++)s.add(a.getJSONObject(i).getLong("task_id"));return s;
    }
    private static JSONArray focusRewardRows(Context ctx,long profile,long fid,int m)throws Exception{
        focusRow(ctx,profile,fid);
        String f=String.valueOf(fid),source=FSOURCES[m];
        JSONArray count=query(ctx,"SELECT COUNT(*) AS n FROM RewardSource s JOIN Reward r ON r.reward_source_id=s.id WHERE s.source_type=? AND s.source_id=?",source,f);
        JSONArray rows=query(ctx,"SELECT r.reward_type AS type,CASE WHEN r.reward_type='ITEM' THEN r.item_id ELSE r.attribute_id END AS id,r.quantity AS amount,r.quantity_variance AS variance FROM RewardSource s JOIN Reward r ON r.reward_source_id=s.id WHERE s.source_type=? AND s.source_id=? ORDER BY r.id LIMIT 100",source,f);
        if(count.length()!=1||rows.length()!=count.getJSONObject(0).getLong("n"))throw new IllegalStateException("focus_rewards_state_unavailable");
        return rows;
    }
    private static Map<String,String> focusRewardSet(JSONArray a)throws Exception{Map<String,String> out=new TreeMap<>();if(a.length()>32)throw new IllegalArgumentException("too_many_focus_rewards");for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);String type=j.getString("type");if(!"ITEM".equals(type)&&!"EXPERIENCE".equals(type))throw new IllegalArgumentException("unsupported_native_focus_reward_type");String k=type+":"+parseId(j,"id");RewardRange range=RewardRange.read(j);if(out.put(k,range.amount+":"+range.variance)!=null)throw new IllegalArgumentException("duplicate_focus_reward");}return out;}
    private static JSONObject focusRewards(Context ctx,long profile,long fid)throws Exception{JSONObject out=new JSONObject();for(int m=0;m<3;m++)out.put(FMODES[m],focusRewardRows(ctx,profile,fid,m));return out;}
    private static JSONObject focusRead(Context ctx,long profile,long fid)throws Exception{
        JSONObject f=focusRow(ctx,profile,fid);JSONArray links=new JSONArray();for(long v:focusLinks(ctx,profile,fid))links.put(String.valueOf(v));
        return f.put("linked_task_ids",links).put("rewards",focusRewards(ctx,profile,fid));
    }
    private static JSONObject focusList(Context ctx,long profile)throws Exception{return new JSONObject().put("focus_tasks",query(ctx,FSELECT+" ORDER BY order_index,id LIMIT 50",String.valueOf(profile)));}
    private static int focusInt(JSONObject p,String key,int fallback)throws Exception{if(!p.has(key))return fallback;Object v=p.get(key);if(!(v instanceof Number))throw new IllegalArgumentException("invalid_focus_integer");long x=((Number)v).longValue();if(x<1||x>999||((Number)v).doubleValue()!=x)throw new IllegalArgumentException("focus_value_out_of_range");return (int)x;}
    private static int focusSeconds(JSONObject p,String key,int fallbackSeconds)throws Exception{return p.has(key)?60*focusInt(p,key,1):fallbackSeconds;}
    private static Object focusLinkModel(Context ctx,long profile,long fid,JSONObject p,Set<Long> old)throws Exception{
        if(!p.has("linked_task_ids"))return field(c("nw4"),"a");
        JSONArray arr=p.getJSONArray("linked_task_ids");if(arr.length()>10)throw new IllegalArgumentException("too_many_focus_links");
        Set<Long> selected=new LinkedHashSet<>();Map<Long,Long> owners=new LinkedHashMap<>();
        for(int i=0;i<arr.length();i++){
            if(!(arr.get(i) instanceof String))throw new IllegalArgumentException("invalid_focus_link_id");
            long tid=parseId(new JSONObject().put("id",arr.get(i)),"id");row(ctx,"Task",profile,tid);if(!selected.add(tid))throw new IllegalArgumentException("duplicate_focus_link");
            JSONArray owner=query(ctx,"SELECT focus_task_id,profile_id FROM FocusTaskTaskLink WHERE task_id=?",String.valueOf(tid));Long owned=null;
            if(owner.length()>1)throw new IllegalStateException("ambiguous_focus_link");
            if(owner.length()==1){JSONObject x=owner.getJSONObject(0);if(x.getLong("profile_id")!=profile||x.getLong("focus_task_id")!=fid)throw new IllegalArgumentException("task_already_linked_to_other_focus");owned=x.getLong("focus_task_id");}
            owners.put(tid,owned);
        }
        return create("mw4",ts(Set.class,Set.class,Map.class),selected,old,owners);
    }
    private static Object focusRewardModel(Context ctx,long profile,long fid,int m,JSONArray specs)throws Exception{
        Object x=rewardModel(ctx,profile,specs,false,0L,0L,"");return create("rt9",ts(long.class,"iv9",long.class,String.class,"ng7",List.class,List.class),0L,field(c("iv9"),FENUM[m]),fid,"",call(c("t1g"),"n",ts()),field(x,"f"),field(x,"g"));
    }
    private static boolean focusActiveSelection(long profile,long fid)throws Exception{
        Object np=repo("n79");if(n(call(np,"i",ts()))!=profile)throw new IllegalStateException("profile_changed");
        Object prefs=field(call(np,"m",ts()),"h"),snap=call(prefs,"g",ts());if(snap==null)snap=call(prefs,"f",ts());if(snap==null)return false;
        Object sid=field(snap,"j");String s=String.valueOf(field(snap,"b"));return sid!=null&&n(sid)==fid&&("RUNNING".equals(s)||"PAUSED".equals(s));
    }
    private static List<String> focusTags(Context ctx,long profile,long fid)throws Exception{
        String f=String.valueOf(fid),p=String.valueOf(profile);
        JSONArray ct=query(ctx,"SELECT COUNT(*) AS n FROM FocusTaskTagRelation WHERE focus_task_id=?",f);
        JSONArray q=query(ctx,"SELECT tag.name FROM FocusTaskTagRelation rel JOIN FocusTaskTag tag ON tag.id=rel.tag_id WHERE rel.focus_task_id=? AND tag.profile_id=? ORDER BY tag.order_index,tag.id",f,p);
        if(ct.length()!=1||q.length()!=ct.getJSONObject(0).getLong("n"))throw new IllegalStateException("focus_tags_state_unavailable");
        List<String> tags=new ArrayList<>();for(int i=0;i<q.length();i++)tags.add(q.getJSONObject(i).getString("name"));return tags;
    }
    private static String focusHistoryState(Context ctx,long profile,long fid)throws Exception{
        String profileId=String.valueOf(profile),id=String.valueOf(fid),predicate="profile_id=? AND source_id=? AND source_type LIKE 'FOCUS%'";
        String[] params={profileId,id};
        StringBuilder state=new StringBuilder();
        for(String table:new String[]{"ActivityHistory","ExperienceRewardHistory","ItemHistory"}){
            JSONArray count=query(ctx,"SELECT COUNT(*) AS n FROM "+table+" WHERE "+predicate,params);
            JSONArray rows=query(ctx,"SELECT * FROM "+table+" WHERE "+predicate+" ORDER BY id",params);
            if(count.length()!=1||rows.length()!=count.getJSONObject(0).getLong("n"))throw new IllegalStateException("focus_history_state_unavailable");
            state.append(rows.toString());
        }
        String child="activity_history_id IN (SELECT id FROM ActivityHistory WHERE "+predicate+")";
        JSONArray count=query(ctx,"SELECT COUNT(*) AS n FROM ActivityHistoryDetail WHERE "+child,params);
        JSONArray rows=query(ctx,"SELECT * FROM ActivityHistoryDetail WHERE "+child+" ORDER BY id",params);
        if(count.length()!=1||rows.length()!=count.getJSONObject(0).getLong("n"))throw new IllegalStateException("focus_history_state_unavailable");
        return state.append(rows.toString()).toString();
    }
    private static JSONObject focusEdit(Context ctx,long profile,JSONObject p,boolean creating)throws Exception{
        final Object r=repo("ku4");final JSONObject[] result=new JSONObject[1];
        // Re-read, validate and verify the native editor inside its own database transaction.
        transaction(r,"i",()->{
            result[0]=focusEditWithin(ctx,profile,p,creating,r);
            if(result[0].has("error"))throw new IllegalStateException(result[0].getString("error"));
            return null;
        });
        if(result[0]==null)return error("native_focus_save_not_verified");
        if(NativeUlives.profile()!=profile)return error("profile_changed_after_focus_save");
        return result[0];
    }
    private static JSONObject focusEditWithin(Context ctx,long profile,JSONObject p,boolean creating,Object r)throws Exception{
        if(!Boolean.TRUE.equals(p.opt("confirmed")))return error("explicit_confirmation_required");
        long fid=creating?0L:parseId(p,"id");Object old=creating?null:call(r,"j",ts(long.class,long.class),profile,fid);JSONObject before=creating?null:focusRow(ctx,profile,fid);
        if(!creating&&(old==null||n(field(old,"b"))!=profile||!"ACTIVE".equals(before.getString("status"))))return error("focus_not_active");
        if(!creating&&(before.getLong("updated_at")!=p.getLong("expected_updated_at")||focusActiveSelection(profile,fid)||before.getLong("unclaimed_focus_seconds")!=0))return error("focus_changed_or_running_or_unclaimed_reward");
        String history=creating?null:focusHistoryState(ctx,profile,fid);
        String title=text(p,"title",creating?null:(String)field(old,"f"),200),desc=p.has("description")&&p.isNull("description")?null:text(p,"description",creating?null:(String)field(old,"g"),2000),icon=p.has("icon")&&p.isNull("icon")?null:text(p,"icon",creating?null:(String)field(old,"h"),64);
        if(title==null)return error("title_required");if(p.has("icon")&&icon!=null&&!ImagesHelper.plainIcon(icon))return error("invalid_focus_icon");
        int w=focusSeconds(p,"work_minutes",creating?1500:(int)n(field(old,"i"))),b=focusSeconds(p,"break_minutes",creating?300:(int)n(field(old,"j"))),l=focusSeconds(p,"long_break_minutes",creating?900:(int)n(field(old,"k"))),interval=focusInt(p,"long_break_interval",creating?4:(int)n(field(old,"l"))),cd=focusSeconds(p,"countdown_minutes",creating?1800:(int)n(field(old,"m")));
        Integer sw=p.has("stopwatch_reward_interval_minutes")?(p.isNull("stopwatch_reward_interval_minutes")?null:focusInt(p,"stopwatch_reward_interval_minutes",1)):(creating?null:(Integer)field(old,"n"));
        List<String> tags=creating?Collections.emptyList():focusTags(ctx,profile,fid);
        Set<Long> links=creating?Collections.emptySet():focusLinks(ctx,profile,fid);
        Object linkModel=focusLinkModel(ctx,profile,fid,p,links);Set<Long> expectedLinks=new LinkedHashSet<>(links);
        if(p.has("linked_task_ids")){expectedLinks.clear();JSONArray a=p.getJSONArray("linked_task_ids");for(int i=0;i<a.length();i++)expectedLinks.add(parseId(new JSONObject().put("id",a.get(i)),"id"));}
        JSONObject specified=p.optJSONObject("rewards");if(p.has("rewards")&&specified==null)return error("invalid_focus_rewards");
        if(specified!=null){Iterator<String> ki=specified.keys();while(ki.hasNext())if(!Arrays.asList(FMODES).contains(ki.next()))return error("invalid_focus_reward_mode");}
        JSONArray[] wants=new JSONArray[3];Object[] models=new Object[3];
        for(int m=0;m<3;m++){
            JSONArray existing=creating?new JSONArray():focusRewardRows(ctx,profile,fid,m);
            boolean change=specified!=null&&specified.has(FMODES[m]);wants[m]=change?specified.getJSONArray(FMODES[m]):existing;
            focusRewardSet(wants[m]);models[m]=change?focusRewardModel(ctx,profile,fid,m,wants[m]):creating?null:field(old,FREW[m]);
            if(models[m]==null&&wants[m].length()!=0)return error("native_focus_reward_model_unavailable");
        }
        if(sw==null&&wants[2].length()>0)return error("stopwatch_reward_interval_required");
        if(NativeUlives.profile()!=profile)return error("profile_changed");
        if(!creating&&(focusRow(ctx,profile,fid).getLong("updated_at")!=before.getLong("updated_at")||focusActiveSelection(profile,fid)))return error("focus_changed_or_running");
        long outId=creating?n(call(r,"d",ts(long.class,String.class,String.class,String.class,int.class,int.class,int.class,int.class,int.class,Integer.class,List.class,"rt9","rt9","rt9","ow4"),profile,title,desc,icon,w,b,l,interval,cd,sw,tags,models[0],models[1],models[2],linkModel)):fid;
        if(!creating)call(r,"w",ts(long.class,long.class,String.class,String.class,String.class,int.class,int.class,int.class,int.class,int.class,Integer.class,List.class,"rt9","rt9","rt9",Long.class,"ow4"),profile,fid,title,desc,icon,w,b,l,interval,cd,sw,tags,models[0],models[1],models[2],Long.MIN_VALUE,linkModel);
        JSONObject actual=focusRead(ctx,profile,outId);
        if(!title.equals(actual.getString("title"))||!Objects.equals(desc,nullable(actual,"description"))||!Objects.equals(icon,nullable(actual,"icon"))||actual.getInt("work_seconds")!=w||actual.getInt("break_seconds")!=b||actual.getInt("long_break_seconds")!=l||actual.getInt("long_break_interval")!=interval||actual.getInt("countdown_seconds")!=cd||!(sw==null?actual.isNull("stopwatch_reward_interval_minutes"):sw.intValue()==actual.getInt("stopwatch_reward_interval_minutes"))||!focusLinks(ctx,profile,outId).equals(expectedLinks)||!tags.equals(focusTags(ctx,profile,outId)))return actual.put("error","native_focus_save_not_verified");
        for(int m=0;m<3;m++)if(!focusRewardSet(wants[m]).equals(focusRewardSet(focusRewardRows(ctx,profile,outId,m))))return actual.put("error","native_focus_rewards_not_verified");
        if(actual.getLong("unclaimed_focus_seconds")!=0||(!creating&&!history.equals(focusHistoryState(ctx,profile,outId))))return actual.put("error","native_focus_history_or_unclaimed_reward_changed");
        return actual;
    }

    static JSONObject execute(Context ctx,long profile,String op,JSONObject p,String requestId)throws Exception{
        if(profile!=profile())return error("active_profile_changed");
        if(!"1.14.6".equals(ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName))return error("unsupported_app_version");
        if(!ModuleCapabilities.allows(op,p))return error("module_not_installed_or_unsupported_operation");
        if(p.optLong("points",0)!=0||p.has("due_date"))return error("rewards_and_scheduling_not_supported_in_beta");
        String profileId=String.valueOf(profile);
        switch(op){
            case "focus.list": return focusList(ctx,profile);
            case "focus.get": return focusRead(ctx,profile,parseId(p,"id"));
            case "focus.rewards_preview": {long fid=parseId(p,"id");return focusRead(ctx,profile,fid);}
            case "focus.create": return focusEdit(ctx,profile,p,true);
            case "focus.update": return focusEdit(ctx,profile,p,false);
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
            case "attributes.status_model_create": return statusModelCreate(ctx,profile,p);
            case "attributes.status_model_update": return statusModelUpdate(ctx,profile,p);
            case "attributes.value_set": return setStatusValue(ctx,profile,p);
            case "attributes.status_model_bind": return statusModelBind(ctx,profile,p);
            case "attributes.list": {
                JSONArray models=query(ctx,"SELECT l.id,l.name AS title,l.description,l.is_default,l.model_kind,l.updated_at,l.prevent_negative_experience,l.per_level_gradients_json AS internal_config,(SELECT COUNT(*) FROM UserAttributeExperience e WHERE e.profile_id=l.profile_id AND e.level_model_id=l.id) AS bound_count,(SELECT CASE WHEN COUNT(*)=1 THEN MIN(e.attribute_id) ELSE NULL END FROM UserAttributeExperience e WHERE e.profile_id=l.profile_id AND e.level_model_id=l.id) AS bound_attribute_id,(SELECT CASE WHEN COUNT(*)=1 THEN MIN(e.experience) ELSE NULL END FROM UserAttributeExperience e WHERE e.profile_id=l.profile_id AND e.level_model_id=l.id) AS bound_experience FROM LevelModel l WHERE l.profile_id=? ORDER BY l.order_index,l.id LIMIT 100",profileId);
                for(int i=0;i<models.length();i++){
                    JSONObject model=models.getJSONObject(i);
                    if(model.optInt("model_kind")==1){
                        try{statusDecode(model,"internal_config");}
                        catch(Throwable ignored){model.put("status_config_verified",false);}
                    }
                    model.remove("internal_config");
                }
                return new JSONObject().put("attributes",query(ctx,"SELECT a.id,a.updated_at,a.name AS title,a.description,a.icon,a.color,a.group_id,e.experience,e.level_model_id,e.follows_default,l.model_kind,l.name AS level_model_name,r.user_enabled AS reset_enabled FROM Attribute a LEFT JOIN UserAttributeExperience e ON a.id=e.attribute_id AND a.profile_id=e.profile_id LEFT JOIN LevelModel l ON e.level_model_id=l.id AND e.profile_id=l.profile_id LEFT JOIN AttributeResetRuleRecord r ON r.profile_id=a.profile_id AND r.attribute_id=a.id WHERE a.profile_id=? ORDER BY a.order_index,a.id LIMIT 100",profileId))
                  .put("groups",query(ctx,"SELECT id,name AS title,description FROM AttributeGroup WHERE profile_id=? ORDER BY order_index,id LIMIT 100",profileId))
                  .put("level_models",models);
            }
            case "attributes.create": if(p.has("icon")&&!ImagesHelper.plainIcon(p.getString("icon")))return error("use_images_attach_for_icons");return attributeSave(ctx,profile,p,false);
            case "attributes.update":
                if(p.has("icon")&&!ImagesHelper.plainIcon(p.getString("icon")))return error("use_images_attach_for_icons");
                if(p.has("level_model_id")){
                    // A status binding must not bypass the new CAS/XP invariants through the generic update route.
                    String attrId=String.valueOf(parseId(p,"id")),targetId=String.valueOf(parseId(p,"level_model_id"));
                    JSONArray currentModel=query(ctx,"SELECT l.model_kind FROM Attribute a JOIN UserAttributeExperience e ON e.attribute_id=a.id AND e.profile_id=a.profile_id JOIN LevelModel l ON l.id=e.level_model_id AND l.profile_id=a.profile_id WHERE a.profile_id=? AND a.id=?",profileId,attrId);
                    JSONArray targetModel=query(ctx,"SELECT model_kind FROM LevelModel WHERE profile_id=? AND id=?",profileId,targetId);
                    if(currentModel.length()!=1||targetModel.length()!=1)return error("attribute_binding_not_found");
                    if(currentModel.getJSONObject(0).getInt("model_kind")!=0||targetModel.getJSONObject(0).getInt("model_kind")!=0)
                        return error("use_status_model_bind");
                }
                return attributeSave(ctx,profile,p,true);
            case "currencies.settings":case "currencies.list":case "currencies.info":
            case "currencies.create":case "currencies.update":case "currencies.move":
            case "currencies.settings_preview":case "currencies.settings_update":case "currencies.delete_preview":case "currencies.delete":return CurrencyModule.execute(ctx,profile,op,p);
            case "inventory.normalize_negative":
            case "categories.shop_info":
            case "categories.shop_group_info":
            case "categories.shop_update":
            case "categories.shop_group_update":
            case "categories.shop_delete":
            case "categories.shop_group_delete": return ShopModule.execute(ctx,profile,op,p);
            case "shop.output_get":case "shop.output_edit": return ShopOutput.execute(ctx,profile,op,p);
            case "shop.effects_list":
            case "shop.effect_edit": return ShopEffects.execute(ctx,profile,op,p);
            case "inventory.adjust": return adjustInventory(ctx,profile,p);
            case "achievements.complete": return completeAchievement(ctx,profile,p);
            case "inventory.list":
                return new JSONObject().put("items",query(ctx,"SELECT i.id,i.name AS title,COALESCE(u.quantity,0) AS quantity FROM Item i LEFT JOIN UserInventory u ON i.id=u.item_id AND i.profile_id=u.profile_id WHERE i.profile_id=? ORDER BY i.id LIMIT 100",profileId));
            case "shop.price": return offerPrice(ctx,profile,p);
            case "tasks.reward_refresh": return refreshTaskCard(ctx,profile,p);
            case "tasks.rewards_list": return rewardSnapshot(ctx,profile,parseId(p,"id"),false);
            case "tasks.rewards_set": return setTaskRewards(ctx,profile,p,false,false);
            case "tasks.reward_edit": return setTaskRewards(ctx,profile,p,false,true);
            case "achievements.rewards_list": return rewardSnapshot(ctx,profile,parseId(p,"id"),true);
            case "achievements.rewards_set": return setTaskRewards(ctx,profile,p,true,false);
            case "achievements.reward_edit": return setTaskRewards(ctx,profile,p,true,true);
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
            case "shop.update":
                if(p.has("price"))return error("use_shop_price_with_offer_id");
                return CurrencyModule.editItem(ctx,profile,p,false);
            default:return error("unsupported_operation");
        }
    }
}
