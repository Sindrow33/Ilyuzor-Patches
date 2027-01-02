package ilyuzor.bridge;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;

/** Native focus FGS only: never starts a service, schedules an alarm or accesses the bridge. */
public final class FocusProgress {
    private static final String SERVICE="io.ulives.plana.focus.FocusForegroundService";
    private static final String CHANNEL="ulives_focus_ongoing";
    private static final int ID=31001;
    private static Active active;
    private FocusProgress() {}

    // On native service destruction or replacement after successful promotion.
    public static void cancel(Service service) {
        try {
            if (Looper.myLooper()!=Looper.getMainLooper()) return;
            if (active!=null && active.service==service) {
                Active old=active; active=null; old.close();
            }
        } catch(Throwable ignored) {}
    }
    // Called after the two original startForeground invocations. Original FGS remains authoritative.
    public static void started(Service service, Notification original) {
        try {
            if (Looper.myLooper()!=Looper.getMainLooper() || service==null ||
                    !SERVICE.equals(service.getClass().getName()) || original==null ||
                    !CHANNEL.equals(original.getChannelId()) ||
                    (original.flags&Notification.FLAG_ONGOING_EVENT)==0) return;
            cancel(service);
            Object session=service.getClass().getField("w").get(service);
            if (session==null || !"kt4".equals(session.getClass().getName())) return;
            Class<?> type=session.getClass();
            if (type.getField("h").getBoolean(session)) return; // pause: native text remains static
            Object mode=type.getField("b").get(session);
            if (!(mode instanceof Enum)) return;
            String name=((Enum<?>)mode).name();
            if (!"POMODORO".equals(name) && !"COUNTDOWN".equals(name)) return;
            long target=type.getField("g").getLong(session);
            long base=type.getField("f").getLong(session);
            long elapsedRef=type.getField("e").getLong(session);
            if(target<=0 || target>Integer.MAX_VALUE || base<0 || base>=target ||
                    elapsedRef<0 || elapsedRef>SystemClock.elapsedRealtime()) return;
            // Do not override user's explicit Simple/disabled progress preferences.
            Class<?> settings=Class.forName("pk0");
            Object style=settings.getField("b").get(null);
            if (style!=null && (!(style instanceof Enum) ||
                    !"PROGRESS".equals(((Enum<?>)style).name()))) return;
            if (!type.getField("j").getBoolean(session)) return;
            Active next=new Active(service, session, original, target, base, elapsedRef);
            if (active!=null) active.close();
            active=next;
            next.open();
        } catch(Throwable ignored) { cancel(service); }
    }

    // Bounded monotonic seconds, with sub-second remainder retained in elapsedRef by native service.
    static long progress(long target,long base,long ref,long now) {
        if(target<=0 || base<0 || base>target || ref<0 || now<ref) return -1L;
        long diff=(now-ref)/1000L;
        return diff>=target-base ? target : base+diff;
    }
    private static final class Active extends BroadcastReceiver implements Runnable {
        final Service service;
        final Object session;
        final Notification original;
        final long target, base, ref;
        final Handler handler=new Handler(Looper.getMainLooper());
        final NotificationManager manager;
        final PowerManager power;
        boolean registered;
        int previous=-1;
        Active(Service service,Object session,Notification original,long target,long base,long ref) {
            this.service=service; this.session=session; this.original=original.clone();
            this.target=target;this.base=base;this.ref=ref;
            manager=service.getSystemService(NotificationManager.class);
            power=service.getSystemService(PowerManager.class);
        }
        void open() {
            if(manager==null || power==null){ cancel(service);return;}
            IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            if(Build.VERSION.SDK_INT>=33) service.registerReceiver(this,filter,Context.RECEIVER_NOT_EXPORTED);
            else service.registerReceiver(this,filter);
            registered=true;
            // Do not interfere with native foreground promotion and native completion alarms.
            if(power.isInteractive()) handler.postDelayed(this,250L);
        }
        void close() {
            handler.removeCallbacks(this);
            if(registered) {
                registered=false;
                try { service.unregisterReceiver(this); } catch(RuntimeException ignored) {}
            }
        }
        @Override public void onReceive(Context c,Intent intent) {
            if(active!=this || intent==null)return;
            handler.removeCallbacks(this);
            if(Intent.ACTION_SCREEN_ON.equals(intent.getAction())) handler.post(this);
        }
        @Override public void run() {
            try {
                if(active!=this)return;
                if(service.getClass().getField("w").get(service)!=session ||
                        !manager.areNotificationsEnabled()) {cancel(service);return;}
                if(!power.isInteractive()) return;
                // Do not resurrect a notification removed by native STOP or the system.
                boolean present=false;
                for(StatusBarNotification n:manager.getActiveNotifications()){
                    if(n.getId()==ID && n.getTag()==null &&
                            CHANNEL.equals(n.getNotification().getChannelId()) &&
                            (n.getNotification().flags&Notification.FLAG_FOREGROUND_SERVICE)!=0) {
                        present=true;break;
                    }
                }
                if(!present){cancel(service);return;}
                long now=SystemClock.elapsedRealtime();
                long value=progress(target,base,ref,now);
                if(value<0){cancel(service);return;}
                if(value!=previous) {
                    Notification.Builder builder=Notification.Builder.recoverBuilder(service, original.clone());
                    // Base notification is cloned so native title, action, style, channel,
                    // lockscreen visibility, ongoing state and PendingIntent are retained.
                    if(Build.VERSION.SDK_INT>=36) {
                        // Public SDK method, reflected so the extension remains buildable on SDK35.
                        Object style=Notification.Builder.class.getMethod("getStyle").invoke(builder);
                        if(style==null || !style.getClass().getName().equals("android.app.Notification$ProgressStyle")){
                            cancel(service);return;
                        }
                        Object max=style.getClass().getMethod("getProgressMax").invoke(style);
                        if(!(max instanceof Integer)||((Integer)max)!=target){cancel(service);return;}
                        style.getClass().getMethod("setProgress",int.class).invoke(style,(int)value);
                    } else {
                        builder.setProgress((int)target,(int)value,false);
                    }
                    long remain=(target-value)*1000L-((now-ref)%1000L);
                    long wall=System.currentTimeMillis();
                    if(remain<0)remain=0;
                    if(wall<0 || remain>Long.MAX_VALUE-wall){cancel(service);return;}
                    builder.setWhen(wall+remain).setUsesChronometer(true)
                            .setChronometerCountDown(true).setShowWhen(true).setOnlyAlertOnce(true);
                    Notification refreshed=builder.build();
                    if(!CHANNEL.equals(refreshed.getChannelId()) ||
                            (refreshed.flags&Notification.FLAG_ONGOING_EVENT)==0) {cancel(service);return;}
                    manager.notify(ID,refreshed);
                    previous=(int)value;
                }
                if(value>=target){cancel(service);return;} // native alarm owns transition
                handler.postDelayed(this,5000L);
            } catch(Throwable ignored){cancel(service);}
        }
    }
}
