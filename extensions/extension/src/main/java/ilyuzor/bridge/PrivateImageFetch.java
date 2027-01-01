package ilyuzor.bridge;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Fetch a single owner-uploaded staged blob from the already paired, fixed private origin. */
final class PrivateImageFetch {
    private static final int CAP=4*1024*1024, MAX_SIDE=4096, MAX_PIXELS=16*1024*1024;
    private static boolean uuid(String s){return s!=null&&s.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}");}
    private static boolean sha(String s){return s!=null&&s.matches("[a-f0-9]{64}");}
    private static String hex(byte[] x){StringBuilder b=new StringBuilder();for(byte v:x)b.append(String.format(Locale.ROOT,"%02x",v&255));return b.toString();}
    private static void must(boolean condition,String code){if(!condition)throw new IllegalArgumentException(code);}
    static byte[] fetch(Context ctx,String origin,String device,String service,String commandId,String claimNonce,long profile,JSONObject payload)throws Exception {
        final String blob=payload.getString("blob_id"),expected=payload.getString("sha256"), mime=payload.getString("mime_type");
        Object sizeValue=payload.get("size");must(sizeValue instanceof Number,"bad_blob_size");long len=((Number)sizeValue).longValue();
        must(((Number)sizeValue).doubleValue()==len&&len>=8&&len<=CAP,"bad_blob_size");
        must(uuid(blob)&&uuid(commandId)&&sha(claimNonce)&&sha(device)&&sha(expected)&&profile>0,"bad_blob_scope");
        must("image/png".equals(mime)||"image/jpeg".equals(mime),"invalid_blob_type");
        must(service!=null&&!service.isEmpty()&&service.length()<=4096&&service.indexOf('\n')<0&&service.indexOf('\r')<0,"bad_service_credential");
        URL base=new URL(origin);must("https".equals(base.getProtocol())&&base.getHost().endsWith(".chatgpt.site")&&base.getUserInfo()==null&&base.getPort()==-1&&base.getQuery()==null&&base.getRef()==null&&(base.getPath().isEmpty()||base.getPath().equals("/")),"bad_paired_origin");
        URL url=new URL("https://"+base.getHost()+"/device/media/"+blob);
        File cache=ctx.getCacheDir().getCanonicalFile();File stage=File.createTempFile("ulives-media-",".part",cache);
        must(stage.getCanonicalFile().getParentFile().equals(cache),"bad_stage_file");
        HttpsURLConnection conn=null;
        try{
            conn=(HttpsURLConnection)url.openConnection();conn.setConnectTimeout(10000);conn.setReadTimeout(20000);conn.setInstanceFollowRedirects(false);conn.setUseCaches(false);
            conn.setRequestMethod("POST");conn.setRequestProperty("Authorization","Bearer "+device);conn.setRequestProperty("OAI-Sites-Authorization","Bearer "+service);conn.setRequestProperty("Accept",mime);conn.setRequestProperty("Accept-Encoding","identity");conn.setRequestProperty("Content-Type","application/json");conn.setDoOutput(true);
            // No entity/path parameters of our own: server matches this active command against its stored, scoped blob.
            byte[] request=new JSONObject().put("command_id",commandId).put("claim_nonce",claimNonce).put("profile_id",String.valueOf(profile)).toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(request.length);try(OutputStream out=conn.getOutputStream()){out.write(request);}
            must(conn.getResponseCode()==200,"blob_unavailable");must(mime.equals(conn.getContentType()),"wrong_blob_type");
            String contentEncoding=conn.getHeaderField("Content-Encoding");must(contentEncoding==null||"identity".equalsIgnoreCase(contentEncoding),"wrong_blob_encoding");
            must(conn.getContentLengthLong()==len,"wrong_blob_length");
            MessageDigest hash=MessageDigest.getInstance("SHA-256");long total=0;
            try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(stage,false)){
                byte[] buffer=new byte[16384];int n;while((n=in.read(buffer))!=-1){if(n==0)continue;total+=n;must(total<=len&&total<=CAP,"blob_oversize");hash.update(buffer,0,n);out.write(buffer,0,n);}out.getFD().sync();
            }
            must(total==len&&expected.equals(hex(hash.digest())),"blob_digest_mismatch");
            byte[] raw=new byte[(int)len];try(DataInputStream in=new DataInputStream(new FileInputStream(stage))){in.readFully(raw);must(in.read()==-1,"blob_oversize");}
            byte[] magicPng={(byte)0x89,0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a};boolean png=true;for(int i=0;i<magicPng.length;i++)png&=raw[i]==magicPng[i];boolean jpeg=raw[0]==(byte)0xff&&raw[1]==(byte)0xd8&&raw[2]==(byte)0xff;
            must("image/png".equals(mime)?png:jpeg,"bad_raster_signature");
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(raw,0,raw.length,opts);
            must(mime.equals(opts.outMimeType)&&opts.outWidth>0&&opts.outHeight>0&&opts.outWidth<=MAX_SIDE&&opts.outHeight<=MAX_SIDE&&(long)opts.outWidth*opts.outHeight<=MAX_PIXELS,"unsupported_raster_dimensions");
            // Full decode and normalization are done by ImagesHelper's native saver, not here; this prevents
            // duplicate large raster allocations. A successful download is deliberately not a committed change.
            return raw;
        }finally{if(conn!=null)conn.disconnect();if(!stage.delete())stage.deleteOnExit();}
    }
}
