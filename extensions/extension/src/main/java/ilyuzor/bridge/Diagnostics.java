package ilyuzor.bridge;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

/** Temporary, owner-requested diagnostics. Never records arguments, messages, credentials, or personal content. */
final class Diagnostics {
    private static final long WINDOW=7L*24*60*60*1000, RELATED=30_000L;
    private static final int CAP=40;
    private static volatile Context context;
    private static volatile String recentOp="",recentId="";
    private static volatile long recentAt=0;
    private static boolean installed;
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("ilyuzor_ulives_diagnostics_v1",Context.MODE_PRIVATE);}
    static synchronized void init(Context c){
        if(installed)return;
        context=c.getApplicationContext();
        SharedPreferences p=prefs(context);
        if(!p.contains("until"))p.edit().putLong("until",System.currentTimeMillis()+WINDOW).commit();
        if(!enabled()){p.edit().remove("events").apply();return;}
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        if(previous==null)return;
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try{
                if(enabled()&&System.currentTimeMillis()-recentAt<=RELATED)
                    record(recentOp,recentId,"process_crash_near_command",error,null);
            }catch(Throwable ignored){}
            finally{previous.uncaughtException(thread,error);}
        });
        installed=true;
    }
    private static boolean enabled(){
        Context c=context;
        return c!=null&&System.currentTimeMillis()<prefs(c).getLong("until",0);
    }
    static void started(String op,String requestId){
        if(!enabled()||"diagnostics.list".equals(op))return;
        recentOp=op;recentId=requestId;recentAt=System.currentTimeMillis();
        record(op,requestId,"started",null,null);
    }
    static void finished(String op,String requestId,boolean success,Throwable error,String code){
        if(!enabled()||"diagnostics.list".equals(op))return;
        recentOp=op;recentId=requestId;recentAt=System.currentTimeMillis();
        record(op,requestId,success?"succeeded":"failed",error,code);
    }
    static void skipped(String op,String requestId,String code){
        if(!enabled()||"diagnostics.list".equals(op))return;
        record(op,requestId,"skipped",null,code);
    }
    private static JSONArray recentProcessExits(Context c,long since){
        JSONArray output=new JSONArray();
        try{
            android.app.ActivityManager am=c.getSystemService(android.app.ActivityManager.class);
            if(am==null)return output;
            java.util.List<android.app.ApplicationExitInfo> exits=am.getHistoricalProcessExitReasons(c.getPackageName(),0,8);
            for(android.app.ApplicationExitInfo exit:exits){
                if(output.length()>=5)break;
                if(exit.getTimestamp()<since)continue;
                JSONObject record=new JSONObject().put("time",exit.getTimestamp()).put("reason",exit.getReason())
                    .put("status",exit.getStatus()).put("importance",exit.getImportance());
                if(exit.getReason()==android.app.ApplicationExitInfo.REASON_CRASH_NATIVE){
                    try(java.io.InputStream trace=exit.getTraceInputStream()){
                        if(trace!=null)record.put("native_trace",NativeCrashTrace.summarize(trace));
                    }catch(Throwable ignored){}
                }
                output.put(record);
            }
        }catch(Throwable ignored){}
        return output;
    }
    private static synchronized void record(String op,String id,String status,Throwable failure,String code){
        if(!enabled()||!op.matches("[a-z_]+\\.[a-z_]+")||!id.matches("[a-f0-9-]{36}"))return;
        try{
            SharedPreferences p=prefs(context);
            JSONArray old=new JSONArray(p.getString("events","[]")), next=new JSONArray();
            for(int i=Math.max(0,old.length()-(CAP-1));i<old.length();i++)next.put(old.getJSONObject(i));
            JSONObject event=new JSONObject().put("time",System.currentTimeMillis()).put("operation",op).put("request_id",id).put("state",status);
            if(code!=null&&code.matches("[a-z_]{1,80}"))event.put("error_code",code);
            if(failure!=null){
                Throwable cause=failure;
                for(int n=0;n<3&&cause.getCause()!=null&&cause.getCause()!=cause;n++)cause=cause.getCause();
                JSONArray frames=new JSONArray();
                for(StackTraceElement frame:cause.getStackTrace()){
                    if(frames.length()>=6)break;
                    frames.put(frame.getClassName()+"."+frame.getMethodName()+":"+frame.getLineNumber());
                }
                event.put("exception",cause.getClass().getName()).put("frames",frames);
            }
            next.put(event);
            p.edit().putString("events",next.toString()).commit();
        }catch(Throwable ignored){}
    }
    static synchronized JSONObject read(Context c)throws Exception {
        SharedPreferences p=prefs(c);long until=p.getLong("until",0);
        if(System.currentTimeMillis()>=until){p.edit().remove("events").apply();return new JSONObject().put("enabled",false).put("events",new JSONArray());}
        return new JSONObject().put("enabled",true).put("expires_at",until).put("events",new JSONArray(p.getString("events","[]"))).put("system_exit_history",recentProcessExits(c,System.currentTimeMillis()-WINDOW));
    }
}
