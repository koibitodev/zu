package app.hxreborn.extension.zarchiver.scripts;

import android.content.Context;
import android.os.Environment;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class ScriptHost {
    final Context c; final ScriptFile s; final String cwd; final JSONObject event;
    private int remaining=150;
    ScriptHost(Context c,ScriptFile s,String cwd,JSONObject event){this.c=c;this.s=s;this.cwd=cwd;this.event=event;}
    private void require(String permission){
        if(!ScriptStore.allowed(c,s,permission)){
            ScriptStore.log(c,"DENIED",s.name+" "+permission);
            ScriptHooks.toast(c,s.name+": "+permission+" permission required");
            throw new SecurityException("Permission required: "+permission);
        }
    }
    private File path(String name) throws IOException {
        if(name.indexOf(0)>=0)throw new IOException("Invalid path");
        File root=Environment.getExternalStorageDirectory().getCanonicalFile();
        File raw=new File(name); if(!raw.isAbsolute())raw=new File(cwd,name);
        File f=raw.getCanonicalFile(); String p=f.getPath();
        if(!p.equals(root.getPath())&&!p.startsWith(root.getPath()+"/"))throw new IOException("Path outside primary shared storage");
        String protectedDir=ScriptStore.directory().getPath();
        if(p.equals(protectedDir)||p.startsWith(protectedDir+"/"))throw new IOException("Script directory is managed only in Settings");
        return f;
    }
    private File mutation(String name) throws IOException {
        File f=path(name), root=Environment.getExternalStorageDirectory().getCanonicalFile();
        String protectedDir=ScriptStore.directory().getPath();
        if(f.equals(root)||protectedDir.startsWith(f.getPath()+"/"))throw new IOException("Protected directory");
        return f;
    }
    public byte[] rpc(byte[] method,byte[] args){
        JSONObject response=new JSONObject();
        try{
            if(--remaining<0)throw new IOException("API call limit exceeded");
            String m=new String(method,StandardCharsets.UTF_8);
            JSONArray a=new JSONArray(new String(args,StandardCharsets.UTF_8));
            Object value=call(m,a);
            response.put("ok",true).put("value",value==null?JSONObject.NULL:value);
        }catch(Exception e){try{response.put("ok",false).put("error",String.valueOf(e.getMessage()));}catch(JSONException ignored){}}
        return response.toString().getBytes(StandardCharsets.UTF_8);
    }
    private Object call(String m,JSONArray a) throws Exception {
        File f,t;
        switch(m){
            case "fs.exists": require("read");return path(a.getString(0)).exists();
            case "fs.isDirectory": require("read");return path(a.getString(0)).isDirectory();
            case "fs.readText": require("read");return new String(ScriptFile.read(path(a.getString(0)),1024*1024),StandardCharsets.UTF_8);
            case "fs.list":
                require("read");f=path(a.getString(0));String[] items=f.list();if(items==null)throw new IOException("Cannot list "+f);
                Arrays.sort(items);if(items.length>5000)throw new IOException("Too many entries");return new JSONArray(Arrays.asList(items));
            case "fs.mkdir":
                require("write");f=mutation(a.getString(0));if(!f.isDirectory()&&!f.mkdirs())throw new IOException("Cannot create "+f);return true;
            case "fs.writeText":
                require("write");f=mutation(a.getString(0));byte[] data=a.getString(1).getBytes(StandardCharsets.UTF_8);
                if(data.length>1024*1024)throw new IOException("Write exceeds 1 MiB");
                if(!a.optBoolean(2,false)&&!f.createNewFile())throw new IOException("File exists: "+f);
                try(FileOutputStream out=new FileOutputStream(f)){out.write(data);}return true;
            case "fs.rename":
                require("rename");f=mutation(a.getString(0));t=mutation(a.getString(1));
                if(!f.exists()||t.exists()||!f.renameTo(t))throw new IOException("Rename failed or destination exists");return true;
            case "fs.delete":
                require("delete");f=mutation(a.getString(0));if(!f.delete())throw new IOException("Delete failed (directory must be empty)");return true;
            case "ui.toast":require("ui");ScriptHooks.toast(c,a.getString(0));return true;
            case "za.refresh":require("refresh");ScriptHooks.refresh();return true;
            case "debug.log":require("log");ScriptStore.log(c,"SCRIPT",s.name+": "+a.getString(0));return true;
            default:throw new IOException("Unknown API: "+m);
        }
    }
    String prelude(){
        return "'use strict';\nconst event=Object.freeze("+event.toString()+");\n"+
          "const __call=(op,...args)=>{const r=JSON.parse(__zuRpc(op,JSON.stringify(args)));if(!r.ok)throw Error(r.error);return r.value;};\n"+
          "const fs=Object.freeze({exists:p=>__call('fs.exists',p),isDirectory:p=>__call('fs.isDirectory',p),list:p=>__call('fs.list',p),readText:p=>__call('fs.readText',p),mkdir:p=>__call('fs.mkdir',p),writeText:(p,t,overwrite=false)=>__call('fs.writeText',p,t,overwrite),rename:(a,b)=>__call('fs.rename',a,b),delete:p=>__call('fs.delete',p)});\n"+
          "const za=Object.freeze({cwd:()=>"+JSONObject.quote(cwd)+",refresh:()=>__call('za.refresh')});\n"+
          "const ui=Object.freeze({toast:t=>__call('ui.toast',String(t))});const debug=Object.freeze({log:t=>__call('debug.log',String(t))});\n";
    }
}
