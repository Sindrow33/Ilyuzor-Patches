package ilyuzor.bridge;

import android.content.Context;
import java.lang.reflect.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** ULives 1.14.6 shop extension; native transactions, fixed schema reads, narrowly scoped writes. */
final class ShopModule {
    private static Class<?> c(String n)throws Exception{return Class.forName(n);}
    private static Class<?>[] ts(Object... a)throws Exception{Class<?>[] o=new Class<?>[a.length];for(int i=0;i<a.length;i++)o[i]=a[i] instanceof Class?(Class<?>)a[i]:c((String)a[i]);return o;}
    private static Object call(Object o,String m,Class<?>[] s,Object...a)throws Exception{Class<?> t=o instanceof Class?(Class<?>)o:o.getClass();Method f=t.getMethod(m,s);f.setAccessible(true);return f.invoke(o instanceof Class?null:o,a);}
    private static Object field(Object o,String f)throws Exception{Class<?> t=o instanceof Class?(Class<?>)o:o.getClass();Field x=t.getField(f);x.setAccessible(true);return x.get(o instanceof Class?null:o);}
    private static Object create(String t,Class<?>[] s,Object...a)throws Exception{Constructor<?> x=c(t).getConstructor(s);x.setAccessible(true);return x.newInstance(a);}
    private static Object repo(String t)throws Exception{Object k=call(c("kof"),"b",ts());Object scope=field(field(k,"c"),"v");return call(scope,"b",ts("vj2","peb","r55"),call(c("of9"),"a",ts(Class.class),c(t)),null,null);}
    private static long n(Object o){return ((Number)o).longValue();}
    private static long num(JSONObject p,String key)throws Exception{Object v=p.get(key);if(!(v instanceof Number))throw new IllegalArgumentException("integer_required");long x=n(v);if(((Number)v).doubleValue()!=x)throw new IllegalArgumentException("integer_required");return x;}
    private static long id(JSONObject p,String key)throws Exception{String v=p.getString(key);if(!v.matches("[1-9][0-9]{0,17}"))throw new IllegalArgumentException("bad_id");return Long.parseLong(v);}
    private static JSONObject error(String code)throws Exception{return new JSONObject().put("error",code);}
    private static String nullable(JSONObject r,String k)throws Exception{return r.isNull(k)?null:r.getString(k);}
    private static JSONArray query(Context x,String s,String...a)throws Exception{return NativeUlives.query(x,s,a);}
    private static JSONObject one(Context x,String s,String...a)throws Exception{JSONArray r=query(x,s,a);if(r.length()!=1)throw new IllegalArgumentException("not_found_or_ambiguous");return r.getJSONObject(0);}
    private static long count(Context x,String s,String...a)throws Exception{return one(x,s,a).getLong("n");}
    private static String v(long x){return String.valueOf(x);}
    private static void profile(long p)throws Exception{if(NativeUlives.profile()!=p)throw new IllegalStateException("profile_changed");}
    private static void confirmed(JSONObject p)throws Exception{if(!Boolean.TRUE.equals(p.opt("confirmed")))throw new IllegalArgumentException("explicit_confirmation_required");}
    private static void cas(JSONObject row,JSONObject p)throws Exception{if(!row.getString("title").equals(p.getString("expected_title"))||row.getLong("updated_at")!=num(p,"expected_updated_at"))throw new IllegalStateException("entity_changed_since_confirmation");}
    private static String name(JSONObject p,String key,String fallback,int max)throws Exception{if(!p.has(key))return fallback;if(p.isNull(key)){if("title".equals(key))throw new IllegalArgumentException("title_required");return null;}String s=p.getString(key);if(s.length()>max||("title".equals(key)&&s.trim().isEmpty()))throw new IllegalArgumentException("invalid_text");return "title".equals(key)?s.trim():s;}
    interface Tx{void run()throws Exception;}
    private static void tx(Object db,Tx cb)throws Exception{Object callback=Proxy.newProxyInstance(c("t55").getClassLoader(),new Class<?>[]{c("t55")},(o,m,args)->{switch(m.getName()){case "f":cb.run();return field(c("bsd"),"a");case "toString":return "Scoped ULives shop transaction";case "hashCode":return System.identityHashCode(o);case "equals":return o==args[0];default:throw new UnsupportedOperationException();}});call(db,"z",ts("t55"),callback);}
    private static JSONObject item(Context ctx,long p,long i)throws Exception{return one(ctx,"SELECT id,name AS title,description,icon,color,list_id,updated_at,use_effects,restriction_config FROM Item WHERE profile_id=? AND id=?",v(p),v(i));}
    private static JSONObject category(Context ctx,long p,long i,boolean group)throws Exception{return one(ctx,group?"SELECT id,name AS title,description,updated_at,order_index FROM ItemListGroup WHERE profile_id=? AND id=?":"SELECT id,name AS title,description,updated_at,order_index,group_id FROM ItemList WHERE profile_id=? AND id=?",v(p),v(i));}
    private static long depend(Context ctx,long i,boolean group)throws Exception{return count(ctx,group?"SELECT COUNT(*) AS n FROM ItemList WHERE group_id=?":"SELECT COUNT(*) AS n FROM Item WHERE list_id=?",v(i));}
    private static JSONObject normalize(Context ctx,long p,JSONObject in)throws Exception{
        confirmed(in);long i=id(in,"id"),expected=num(in,"expected_quantity");String reason=in.getString("reason").trim();if(expected>=0||expected< -1000000||num(in,"target_quantity")!=0||reason.isEmpty()||reason.length()>500)return error("negative_to_zero_only");
        Object r=repo("gi6"),db=call(r,"t",ts()),q=field(field(db,"q"),"D");
        tx(db,()->{profile(p);JSONObject row=item(ctx,p,i);if(!row.getString("title").equals(in.getString("expected_title")))throw new IllegalStateException("item_name_changed");Object current=call(call(q,"z0",ts(long.class,long.class),p,i),"P",ts());if(current==null||n(current)!=expected)throw new IllegalStateException("balance_changed");Object result=call(r,"h",ts(long.class,long.class,long.class,"y36","z36"),p,i,-expected,field(c("y36"),"y"),field(c("z36"),"q"));if(n(field(result,"c"))!=-expected||n(field(result,"h"))!=expected||n(field(result,"i"))!=0)throw new IllegalStateException("native_limit_rejected");});
        call(field(r,"m"),"i",ts(Object.class),field(c("bsd"),"a"));if(count(ctx,"SELECT COALESCE(SUM(quantity),0) AS n FROM UserInventory WHERE profile_id=? AND item_id=?",v(p),v(i))!=0)return error("inventory_change_not_verified");return new JSONObject().put("id",v(i)).put("before",expected).put("after",0).put("reason",reason);
    }
    private static JSONObject categoryEdit(Context ctx,long p,JSONObject in)throws Exception{
        long i=id(in,"id");confirmed(in);Object r=repo("cb6"),db=call(r,"c",ts()),q=field(field(db,"q"),"F");final String[] desired=new String[2];final Long[] destination=new Long[1];
        tx(db,()->{profile(p);JSONObject old=category(ctx,p,i,false);cas(old,in);String title=name(in,"title",old.getString("title"),200),desc=name(in,"description",nullable(old,"description"),2000);Long g=in.has("group_id")?(in.isNull("group_id")?null:id(in,"group_id")):(old.isNull("group_id")?null:old.getLong("group_id"));if(g!=null)category(ctx,p,g,true);CurrencyModule.guardCategoryMove(ctx,p,i,old.isNull("group_id")?null:old.getLong("group_id"),g,in);
            desired[0]=title;desired[1]=desc;destination[0]=g;
            if(count(ctx,"SELECT COUNT(*) AS n FROM ItemList WHERE profile_id=? AND id<>? AND name=?",v(p),v(i),title)>0)throw new IllegalArgumentException("duplicate_category_name");Object now=call(c("t1g"),"n",ts());Object binder=create("fm",ts(String.class,String.class,Long.class,"tc6","ng7",long.class,long.class),title,desc,g,q,now,i,p);call(field(q,"q"),"T",ts(Integer.class,String.class,int.class,"t55"),-1373445861,"UPDATE ItemList SET name=?,description=?,group_id=?,updated_at=? WHERE id=? AND profile_id=?",6,binder);call(q,"d0",ts(int.class,"t55"),-1373445861,create("kc6",ts(int.class),3));});
        JSONObject actual=category(ctx,p,i,false);if(!Objects.equals(desired[0],actual.getString("title"))||!Objects.equals(desired[1],nullable(actual,"description"))||!Objects.equals(destination[0],actual.isNull("group_id")?null:actual.getLong("group_id")))return error("category_update_not_verified");return actual;
    }
    private static JSONObject groupEdit(Context ctx,long p,JSONObject in)throws Exception{
        long i=id(in,"id");confirmed(in);Object r=repo("cb6"),db=call(r,"c",ts()),q=field(field(db,"q"),"F");final String[] desired=new String[2];
        tx(db,()->{profile(p);JSONObject old=category(ctx,p,i,true);cas(old,in);String title=name(in,"title",old.getString("title"),200),desc=name(in,"description",nullable(old,"description"),2000);desired[0]=title;desired[1]=desc;if(count(ctx,"SELECT COUNT(*) AS n FROM ItemListGroup WHERE profile_id=? AND id<>? AND name=?",v(p),v(i),title)>0)throw new IllegalArgumentException("duplicate_group_name");Object now=call(c("t1g"),"n",ts());Object binder=create("cm",ts(String.class,Object.class,"z22","ng7",long.class,long.class,int.class),title,desc,q,now,i,p,6);call(field(q,"q"),"T",ts(Integer.class,String.class,int.class,"t55"),-72180188,"UPDATE ItemListGroup SET name=?,description=?,updated_at=? WHERE id=? AND profile_id=?",5,binder);call(q,"d0",ts(int.class,"t55"),-72180188,create("u56",ts(int.class),28));});
        JSONObject actual=category(ctx,p,i,true);if(!Objects.equals(desired[0],actual.getString("title"))||!Objects.equals(desired[1],nullable(actual,"description")))return error("group_update_not_verified");return actual;
    }
    private static JSONObject categoryDelete(Context ctx,long p,JSONObject in,boolean group)throws Exception{
        confirmed(in);long i=id(in,"id");Object r=repo("cb6"),db=call(r,"c",ts());tx(db,()->{profile(p);cas(category(ctx,p,i,group),in);if(CurrencyModule.categorySettingReferenced(p,i,group))throw new IllegalStateException("currency_setting_references_category");if(num(in,"expected_dependencies")!=0||depend(ctx,i,group)!=0)throw new IllegalStateException("category_not_empty");Object callback=create("uc6",ts("bd6",long.class,long.class,int.class),r,group?i:p,group?p:i,group?0:1); // Native delete normally cascades/detaches; zero dependencies required.
            // Run native callback under this same outer transaction; nested native transaction retains SQLDelight ownership.
            call(db,"z",ts("t55"),callback);});
        if(query(ctx,group?"SELECT id FROM ItemListGroup WHERE profile_id=? AND id=?":"SELECT id FROM ItemList WHERE profile_id=? AND id=?",v(p),v(i)).length()!=0)return error("category_delete_not_verified");return new JSONObject().put("id",v(i)).put("deleted",true);
    }
    private static JSONObject categoryInfo(Context ctx,long p,JSONObject in,boolean group)throws Exception{long i=id(in,"id");return category(ctx,p,i,group).put("dependencies",depend(ctx,i,group)).put("currency_setting_referenced",CurrencyModule.categorySettingReferenced(p,i,group));}
    // Effects read/write helper methods are separate; NO calls to gi6.c0 (native item consumption).
    static JSONObject execute(Context ctx,long p,String op,JSONObject in)throws Exception{
        profile(p);if(!"1.14.6".equals(ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName))return error("unsupported_app_version");
        switch(op){case "inventory.normalize_negative":return normalize(ctx,p,in);case "categories.shop_info":return categoryInfo(ctx,p,in,false);case "categories.shop_group_info":return categoryInfo(ctx,p,in,true);case "categories.shop_update":return categoryEdit(ctx,p,in);case "categories.shop_group_update":return groupEdit(ctx,p,in);case "categories.shop_delete":return categoryDelete(ctx,p,in,false);case "categories.shop_group_delete":return categoryDelete(ctx,p,in,true);default:return error("unsupported_shop_operation");}
    }
    /** Called only by trusted image helper, after native file publication. Exact entity CAS in transaction. */
    static JSONObject commitIcon(Context ctx,long p,JSONObject meta,String nativeReference)throws Exception{
        long i=id(meta,"id");if(!nativeReference.matches("Images/[a-f0-9-]{36}\\.(png|jpg)"))return error("invalid_native_image_reference");Object r=repo("gi6"),db=call(r,"t",ts());
        tx(db,()->{profile(p);JSONObject old=item(ctx,p,i);cas(old,meta);if(!Objects.equals(nullable(old,"icon"),nullable(meta,"internal_expected_icon")))throw new IllegalStateException("image_changed_since_confirmation");if(meta.has("expected_image_sha256")&&!meta.getString("expected_image_sha256").equals(ImagesHelper.fingerprint(ctx,nullable(old,"icon"))))throw new IllegalStateException("image_changed_since_confirmation");Object model=call(r,"y",ts(Long.class,long.class,boolean.class,boolean.class),p,i,true,false);if(model==null||n(field(model,"b"))!=p)throw new IllegalStateException("not_found");Object callback=create("vl",ts("gi6",long.class,long.class,"qi6",String.class,String.class,String.class,String.class,Long.class,"vm6"),r,p,i,field(model,"m"),field(model,"c"),field(model,"d"),nativeReference,field(model,"f"),field(model,"i"),field(model,"l"));call(db,"z",ts("t55"),callback);JSONObject after=item(ctx,p,i);for(String key:Arrays.asList("title","description","color","list_id","use_effects","restriction_config"))if(!Objects.equals(old.opt(key),after.opt(key)))throw new IllegalStateException("item_other_fields_changed");});
        if(!nativeReference.equals(nullable(item(ctx,p,i),"icon")))return error("item_icon_not_verified");return new JSONObject().put("kind","item").put("id",v(i)).put("image_saved",true);
    }
}
