package ilyuzor.bridge;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Minimal reader of the public Android tombstone protobuf schema.
 * Reads only crashing-thread stack symbols and module basenames. Never stores or returns raw reports,
 * memory, addresses, registers, command lines, log messages, build fingerprints or open files.
 */
final class NativeCrashTrace {
    private static final long LIMIT=16L*1024*1024;
    private static final int FRAMES=12;
    private static final class Proto {
        final InputStream in;
        long remaining;
        Proto(InputStream in,long remaining){this.in=in;this.remaining=remaining;}
        int read()throws IOException {
            if(remaining==0)return -1;
            int x=in.read();
            if(x<0){remaining=0;return -1;}
            remaining--;return x;
        }
        long varint()throws IOException {
            long v=0;
            for(int i=0;i<10;i++){
                int b=read();if(b<0)throw new EOFException();
                v|=(long)(b&127)<<(7*i);
                if((b&128)==0)return v;
            }
            throw new IOException("invalid varint");
        }
        int tag()throws IOException {
            if(remaining==0)return 0;
            int x=read();if(x<0)return 0;
            long v=x&127;int shift=7;
            while((x&128)!=0){
                if(shift>=35)throw new IOException("invalid tag");
                x=read();if(x<0)throw new EOFException();
                v|=(long)(x&127)<<shift;shift+=7;
            }
            if(v<=0||v>Integer.MAX_VALUE)throw new IOException("invalid tag");
            return (int)v;
        }
        Proto child()throws IOException {
            long n=varint();if(n<0||n>remaining)throw new EOFException();
            remaining-=n;return new Proto(in,n);
        }
        void skip(long n)throws IOException {
            if(n<0||n>remaining)throw new EOFException();
            while(n>0){long k=in.skip(n);if(k<=0){if(in.read()<0)throw new EOFException();k=1;}remaining-=k;n-=k;}
        }
        void finish()throws IOException{skip(remaining);}
        void skipField(int tag)throws IOException{
            switch(tag&7){case 0:varint();return;case 1:skip(8);return;case 2:child().finish();return;case 5:skip(4);return;default:throw new IOException("wire type");}
        }
        String text()throws IOException{
            Proto s=child();
            if(s.remaining>384){s.finish();return "";}
            byte[] buf=new byte[(int)s.remaining];for(int i=0;i<buf.length;i++){int b=s.read();if(b<0)throw new EOFException();buf[i]=(byte)b;}
            return new String(buf,StandardCharsets.UTF_8);
        }
    }
    static JSONObject summarize(InputStream stream){
        JSONObject out=new JSONObject();JSONArray frames=new JSONArray();
        try{
            Proto p=new Proto(stream,LIMIT);
            long crashingTid=-1;
            for(int tag;(tag=p.tag())!=0;){
                if(tag==48)crashingTid=p.varint();
                else if(tag==82){
                    Proto sig=p.child();
                    for(int t;(t=sig.tag())!=0;){
                        if(t==8)out.put("signal",sig.varint());
                        else if(t==24)out.put("signal_code",sig.varint());
                        else sig.skipField(t);
                    }
                    sig.finish();
                }else if(tag==130){
                    Proto entry=p.child();long key=-1;
                    for(int t;(t=entry.tag())!=0;){
                        if(t==8)key=entry.varint();
                        else if(t==18){
                            Proto thread=entry.child();
                            if(key==crashingTid&&crashingTid>0)readFrames(thread,frames);
                            thread.finish();
                        }else entry.skipField(t);
                    }
                    entry.finish();
                    if(frames.length()>0)break;
                }else p.skipField(tag);
            }
            out.put("frames",frames);
        }catch(Throwable ignored){try{out.put("frames",frames).put("trace_incomplete",true);}catch(Exception unused){}}
        return out;
    }
    private static void readFrames(Proto p,JSONArray frames)throws Exception{
        for(int t;(t=p.tag())!=0;){
            if(t==34){
                Proto f=p.child();
                String module="",symbol="";
                for(int v;(v=f.tag())!=0;){
                    if(v==34)symbol=f.text();
                    else if(v==50)module=f.text();
                    else f.skipField(v);
                }
                f.finish();
                String basename=module.substring(module.lastIndexOf('/')+1);
                if(!basename.matches("[A-Za-z0-9._+!-]{1,120}"))basename="anonymous_or_redacted";
                if(!symbol.matches("[A-Za-z0-9_.$:<>()~+, *&\\-]{1,180}"))symbol="";
                frames.put(new JSONObject().put("module",basename).put("symbol",symbol));
                if(frames.length()>=FRAMES)return;
            }else p.skipField(t);
        }
    }
}
