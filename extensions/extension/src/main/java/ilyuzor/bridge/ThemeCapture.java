package ilyuzor.bridge;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Looper;
import java.lang.reflect.Field;

/**
 * Appearance-only. Observes the actual Compose root theme, never changes native
 * settings, profile model, entitlement state or connection credentials.
 * For ULives 1.14.6: x9.o branch 11 passes field v (ym2 ColorScheme) to eo7.b.
 */
public final class ThemeCapture {
    private static volatile Palette current;
    private static final String[] FIELDS = {"p", "q", "r", "s", "a", "b", "A"};
    private ThemeCapture() {}

    static final class Palette {
        final int bg, fg, fieldColor, muted, accent, onAccent, outline;
        Palette(int bg, int fg, int fieldColor, int muted, int accent, int onAccent, int outline) {
            this.bg=bg; this.fg=fg; this.fieldColor=fieldColor; this.muted=muted;
            this.accent=accent; this.onAccent=onAccent; this.outline=outline;
        }
    }

    /** Must be hooked only in x9.o at entry of the exact 1.14.6 fingerprint. */
    public static void observeRoot(Object owner) {
        try {
            if (owner == null || !owner.getClass().getName().equals("x9")
                    || Looper.myLooper() != Looper.getMainLooper()) return;
            if (owner.getClass().getField("q").getInt(owner) != 11) return;
            Object scheme = owner.getClass().getField("v").get(owner);
            if (scheme == null || !scheme.getClass().getName().equals("ym2")) { current=null; return; }
            int[] colors = new int[FIELDS.length];
            for(int i=0;i<FIELDS.length;i++) {
                Field f = scheme.getClass().getField(FIELDS[i]);
                long packed=f.getLong(scheme);
                // ULives Compose rm2 packs sRGB ARGB in the high 32 bits; non-sRGB is
                // deliberately rejected rather than approximated or guessed.
                if ((packed & 0xFFFFFFFFL) != 0L) { current=null; return; }
                colors[i]=(int)(packed >>> 32);
                if (Color.alpha(colors[i])!=255) {current=null;return;}
            }
            Palette p=new Palette(colors[0],colors[1],colors[2],colors[3],colors[4],colors[5],colors[6]);
            if (contrast(p.bg,p.fg)<4.5 || contrast(p.fieldColor,p.fg)<4.5
                    || contrast(p.bg,p.muted)<3.0 || contrast(p.fieldColor,p.muted)<3.0
                    || contrast(p.accent,p.onAccent)<4.5) {current=null;return;}
            current=p;
        } catch(Throwable ignored) { current=null; }
    }

    static Palette palette(Activity activity) {
        boolean dark = (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        try {
            String mode=NativeUlives.themeMode();
            if("DARK".equals(mode)) dark=true;
            else if("LIGHT".equals(mode)) dark=false;
        }catch(Throwable ignored){}
        Palette p=current;
        // Don't reuse a stale dark theme after a mode switch (or vice versa).
        if(p!=null && (luminance(p.bg)<0.35)==dark) return p;
        return new Palette(
            Color.parseColor(dark?"#23232B":"#F7F7FC"),
            Color.parseColor(dark?"#F1F1F7":"#20212C"),
            Color.parseColor(dark?"#30313B":"#FFFFFF"),
            Color.parseColor(dark?"#B8BACB":"#63677B"),
            Color.parseColor(dark?"#A7AFFF":"#4D58C7"),
            Color.parseColor(dark?"#171A31":"#FFFFFF"),
            Color.parseColor(dark?"#77798B":"#747889"));
    }

    private static double channel(int value) {
        double v=value/255.0;
        return v<=0.04045?v/12.92:Math.pow((v+0.055)/1.055,2.4);
    }
    private static double luminance(int color) {
        return 0.2126*channel(Color.red(color))+0.7152*channel(Color.green(color))
             + 0.0722*channel(Color.blue(color));
    }
    private static double contrast(int a,int b){
        double x=luminance(a),y=luminance(b);
        return (Math.max(x,y)+0.05)/(Math.min(x,y)+0.05);
    }
}
