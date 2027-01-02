package ilyuzor.bridge;

import android.content.Context;
import java.lang.reflect.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

final class ShopOutput {
    private static Class<?> c(String n)throws Exception{return Class.forName(n);}
    private static Class<?>[] ts(Object... a)throws Exception{Class<?>[] o=new Class<?>[a.length];for(int i=0;i<a.length;i++)o[i]=a[i] instanceof Class?(Class<?>)a[i]:c((String)a[i]);return o;}
    private static Object call(Object o,String m,Class<?>[] s,Object...a)throws Exception{Class<?> t=o instanceof Class?(Class<?>)o:o.getClass();Method f=t.getMethod(m,s);f.setAccessible(true);return f.invoke(o instanceof Class?null:o,a);}
    private static Object field(Object o,String f)throws Exception{Class<?> t=o instanceof Class?(Class<?>)o:o.getClass();Field x=t.getField(f);x.setAccessible(true);return x.get(o instanceof Class?null:o);}
    private static Object create(String t,Class<?>[] s,Object...a)throws Exception{Constructor<?> x=c(t).getConstructor(s);x.setAccessible(true);return x.newInstance(a);}
    private static Object repo(String t)throws Exception{Object k=call(c("kof"),"b",ts());Object scope=field(field(k,"c"),"v");return call(scope,"b",ts("vj2","peb","r55"),call(c("of9"),"a",ts(Class.class),c(t)),null,null);}
    private static long n(Object o){return ((Number)o).longValue();}
    private static long id(JSONObject p,String key)throws Exception{String v=p.getString(key);if(!v.matches("[1-9][0-9]{0,17}"))throw new IllegalArgumentException("bad_id");return Long.parseLong(v);}
    private static String s(long x){return String.valueOf(x);}
    private static JSONObject error(String code)throws Exception{return new JSONObject().put("error",code);}
    private static String hash(String raw)throws Exception{byte[] b=MessageDigest.getInstance("SHA-256").digest((raw==null?"N":"S"+raw).getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(byte x:b)out.append(String.format(Locale.ROOT,"%02x",x&255));return out.toString();}
    // Exactly one paid SHOP path with a deterministic, single-item output.
    private static final String SELECT =
        "SELECT a.id AS offer_id,a.profile_id,a.name AS title,a.description,a.created_at,a.updated_at,"+
        "a.input_group_id,i.item_id AS cost_item_id,i.quantity AS price,g.id AS output_group_id,"+
        "o.item_id AS item_id,o.quantity AS quantity,t.name AS item_title,c.name AS currency_title "+
        "FROM AcquisitionPath a JOIN InputGroup b ON b.id=a.input_group_id AND b.profile_id=a.profile_id "+
        "JOIN InputGroupItem i ON i.group_id=b.id JOIN OutputGroup g ON g.acquisition_path_id=a.id "+
        "JOIN PathOutput o ON o.output_group_id=g.id "+
        "JOIN Item t ON t.id=o.item_id AND t.profile_id=a.profile_id "+
        "JOIN Item c ON c.id=i.item_id AND c.profile_id=a.profile_id "+
        "WHERE a.profile_id=? AND a.id=? AND a.path_type='SHOP' AND g.probability=1 "+
        "AND i.item_id<>o.item_id AND typeof(i.quantity)='integer' AND i.quantity BETWEEN 1 AND 1000000 "+
        "AND typeof(o.quantity)='integer' AND o.quantity BETWEEN 1 AND 1000000 "+
        "AND (SELECT COUNT(*) FROM OutputGroup WHERE acquisition_path_id=a.id)=1 "+
        "AND (SELECT COUNT(*) FROM PathOutput WHERE output_group_id=g.id)=1 "+
        "AND (SELECT COUNT(*) FROM InputGroupItem WHERE group_id=b.id)=1";
    private static final String OUTPUT="UPDATE PathOutput SET quantity=? WHERE output_group_id=? AND item_id=? AND quantity=?";
    private static final String TOUCH="UPDATE AcquisitionPath SET updated_at=? WHERE id=? AND profile_id=? AND path_type='SHOP' AND updated_at=?";

    private static JSONObject read(Context ctx,long profile,long offer)throws Exception {
        if(NativeUlives.profile()!=profile)throw new IllegalStateException("profile_changed");
        JSONArray rows=NativeUlives.query(ctx,SELECT,s(profile),s(offer));
        if(rows.length()!=1)throw new IllegalStateException("simple_paid_offer_required");
        return rows.getJSONObject(0);
    }
    private static JSONObject view(JSONObject row)throws Exception {
        JSONObject out=new JSONObject().put("offer_sha256",hash(row.toString()));
        for(String key:new String[]{"offer_id","item_id","cost_item_id"})out.put(key,row.getString(key));
        for(String key:new String[]{"title","item_title","currency_title","price","quantity","updated_at"})out.put(key,row.get(key));
        return out;
    }
    private static long positive(JSONObject in,String key)throws Exception {
        Object v=in.get(key);
        if(!(v instanceof Integer||v instanceof Long)||n(v)<1||n(v)>1000000)
            throw new IllegalArgumentException("bounded_integer_required");
        return n(v);
    }
    private static void write(Object driver,String sql,long... values)throws Exception {
        Class<?> fn=c("t55");
        Object binder=Proxy.newProxyInstance(fn.getClassLoader(),new Class<?>[]{fn},(self,m,args)->{
            switch(m.getName()){
                case "toString":return "Offer quantity binder";
                case "equals":return self==args[0];
                case "hashCode":return System.identityHashCode(self);
                case "f":
                    for(int i=0;i<values.length;i++)call(args[0],"d",ts(int.class,Long.class),i,values[i]);
                    return field(c("bsd"),"a");
                default:throw new UnsupportedOperationException();
            }
        });
        Object result=call(driver,"T",ts(Integer.class,String.class,int.class,fn),null,sql,values.length,binder);
        if(n(call(result,"getValue",ts()))!=1)throw new IllegalStateException("offer_update_conflict");
    }
    static JSONObject execute(Context ctx,long profile,String op,JSONObject in)throws Exception {
        if(!(in.get("offer_id") instanceof String))return error("offer_id_string_required");
        long offer=id(in,"offer_id");
        if(op.equals("shop.output_get"))return in.length()==1?view(read(ctx,profile,offer)):error("unexpected_fields");
        if(!op.equals("shop.output_edit")||in.length()!=8||!Boolean.TRUE.equals(in.opt("confirmed")))
            return error("explicit_scoped_confirmation_required");
        long qty=positive(in,"quantity"),expected=positive(in,"expected_quantity"),price=positive(in,"expected_price");
        if(!(in.get("expected_item_id") instanceof String)||!(in.get("expected_cost_item_id") instanceof String)||
           !(in.get("expected_offer_sha256") instanceof String)||!in.getString("expected_offer_sha256").matches("[0-9a-f]{64}"))
            return error("invalid_offer_snapshot");
        long item=id(in,"expected_item_id"),currency=id(in,"expected_cost_item_id");
        Object r=repo("gi6"),db=call(r,"t",ts());
        JSONObject[] saved=new JSONObject[1];
        Class<?> fn=c("t55");
        Object tx=Proxy.newProxyInstance(fn.getClassLoader(),new Class<?>[]{fn},(self,m,args)->{
            switch(m.getName()){
                case "toString":return "Offer quantity transaction";
                case "equals":return self==args[0];
                case "hashCode":return System.identityHashCode(self);
                case "f":break;
                default:throw new UnsupportedOperationException();
            }
            JSONObject row=read(ctx,profile,offer);
            if(row.getLong("item_id")!=item||row.getLong("cost_item_id")!=currency||row.getLong("price")!=price||
               row.getLong("quantity")!=expected||!hash(row.toString()).equals(in.getString("expected_offer_sha256")))
                throw new IllegalStateException("offer_changed");
            if(qty==expected){saved[0]=view(row);return field(c("bsd"),"a");}
            Object queries=field(field(db,"q"),"D"),driver=field(queries,"q");
            if(!c("rm").isInstance(queries)||!c("s4b").isInstance(driver))throw new IllegalStateException("unexpected_shop_driver");
            long before=row.getLong("updated_at"),now=n(call(c("t1g"),"c",ts("ng7"),call(c("t1g"),"n",ts())));
            if(now<=before)throw new IllegalStateException("offer_clock_conflict");
            write(driver,OUTPUT,qty,row.getLong("output_group_id"),item,expected);
            write(driver,TOUCH,now,offer,profile,before);
            row.put("quantity",qty).put("updated_at",now);
            JSONObject actual=read(ctx,profile,offer);
            if(!row.toString().equals(actual.toString()))throw new IllegalStateException("offer_write_not_verified");
            call(queries,"d0",ts(int.class,fn),-2093655934,create("fe6",ts(int.class),9));
            call(queries,"d0",ts(int.class,fn),27533254,create("kc6",ts(int.class),21));
            saved[0]=view(actual);
            return field(c("bsd"),"a");
        });
        call(db,"z",ts(fn),tx);
        if(saved[0]==null)return error("offer_write_not_verified");
        if(qty!=expected)call(field(r,"m"),"i",ts(Object.class),field(c("bsd"),"a"));
        return saved[0];
    }
}
