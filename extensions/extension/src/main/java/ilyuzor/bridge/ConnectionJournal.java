package ilyuzor.bridge;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Opt-in connection telemetry only. No account IDs, profile IDs, command IDs,
 * command contents, URL, credentials, exception text, stack traces or response bodies.
 */
public final class ConnectionJournal {
    private static final String STORE = "ilyuzor_ulives_connection_journal_v1";
    private static final int CAP = 96, SAMPLE_CAP = 64, TRANSITION_CAP = 32;
    private static final long TTL = 72L * 60L * 60L * 1000L;
    private static final long MAX_DURATION = 24L * 60L * 60L * 1000L;
    private static Context context;
    private static boolean enabled;
    private static String link = "unknown", readiness = "unknown", activity = "unknown";
    private static long attemptStart = -1;
    private ConnectionJournal() {}

    // Called only by the optional diagnostics patch before the bridge onResume hook.
    public static synchronized void enable(Activity a) {
        try {
            if (a == null || !a.getPackageName().equals("io.ulives.plana")) return;
            context = a.getApplicationContext();
            if (!enabled) {
                enabled = true;
                try{Diagnostics.init(context);}catch(Throwable ignored){}
                persist(null, null, null, -1, -1);
            }
        } catch (Throwable ignored) {}
    }
    public static synchronized boolean isEnabled() { return enabled; }

    private static SharedPreferences prefs() {
        return context.getSharedPreferences(STORE, Context.MODE_PRIVATE);
    }
    private static long duration(long value) {
        return value >= 0 && value <= MAX_DURATION ? value : -1;
    }

    /** Only finite event names accepted; cannot persist external text. */
    private static boolean eventAllowed(String value) {
        if(value == null) return false;
        switch(value) {
            case "foreground": case "inactive": case "paired": case "pairing_failed":
            case "manual_disconnect": case "attempt": case "connected": case "reconnected":
            case "link_lost": case "poll_ok": case "poll_failed": case "profile_changed":
            case "native_not_ready": case "native_ready": case "command_received":
            case "command_completed": case "result_delivered": case "result_uncertain": return true;
            default: return false;
        }
    }

    private static boolean codeAllowed(String code) {
        if (code == null) return false;
        switch(code) {
            case "timeout": case "dns": case "tls": case "offline_or_io":
            case "http_auth": case "http_rate_limit": case "http_server":
            case "http_other": case "invalid_response": case "response_too_large":
            case "profile_changed": case "native_not_ready": case "bridge_unavailable":
            case "native_failed": case "duplicate_or_uncertain": case "manual_disconnect": return true;
            default:return false;
        }
    }

    private static boolean sample(String value){
        return "attempt".equals(value)||"poll_ok".equals(value)||"poll_failed".equals(value);
    }
    private static synchronized void persist(String event,String code,String stage,long elapsed,long queueWait) {
        if (!enabled || context == null) return;
        try {
            SharedPreferences p=prefs();
            long now=System.currentTimeMillis();
            JSONArray old;
            try { old=new JSONArray(p.getString("events","[]")); }
            catch(Exception ignored) { old=new JSONArray(); }
            java.util.ArrayList<JSONObject> samples=new java.util.ArrayList<>(), transitions=new java.util.ArrayList<>();
            for(int i=Math.max(0,old.length()-CAP);i<old.length();i++){
                JSONObject o=old.optJSONObject(i);
                if(o == null) continue;
                long timestamp=o.optLong("time",-1);
                // Reject unknown future timestamps (clock rollback, corrupt storage), and expire old.
                String kind=o.optString("event","");
                if(timestamp < now-TTL || timestamp > now || !eventAllowed(kind))continue;
                JSONObject clean=new JSONObject().put("time",timestamp).put("event",kind);
                String oldCode=o.optString("code",""); if(codeAllowed(oldCode))clean.put("code",oldCode);
                String oldStage=o.optString("stage","");
                if("poll".equals(oldStage)||"result".equals(oldStage))clean.put("stage",oldStage);
                long ms=duration(o.optLong("duration_ms",-1)); if(ms>=0)clean.put("duration_ms",ms);
                long wait=duration(o.optLong("server_queue_wait_ms",-1));
                if(wait>=0)clean.put("server_queue_wait_ms",wait);
                (sample(kind)?samples:transitions).add(clean);
            }
            if(eventAllowed(event)){
                JSONObject entry=new JSONObject().put("time",now).put("event",event);
                if(codeAllowed(code)) entry.put("code",code);
                if("poll".equals(stage)||"result".equals(stage))entry.put("stage",stage);
                long ms=duration(elapsed);if(ms>=0)entry.put("duration_ms",ms);
                long wait=duration(queueWait);if(wait>=0)entry.put("server_queue_wait_ms",wait);
                (sample(event)?samples:transitions).add(entry);
            }
            // Preserve useful transitions longer than routine healthy poll traffic.
            java.util.ArrayList<JSONObject> kept=new java.util.ArrayList<>();
            kept.addAll(samples.subList(Math.max(0,samples.size()-SAMPLE_CAP),samples.size()));
            kept.addAll(transitions.subList(Math.max(0,transitions.size()-TRANSITION_CAP),transitions.size()));
            java.util.Collections.sort(kept,(a,b)->Long.compare(a.optLong("time",0),b.optLong("time",0)));
            JSONArray events=new JSONArray();for(JSONObject item:kept)events.put(item);
            SharedPreferences.Editor edit=p.edit().putString("events",events.toString());
            // Ring only; no unbounded aggregate or old timestamps outside the expiry window.
            edit.apply();
        } catch(Throwable ignored){}
    }

    public static synchronized void activity(boolean foreground) {
        if(!enabled)return;
        String next=foreground?"foreground":"inactive";
        if(!next.equals(activity)) {activity=next;persist(next,null,null,-1,-1);}
        // Being backgrounded is intentionally NOT classified as a crash or link failure.
    }
    public static synchronized void pairing(boolean success) {
        if(!enabled)return;
        if(success){link="unknown";readiness="unknown";persist("paired",null,null,-1,-1);}
        else persist("pairing_failed","bridge_unavailable",null,-1,-1);
    }
    public static synchronized void disconnected() {
        if(!enabled)return;
        link="manual_disconnect";readiness="unknown";attemptStart=-1;
        persist("manual_disconnect","manual_disconnect",null,-1,-1);
    }
    public static synchronized void readiness(boolean profileMatches, boolean nativeReady) {
        if(!enabled)return;
        String next=!profileMatches?"profile_changed":(!nativeReady?"native_not_ready":"native_ready");
        if(!next.equals(readiness)){
            readiness=next;persist(next,"native_ready".equals(next)?null:next,null,-1,-1);
        }
    }
    public static synchronized void attempt() {
        if(!enabled)return;
        attemptStart=SystemClock.elapsedRealtime();
        persist("attempt",null,"poll",-1,-1);
    }
    public static synchronized void pollSuccess() {
        if(!enabled)return;
        long ms=attemptStart<0?-1:SystemClock.elapsedRealtime()-attemptStart;attemptStart=-1;
        if("lost".equals(link))persist("reconnected",null,"poll",ms,-1);
        else if(!"connected".equals(link))persist("connected",null,"poll",ms,-1);
        link="connected";
        persist("poll_ok",null,"poll",ms,-1);
    }
    public static synchronized void pollFailure(Throwable error) {
        if(!enabled)return;
        long ms=attemptStart<0?-1:SystemClock.elapsedRealtime()-attemptStart;attemptStart=-1;
        String code=errorCode(error);
        if("connected".equals(link))persist("link_lost",code,"poll",ms,-1);
        link="lost";
        persist("poll_failed",code,"poll",ms,-1);
    }
    /** The optional server-provided value is computed on the server clock. Unknown stays absent. */
    public static synchronized void commandReceived(long serverQueueWait) {
        if(!enabled)return;
        persist("command_received",null,null,-1,serverQueueWait);
    }
    public static synchronized void commandCompleted(long elapsed,boolean success) {
        if(!enabled)return;
        persist("command_completed",success?null:"native_failed",null,elapsed,-1);
    }
    public static synchronized void resultDelivery(boolean success,long elapsed,Throwable error) {
        if(!enabled)return;
        if(!success && "connected".equals(link)){link="lost";persist("link_lost",errorCode(error),"result",elapsed,-1);}
        persist(success?"result_delivered":"result_uncertain",success?null:errorCode(error),"result",elapsed,-1);
    }
    public static synchronized JSONObject read(Context c)throws Exception {
        if(!enabled || context==null)return new JSONObject().put("enabled",false).put("error","diagnostics_module_not_installed");
        persist(null,null,null,-1,-1);
        return new JSONObject().put("enabled",true).put("retention_hours",72).put("max_events",CAP)
            .put("link",link).put("readiness",readiness).put("activity",activity)
            .put("scope","foreground_connection_only")
            .put("events",new JSONArray(prefs().getString("events","[]")));
    }

    /** Exception type plus explicit HTTP classification only; never exception messages. */
    private static String errorCode(Throwable e) {
        for(int i=0;e!=null && i<4;i++,e=e.getCause()){
            if(e instanceof NetworkFault)return ((NetworkFault)e).code;
            if(e instanceof java.net.SocketTimeoutException)return "timeout";
            if(e instanceof java.net.UnknownHostException)return "dns";
            if(e instanceof javax.net.ssl.SSLException)return "tls";
            if(e instanceof org.json.JSONException)return "invalid_response";
            if(e instanceof java.io.IOException)return "offline_or_io";
        }
        return "bridge_unavailable";
    }
    public static final class NetworkFault extends java.io.IOException {
        private final String code;
        private NetworkFault(String code){super(code);this.code=code;}
        public static NetworkFault http(int status){
            return new NetworkFault(status==401||status==403?"http_auth":status==429?"http_rate_limit":status>=500&&status<=599?"http_server":"http_other");
        }
        public static NetworkFault oversize(){return new NetworkFault("response_too_large");}
    }
}
