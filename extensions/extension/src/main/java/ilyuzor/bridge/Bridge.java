package ilyuzor.bridge;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.SystemClock;
import java.util.concurrent.ScheduledFuture;
import android.app.Dialog;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Collections;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;
import java.lang.ref.WeakReference;

public final class Bridge {
    private static final String ACTION = "ilyuzor.bridge.OPEN_SETTINGS";
    private static final String KEY = "ilyuzor-ulives-bridge-v1";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ScheduledExecutorService WORK = Executors.newSingleThreadScheduledExecutor();
    private static volatile WeakReference<Activity> activity = new WeakReference<>(null);
    private static volatile Config config;
    private static volatile boolean started;
    private static volatile boolean showing;
    private static volatile String status = "Not connected";
    private static volatile boolean paused;
    private static volatile boolean resumed;
    private static volatile Config capabilitiesAcceptedFor;
    private static boolean lifecycleRegistered;
    private static final Object POLL_LOCK=new Object();
    private static ScheduledFuture<?> nextPoll;
    private static long pollGeneration;
    private static final PollCadence cadence=new PollCadence();
    // Outcomes are policy inputs, not command outcomes. A command may fail without losing network.
    private static final int NO_NETWORK=0, QUIET=1, COMMAND=2, INACTIVE=3;

    private static void stopPolling(){
        synchronized(POLL_LOCK){
            ++pollGeneration;
            if(nextPoll!=null)nextPoll.cancel(false);
            nextPoll=null;
        }
    }
    private static void restartPolling(Context c){
        synchronized(POLL_LOCK){
            ++pollGeneration;
            if(nextPoll!=null)nextPoll.cancel(false);
            nextPoll=null;
            cadence.reset();
            scheduleLocked(c,pollGeneration,2);
        }
    }
    private static void scheduleLocked(Context c,long generation,long delay){
        if(!resumed||paused||config==null||generation!=pollGeneration)return;
        nextPoll=WORK.schedule(()->{
            synchronized(POLL_LOCK){if(generation!=pollGeneration)return;nextPoll=null;}
            long[] serverHintMs={0};
            int outcome=poll(c,serverHintMs);
            synchronized(POLL_LOCK){
                if(generation!=pollGeneration||!resumed||paused||config==null)return;
                long next=outcome==INACTIVE?15:cadence.after(outcome!=NO_NETWORK,outcome==COMMAND,serverHintMs[0]);
                scheduleLocked(c,generation,next);
            }
        },delay,TimeUnit.SECONDS);
    }
    private static void registerLifecycle(Activity a) {
        if(lifecycleRegistered)return;
        a.getApplication().registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks(){
            public void onActivityCreated(Activity a,Bundle b){}
            public void onActivityStarted(Activity a){}
            public void onActivityResumed(Activity a){}
            public void onActivityPaused(Activity a){
                if(activity.get()==a){resumed=false;stopPolling();ConnectionJournal.activity(false);}
            }
            public void onActivityStopped(Activity a){}
            public void onActivitySaveInstanceState(Activity a,Bundle b){}
            public void onActivityDestroyed(Activity a){
                if(activity.get()==a){resumed=false;stopPolling();ConnectionJournal.activity(false);}
            }
        });
        lifecycleRegistered=true;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("ilyuzor_ulives_bridge", Context.MODE_PRIVATE);
    }
    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if (!ks.containsAlias(KEY)) {
            KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            kg.generateKey();
        }
        return (SecretKey)ks.getKey(KEY, null);
    }
    private static String encrypt(String s) throws Exception {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,key());
        return Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(c.doFinal(s.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
    }
    private static String decrypt(String s) throws Exception {
        String[] parts=s.split(":",2); Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }

    private static final class Config {
        final String origin,device,service; final long profile;
        Config(JSONObject j,long profile) throws Exception {
            URL url=new URL(j.getString("origin"));
            if(!"https".equals(url.getProtocol()) || !url.getHost().endsWith(".chatgpt.site")
                || url.getUserInfo()!=null || url.getPort()!=-1 || url.getQuery()!=null || url.getRef()!=null
                || !(url.getPath().isEmpty()||"/".equals(url.getPath()))) throw new IllegalArgumentException("Invalid private Sites origin");
            origin="https://"+url.getHost(); device=j.getString("device_token"); service=j.getString("service_token"); this.profile=profile;
            if(!device.matches("[a-f0-9]{64}") || service.isEmpty() || service.length()>4096 || service.indexOf('\n')>=0 || service.indexOf('\r')>=0) throw new IllegalArgumentException("Invalid credentials");
        }
    }

    public static void onResume(Activity a) {
        try {
            ModuleCapabilities.install();
            if(ModuleCapabilities.hasDiagnostics())ConnectionJournal.enable(a);
            activity=new WeakReference<>(a);
            Context c=a.getApplicationContext();
            registerLifecycle(a);
            resumed=true;
            ConnectionJournal.activity(true);
            if(!started){
                started=true;
                String stored=prefs(c).getString("connection",null);
                if(stored!=null){try{JSONObject j=new JSONObject(decrypt(stored));config=new Config(j,j.getLong("profile"));}catch(Exception ignored){config=null;status="Pair again";}}

            }
            restartPolling(c);
            installShortcut(a);
            boolean opened=ACTION.equals(a.getIntent().getAction());
            if(opened) a.getIntent().setAction(Intent.ACTION_MAIN);
            if(opened||(!prefs(c).getBoolean("setup_seen",false)&&config==null)){
                prefs(c).edit().putBoolean("setup_seen",true).apply();
                MAIN.postDelayed(()->show(a),1800);
            }
        } catch(Throwable ignored) { status="Bridge unavailable"; }
    }
    private static void installShortcut(Activity a){
        try {
            ShortcutManager manager=a.getSystemService(ShortcutManager.class);
            if(manager==null)return;
            Intent i=new Intent(ACTION).setClass(a,a.getClass()).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            ShortcutInfo s=new ShortcutInfo.Builder(a,"ilyuzor_bridge").setShortLabel("Лотос · ULives").setIntent(i).build();
            manager.addDynamicShortcuts(Collections.singletonList(s));
        }catch(Throwable ignored){}
    }
    private static int dp(Activity a,int value){return (int)(a.getResources().getDisplayMetrics().density*value+0.5f);}
    private static GradientDrawable surface(int color,int stroke,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);if(stroke!=0)d.setStroke(1,stroke);return d;
    }
    private static TextView label(Activity a,String value,int color,int size){TextView v=new TextView(a);v.setText(value);v.setTextColor(color);v.setTextSize(size);return v;}
    private static Button button(Activity a,String value,int fg,int bg){Button b=new Button(a);b.setText(value);b.setAllCaps(false);b.setTextColor(fg);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextSize(15);b.setBackground(surface(bg,0,dp(a,14)));return b;}
    private static void show(Activity a){
        if(showing||a.isFinishing()||a.isDestroyed())return;showing=true;
        ThemeCapture.Palette palette=ThemeCapture.palette(a);
        int bg=palette.bg,fg=palette.fg,muted=palette.muted,accent=palette.accent,fieldColor=palette.fieldColor,outline=palette.outline;
        Dialog d=new Dialog(a);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        // Present no unprotected frame, and never load saved credentials into a View.
        Window secureWindow=d.getWindow();
        if(secureWindow==null){showing=false;return;}
        secureWindow.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(a,22),dp(a,22),dp(a,22),dp(a,18));body.setBackground(surface(bg,0,dp(a,24)));
        TextView title=label(a,"Лотос · ULives",fg,22);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);body.addView(title);
        TextView info=label(a,config==null?"Подключение не настроено. Вставь код из закрытой страницы.":"Подключение сохранено. Можно оставить код без изменений.",muted,14);
        LinearLayout.LayoutParams textParams=new LinearLayout.LayoutParams(-1,-2);textParams.topMargin=dp(a,12);body.addView(info,textParams);
        TextView state=label(a,status,accent,13);LinearLayout.LayoutParams stateParams=new LinearLayout.LayoutParams(-1,-2);stateParams.topMargin=dp(a,8);body.addView(state,stateParams);
        EditText token=new EditText(a);token.setTextColor(fg);token.setHintTextColor(muted);token.setHint("Код подключения JSON");token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);token.setSingleLine(false);token.setMaxLines(5);
        token.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
        token.setSaveEnabled(false);token.setFreezesText(false);
        token.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        token.setImportantForContentCapture(android.view.View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        token.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);token.setPadding(dp(a,14),dp(a,10),dp(a,14),dp(a,10));token.setBackground(surface(fieldColor,outline,dp(a,16)));
        LinearLayout.LayoutParams inputParams=new LinearLayout.LayoutParams(-1,-2);inputParams.topMargin=dp(a,16);body.addView(token,inputParams);
        Button save=button(a,config==null?"Подключить":"Сохранить новый код",palette.onAccent,accent);
        LinearLayout.LayoutParams buttonParams=new LinearLayout.LayoutParams(-1,dp(a,48));buttonParams.topMargin=dp(a,16);body.addView(save,buttonParams);
        if(ModuleCapabilities.hasLocalProfileAvatar()){
            Button avatar=button(a,"Локальный аватар профиля",fg,fieldColor);
            LinearLayout.LayoutParams avatarParams=new LinearLayout.LayoutParams(-1,dp(a,48));
            avatarParams.topMargin=dp(a,10);body.addView(avatar,avatarParams);
            avatar.setOnClickListener(v->{d.dismiss();ProfileAvatar.showLocal(a);});
        }
        LinearLayout actions=new LinearLayout(a);actions.setGravity(Gravity.END);actions.setOrientation(LinearLayout.HORIZONTAL);
        Button later=button(a,"Закрыть",accent,bg);actions.addView(later,new LinearLayout.LayoutParams(0,dp(a,44),1));later.setOnClickListener(v->d.dismiss());
        if(config!=null){Button disconnect=button(a,"Отключить",muted,bg);actions.addView(disconnect,new LinearLayout.LayoutParams(0,dp(a,44),1));disconnect.setOnClickListener(v->{paused=true;config=null;prefs(a).edit().remove("connection").apply();status="Disconnected";capabilitiesAcceptedFor=null;stopPolling();ConnectionJournal.disconnected();d.dismiss();});}
        body.addView(actions);android.widget.ScrollView scroll=new android.widget.ScrollView(a);scroll.setFillViewport(false);scroll.addView(body);d.setContentView(scroll);
        d.setOnDismissListener(x->{token.setText("");showing=false;});d.show();Window window=d.getWindow();if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);window.setLayout(Math.min(a.getResources().getDisplayMetrics().widthPixels-dp(a,32),dp(a,440)),WindowManager.LayoutParams.WRAP_CONTENT);window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}
        save.setOnClickListener(v->{
            String value=token.getText().toString();if(value.trim().isEmpty()){info.setText("Вставь код подключения или закрой окно.");return;}
            token.setText("");paused=true;save.setEnabled(false);
            WORK.execute(()->{
                try {
                    long profile=NativeUlives.profile();JSONObject j=new JSONObject(value);j.put("profile",profile);Config next=new Config(j,profile);
                    if(!prefs(a).edit().putString("connection",encrypt(j.toString())).commit())throw new IllegalStateException("connection not saved");
                    config=next;capabilitiesAcceptedFor=null;paused=false;status="Connected • awaiting verification";ConnectionJournal.pairing(true);restartPolling(a.getApplicationContext());
                    MAIN.post(()->{d.dismiss();Toast.makeText(a,"Лотос подключается к твоему профилю",Toast.LENGTH_SHORT).show();});
                }catch(Throwable ex){paused=false;status="Connection not saved";ConnectionJournal.pairing(false);restartPolling(a.getApplicationContext());MAIN.post(()->{info.setText("Не удалось подключиться. Проверь код и выбранный профиль.");save.setEnabled(true);});}
            });
        });
    }
    private static boolean foreground() {
        Activity a=activity.get();return resumed&&a!=null&&!a.isFinishing()&&!a.isDestroyed()&&a.hasWindowFocus();
    }
    private static int poll(Context c,long[] serverHintMs) {
        Config conf=config;
        if(conf==null||paused||!foreground()){ConnectionJournal.activity(false);return INACTIVE;}
        boolean attempted=false;
        try{
            ConnectionJournal.activity(true);
            boolean profileMatches=NativeUlives.profile()==conf.profile;
            boolean ready=profileMatches && NativeUlives.ready();
            ConnectionJournal.readiness(profileMatches,ready);
            JSONObject heartbeat=new JSONObject().put("version","0.4.3-dev.1").put("ready",ready?1:0);
            if(capabilitiesAcceptedFor==conf)heartbeat.put("capabilities_version",1).put("capabilities",ModuleCapabilities.metadata());
            ConnectionJournal.attempt();attempted=true;
            JSONObject response=post(conf,"/device/poll",heartbeat);
            // Advisory only and authenticated by the existing paired HTTPS request.
            // Old 0.4.0 cloud responses have no hint; fallback cadence is unchanged.
            Object hint=response.opt("poll_after_ms");
            if(hint instanceof Number){
                double numeric=((Number)hint).doubleValue();
                long ms=((Number)hint).longValue();
                if(Double.isFinite(numeric)&&numeric==ms&&ms>0)serverHintMs[0]=ms;
            }
            ConnectionJournal.pollSuccess();attempted=false;
            // Old server never sends this flag; continue sending exactly the old heartbeat shape.
            if(config==conf)capabilitiesAcceptedFor=response.optBoolean("accepts_capabilities",false)?conf:null;
            status=ready?"Online":"Profile or app not ready";
            JSONObject command=response.optJSONObject("command");if(command==null)return QUIET;
            String id=command.getString("id"),nonce=command.getString("claim_nonce");
            if(!id.matches("[0-9a-f-]{36}")||!nonce.matches("[a-f0-9]{64}"))return QUIET;
            long commandStart=SystemClock.elapsedRealtime();
            ConnectionJournal.commandReceived(command.optLong("queue_wait_ms",-1));
            JSONObject result;
            String state="failed";
            // Mark before mutating; do not silently repeat an uncertain native write.
            SharedPreferences p=prefs(c);
            if(p.contains("seen_"+id)){
                result=new JSONObject().put("error","duplicate_or_uncertain_command");
                try{Diagnostics.skipped(command.getString("operation"),id,"duplicate_or_uncertain_command");}catch(Throwable ignored){}
            }else if(paused||!foreground()||config!=conf||NativeUlives.profile()!=conf.profile){
                result=new JSONObject().put("error","profile_or_connection_changed");
                try{Diagnostics.skipped(command.getString("operation"),id,"profile_or_connection_changed");}catch(Throwable ignored){}
            }else{
                if(!p.edit().putBoolean("seen_"+id,true).commit())throw new IllegalStateException("journal unavailable");
                String op=command.getString("operation");
                try{Diagnostics.started(op,id);}catch(Throwable ignored){}
                Throwable failure=null;
                try{
                    JSONObject payload=command.getJSONObject("payload");
                    if(!ModuleCapabilities.allows(op,payload)) result=new JSONObject().put("error","module_not_installed_or_unsupported_operation");
                    else if("diagnostics.connection".equals(op))result=ConnectionJournal.read(c);
                    else if("diagnostics.list".equals(op))result=ConnectionJournal.isEnabled()?Diagnostics.read(c):new JSONObject().put("error","diagnostics_module_not_installed");
                    else if("images.replace_blob".equals(op)){
                        result=ImagesHelper.preflightBlob(c,conf.profile,payload);
                        if(!result.has("error")){
                            byte[] media=null;
                            // Isolate fetch exceptions: never pass request headers, credentials, or remote errors into diagnostics.
                            try{media=PrivateImageFetch.fetch(c,conf.origin,conf.device,conf.service,id,nonce,conf.profile,payload);}
                            catch(Throwable ignored){result=new JSONObject().put("error","private_media_fetch_failed");}
                            if(media!=null){
                                if(paused||!foreground()||config!=conf||NativeUlives.profile()!=conf.profile||!ModuleCapabilities.allows(op,payload))
                                    result=new JSONObject().put("error","profile_or_connection_changed");
                                else result=ImagesHelper.replaceBlob(c,conf.profile,payload,media);
                            }
                        }
                    }
                    else result=NativeUlives.execute(c,conf.profile,op,payload,id);
                    if(!result.has("error"))state="succeeded";
                }catch(Throwable e){failure=e;result=new JSONObject().put("error","native_operation_failed_or_uncertain");}
                try{Diagnostics.finished(op,id,"succeeded".equals(state),failure,result.optString("error",null));}catch(Throwable ignored){}
            }
            ConnectionJournal.commandCompleted(SystemClock.elapsedRealtime()-commandStart,"succeeded".equals(state));
            JSONObject reply=new JSONObject().put("id",id).put("claim_nonce",nonce).put("status",state).put("result",result);
            long resultStart=SystemClock.elapsedRealtime();
            try{post(conf,"/device/result",reply);ConnectionJournal.resultDelivery(true,SystemClock.elapsedRealtime()-resultStart,null);}
            catch(Exception e){ConnectionJournal.resultDelivery(false,SystemClock.elapsedRealtime()-resultStart,e);status="Result uncertain; no automatic replay";return NO_NETWORK;}
            status="Last operation: "+state;return COMMAND;
        }catch(Throwable error){if(attempted)ConnectionJournal.pollFailure(error);status="Connection unavailable";return NO_NETWORK;}
    }
    private static JSONObject post(Config c,String path,JSONObject request) throws Exception {
        HttpsURLConnection conn=(HttpsURLConnection)new URL(c.origin+path).openConnection();
        conn.setConnectTimeout(10000);conn.setReadTimeout(10000);conn.setInstanceFollowRedirects(false);
        conn.setRequestMethod("POST");conn.setRequestProperty("Content-Type","application/json");
        conn.setRequestProperty("Authorization","Bearer "+c.device);
        conn.setRequestProperty("OAI-Sites-Authorization","Bearer "+c.service);
        conn.setDoOutput(true);try(java.io.OutputStream out=conn.getOutputStream()){out.write(request.toString().getBytes(StandardCharsets.UTF_8));}
        try{
            int http=conn.getResponseCode();if(http!=200)throw ConnectionJournal.NetworkFault.http(http);
            ByteArrayOutputStream buffer=new ByteArrayOutputStream();
            try(InputStream in=conn.getInputStream()){byte[] chunk=new byte[4096];int n;while((n=in.read(chunk))!=-1){if(buffer.size()+n>65536)throw ConnectionJournal.NetworkFault.oversize();buffer.write(chunk,0,n);}}
            return new JSONObject(new String(buffer.toByteArray(),StandardCharsets.UTF_8));
        }finally{conn.disconnect();}
    }
}
