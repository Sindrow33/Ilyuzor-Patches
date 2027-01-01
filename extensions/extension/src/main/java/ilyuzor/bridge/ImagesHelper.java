package ilyuzor.bridge;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Looper;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;

/** Personal image bridge. Targets existing records in the pinned profile, never arbitrary paths. */
final class ImagesHelper {
    private ImagesHelper() {}
    private static final int MAX_INPUT_B64 = 44000; // fits queue's 64 KiB JSON envelope
    private static final int MAX_THUMB_BYTES = 24000;
    private static final int MAX_SOURCE_FILE = 20 * 1024 * 1024;
    private static final int MAX_SIDE = 8192;
    private static final int MAX_PIXELS = 32 * 1024 * 1024;
    private static final int MAX_TASK_IMAGES = 8; // bridge-specific conservative cap
    interface AttributeCommit { JSONObject save(long id, String safeLocalReference) throws Exception; }
    private static Class<?> c(String name) throws Exception {return Class.forName(name);}
    private static Class<?>[] ts(Object... types)throws Exception {Class<?>[] o=new Class<?>[types.length];for(int i=0;i<types.length;i++)o[i]=types[i] instanceof Class?(Class<?>)types[i]:c((String)types[i]);return o;}
    private static Object call(Object target,String name,Class<?>[] signature,Object... args)throws Exception {
        Class<?> cls=target instanceof Class?(Class<?>)target:target.getClass();Method m=cls.getMethod(name,signature);m.setAccessible(true);return m.invoke(target instanceof Class?null:target,args);
    }
    private static Object get(Object target,String name)throws Exception {Class<?> cls=target instanceof Class?(Class<?>)target:target.getClass();Field f=cls.getField(name);f.setAccessible(true);return f.get(target instanceof Class?null:target);}
    private static Object make(String type,Class<?>[] signature,Object... args)throws Exception {Constructor<?> ctor=c(type).getConstructor(signature);ctor.setAccessible(true);return ctor.newInstance(args);}
    private static Object repo(String type)throws Exception {
        Object k=call(c("kof"),"b",ts());Object scope=get(get(k,"c"),"v");Object key=call(c("of9"),"a",ts(Class.class),c(type));return call(scope,"b",ts("vj2","peb","r55"),key,null,null);
    }
    private static long n(Object x){return ((Number)x).longValue();}
    private static JSONObject error(String code)throws Exception{return new JSONObject().put("error",code);}
    private static long id(JSONObject p)throws Exception{String s=p.getString("id");if(!s.matches("[1-9][0-9]{0,17}"))throw new IllegalArgumentException("bad_id");return Long.parseLong(s);}
    private static boolean current(long profile)throws Exception{return NativeUlives.profile()==profile;}
    /** Ordinary icon editing accepts emoji/labels only, not a local/remote file reference. */
    static boolean plainIcon(String s){return s!=null && !s.trim().isEmpty() && s.length()<=64 && !s.contains("/")&&!s.contains("\\")&&!s.contains(":")&&s.indexOf('\0')<0;}

    private static final class Record {
        final long id,updated; final String title; final String icon; final String kind;
        Record(long id,long updated,String title,String icon,String kind){this.id=id;this.updated=updated;this.title=title;this.icon=icon;this.kind=kind;}
    }
    private static Record read(Context ctx,long profile,String kind,long id)throws Exception {
        if(!kind.equals("task")&&!kind.equals("attribute"))throw new IllegalArgumentException("unsupported_kind");
        String sql=kind.equals("task")?"SELECT title,updated_at,NULL FROM Task WHERE profile_id=? AND id=?":"SELECT name,updated_at,icon FROM Attribute WHERE profile_id=? AND id=?";
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase(ctx.getDatabasePath("ulives.db").getPath(),null,SQLiteDatabase.OPEN_READONLY);
            Cursor r=db.rawQuery(sql,new String[]{String.valueOf(profile),String.valueOf(id)})){
            if(!r.moveToFirst())throw new IllegalArgumentException("not_found");
            Record row=new Record(id,r.getLong(1),r.getString(0),r.isNull(2)?null:r.getString(2),kind);
            if(r.moveToNext())throw new IllegalStateException("ambiguous_target");return row;
        }
    }
    private static Object task(Object repository,long profile,long id)throws Exception {
        Object task=call(repository,"U",ts(long.class,boolean.class),id,true);
        if(task==null||n(get(task,"b"))!=profile||n(get(task,"a"))!=id)throw new IllegalStateException("not_found");return task;
    }
    private static List<?> taskImages(Object task)throws Exception {Object refs=get(task,"f");if(!(refs instanceof List))throw new IllegalStateException("unexpected_image_model");return (List<?>)refs;}
    private static String reference(Object nativeRef)throws Exception {
        if(nativeRef==null||!c("wu5").isInstance(nativeRef))return null;
        Object ref=get(nativeRef,"a");return ref instanceof String?(String)ref:null;
    }
    /** No network schemes, media provider URIs, other app paths, or escapes via symlink. */
    private static File localFile(Context ctx,String ref)throws Exception {
        if(ref==null||ref.length()>1024||ref.indexOf('\0')>=0||ref.contains("\\"))return null;
        File expected=new File(ctx.getFilesDir().getCanonicalFile(),"Images");
        File root=expected.getCanonicalFile();if(!root.equals(expected))return null;
        String relative;
        if(ref.startsWith("Images/")||ref.startsWith("images/"))relative=ref.substring(7);
        else if(ref.startsWith("file://")||ref.startsWith("/")){
            String raw=ref.startsWith("file://")?ref.substring(7):ref;
            if(!raw.startsWith(root.getPath()+File.separator))return null;
            relative=raw.substring(root.getPath().length()+1);
        }else return null;
        if(relative.isEmpty()||relative.startsWith("/")||relative.contains("..")||relative.contains(":"))return null;
        File f=new File(root,relative).getCanonicalFile();
        if(!f.getPath().startsWith(root.getPath()+File.separator)||!f.isFile()||f.length()<1||f.length()>MAX_SOURCE_FILE)return null;
        return f;
    }
    private static JSONObject info(Context ctx,long profile,Record rec)throws Exception {
        JSONArray imgs=new JSONArray();
        if(rec.kind.equals("task")){
            List<?> refs=taskImages(task(repo("ypb"),profile,rec.id));
            for(int i=0;i<Math.min(64,refs.size());i++){
                Object nativeRef=refs.get(i);String path=reference(nativeRef);
                JSONObject item=new JSONObject().put("index",i).put("has_local_image",localFile(ctx,path)!=null);
                if(nativeRef!=null&&c("wu5").isInstance(nativeRef)){
                    Object mime=get(nativeRef,"c"),width=get(nativeRef,"d"),height=get(nativeRef,"e");
                    if(mime!=null)item.put("mime_type",String.valueOf(mime));if(width instanceof Number)item.put("width",n(width));if(height instanceof Number)item.put("height",n(height));
                }
                imgs.put(item);
            }
        }else if(rec.icon!=null) {
            boolean local=localFile(ctx,rec.icon)!=null;
            JSONObject item=new JSONObject().put("index",0).put("has_local_image",local);
            if(!local&&plainIcon(rec.icon))item.put("icon_text",rec.icon);imgs.put(item);
        }
        return new JSONObject().put("kind",rec.kind).put("id",String.valueOf(rec.id)).put("title",rec.title).put("updated_at",rec.updated).put("images",imgs);
    }
    private static void validateBounds(BitmapFactory.Options o){if(o.outWidth<1||o.outHeight<1||o.outWidth>MAX_SIDE||o.outHeight>MAX_SIDE||(long)o.outWidth*o.outHeight>MAX_PIXELS)throw new IllegalArgumentException("image_dimensions_not_supported");}
    private static Bitmap scaleDown(Bitmap b,int side){int longest=Math.max(b.getWidth(),b.getHeight());if(longest<=side)return b;float mult=side/(float)longest;Bitmap out=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*mult)),Math.max(1,Math.round(b.getHeight()*mult)),true);if(out!=b)b.recycle();return out;}
    private static byte[] encode(Bitmap b,Bitmap.CompressFormat f,int quality){ByteArrayOutputStream out=new ByteArrayOutputStream();if(!b.compress(f,quality,out))throw new IllegalStateException("image_encoding_failed");return out.toByteArray();}
    private static Bitmap fromLocal(File file,int side){BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.getPath(),opt);validateBounds(opt);int sample=1;while(Math.max(opt.outWidth,opt.outHeight)/sample>side*2)sample*=2;opt.inJustDecodeBounds=false;opt.inSampleSize=sample;Bitmap b=BitmapFactory.decodeFile(file.getPath(),opt);if(b==null)throw new IllegalArgumentException("image_decode_failed");return scaleDown(b,side);}
    private static JSONObject preview(Context ctx,long profile,Record rec,JSONObject p)throws Exception {
        int index=p.getInt("index");String ref=null;
        if(rec.kind.equals("task")){
            List<?> refs=taskImages(task(repo("ypb"),profile,rec.id));if(index<0||index>=refs.size())return error("image_index_not_found");ref=reference(refs.get(index));
        }else if(index==0)ref=rec.icon;else return error("image_index_not_found");
        File f=localFile(ctx,ref);if(f==null)return error("no_local_image_at_index");
        if(!current(profile))return error("active_profile_changed");
        Bitmap b=fromLocal(f,192);
        try{
            boolean png=b.hasAlpha();Bitmap.CompressFormat format=png?Bitmap.CompressFormat.PNG:Bitmap.CompressFormat.JPEG;
            byte[] data=encode(b,format,80);
            while(data.length>MAX_THUMB_BYTES&&Math.max(b.getWidth(),b.getHeight())>48){b=scaleDown(b,Math.max(48,(int)(Math.max(b.getWidth(),b.getHeight())*.7)));data=encode(b,format,75);}
            if(data.length>MAX_THUMB_BYTES)return error("preview_too_large");
            if(!current(profile)||read(ctx,profile,rec.kind,rec.id).updated!=rec.updated)return error("entity_changed_during_read");
            return new JSONObject().put("kind",rec.kind).put("id",String.valueOf(rec.id)).put("index",index).put("mime_type",png?"image/png":"image/jpeg").put("width",b.getWidth()).put("height",b.getHeight()).put("image_base64",Base64.encodeToString(data,Base64.NO_WRAP));
        }finally{b.recycle();}
    }
    private static String prepareImage(Context ctx,String encoded)throws Exception {
        if(encoded.length()<16||encoded.length()>MAX_INPUT_B64||!encoded.matches("[A-Za-z0-9+/]+={0,2}"))throw new IllegalArgumentException("invalid_image_payload");
        byte[] raw=Base64.decode(encoded,Base64.NO_WRAP);if(raw.length>MAX_INPUT_B64*3/4)throw new IllegalArgumentException("image_payload_too_large");
        boolean png=raw.length>=8&&raw[0]==(byte)0x89&&raw[1]==0x50&&raw[2]==0x4e&&raw[3]==0x47&&raw[4]==0x0d&&raw[5]==0x0a&&raw[6]==0x1a&&raw[7]==0x0a;
        boolean jpeg=raw.length>=3&&raw[0]==(byte)0xff&&raw[1]==(byte)0xd8&&raw[2]==(byte)0xff;
        if(!png&&!jpeg)throw new IllegalArgumentException("png_or_jpeg_required");
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(raw,0,raw.length,opt);validateBounds(opt);
        int sample=1;while(Math.max(opt.outWidth,opt.outHeight)/sample>2048)sample*=2;opt.inSampleSize=sample;opt.inJustDecodeBounds=false;
        Bitmap b=BitmapFactory.decodeByteArray(raw,0,raw.length,opt);if(b==null)throw new IllegalArgumentException("image_decode_failed");b=scaleDown(b,1024);
        try {
            // Re-encode to discard EXIF/metadata and to ensure this is real raster data.
            boolean alpha=b.hasAlpha();byte[] image=encode(b,alpha?Bitmap.CompressFormat.PNG:Bitmap.CompressFormat.JPEG,90);
            if(image.length>4*1024*1024)throw new IllegalArgumentException("normalized_image_too_large");
            String name=UUID.randomUUID()+(alpha?".png":".jpg");Object imageKind=get(c("icd"),"t");
            File dir=(File)call(c("dkd"),"f",ts(Context.class,"icd"),ctx,imageKind);
            File expectedDir=new File(ctx.getFilesDir().getCanonicalFile(),"Images");
            if(!expectedDir.getCanonicalFile().equals(expectedDir)||!dir.getCanonicalFile().equals(expectedDir))throw new IllegalStateException("unexpected_media_directory");
            File dest=new File(dir,name);if(dest.exists())throw new IllegalStateException("image_name_collision");
            // Native final image-save coroutine (same atomic file publication used by the app).
            // fmf.g invokes the app's runBlocking with the native suspend lambda; no synthetic continuation manipulation.
            Object lambda=make("oa1",ts(Context.class,"icd",byte[].class,File.class,String.class,"sx2"),ctx,imageKind,image,dest,name,null);
            Object out=call(c("fmf"),"g",ts("g65"),lambda);
            String ref="Images/"+name;if(!ref.equals(out)||localFile(ctx,ref)==null)throw new IllegalStateException("native_image_save_unverified");
            return ref;
        }finally{b.recycle();}
    }
    private static Object appendNativeImage(Object task,String ref)throws Exception {
        List<?> old=taskImages(task);if(old.size()>=MAX_TASK_IMAGES)throw new IllegalArgumentException("bridge_task_image_limit");
        List<Object> updated=new ArrayList<>(old);String mime=ref.endsWith(".png")?"image/png":"image/jpeg";
        updated.add(make("wu5",ts(int.class,String.class,String.class),58,ref,mime));
        // Clear only the Kotlin copy-default bit for images (32), preserving every other model field.
        return call(c("a1c"),"a",ts("a1c",long.class,String.class,String.class,String.class,List.class,"ng7","ng7",Long.class,Long.class,List.class,"qe9","q3c",List.class,List.class,"rt9",int.class,int.class,int.class,"hpb",boolean.class,String.class,"rhb",int.class),
            task,0L,null,null,null,updated,null,null,null,null,null,null,null,null,null,null,0,0,0,null,false,null,null,268435455&~32);
    }
    private static void saveTask(Context ctx,long profile,Record rec,String ref)throws Exception {
        Object r=repo("ypb");Object db=call(r,"O",ts());
        Object callback=Proxy.newProxyInstance(c("t55").getClassLoader(),new Class<?>[]{c("t55")},(o,m,args)->{
            if("f".equals(m.getName())){
                if(!current(profile)||read(ctx,profile,rec.kind,rec.id).updated!=rec.updated)throw new IllegalStateException("entity_changed_since_confirmation");
                Object old=task(r,profile,rec.id);
                // Match existing bridge restrictions: complex/subtask edits must be separately verified.
                if(!((List<?>)get(old,"p")).isEmpty())throw new IllegalStateException("complex_task_edit_not_supported");
                call(r,"l1",ts("a1c"),appendNativeImage(old,ref));return get(c("bsd"),"a");
            }
            if("toString".equals(m.getName()))return "Personal task image update";
            if("hashCode".equals(m.getName()))return System.identityHashCode(o);
            if("equals".equals(m.getName()))return o==args[0];throw new UnsupportedOperationException();
        });
        call(db,"z",ts("t55"),callback);call(r,"u0",ts(long.class,String.class),rec.id,"Bridge image update");
    }
    private static JSONObject attach(Context ctx,long profile,Record rec,JSONObject p,AttributeCommit attributeCommit)throws Exception {
        if(!p.getString("expected_title").equals(rec.title)||p.getLong("expected_updated_at")!=rec.updated)return error("entity_changed_since_confirmation");
        if(rec.kind.equals("task")){
            Object old=task(repo("ypb"),profile,rec.id);
            if(!((List<?>)get(old,"p")).isEmpty())return error("complex_task_edit_not_supported");
            if(taskImages(old).size()>=MAX_TASK_IMAGES)return error("bridge_task_image_limit");
        }else if(attributeCommit==null)return error("attribute_image_write_not_integrated");
        if(!current(profile))return error("active_profile_changed");
        String newRef=prepareImage(ctx,p.getString("image_base64"));
        // Never delete an imported file if the save might have been committed; let native image management handle orphans.
        if(!current(profile)||read(ctx,profile,rec.kind,rec.id).updated!=rec.updated)return error("entity_changed_since_confirmation");
        if(rec.kind.equals("task")){
            saveTask(ctx,profile,rec,newRef);
            boolean saved=false;for(Object image:taskImages(task(repo("ypb"),profile,rec.id)))if(newRef.equals(reference(image)))saved=true;
            if(!saved)return error("task_image_save_not_verified");
        }else{
            JSONObject result=attributeCommit.save(rec.id,newRef);if(result==null||result.has("error"))return error("attribute_image_save_not_verified");
            if(!newRef.equals(read(ctx,profile,rec.kind,rec.id).icon))return error("attribute_image_save_not_verified");
        }
        return new JSONObject().put("kind",rec.kind).put("id",String.valueOf(rec.id)).put("image_saved",true);
    }
    static JSONObject execute(Context ctx,long profile,String op,JSONObject p,AttributeCommit attributeCommit)throws Exception {
        if(Looper.myLooper()==Looper.getMainLooper())return error("background_worker_required");
        if(!current(profile))return error("active_profile_changed");
        if(!"1.14.6".equals(ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName))return error("unsupported_app_version");
        String kind=p.getString("kind");long id=id(p);Record record=read(ctx,profile,kind,id);
        switch(op){case "images.list":return info(ctx,profile,record);case "images.preview":return preview(ctx,profile,record,p);case "images.attach":return attach(ctx,profile,record,p,attributeCommit);default:return error("unsupported_operation");}
    }
}
