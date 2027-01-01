package ilyuzor.bridge;

import android.app.Activity;
import android.app.AlertDialog;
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
            activity=new WeakReference<>(a);
            Context c=a.getApplicationContext();
            if(!started){
                started=true;
                String stored=prefs(c).getString("connection",null);
                if(stored!=null){try{JSONObject j=new JSONObject(decrypt(stored));config=new Config(j,j.getLong("profile"));}catch(Exception ignored){config=null;status="Pair again";}}
                WORK.scheduleWithFixedDelay(()->poll(c),2,12,TimeUnit.SECONDS);
            }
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
    private static void show(Activity a){
        if(showing||a.isFinishing()||a.isDestroyed())return;showing=true;
        LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(18*a.getResources().getDisplayMetrics().density);body.setPadding(p,p,p,p);
        TextView info=new TextView(a);info.setText("Личный защищённый мост. Работает только при открытом ULives.\n"+status+"\nВставь код подключения из своей закрытой страницы. Профиль будет закреплён за подключением.");
        body.addView(info);
        EditText token=new EditText(a);token.setHint("Код подключения JSON");token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);token.setSingleLine(false);body.addView(token,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
        AlertDialog d=new AlertDialog.Builder(a).setTitle("Лотос · ULives").setView(body)
            .setPositiveButton("Подключить",null).setNeutralButton("Отключить",(x,y)->{paused=true;config=null;prefs(a).edit().remove("connection").apply();status="Disconnected";})
            .setNegativeButton("Позже",null).create();
        d.setOnDismissListener(x->showing=false);d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=token.getText().toString(); token.setText("");paused=true;
            WORK.execute(()->{
                try {
                    long profile=NativeUlives.profile();
                    JSONObject j=new JSONObject(value);j.put("profile",profile);
                    Config next=new Config(j,profile);
                    prefs(a).edit().putString("connection",encrypt(j.toString())).apply();
                    config=next;paused=false;status="Connected • awaiting verification";
                    MAIN.post(()->{d.dismiss();Toast.makeText(a,"Лотос подключается к твоему профилю",Toast.LENGTH_SHORT).show();});
                }catch(Throwable ex){paused=false;status="Connection not saved";MAIN.post(()->info.setText("Не удалось подключиться. Проверь код и выбранный профиль."));}
            });
        });
    }
    private static boolean foreground() {
        Activity a=activity.get();return a!=null&&!a.isFinishing()&&!a.isDestroyed()&&a.hasWindowFocus();
    }
    private static void poll(Context c) {
        Config conf=config;
        if(conf==null||paused||!foreground())return;
        try{
            boolean ready=NativeUlives.profile()==conf.profile && NativeUlives.ready();
            JSONObject heartbeat=new JSONObject().put("version","0.1.0-beta").put("ready",ready?1:0);
            JSONObject response=post(conf,"/device/poll",heartbeat);
            status=ready?"Online":"Profile or app not ready";
            JSONObject command=response.optJSONObject("command");if(command==null)return;
            String id=command.getString("id"),nonce=command.getString("claim_nonce");
            if(!id.matches("[0-9a-f-]{36}")||!nonce.matches("[a-f0-9]{64}"))return;
            JSONObject result;
            String state="failed";
            // Mark before mutating; do not silently repeat an uncertain native write.
            SharedPreferences p=prefs(c);
            if(p.contains("seen_"+id)){
                result=new JSONObject().put("error","duplicate_or_uncertain_command");
            }else if(paused||!foreground()||config!=conf||NativeUlives.profile()!=conf.profile){
                result=new JSONObject().put("error","profile_or_connection_changed");
            }else{
                if(!p.edit().putBoolean("seen_"+id,true).commit())throw new IllegalStateException("journal unavailable");
                try{
                    result=NativeUlives.execute(c,conf.profile,command.getString("operation"),command.getJSONObject("payload"));
                    if(!result.has("error"))state="succeeded";
                }catch(Throwable e){result=new JSONObject().put("error","native_operation_failed_or_uncertain");}
            }
            JSONObject reply=new JSONObject().put("id",id).put("claim_nonce",nonce).put("status",state).put("result",result);
            try{post(conf,"/device/result",reply);}catch(Exception e){status="Result uncertain; no automatic replay";return;}
            status="Last operation: "+state;
        }catch(Throwable ignored){status="Connection unavailable";}
    }
    private static JSONObject post(Config c,String path,JSONObject request) throws Exception {
        HttpsURLConnection conn=(HttpsURLConnection)new URL(c.origin+path).openConnection();
        conn.setConnectTimeout(10000);conn.setReadTimeout(10000);conn.setInstanceFollowRedirects(false);
        conn.setRequestMethod("POST");conn.setRequestProperty("Content-Type","application/json");
        conn.setRequestProperty("Authorization","Bearer "+c.device);
        conn.setRequestProperty("OAI-Sites-Authorization","Bearer "+c.service);
        conn.setDoOutput(true);try(java.io.OutputStream out=conn.getOutputStream()){out.write(request.toString().getBytes(StandardCharsets.UTF_8));}
        try{
            if(conn.getResponseCode()!=200)throw new IllegalStateException("HTTP error");
            ByteArrayOutputStream buffer=new ByteArrayOutputStream();
            try(InputStream in=conn.getInputStream()){byte[] chunk=new byte[4096];int n;while((n=in.read(chunk))!=-1){if(buffer.size()+n>65536)throw new IllegalStateException("oversize");buffer.write(chunk,0,n);}}
            return new JSONObject(new String(buffer.toByteArray(),StandardCharsets.UTF_8));
        }finally{conn.disconnect();}
    }
}
