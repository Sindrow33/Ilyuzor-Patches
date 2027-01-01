package ilyuzor.bridge;

import android.app.Activity;
import android.app.Dialog;
import android.app.Fragment;
import android.app.FragmentManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.AtomicFile;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Local-only profile avatar storage and picker. Does not read image libraries,
 * change native profile rows, request filesystem permission, transmit media, or
 * write any remote/cloud state. Caller must be a user-initiated on-screen button.
 */
public final class ProfileAvatar {
    private static final String FRAGMENT_TAG="ilyuzor.profile.avatar.picker";
    private static final String PREFS="ilyuzor_ulives_avatars";
    private static final String ARG_PROFILE="profile";
    private static final int REQUEST=0x5A26;
    private static final int MAX_BYTES=16*1024*1024;
    private static final int MAX_SIDE=8192;
    private static final long MAX_PIXELS=32L*1024L*1024L;
    private static final int AVATAR_SIDE=512;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private ProfileAvatar(){}

    private static long activeProfile(){
        try{return NativeUlives.profile();}catch(Throwable ignored){return -1L;}
    }
    private static boolean eligible(Activity a) {
        return a!=null && !a.isFinishing() && !a.isDestroyed();
    }
    private static boolean compatible(Context c) {
        try { return "1.14.6".equals(c.getPackageManager()
                .getPackageInfo(c.getPackageName(),0).versionName); }
        catch(Throwable ignored){return false;}
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    private static String key(long id){return "profile_"+id;}

    /** A local preview in bridge settings. Does not touch native Compose/profile rows. */
    public static void showLocal(Activity a){
        if(!ModuleCapabilities.hasLocalProfileAvatar()||!eligible(a)||Looper.myLooper()!=Looper.getMainLooper())return;
        Bitmap image=null;
        try {
            long id=activeProfile();if(id<=0||!compatible(a)){toast(a,"Сначала открой активный профиль ULives.");return;}
            File file=localImage(a,id);
            if(file!=null) {
                try{
                    BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(file.getAbsolutePath(),options);
                    if(options.outWidth>0&&options.outHeight>0&&options.outWidth<=AVATAR_SIDE&&options.outHeight<=AVATAR_SIDE){
                        options.inJustDecodeBounds=false;
                        image=BitmapFactory.decodeFile(file.getAbsolutePath(),options);
                    }
                }catch(Throwable ignored){}
            }
            if(activeProfile()!=id){if(image!=null)image.recycle();return;}
            ThemeCapture.Palette p=ThemeCapture.palette(a);
            Dialog dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            Window window=dialog.getWindow();
            if(window==null){if(image!=null)image.recycle();return;}
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
            body.setGravity(Gravity.CENTER_HORIZONTAL);body.setPadding(dp(a,24),dp(a,22),dp(a,24),dp(a,20));
            body.setBackground(surface(a,p.bg,24));
            TextView title=new TextView(a);title.setText("Локальный аватар профиля");
            title.setTextColor(p.fg);title.setTextSize(20);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            body.addView(title);
            ImageView preview=new ImageView(a);
            preview.setContentDescription("Локальное фото текущего профиля");
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            preview.setBackground(surface(a,p.fieldColor,16));preview.setClipToOutline(true);
            LinearLayout.LayoutParams picture=new LinearLayout.LayoutParams(dp(a,148),dp(a,148));
            picture.topMargin=dp(a,16);
            preview.setImageBitmap(image);
            body.addView(preview,picture);
            TextView info=new TextView(a);info.setTextColor(p.muted);info.setTextSize(14);
            info.setText(image==null?"Фото пока не выбрано или недоступно.":"Фото сохранено на устройстве.");
            LinearLayout.LayoutParams note=new LinearLayout.LayoutParams(-1,-2);note.topMargin=dp(a,12);body.addView(info,note);
            TextView scope=new TextView(a);scope.setTextSize(13);scope.setTextColor(p.muted);
            scope.setText("Это локальный предпросмотр. Штатные карточки профиля пока не меняются, фото никуда не отправляется.");
            body.addView(scope);
            Button choose=new Button(a);choose.setAllCaps(false);choose.setText("Выбрать фото");
            choose.setTextColor(p.onAccent);choose.setBackground(surface(a,p.accent,14));
            LinearLayout.LayoutParams button=new LinearLayout.LayoutParams(-1,dp(a,48));
            button.topMargin=dp(a,16);body.addView(choose,button);
            choose.setOnClickListener(v->{dialog.dismiss();if(activeProfile()==id)choose(a);else toast(a,"Активный профиль изменился.");});
            Button close=new Button(a);close.setAllCaps(false);close.setText("Закрыть");
            close.setTextColor(p.accent);close.setBackground(surface(a,p.bg,14));
            body.addView(close,new LinearLayout.LayoutParams(-1,dp(a,44)));close.setOnClickListener(v->dialog.dismiss());
            ScrollView scroll=new ScrollView(a);scroll.setFillViewport(false);scroll.addView(body);dialog.setContentView(scroll);
            final Bitmap shown=image;
            dialog.setOnDismissListener(ignored->{preview.setImageDrawable(null);if(shown!=null&&!shown.isRecycled())shown.recycle();});
            // Prepare non-content window attributes before showing the secured photo.
            window.setBackgroundDrawableResource(android.R.color.transparent);
            dialog.show();
            try{window.setLayout(Math.min(a.getResources().getDisplayMetrics().widthPixels-dp(a,24),dp(a,440)),WindowManager.LayoutParams.WRAP_CONTENT);}
            catch(Throwable ignored){dialog.dismiss();}
        }catch(Throwable ignored){
            if(image!=null&&!image.isRecycled())image.recycle();
            toast(a,"Не удалось открыть локальный аватар.");
        }
    }

    private static int dp(Activity a,int value){return (int)(a.getResources().getDisplayMetrics().density*value+0.5f);}
    private static GradientDrawable surface(Activity a,int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(a,radius));return d;
    }

    public static void choose(Activity a){
        if(!ModuleCapabilities.hasLocalProfileAvatar()||!eligible(a)||Looper.myLooper()!=Looper.getMainLooper())return;
        try {
            long id=activeProfile();FragmentManager fm=a.getFragmentManager();
            if(id<=0||!compatible(a)||fm.isStateSaved()||fm.findFragmentByTag(FRAGMENT_TAG)!=null){
                toast(a,"Сначала открой активный профиль ULives.");return;
            }
            Picker p=new Picker(); Bundle args=new Bundle();args.putLong(ARG_PROFILE,id);p.setArguments(args);
            fm.beginTransaction().add(p,FRAGMENT_TAG).commit();
        }catch(Throwable ignored){toast(a,"Не удалось открыть выбор фотографии.");}
    }

    public static final class Picker extends Fragment {
        @Override public void onActivityCreated(Bundle state){
            super.onActivityCreated(state);
            if(state!=null)return;
            Activity a=getActivity();
            if(!ModuleCapabilities.hasLocalProfileAvatar()||!eligible(a)||getArguments()==null||activeProfile()!=getArguments().getLong(ARG_PROFILE,-1)){
                close();return;
            }
            try{
                if(Build.VERSION.SDK_INT>=33){
                    try{
                        Intent i=new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*");
                        startActivityForResult(i,REQUEST);return;
                    }catch(ActivityNotFoundException ignored){}
                }
                // API 32/fallback: system document chooser with a one-shot URI grant.
                Intent doc=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(doc,REQUEST);
            }catch(Throwable ignored){toast(a,"Системный выбор фотографии недоступен.");close();}
        }

        @Override public void onActivityResult(int requestCode,int resultCode,Intent data){
            super.onActivityResult(requestCode,resultCode,data);
            if(requestCode!=REQUEST)return;
            Activity a=getActivity();
            long id=getArguments()==null?-1:getArguments().getLong(ARG_PROFILE,-1);
            Uri uri=data==null?null:data.getData();
            if(!ModuleCapabilities.hasLocalProfileAvatar()||resultCode!=Activity.RESULT_OK||!eligible(a)||id<=0||activeProfile()!=id||uri==null
                    || !"content".equals(uri.getScheme()) || (data.getClipData()!=null &&
                    (data.getClipData().getItemCount()!=1 || !uri.equals(data.getClipData().getItemAt(0).getUri())))){
                close();return;
            }
            Context c=a.getApplicationContext();
            // The one-shot URI read occurs while the provider grant is live.
            // Neither URI nor raw bytes are stored in preferences.
            try{
                IO.execute(()->{
                    try{
                        if(!ModuleCapabilities.hasLocalProfileAvatar()||!compatible(c)||activeProfile()!=id)throw new IllegalStateException();
                        Bitmap bitmap=decode(c,uri);
                        try{ if(activeProfile()!=id)throw new IllegalStateException(); store(c,id,bitmap); }
                        finally{bitmap.recycle();}
                        MAIN.post(()->toast(c,"Аватар сохранён. Открой локальный предпросмотр снова."));
                    }catch(Throwable ignored){MAIN.post(()->toast(c,"Не удалось подтвердить сохранение аватара. Проверь профиль."));}
                });
                // The worker has only app Context and the one-shot URI; avoid retaining
                // a headless fragment across configuration changes.
                close();
            }catch(Throwable ignored){toast(c,"Аватар не сохранён.");close();}
        }

        private void close(){
            try {
                FragmentManager fm=getFragmentManager();
                if(fm!=null&&isAdded())fm.beginTransaction().remove(this).commitAllowingStateLoss();
            }catch(Throwable ignored){}
        }
    }

    private static Bitmap decode(Context c,Uri uri)throws Exception{
        byte[] raw;
        try(InputStream in=c.getContentResolver().openInputStream(uri);
                ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IllegalArgumentException();
            byte[] buf=new byte[32768];int total=0,n;
            while((n=in.read(buf))!=-1) {
                if(n==0)continue;
                total+=n;
                if(total>MAX_BYTES)throw new IllegalArgumentException();
                out.write(buf,0,n);
            }
            if(total==0)throw new IllegalArgumentException();
            raw=out.toByteArray();
        }
        Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(raw)),(decoder,info,source)->{
            int w=info.getSize().getWidth(), h=info.getSize().getHeight();
            if(info.isAnimated()||w<1||h<1||w>MAX_SIDE||h>MAX_SIDE||(long)w*h>MAX_PIXELS)
                throw new IllegalArgumentException("unsupported image");
            // ImageDecoder honors EXIF orientation; normalize to bounded software pixels.
            float scale=Math.min(1f,(float)AVATAR_SIDE/Math.max(w,h));
            decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
        int side=Math.min(b.getWidth(),b.getHeight()); if(side<1){b.recycle();throw new IllegalArgumentException();}
        Bitmap square=Bitmap.createBitmap(b,(b.getWidth()-side)/2,(b.getHeight()-side)/2,side,side);
        if(square!=b)b.recycle();
        return square;
    }

    private static File directory(Context c)throws Exception {
        File root=c.getNoBackupFilesDir().getCanonicalFile();
        File expected=new File(root,"ilyuzor-profile-avatars");
        if(!expected.exists()&&!expected.mkdir())throw new IllegalStateException();
        File actual=expected.getCanonicalFile();
        if(!expected.equals(actual)||!actual.isDirectory())throw new IllegalStateException();
        return actual;
    }

    private static File validated(Context c,long id,String name)throws Exception{
        if(id<=0||name==null||!name.matches("profile-"+id+"-[0-9a-f]{32}\\.png"))return null;
        File root=directory(c), expected=new File(root,name), real=expected.getCanonicalFile();
        if(!real.equals(expected)||!real.isFile()||real.length()<1||real.length()>4*1024*1024)return null;
        return real;
    }

    /** For rendering only: no URI or arbitrary path accepted from a remote command. */
    static File localImage(Context c,long id){
        try{return validated(c,id,prefs(c).getString(key(id),null));}
        catch(Throwable ignored){return null;}
    }

    private static void store(Context c,long id,Bitmap b)throws Exception{
        if(!ModuleCapabilities.hasLocalProfileAvatar()||id<=0||activeProfile()!=id)throw new IllegalStateException();
        String name="profile-"+id+"-"+UUID.randomUUID().toString().replace("-","")+".png";
        File root=directory(c), target=new File(root,name);
        if(!target.getCanonicalFile().equals(target)||target.exists())throw new IllegalStateException();
        // Keep bounded old generations rather than silently deleting user-selected images.
        File[] own=root.listFiles((dir,n)->n.matches("profile-"+id+"-[0-9a-f]{32}\\.png"));
        if(own==null||own.length>=8)throw new IllegalStateException("avatar generation limit");
        AtomicFile atomic=new AtomicFile(target);
        FileOutputStream out=null;
        try{
            out=atomic.startWrite();
            if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new IllegalStateException();
            atomic.finishWrite(out);out=null;
            if(validated(c,id,name)==null||activeProfile()!=id)throw new IllegalStateException();
            // Publish only after the new raster is fully committed and verified.
            // Keep old generations until pointer commit; no overwrite of the user's old image.
            if(!prefs(c).edit().putString(key(id),name).commit())throw new IllegalStateException();
            if(!name.equals(prefs(c).getString(key(id),null))||localImage(c,id)==null)throw new IllegalStateException();
            // Old generations are intentionally left alone here. A future explicit local
            // cleanup can retain current/previous IDs after checking their pointers.
        }catch(Throwable e){
            if(out!=null)atomic.failWrite(out);
            // Do not delete the file if commit outcome or current pointer is uncertain.
            if(e instanceof Exception)throw (Exception)e;
            throw new IllegalStateException(e);
        }
    }

    private static void toast(Context c,String literal){
        try{Toast.makeText(c,literal,Toast.LENGTH_SHORT).show();}catch(Throwable ignored){}
    }
}
