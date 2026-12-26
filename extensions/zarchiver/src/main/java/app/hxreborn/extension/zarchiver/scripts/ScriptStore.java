package app.hxreborn.extension.zarchiver.scripts;

import android.content.*;
import android.os.Environment;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

final class ScriptStore {
    static final String[] PERMISSIONS={"read","write","rename","delete","ui","refresh","log","sudo"};
    static final String[] LABELS={"Read / list files","Create / write files","Move / rename files","Delete files or empty folders","Show notifications","Refresh file lists","Write debug logs","Sudo — all exposed permissions"};
    static File directory() throws IOException {
        File dir=new File(Environment.getExternalStorageDirectory(),".0/zu/scripts");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create scripts directory");
        return dir.getCanonicalFile();
    }
    static SharedPreferences config(Context c){return c.getSharedPreferences("zu_scripts",Context.MODE_PRIVATE);}
    static String key(ScriptFile s){return "script:"+s.file.getName()+":";}
    static boolean approved(Context c,ScriptFile s){return s.hash.equals(config(c).getString(key(s)+"approved",""));}
    static boolean allowed(Context c,ScriptFile s,String p){
        if(!approved(c,s))return false;
        Set<String> grants=config(c).getStringSet(key(s)+"grants",Collections.emptySet());
        return grants.contains(p)||grants.contains("sudo");
    }
    static boolean enabled(Context c,ScriptFile s){return config(c).getBoolean(key(s)+"enabled",false);}
    static void save(Context c,ScriptFile s,Set<String> grants,boolean enabled){
        config(c).edit().putString(key(s)+"approved",s.hash).putStringSet(key(s)+"grants",new HashSet<>(grants)).putBoolean(key(s)+"enabled",enabled).apply();
        log(c,"APPROVED",s.file.getName()+" "+grants+" enabled="+enabled);
    }
    static List<ScriptFile> scan(Context c) throws IOException {
        File dir=directory(); List<ScriptFile> result=new ArrayList<>();
        File[] all=dir.listFiles(); if(all==null)throw new IOException("Cannot list scripts directory");
        Arrays.sort(all,Comparator.comparing(File::getName));
        for(File f:all){
            if(!f.getName().endsWith(".js")||!f.isFile())continue;
            try{
                if(!f.getCanonicalFile().equals(f.getAbsoluteFile()))throw new IOException("Symlink rejected");
                ScriptFile s=new ScriptFile(f); result.add(s);
                String key=key(s)+"seen";
                if(!s.hash.equals(config(c).getString(key,""))){
                    log(c,"DISCOVERED",f.getName()+" "+s.hash);
                    config(c).edit().putString(key,s.hash).remove(key(s)+"approved").remove(key(s)+"grants").putBoolean(key(s)+"enabled",false).apply();
                }
            }catch(Exception e){
                String k="invalid:"+f.getName(), sig=f.lastModified()+":"+f.length();
                if(!sig.equals(config(c).getString(k,""))){log(c,"INVALID",f.getName()+": "+e.getMessage());config(c).edit().putString(k,sig).apply();}
            }
        }
        return result;
    }
    static File logFile(Context c){return new File(c.getFilesDir(),"zu-scripts.log");}
    static synchronized void log(Context c,String action,String message){
        try{
            File f=logFile(c);
            if(f.length()>512*1024){File old=new File(c.getFilesDir(),"zu-scripts.previous.log");old.delete();f.renameTo(old);}
            String stamp=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX",Locale.US).format(new Date());
            String safe=String.valueOf(message).replace("\r","\\r").replace("\n","\\n");
            if(safe.length()>2048)safe=safe.substring(0,2048);
            try(FileOutputStream out=new FileOutputStream(f,true)){out.write((stamp+" "+action+" "+safe+"\n").getBytes(StandardCharsets.UTF_8));}
        }catch(Exception e){android.util.Log.e("ZuScripts","Log write failed",e);}
    }
}
