package ilyuzor.bridge;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import org.json.JSONObject;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Version-pinned native UI backup actions; never reads any credential or archive. */
public final class NativeBackup {
    private static WeakReference<Object> controller = new WeakReference<>(null);
    private static final Object LOCK = new Object();
    private static Pending last;
    private static final long MAX_PENDING_MS = 30 * 60 * 1000L;
    private NativeBackup() {}

    private static final class Pending {
        final WeakReference<Object> session;
        final String operation, expectedMessage, requestId;
        final long startedElapsed = SystemClock.elapsedRealtime();
        final long startedAt = System.currentTimeMillis();
        long completedAt = 0;
        String state = "started";
        Pending(Object session, String operation, String message, String requestId) {
            this.session = new WeakReference<>(session);
            this.operation = operation;
            this.expectedMessage = message;
            this.requestId = requestId;
        }
    }

    /** Hook only the native backup screen controller; never retain an Activity. */
    public static void capture(Object value) {
        try {
            if (value != null && value.getClass().getName().equals("h12")) {
                synchronized (LOCK) { controller = new WeakReference<>(value); }
            }
        } catch (Throwable ignored) { /* cannot interfere with native UI */ }
    }

    /** Native feedback hook. Only the exact successful callback can verify a backup. */
    public static void feedback(Object session, Object event) {
        try {
            synchronized (LOCK) {
                Pending p = last;
                if (p == null || !p.state.equals("started") || p.session.get() != session || event == null) return;
                // Ignore unrelated feedback when this native exclusive action is not busy.
                if (!flag(current(session), "g")) return;
                String type = event.getClass().getName();
                if (type.equals("sz1")) {
                    p.state = "native_warning_unverified";
                    p.completedAt = System.currentTimeMillis();
                } else if (type.equals("rz1") && p.expectedMessage.equals(field(event, "a"))) {
                    p.state = "verified";
                    p.completedAt = System.currentTimeMillis();
                }
            }
        } catch (Throwable ignored) { /* do not log native objects or exception details */ }
    }

    private static Object field(Object owner, String name) throws Exception {
        Field f = owner.getClass().getField(name);
        f.setAccessible(true);
        return f.get(owner);
    }
    private static Object staticField(String type, String name) throws Exception {
        Field f = Class.forName(type).getField(name);
        f.setAccessible(true);
        return f.get(null);
    }
    private static Object call(Object owner, String name) throws Exception {
        Method method = owner.getClass().getMethod(name);
        method.setAccessible(true);
        return method.invoke(owner);
    }
    private static Object current(Object session) throws Exception {
        Object value = call(field(session, "i"), "getValue");
        if (value == null || !value.getClass().getName().equals("vz1")) throw new IllegalStateException();
        return value;
    }
    private static boolean flag(Object obj, String name) throws Exception {
        return Boolean.TRUE.equals(field(obj, name));
    }

    private static JSONObject state(String value) throws Exception {
        return new JSONObject().put("state", value).put("backup_verified", value.equals("verified"));
    }
    private static JSONObject result(Pending p) throws Exception {
        if (p == null) return state("no_request_in_this_process");
        if (p.state.equals("started") && SystemClock.elapsedRealtime()-p.startedElapsed > MAX_PENDING_MS) {
            p.state = "timeout_unverified";
            p.completedAt = System.currentTimeMillis();
        }
        JSONObject o = state(p.state).put("operation",p.operation).put("started_at_ms",p.startedAt);
        if (p.completedAt != 0) o.put("completed_at_ms", p.completedAt);
        if (p.requestId != null) o.put("request_id",p.requestId);
        return o;
    }
    private static JSONObject readiness() throws Exception {
        Object ctrl;
        synchronized (LOCK) { ctrl = controller.get(); }
        if (ctrl == null) return state("open_backup_settings");
        Object session = field(ctrl,"t");
        Object nativeState = current(session);
        if (field(nativeState,"a") != staticField("oz1","u")) return state("google_drive_not_connected");
        if (flag(nativeState,"g") || flag(nativeState,"h")) return state("native_busy");
        if (!flag(nativeState,"f")) return state("retention_not_loaded");
        Object syncUi = call(field(staticField("ri0","f"),"q"),"getValue");
        if (flag(syncUi,"b") || flag(syncUi,"d")) return state("sync_busy_or_conflict");
        return state("ready").put("current_data_retention", field(nativeState,"e"));
    }

    private static JSONObject start(String op, JSONObject payload, String requestId) throws Exception {
        final boolean media = op.equals("backup.media_start");
        if (!payload.optBoolean("confirm_full_backup", false) ||
                !(media ? payload.optBoolean("confirm_replace_media", false) : payload.optBoolean("confirm_native_retention",false))) {
            return state("confirmation_required");
        }
        synchronized (LOCK) {
            if (last != null && requestId != null && requestId.equals(last.requestId)) return result(last);
            if (last != null && (last.state.equals("started") || last.state.equals("timeout_unverified") || last.state.equals("dispatch_uncertain"))) return result(last);
        }
        JSONObject ready = readiness();
        if (!ready.optString("state").equals("ready")) return ready;
        Object ctrl;
        synchronized (LOCK) { ctrl = controller.get(); }
        if (ctrl == null) return state("open_backup_settings");
        Object session = field(ctrl,"t");
        String expected = (String)Class.forName("cxf").getMethod("j",String.class,String.class,Object[].class)
            .invoke(null, media ? "local_backup_done_title" : "google_drive_backup_done",
                media ? "Done" : "Google Drive backup completed", new Object[0]);
        if (expected == null || expected.isEmpty()) return state("native_feedback_unavailable");
        Pending p = new Pending(session,op,expected,requestId);
        synchronized (LOCK) { last = p; }
        try {
            call(ctrl, media ? "g" : "n");
            synchronized (LOCK) {
                if (p.state.equals("started") && !flag(current(session),"g")) {
                    p.state = "native_not_started_or_unverified";
                    p.completedAt = System.currentTimeMillis();
                }
                return result(p);
            }
        } catch (Throwable ignored) {
            synchronized (LOCK) {
                if (p.state.equals("started")) {
                    p.state = "dispatch_uncertain";
                    p.completedAt = System.currentTimeMillis();
                }
                return result(p);
            }
        }
    }

    public static JSONObject execute(Context ctx,long profile,String op,JSONObject payload,String requestId) throws Exception {
        try {
            if (!"io.ulives.plana".equals(ctx.getPackageName())
                || !"1.14.6".equals(ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName)) {
                return state("unsupported_app_version");
            }
            if (payload == null) payload = new JSONObject();
            final JSONObject args = payload;
            if (op.equals("backup.status")) {
                synchronized (LOCK) { return result(last); }
            }
            if (!op.equals("backup.ready") && !op.equals("backup.start") && !op.equals("backup.media_start")) {
                return state("unsupported_backup_action");
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                return op.equals("backup.ready") ? readiness() : start(op,args,requestId);
            }
            FutureTask<JSONObject> task = new FutureTask<>(() ->
                op.equals("backup.ready") ? readiness() : start(op,args,requestId));
            if (!new Handler(Looper.getMainLooper()).post(task)) return state("native_main_thread_unavailable");
            try { return task.get(5,TimeUnit.SECONDS); }
            catch (Exception ignored) {
                task.cancel(false);
                return state("dispatch_uncertain_check_status");
            }
        } catch (Throwable ignored) {
            return state("native_backup_unavailable");
        }
    }
}
