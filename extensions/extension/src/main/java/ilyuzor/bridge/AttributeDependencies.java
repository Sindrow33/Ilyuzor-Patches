package ilyuzor.bridge;

import android.content.Context;
import java.lang.reflect.*;
import java.util.*;
import org.json.*;

/** Read-only, profile-scoped dependency inventory for ULives 1.14.6. Never removes or rewrites dependencies. */
final class AttributeDependencies {
    private static Class<?> c(String name)throws Exception{return Class.forName(name);}
    private static Class<?>[] ts(Object... types)throws Exception{Class<?>[] result=new Class<?>[types.length];for(int i=0;i<types.length;i++)result[i]=types[i] instanceof Class?(Class<?>)types[i]:c((String)types[i]);return result;}
    private static Object field(Object o,String name)throws Exception{Class<?> t=o instanceof Class?(Class<?>)o:o.getClass();Field f=t.getField(name);f.setAccessible(true);return f.get(o instanceof Class?null:o);}
    private static Object call(Object o,String name,Class<?>[] sig,Object... args)throws Exception{Class<?> t=o instanceof Class?(Class<?>)o:o.getClass();Method m=t.getMethod(name,sig);m.setAccessible(true);return m.invoke(o instanceof Class?null:o,args);}
    private static long n(Object v){return ((Number)v).longValue();}
    private static String s(long v){return String.valueOf(v);}
    private static JSONObject error(String code)throws Exception{return new JSONObject().put("error",code);}
    private static long id(JSONObject p,String key,boolean allowZero)throws Exception{String v=p.getString(key);if(!v.matches(allowZero?"0|[1-9][0-9]{0,17}":"[1-9][0-9]{0,17}"))throw new IllegalArgumentException("invalid_dependency_id");return Long.parseLong(v);}
    private static void profile(long p)throws Exception{if(NativeUlives.profile()!=p)throw new IllegalStateException("profile_changed");}
    private static JSONArray query(Context x,String sql,String...args)throws Exception{return NativeUlives.query(x,sql,args);}
    private static long count(Context x,String sql,String...args)throws Exception{JSONArray rows=query(x,sql,args);if(rows.length()!=1)throw new IllegalStateException("dependency_count_unavailable");long result=rows.getJSONObject(0).getLong("n");if(result<0)throw new IllegalStateException("invalid_dependency_count");return result;}
    private static JSONObject attribute(Context ctx,long p,long i)throws Exception{
        JSONArray row=query(ctx,"SELECT a.id,a.name AS title,a.updated_at,e.level_model_id,l.model_kind,l.name AS level_model_name FROM Attribute a LEFT JOIN UserAttributeExperience e ON e.profile_id=a.profile_id AND e.attribute_id=a.id LEFT JOIN LevelModel l ON l.profile_id=a.profile_id AND l.id=e.level_model_id WHERE a.profile_id=? AND a.id=?",s(p),s(i));
        if(row.length()!=1)throw new IllegalArgumentException("attribute_not_found_or_ambiguous");return row.getJSONObject(0);
    }
    private static final String REWARD_PAGE="SELECT r.id AS reward_id,r.reward_source_id,rs.source_type,rs.source_id,r.reward_type,r.item_id,r.quantity AS amount,r.quantity_variance AS variance,"+
        "CASE WHEN t.id IS NOT NULL OR st.id IS NOT NULL OR ac.id IS NOT NULL OR al.id IS NOT NULL OR i.id IS NOT NULL OR f.id IS NOT NULL OR mg.id IS NOT NULL THEN 'verified_profile' WHEN rs.source_type='SYSTEM' THEN 'unresolved_system' ELSE 'missing_or_foreign_or_unknown' END AS scope,"+
        "substr(COALESCE(t.title,st.title,ac.name,al.name,i.name,f.name,CASE WHEN mg.id IS NULL THEN NULL ELSE COALESCE(m.name_override,m.built_in_key,m.fallback_built_in_key) END),1,200) AS source_title,"+
        "COALESCE(t.id,stt.id) AS task_id,substr(stt.title,1,200) AS parent_task_title,COALESCE(t.status,stt.status,f.status) AS task_or_focus_status,st.deleted_at AS subtask_deleted_at,ac.cycle_type AS achievement_cycle_type,"+
        "CASE WHEN t.id IS NULL AND st.id IS NULL THEN NULL WHEN t.id IS NOT NULL THEN (SELECT COUNT(*) FROM TaskPeriod p WHERE p.task_id=t.id) ELSE (SELECT COUNT(*) FROM SubTaskPeriod sp JOIN TaskPeriod p ON p.id=sp.task_period_id WHERE sp.subtask_setting_id=st.id AND p.task_id=stt.id AND sp.removed_at IS NULL) END AS occurrence_count,"+
        "CASE WHEN t.id IS NULL AND st.id IS NULL THEN NULL WHEN t.id IS NOT NULL THEN (SELECT COUNT(*) FROM TaskPeriod p WHERE p.task_id=t.id AND p.status='COMPLETED') ELSE (SELECT COUNT(*) FROM SubTaskPeriod sp JOIN TaskPeriod p ON p.id=sp.task_period_id WHERE sp.subtask_setting_id=st.id AND p.task_id=stt.id AND sp.removed_at IS NULL AND sp.status='COMPLETED') END AS completed_occurrence_count,"+
        "CASE WHEN i.id IS NULL THEN NULL ELSE (SELECT COUNT(DISTINCT ap.id) FROM AcquisitionPath ap JOIN OutputGroup og ON og.acquisition_path_id=ap.id JOIN PathOutput po ON po.output_group_id=og.id WHERE ap.profile_id=a.profile_id AND po.item_id=i.id) END AS item_acquisition_paths,"+
        "CASE WHEN mg.id IS NULL THEN NULL ELSE m.is_archived END AS mood_archived "+
        "FROM Reward r JOIN Attribute a ON a.id=r.attribute_id LEFT JOIN RewardSource rs ON rs.id=r.reward_source_id "+
        "LEFT JOIN Task t ON rs.source_type='TASK' AND t.id=rs.source_id AND t.profile_id=a.profile_id "+
        "LEFT JOIN Task stt ON rs.source_type='SUBTASK' AND stt.profile_id=a.profile_id AND stt.id=(SELECT x.task_id FROM SubTaskSetting x WHERE x.id=rs.source_id) "+
        "LEFT JOIN SubTaskSetting st ON rs.source_type='SUBTASK' AND st.id=rs.source_id AND st.task_id=stt.id "+
        "LEFT JOIN Achievement ac ON rs.source_type='ACHIEVEMENT' AND ac.id=rs.source_id AND ac.profile_id=a.profile_id "+
        "LEFT JOIN AchievementList al ON rs.source_type='ACHIEVEMENT_LIST' AND al.id=rs.source_id AND al.profile_id=a.profile_id "+
        "LEFT JOIN Item i ON rs.source_type='SHOP' AND i.id=rs.source_id AND i.profile_id=a.profile_id "+
        "LEFT JOIN FocusTask f ON rs.source_type IN ('FOCUS_TASK_POMODORO','FOCUS_TASK_COUNTDOWN','FOCUS_TASK_STOPWATCH') AND f.id=rs.source_id AND f.profile_id=a.profile_id "+
        "LEFT JOIN MoodOption m ON rs.source_type='MOOD_OPTION' AND m.id=rs.source_id AND m.profile_id=a.profile_id "+
        "LEFT JOIN MoodGroup mg ON mg.id=m.group_id AND mg.profile_id=a.profile_id "+
        "WHERE a.profile_id=? AND a.id=? AND r.id>? ORDER BY r.id LIMIT 26";
    private static boolean jsonSame(Object a,Object b)throws Exception{
        if(a==JSONObject.NULL||b==JSONObject.NULL||a==null||b==null)return a==b;
        if(a instanceof JSONObject&&b instanceof JSONObject){JSONObject x=(JSONObject)a,y=(JSONObject)b;if(x.length()!=y.length())return false;Iterator<String> k=x.keys();while(k.hasNext()){String v=k.next();if(!y.has(v)||!jsonSame(x.get(v),y.get(v)))return false;}return true;}
        if(a instanceof JSONArray&&b instanceof JSONArray){JSONArray x=(JSONArray)a,y=(JSONArray)b;if(x.length()!=y.length())return false;for(int j=0;j<x.length();j++)if(!jsonSame(x.get(j),y.get(j)))return false;return true;}
        if(a instanceof Number&&b instanceof Number)return new java.math.BigDecimal(a.toString()).compareTo(new java.math.BigDecimal(b.toString()))==0;return a.equals(b);
    }
    private static JSONObject itemEffects(Context ctx,long p,long aid)throws Exception{
        String pid=s(p);long expected=count(ctx,"SELECT COUNT(*) AS n FROM Item WHERE profile_id=? AND use_effects IS NOT NULL AND length(trim(use_effects))>0",pid);
        JSONArray matches=new JSONArray(),unresolved=new JSONArray();long scanned=0,cursor=0,refCount=0,unknown=0;
        if(expected>200)return new JSONObject().put("complete",false).put("reason","item_scan_limit").put("items_total",expected).put("items_scanned",0).put("item_effect_refs",0).put("unknown_items",0).put("refs",matches).put("unresolved",unresolved);
        Object codec=field(c("yo6"),"a"),serializer=call(field(c("vm6"),"Companion"),"serializer",ts());
        while(scanned<expected){JSONArray items=query(ctx,"SELECT id,substr(name,1,200) AS title,length(use_effects) AS bytes FROM Item WHERE profile_id=? AND use_effects IS NOT NULL AND length(trim(use_effects))>0 AND id>? ORDER BY id LIMIT 25",pid,s(cursor));if(items.length()==0)break;
            for(int x=0;x<items.length();x++){JSONObject i=items.getJSONObject(x);long next=i.getLong("id");if(next<=cursor)throw new IllegalStateException("item_scan_order_invalid");cursor=next;scanned++;boolean known=true;
                try{
                    if(i.getLong("bytes")>10000)throw new IllegalStateException("effect_config_too_large");JSONArray row=query(ctx,"SELECT use_effects FROM Item WHERE profile_id=? AND id=?",pid,s(cursor));if(row.length()!=1)throw new IllegalStateException("item_changed");String raw=row.getJSONObject(0).getString("use_effects");if(raw.length()>10000)throw new IllegalStateException("effect_config_too_large");
                    Object model=call(codec,"b",ts("tq6",String.class),serializer,raw);String encoded=(String)call(codec,"c",ts("tq6",Object.class),serializer,model);
                    if(!jsonSame(new JSONTokener(raw).nextValue(),new JSONTokener(encoded).nextValue()))known=false;
                    if(c("tm6").isInstance(model)){List<?> effects=(List<?>)field(model,"b");if(effects.size()>128)known=false;else for(int j=0;j<effects.size();j++){Object e=effects.get(j);if(c("vd4").isInstance(e)){if(n(field(e,"b"))==aid){refCount++;if(matches.length()<24)matches.put(new JSONObject().put("item_id",s(cursor)).put("title",i.getString("title")).put("effect_index",j).put("amount",n(field(e,"c"))).put("variance",n(field(e,"d"))).put("enforce_nonnegative",field(e,"e")).put("mode",field(e,"f")==field(c("k44"),"t")?"DELTA":"OTHER_NATIVE_MODE"));}}else if(!(c("yd4").isInstance(e)||c("he4").isInstance(e)||c("ee4").isInstance(e)||c("ke4").isInstance(e)))known=false;}}
                    else if(!c("um6").isInstance(model))known=false;
                }catch(Exception ignored){known=false;} // Native parser failures can include raw JSON: never log or return their text.
                if(!known){unknown++;if(unresolved.length()<20)unresolved.put(new JSONObject().put("item_id",s(cursor)).put("reason","unknown_or_invalid_effect"));}
            }
        }
        long current=count(ctx,"SELECT COUNT(*) AS n FROM Item WHERE profile_id=? AND use_effects IS NOT NULL AND length(trim(use_effects))>0",pid);
        return new JSONObject().put("complete",scanned==expected&&expected==current&&unknown==0&&NativeUlives.profile()==p).put("items_total",expected).put("items_scanned",scanned).put("item_effect_refs",refCount).put("unknown_items",unknown).put("refs",matches).put("unresolved",unresolved);
    }
    private static JSONObject counts(Context ctx,long p,long i,JSONObject effects)throws Exception{
        // Attr ids are globally allocated; aggregate references even when corruption points across profiles, never return those rows.
        String aid=s(i);return new JSONObject()
            .put("reward_rules",count(ctx,"SELECT COUNT(*) AS n FROM Reward WHERE attribute_id=?",aid))
            .put("experience_history",count(ctx,"SELECT COUNT(*) AS n FROM ExperienceRewardHistory WHERE attribute_id=?",aid))
            .put("activity_history_details",count(ctx,"SELECT COUNT(*) AS n FROM ActivityHistoryDetail WHERE target_type='ATTRIBUTE' AND target_id=?",aid))
            .put("reset_rules",count(ctx,"SELECT COUNT(*) AS n FROM AttributeResetRuleRecord WHERE attribute_id=?",aid))
            .put("reset_history",count(ctx,"SELECT COUNT(*) AS n FROM AttributeResetAudit WHERE attribute_id=?",aid))
            .put("achievement_conditions",count(ctx,"SELECT COUNT(*) AS n FROM AchievementCondition WHERE related_attribute_id=?",aid))
            .put("foreign_experience_records",count(ctx,"SELECT COUNT(*) AS n FROM UserAttributeExperience WHERE attribute_id=? AND profile_id<>?",aid,s(p)))
            .put("item_effect_refs",effects.getLong("item_effect_refs"))
            .put("item_effect_scan_incomplete",effects.getBoolean("complete")?0:1)
            .put("foreign_item_effect_scope_unverified",count(ctx,"SELECT COUNT(*) AS n FROM Item WHERE profile_id<>? AND use_effects IS NOT NULL AND length(trim(use_effects))>0",s(p))>0?1:0);
    }
    static boolean deletionAllowed(JSONObject counts)throws Exception{Iterator<String> keys=counts.keys();while(keys.hasNext())if(counts.getLong(keys.next())!=0)return false;return true;}
    /** Same count dataset used in read-only preview and again inside the deletion transaction. */
    static JSONObject deletionCounts(Context ctx,long p,long i)throws Exception{profile(p);attribute(ctx,p,i);JSONObject result=counts(ctx,p,i,itemEffects(ctx,p,i));profile(p);return result;}
    static JSONObject execute(Context ctx,long p,JSONObject payload)throws Exception{
        profile(p);long i=id(payload,"id",false),after=payload.has("after_reward_id")?id(payload,"after_reward_id",true):0;
        JSONObject attr=attribute(ctx,p,i),effects=itemEffects(ctx,p,i),counts=counts(ctx,p,i,effects);
        long remaining=count(ctx,"SELECT COUNT(*) AS n FROM Reward WHERE attribute_id=? AND id>?",s(i),s(after));JSONArray fetched=query(ctx,REWARD_PAGE,s(p),s(i),s(after)),page=new JSONArray();long last=after;
        if(remaining>0&&fetched.length()==0)return error("dependency_page_truncated");
        for(int j=0;j<Math.min(25,fetched.length());j++){JSONObject r=fetched.getJSONObject(j);long next=r.getLong("reward_id");if(next<=last)return error("dependency_page_order_invalid");last=next;
            // Corrupt/missing cross-profile source ids never identify another profile's records.
            if(!"verified_profile".equals(r.getString("scope"))){for(String k:Arrays.asList("source_id","source_title","task_id","parent_task_title","task_or_focus_status","subtask_deleted_at","achievement_cycle_type","occurrence_count","completed_occurrence_count","item_acquisition_paths","mood_archived"))r.put(k,JSONObject.NULL);}
            r.remove("item_id"); // An attribute rule need not expose an unrelated item id even if the native row is corrupt.
            if(!r.isNull("amount")&&!r.isNull("variance")){long base=r.getLong("amount"),var=r.getLong("variance");if(base>=Integer.MIN_VALUE&&base<=Integer.MAX_VALUE&&var>=0&&var<=Integer.MAX_VALUE&&base+var<=Integer.MAX_VALUE)r.put("configured_reward_min",base).put("configured_reward_max",base+var);}
            page.put(r);
        }
        if(remaining<page.length())return error("dependency_page_changed");
        long remainingAfter=count(ctx,"SELECT COUNT(*) AS n FROM Reward WHERE attribute_id=? AND id>?",s(i),s(last));
        if(remainingAfter!=remaining-page.length())return error("dependency_page_changed");
        JSONObject finalAttr=attribute(ctx,p,i);profile(p);if(!attr.getString("title").equals(finalAttr.getString("title"))||attr.getLong("updated_at")!=finalAttr.getLong("updated_at"))return error("attribute_changed_during_read");
        return attr.put("counts",counts).put("reward_rules",page).put("remaining_reward_rules",remainingAfter).put("next_after_reward_id",remainingAfter>0?s(last):JSONObject.NULL).put("item_effects",effects).put("deletion_allowed",deletionAllowed(counts));
    }
}
