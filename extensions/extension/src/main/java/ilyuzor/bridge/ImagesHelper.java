package ilyuzor.bridge;

import android.content.Context;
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
        if(!kind.equals("task")&&!kind.equals("attribute")&&!kind.equals("item"))throw new IllegalArgumentException("unsupported_kind");
        String sql=kind.equals("task")?"SELECT title,updated_at,NULL AS icon FROM Task WHERE profile_id=? AND id=?":(kind.equals("item")?"SELECT name AS title,updated_at,icon FROM Item WHERE profile_id=? AND id=?":"SELECT name AS title,updated_at,icon FROM Attribute WHERE profile_id=? AND id=?");
        JSONArray rows=NativeUlives.query(ctx,sql,String.valueOf(profile),String.valueOf(id));
        if(rows.length()==0)throw new IllegalArgumentException("not_found");
        if(rows.length()!=1)throw new IllegalStateException("ambiguous_target");
        JSONObject row=rows.getJSONObject(0);
        return new Record(id,row.getLong("updated_at"),row.getString("title"),row.isNull("icon")?null:row.getString("icon"),kind);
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
        return prepareRaster(ctx,raw,false);
    }
    private static String prepareRaster(Context ctx,byte[] raw,boolean highQuality)throws Exception {
        if(raw.length<8 || raw.length>4*1024*1024)throw new IllegalArgumentException("image_payload_too_large");
        boolean png=raw.length>=8&&raw[0]==(byte)0x89&&raw[1]==0x50&&raw[2]==0x4e&&raw[3]==0x47&&raw[4]==0x0d&&raw[5]==0x0a&&raw[6]==0x1a&&raw[7]==0x0a;
        boolean jpeg=raw.length>=3&&raw[0]==(byte)0xff&&raw[1]==(byte)0xd8&&raw[2]==(byte)0xff;
        if(!png&&!jpeg)throw new IllegalArgumentException("png_or_jpeg_required");
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(raw,0,raw.length,opt);validateBounds(opt);
        int sample=1;while(Math.max(opt.outWidth,opt.outHeight)/sample>(highQuality?4096:2048))sample*=2;opt.inSampleSize=sample;opt.inJustDecodeBounds=false;
        Bitmap b=BitmapFactory.decodeByteArray(raw,0,raw.length,opt);if(b==null)throw new IllegalArgumentException("image_decode_failed");b=scaleDown(b,highQuality?4096:1024);
        try {
            // Re-encode to discard EXIF/metadata and to ensure this is real raster data.
            boolean alpha=highQuality?png:b.hasAlpha();byte[] image=encode(b,alpha?Bitmap.CompressFormat.PNG:Bitmap.CompressFormat.JPEG,highQuality?97:90);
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
        }else if(!rec.kind.equals("item")&&attributeCommit==null)return error("attribute_image_write_not_integrated");
        if(!current(profile))return error("active_profile_changed");
        String newRef=prepareImage(ctx,p.getString("image_base64"));
        // Never delete an imported file if the save might have been committed; let native image management handle orphans.
        if(!current(profile)||read(ctx,profile,rec.kind,rec.id).updated!=rec.updated)return error("entity_changed_since_confirmation");
        if(rec.kind.equals("task")){
            saveTask(ctx,profile,rec,newRef);
            boolean saved=false;for(Object image:taskImages(task(repo("ypb"),profile,rec.id)))if(newRef.equals(reference(image)))saved=true;
            if(!saved)return error("task_image_save_not_verified");
        }else if(rec.kind.equals("item")){
            JSONObject internal=new JSONObject(p.toString()).put("internal_expected_icon",rec.icon==null?JSONObject.NULL:rec.icon);
            JSONObject result=ShopModule.commitIcon(ctx,profile,internal,newRef);if(result.has("error"))return result;
        }else{
            JSONObject result=attributeCommit.save(rec.id,newRef);if(result==null||result.has("error"))return error("attribute_image_save_not_verified");
            if(!newRef.equals(read(ctx,profile,rec.kind,rec.id).icon))return error("attribute_image_save_not_verified");
        }
        return new JSONObject().put("kind",rec.kind).put("id",String.valueOf(rec.id)).put("image_saved",true);
    }
    // Selected image fingerprint includes its reference and content, not a publicly exposed path.
    static String fingerprint(Context ctx,String ref)throws Exception {
        if(ref==null)return "none";
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        md.update(ref.getBytes(java.nio.charset.StandardCharsets.UTF_8));md.update((byte)0);
        File f=localFile(ctx,ref);if(f!=null){long total=0;try(java.io.InputStream in=new java.io.FileInputStream(f)){byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1){total+=n;if(total>MAX_SOURCE_FILE)throw new IllegalStateException("source_image_too_large");md.update(b,0,n);}}}
        else if(!plainIcon(ref))throw new IllegalStateException("source_image_unavailable");
        StringBuilder out=new StringBuilder();for(byte b:md.digest())out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return out.toString();
    }
    private static String selectedReference(Context ctx,long profile,Record rec,int index)throws Exception {
        if(rec.kind.equals("task")){
            List<?> refs=taskImages(task(repo("ypb"),profile,rec.id));if(index<0||index>=refs.size())throw new IllegalArgumentException("image_index_not_found");
            String ref=reference(refs.get(index));if(ref==null)throw new IllegalStateException("unknown_image_reference");return ref;
        }
        if(index!=0)throw new IllegalArgumentException("image_index_not_found");return rec.icon;
    }
    private static JSONObject snapshot(Context ctx,long profile,Record rec,JSONObject p)throws Exception {
        int index=p.getInt("index");String ref=selectedReference(ctx,profile,rec,index);String hash=fingerprint(ctx,ref);
        if(!current(profile)||read(ctx,profile,rec.kind,rec.id).updated!=rec.updated)return error("entity_changed_during_read");
        JSONObject result=new JSONObject().put("kind",rec.kind).put("id",String.valueOf(rec.id)).put("profile_id",String.valueOf(profile)).put("title",rec.title).put("updated_at",rec.updated).put("index",index).put("image_sha256",hash);
        if(rec.kind.equals("task")){
            String state=taskState(ctx,profile,rec.id,true);
            if(!current(profile)||read(ctx,profile,rec.kind,rec.id).updated!=rec.updated||
                    !hash.equals(fingerprint(ctx,selectedReference(ctx,profile,rec,index))))return error("entity_changed_during_read");
            result.put("task_state_sha256",stateHash(state));
        }
        return result;
    }
    private static void verifySelected(Context ctx,long profile,Record rec,JSONObject p,int index)throws Exception {
        if(!current(profile))throw new IllegalStateException("active_profile_changed");Record latest=read(ctx,profile,rec.kind,rec.id);
        if(latest.updated!=rec.updated||!latest.title.equals(rec.title)||!p.getString("expected_title").equals(latest.title)||p.getLong("expected_updated_at")!=latest.updated)throw new IllegalStateException("entity_changed_since_confirmation");
        if(!p.getString("expected_image_sha256").equals(fingerprint(ctx,selectedReference(ctx,profile,latest,index))))throw new IllegalStateException("image_changed_since_confirmation");
        if(rec.kind.equals("task")){
            String expected=p.optString("expected_task_state_sha256","");
            if(!expected.matches("[0-9a-f]{64}"))throw new IllegalStateException("task_state_confirmation_required");
            if(!expected.equals(stateHash(taskState(ctx,profile,rec.id,true))))throw new IllegalStateException("task_state_changed_since_confirmation");
        }
    }
    /**
     * Native z9c.l1 is a full editor rather than an image-only setter. The APK contains
     * only its multi-column UPDATE Task for images. Permit complex tasks only inside a
     * native transaction whose before/after state proves all non-image semantics are unchanged.
     * Each row-count is checked because NativeUlives.query has a deliberate 100-row/30KB cap.
     */
    private static String exactRows(Context ctx,String table,String predicate,String order,String[] args,String... ignore)throws Exception {
        JSONArray count=NativeUlives.query(ctx,"SELECT COUNT(*) AS n FROM "+table+" WHERE "+predicate,args);
        if(count.length()!=1)throw new IllegalStateException("task_preservation_state_unavailable");
        long n=count.getJSONObject(0).getLong("n");
        if(n<0||n>100)throw new IllegalStateException("task_preservation_requires_native_editor");
        JSONArray rows=NativeUlives.query(ctx,"SELECT * FROM "+table+" WHERE "+predicate+" ORDER BY "+order,args);
        if(rows.length()!=n)throw new IllegalStateException("task_preservation_state_truncated");
        for(int i=0;i<rows.length();i++)for(String column:ignore)rows.getJSONObject(i).remove(column);
        return rows.toString();
    }
    private static String stateHash(String state)throws Exception {
        byte[] bytes=java.security.MessageDigest.getInstance("SHA-256").digest(state.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return out.toString();
    }
    private static String taskState(Context ctx,long profile,long tid,boolean strict)throws Exception {
        String id=String.valueOf(tid),p=String.valueOf(profile);
        String[] one={id},two={p,id};
        StringBuilder out=new StringBuilder();
        // Only the Task timestamp and images may change.
        // Include image and timestamps in strict CAS snapshots; omit those only in semantic comparison.
        out.append(exactRows(ctx,"Task","profile_id=? AND id=?","id",two,strict?new String[0]:new String[]{"images","updated_at"}));
        out.append(exactRows(ctx,"RecurrenceRuleV2","id IN (SELECT recurrence_rule_v2_id FROM Task WHERE id=?)","id",one));
        out.append(exactRows(ctx,"RecurrenceRule","id IN (SELECT recurrence_rule_id FROM Task WHERE id=?)","id",one));
        out.append(exactRows(ctx,"SubTaskSetting","task_id=?","id",one));
        out.append(exactRows(ctx,"TaskPeriod","task_id=?","id",one));
        out.append(exactRows(ctx,"SubTaskPeriod","task_period_id IN (SELECT id FROM TaskPeriod WHERE task_id=?)","id",one));
        out.append(exactRows(ctx,"TaskCountConfig","task_id=?","id",one));
        out.append(exactRows(ctx,"TaskPeriodCount","period_id IN (SELECT id FROM TaskPeriod WHERE task_id=?)","id",one));
        String rewardPredicate="((source_type='TASK' AND source_id=?) OR (source_type='SUBTASK' AND source_id IN (SELECT id FROM SubTaskSetting WHERE task_id=?)))";
        String[] duplicate={id,id};
        out.append(exactRows(ctx,"RewardSource",rewardPredicate,"id",duplicate));
        out.append(exactRows(ctx,"Reward","reward_source_id IN (SELECT id FROM RewardSource WHERE "+rewardPredicate+")","id",duplicate));
        out.append(exactRows(ctx,"TaskCustomOrder","task_id=?","task_id",one));
        out.append(exactRows(ctx,"TaskGroupCustomOrder","task_id=?","profile_id,group_id,task_id",one));
        out.append(exactRows(ctx,"SmartTaskCustomOrder","task_id=?","profile_id,smart_list_id,task_id",one));
        out.append(exactRows(ctx,"SmartTaskListMembership","task_id=?","profile_id,smart_list_id,task_id",one));
        out.append(exactRows(ctx,"TaskDependency","dependent_task_id=? OR prerequisite_task_id=?","id",duplicate));
        out.append(exactRows(ctx,"FocusTaskTaskLink","task_id=?","task_id",one));
        out.append(exactRows(ctx,"TimeRecord","task_id=?","id",one));
        if(!current(profile))throw new IllegalStateException("active_profile_changed");
        return out.toString();
    }
    private static void verifyNativeTaskCopy(Object old,Object updated,int index,String ref)throws Exception {
        // a1c copy-default mask: all 28 primary constructor fields preserved except f (images).
        for(char field='a';field<='z';field++)if(field!='f'&&!Objects.equals(get(old,String.valueOf(field)),get(updated,String.valueOf(field))))
            throw new IllegalStateException("native_task_copy_changed_unrelated_field");
        for(String field:new String[]{"A","B"})if(!Objects.equals(get(old,field),get(updated,field)))
            throw new IllegalStateException("native_task_copy_changed_unrelated_field");
        List<?> was=taskImages(old),now=taskImages(updated);
        if(was.size()!=now.size())throw new IllegalStateException("task_image_count_changed");
        for(int i=0;i<was.size();i++)if(i==index?!ref.equals(reference(now.get(i))):!Objects.equals(was.get(i),now.get(i)))
            throw new IllegalStateException("task_image_copy_not_verified");
    }
    private static void verifyTaskImages(List<?> before,List<?> actual,int index,String ref)throws Exception {
        if(before.size()!=actual.size())throw new IllegalStateException("task_image_count_changed");
        for(int i=0;i<before.size();i++){
            if(i==index){if(!ref.equals(reference(actual.get(i))))throw new IllegalStateException("task_image_replacement_not_verified");}
            else if(!Objects.equals(before.get(i),actual.get(i)))throw new IllegalStateException("unrelated_task_image_changed");
        }
    }
    private static Object replacedTaskImage(Object task,int index,String ref)throws Exception {
        List<?> old=taskImages(task);if(index<0||index>=old.size())throw new IllegalArgumentException("image_index_not_found");
        List<Object> updated=new ArrayList<>(old);String mime=ref.endsWith(".png")?"image/png":"image/jpeg";
        updated.set(index,make("wu5",ts(int.class,String.class,String.class),58,ref,mime));
        return call(c("a1c"),"a",ts("a1c",long.class,String.class,String.class,String.class,List.class,"ng7","ng7",Long.class,Long.class,List.class,"qe9","q3c",List.class,List.class,"rt9",int.class,int.class,int.class,"hpb",boolean.class,String.class,"rhb",int.class),
            task,0L,null,null,null,updated,null,null,null,null,null,null,null,null,null,null,0,0,0,null,false,null,null,268435455&~32);
    }
    // Only called in the existing transaction after strict state + selected file CAS.
    // Use the app's list serializer, timestamp codec and transactional Task invalidation.
    // The general task editor also rewrites unrelated columns and reconciles periods.
    private static void writeTaskImages(Object db,long profile,Record rec,List<?> images)throws Exception {
        Object queries=get(get(db,"q"),"P");
        Object driver=get(queries,"q");
        if(!c("hqc").isInstance(queries)||!c("s4b").isInstance(driver))
            throw new IllegalStateException("task_image_driver_unavailable");
        Object codec=call(get(c("wu5"),"Companion"),"serializer",ts());
        Object listCodec=make("j71",ts("tq6",int.class),codec,0);
        String json=(String)call(get(c("yo6"),"a"),"c",ts("tq6",Object.class),listCodec,images);
        long now=n(call(c("t1g"),"c",ts("ng7"),call(c("t1g"),"n",ts())));
        Class<?> fn=c("t55");
        Object binder=Proxy.newProxyInstance(fn.getClassLoader(),new Class<?>[]{fn},(self,m,args)->{
            if("f".equals(m.getName())){
                Object stmt=args[0];
                call(stmt,"b",ts(int.class,String.class),0,json);
                long[] values={now,profile,rec.id,rec.updated};
                for(int i=0;i<values.length;i++)call(stmt,"d",ts(int.class,Long.class),i+1,values[i]);
                return get(c("bsd"),"a");
            }
            if("toString".equals(m.getName()))return "Task image binder";
            if("hashCode".equals(m.getName()))return System.identityHashCode(self);
            if("equals".equals(m.getName()))return self==args[0];
            throw new UnsupportedOperationException();
        });
        // Null statement ID prevents collisions with generated cached statements.
        String sql="UPDATE Task SET images=?, updated_at=? WHERE profile_id=? AND id=? AND updated_at=?";
        Object result=call(driver,"T",ts(Integer.class,String.class,int.class,fn),null,sql,5,binder);
        if(n(call(result,"getValue",ts()))!=1L)throw new IllegalStateException("task_image_update_conflict");
        call(queries,"d0",ts(int.class,fn),369140680,make("fmc",ts(int.class),9));
    }
    /** Validate the confirmed target before any private media download or native file write. */
    static JSONObject preflightBlob(Context ctx,long profile,JSONObject p)throws Exception {
        if(Looper.myLooper()==Looper.getMainLooper()||!current(profile))return error("background_profile_required");
        if(!Boolean.TRUE.equals(p.opt("confirmed")))return error("explicit_confirmation_required");
        if(!"1.14.6".equals(ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName))return error("unsupported_app_version");
        String kind=p.getString("kind");if(!kind.equals("task")&&!kind.equals("item"))return error("hq_kind_not_supported_yet");
        Record rec=read(ctx,profile,kind,id(p));int index=p.getInt("index");verifySelected(ctx,profile,rec,p,index);
        return new JSONObject().put("ready",true);
    }
    /** One explicit HQ task image replacement or item icon update; caller supplies bytes fetched only from paired private origin. */
    static JSONObject replaceBlob(Context ctx,long profile,JSONObject p,byte[] bytes)throws Exception {
        if(Looper.myLooper()==Looper.getMainLooper()||!current(profile))return error("background_profile_required");
        if(!Boolean.TRUE.equals(p.opt("confirmed")))return error("explicit_confirmation_required");
        if(!"1.14.6".equals(ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName))return error("unsupported_app_version");
        String kind=p.getString("kind");if(!kind.equals("task")&&!kind.equals("item"))return error("hq_kind_not_supported_yet");
        Record rec=read(ctx,profile,kind,id(p));int index=p.getInt("index");verifySelected(ctx,profile,rec,p,index);
        final String expectedState=kind.equals("task")?taskState(ctx,profile,rec.id,true):null;
        String oldRef=selectedReference(ctx,profile,rec,index);String ref=prepareRaster(ctx,bytes,true);
        // Native publication comes first; old image is never deleted. If a race occurs the new file is an orphan for native cleanup.
        verifySelected(ctx,profile,rec,p,index);
        if(kind.equals("item")){
            JSONObject meta=new JSONObject(p.toString()).put("internal_expected_icon",oldRef==null?JSONObject.NULL:oldRef);
            return ShopModule.commitIcon(ctx,profile,meta,ref);
        }
        Object r=repo("ypb"),db=call(r,"O",ts());
        final String[] committedState=new String[1];
        final List<Object> priorImages=new ArrayList<>();
        Object callback=Proxy.newProxyInstance(c("t55").getClassLoader(),new Class<?>[]{c("t55")},(o,m,args)->{
            if("f".equals(m.getName())){
                verifySelected(ctx,profile,rec,p,index);
                if(!expectedState.equals(taskState(ctx,profile,rec.id,true)))throw new IllegalStateException("task_state_changed_since_confirmation");
                Object old=task(r,profile,rec.id);
                priorImages.addAll(taskImages(old));
                String semantic=taskState(ctx,profile,rec.id,false);
                Object updated=replacedTaskImage(old,index,ref);
                verifyNativeTaskCopy(old,updated,index,ref);
                writeTaskImages(db,profile,rec,taskImages(updated));
                // Any mismatch throws inside the native transaction, causing rollback.
                if(!semantic.equals(taskState(ctx,profile,rec.id,false)))throw new IllegalStateException("task_image_edit_would_change_task_state");
                verifyTaskImages(priorImages,taskImages(task(r,profile,rec.id)),index,ref);
                committedState[0]=taskState(ctx,profile,rec.id,true);
                return get(c("bsd"),"a");
            }
            if("toString".equals(m.getName()))return "Personal task image replacement";if("hashCode".equals(m.getName()))return System.identityHashCode(o);if("equals".equals(m.getName()))return o==args[0];throw new UnsupportedOperationException();});
        call(db,"z",ts("t55"),callback);
        if(committedState[0]==null||!committedState[0].equals(taskState(ctx,profile,rec.id,true)))return error("task_image_save_not_verified");
        verifyTaskImages(priorImages,taskImages(task(r,profile,rec.id)),index,ref);
        call(r,"u0",ts(long.class,String.class),rec.id,"Bridge image replacement");
        if(!committedState[0].equals(taskState(ctx,profile,rec.id,true)))return error("task_image_post_edit_state_changed");
        return new JSONObject().put("kind",kind).put("id",String.valueOf(rec.id)).put("index",index).put("image_saved",true);
    }
    static JSONObject execute(Context ctx,long profile,String op,JSONObject p,AttributeCommit attributeCommit)throws Exception {
        if(Looper.myLooper()==Looper.getMainLooper())return error("background_worker_required");
        if(!current(profile))return error("active_profile_changed");
        if(!"1.14.6".equals(ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName))return error("unsupported_app_version");
        String kind=p.getString("kind");long id=id(p);Record record=read(ctx,profile,kind,id);
        switch(op){case "images.snapshot":return snapshot(ctx,profile,record,p);case "images.list":return info(ctx,profile,record);case "images.preview":return preview(ctx,profile,record,p);case "images.attach":return attach(ctx,profile,record,p,attributeCommit);default:return error("unsupported_operation");}
    }
}
