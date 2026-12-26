package app.hxreborn.extension.zarchiver.scripts;

import android.content.Context;
import android.os.Build;
import android.os.Process;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

final class ScriptEngine {
    private static boolean loaded;
    private static synchronized void load(Context c) throws IOException {
        if (loaded) return;
        String abi = null;
        String[] supported = Process.is64Bit() ? Build.SUPPORTED_64_BIT_ABIS : Build.SUPPORTED_32_BIT_ABIS;
        for (String candidate : supported) {
            if (Arrays.asList("arm64-v8a","armeabi-v7a","x86_64","x86").contains(candidate)) { abi=candidate; break; }
        }
        if (abi == null) throw new IOException("Unsupported CPU architecture");
        File so = File.createTempFile("zu-quickjs-", ".so", c.getCodeCacheDir());
        try {
            try (InputStream in = c.getAssets().open("zu-scripts/"+abi+".so");
                 FileOutputStream out = new FileOutputStream(so)) {
                if (!so.setReadOnly()) throw new IOException("Cannot protect native library");
                byte[] b=new byte[32768]; int n;
                while ((n=in.read(b))!=-1) out.write(b,0,n);
            }
            System.load(so.getAbsolutePath());
            loaded=true;
        } finally { so.delete(); }
    }
    static void run(Context c, ScriptHost host, String source) throws IOException {
        load(c);
        byte[] error=evaluate(host,source.getBytes(StandardCharsets.UTF_8));
        if(error==null) throw new IOException("QuickJS returned no result");
        if(error.length!=0) throw new IOException(new String(error,StandardCharsets.UTF_8));
    }
    private static native byte[] evaluate(ScriptHost host, byte[] code);
}
