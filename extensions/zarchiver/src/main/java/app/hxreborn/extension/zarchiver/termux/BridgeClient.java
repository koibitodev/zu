package app.hxreborn.extension.zarchiver.termux;

import android.content.ContentProviderClient;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.FileNotFoundException;
import java.lang.reflect.Method;

public final class BridgeClient {
    public static final String AUTHORITY = "com.termux.filemanager";
    public static boolean ours(String authority) { return AUTHORITY.equals(authority); }
    public static Uri normalize(Uri uri) { return ours(uri.getAuthority()) ? uri.buildUpon().scheme("content").build() : uri; }
    public static boolean existsPath(Object file,String name) {
        try {
            Object path=file.getClass().getField("a").get(file);
            String authority=(String)path.getClass().getField("b").get(path);
            if(!ours(authority)) return false;
            String raw=(String)path.getClass().getField("c").get(path);
            android.content.ContentResolver resolver=(android.content.ContentResolver)Class.forName("ru.zdevs.zarchiver.ZApp").getMethod("a").invoke(null);
            return exists(resolver.acquireUnstableContentProviderClient(authority),new Uri.Builder().scheme("content").authority(authority).path(raw).fragment("termux").build(),name);
        } catch(Exception e) { return false; }
    }
    public static boolean exists(ContentProviderClient client,Uri uri,String name) {
        if (client==null) return false;
        try (Cursor c=client.query(normalize(uri).buildUpon().appendPath(name).build(),null,"get=file",null,null)) {
            return c!=null && c.moveToFirst();
        } catch(Exception e) { return false; } finally { close(client); }
    }
    private static void close(ContentProviderClient client) {
        if (client!=null) { if (Build.VERSION.SDK_INT>=24) client.close(); else client.release(); }
    }
    private static Bundle call(ContentProviderClient client,Uri uri,String method) throws Exception {
        Bundle args=new Bundle(); args.putParcelable("_uri",normalize(uri)); args.putString("_account","termux");
        Bundle result=client.call(method,null,args);
        if(result==null || result.getInt("_ret",1)!=0) throw new IOException(result==null ? "Termux bridge unavailable" : result.getString("_text","Termux operation failed"));
        return result;
    }
    private static void commit(ContentProviderClient client,Uri uri,long transferred) throws Exception {
        call(client,normalize(uri).buildUpon().appendQueryParameter("bridge_bytes",Long.toString(transferred)).build(),"flush");
    }
    private static void abort(ContentProviderClient client, Uri uri) {
        try { call(client,uri,"abort"); } catch(Exception ignored) { }
    }
    private static ParcelFileDescriptor open(ContentProviderClient client,Uri uri,long size) throws Exception {
        if(client==null || size< -1) throw new IOException("Invalid Termux transfer length");
        Uri target=normalize(uri).buildUpon().appendQueryParameter("bridge_size",Long.toString(size)).build();
        ParcelFileDescriptor fd=client.openFile(target,"w");
        if(fd==null) throw new IOException("Cannot open Termux transfer");
        return fd;
    }
    public static OutputStream output(ContentProviderClient client,Uri uri,long size) throws FileNotFoundException {
        try { if(size<0)throw new IOException("Unknown length requires explicit copy"); return new Transaction(client,uri,open(client,uri,size),size); }
        catch(Exception e) { close(client); FileNotFoundException f=new FileNotFoundException(e.getMessage()); f.initCause(e); throw f; }
    }
    public static boolean copy(ContentProviderClient client,Uri uri,Object source,Object task) {
        boolean started=false;
        String filename=uri==null?"Termux":uri.getLastPathSegment();
        try {
            Class<?> fileType=Class.forName("g0.f");
            Class<?> taskType=Class.forName("r0.g");
            Method cancelled=taskType.getMethod("isCancelled");
            Method progress=Class.forName("r0.a").getMethod("c",long.class);
            long size=((Number)fileType.getMethod("o").invoke(source)).longValue();
            if ((Boolean)cancelled.invoke(task)) return false;
            ParcelFileDescriptor sourceFd=(ParcelFileDescriptor)fileType.getMethod("v",int.class).invoke(source,ParcelFileDescriptor.MODE_READ_ONLY);
            if(sourceFd==null)throw new IOException("Cannot open source");
            long total=0;
            try (InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(sourceFd)) {
                long stat=sourceFd.getStatSize();
                if(stat>=0)size=stat;
                else if(size<=0)size=-1;
                ParcelFileDescriptor fd=open(client,uri,size);
                started=true;
                try(OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(fd)){
                    byte[] buffer=new byte[65536]; int count;
                    while ((count=in.read(buffer))!=-1) {
                        if((Boolean)cancelled.invoke(task)) throw new IOException("Transfer cancelled");
                        if(count==0)continue;
                        total+=count;
                        if(size>=0 && total>size) throw new IOException("Source changed during transfer");
                        out.write(buffer,0,count);
                        progress.invoke(task,(long)count);
                    }
                    out.flush();
                }
            }
            if((size>=0 && total!=size) || (Boolean)cancelled.invoke(task)) throw new IOException("Incomplete or cancelled transfer");
            commit(client,uri,total);
            started=false;
            return true;
        } catch(Exception e) {
            Throwable cause=e instanceof java.lang.reflect.InvocationTargetException && e.getCause()!=null?e.getCause():e;
            String detail=cause.getMessage()==null?cause.getClass().getSimpleName():cause.getMessage();
            android.util.Log.w("TermuxBridge","Transfer failed: "+detail,cause);
            try { Class.forName("r0.g").getMethod("m",String.class,String.class).invoke(task,filename,detail); } catch(Exception ignored) { }
            return false;
        } finally {
            if(started) abort(client,uri);
            close(client);
        }
    }
    public static Uri editorUri(String path) {
        return new Uri.Builder().scheme("content").authority("ru.zdevs.zarchiver.external").path("/u/"+AUTHORITY+"/termux"+path).build();
    }
    public static boolean editorTarget(Uri uri) {
        return uri!=null && "ru.zdevs.zarchiver.external".equals(uri.getAuthority()) && uri.getPath()!=null && uri.getPath().startsWith("/u/"+AUTHORITY+"/termux/");
    }
    public static Object saveEditor(Object task,Uri external) {
        java.io.File temp=null;
        ContentProviderClient client=null;
        boolean started=false;
        Uri uri=new Uri.Builder().scheme("content").authority(AUTHORITY).path(external.getPath().substring(("/u/"+AUTHORITY+"/termux").length())).fragment("termux").build();
        try {
            android.content.Context context=(android.content.Context)Class.forName("ru.zdevs.zarchiver.ZApp").getMethod("e").invoke(null);
            Object format=task.getClass().getField("g").get(task);
            CharSequence text=(CharSequence)task.getClass().getField("h").get(task);
            boolean flag=task.getClass().getField("i").getBoolean(task);
            temp=java.io.File.createTempFile("termux-editor-", ".part",context.getCacheDir());
            try (OutputStream out=new java.io.FileOutputStream(temp)) {
                Class.forName("m0.d").getMethod("n",OutputStream.class,CharSequence.class,Class.forName("m0.d$a"),long.class).invoke(null,out,text,format,0L);
            }
            client=context.getContentResolver().acquireUnstableContentProviderClient(AUTHORITY);
            ParcelFileDescriptor fd=open(client,uri,temp.length());
            started=true;
            try (OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(fd); InputStream in=new java.io.FileInputStream(temp)) {
                byte[] bytes=new byte[65536]; int n;
                while((n=in.read(bytes))!=-1) out.write(bytes,0,n);
                out.flush();
            }
            commit(client,uri,temp.length());
            started=false;
            return Class.forName("ru.zdevs.zarchiver.ZTextEditor$r").getConstructor(boolean.class).newInstance(flag);
        } catch(Exception ex) {
            android.util.Log.w("TermuxBridge","Editor save failed",ex);
            try { return Class.forName("ru.zdevs.zarchiver.ZTextEditor$o").getConstructor(String.class).newInstance("Termux save failed: "+ex.getMessage()); }
            catch(Exception reflection) { throw new IllegalStateException(reflection); }
        } finally {
            if(started) abort(client,uri);
            close(client);
            if(temp!=null) temp.delete();
        }
    }
    private static final class Transaction extends OutputStream {
        private final ContentProviderClient client;
        private final Uri uri;
        private final OutputStream out;
        private final long size;
        private long total;
        private boolean failed,closed;
        Transaction(ContentProviderClient client,Uri uri,ParcelFileDescriptor fd,long size) {
            this.client=client; this.uri=uri; this.out=new ParcelFileDescriptor.AutoCloseOutputStream(fd); this.size=size;
        }
        @Override public void write(int b) throws IOException { write(new byte[]{(byte)b},0,1); }
        @Override public void write(byte[] bytes,int off,int len) throws IOException {
            if(closed || total+len>size) { failed=true; throw new IOException("Invalid transfer length"); }
            try { out.write(bytes,off,len); total+=len; } catch(IOException e) { failed=true; throw e; }
        }
        @Override public void flush() throws IOException { try { out.flush(); } catch(IOException e) { failed=true; throw e; } }
        @Override public void close() throws IOException {
            if(closed) return;
            closed=true;
            try {
                out.close();
                if(failed || total!=size) throw new IOException("Incomplete transfer; original preserved");
                commit(client,uri,total);
            } catch(Exception e) { abort(client,uri); throw new IOException(e); } finally { BridgeClient.close(client); }
        }
    }
}

