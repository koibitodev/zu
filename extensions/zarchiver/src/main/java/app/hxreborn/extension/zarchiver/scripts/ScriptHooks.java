package app.hxreborn.extension.zarchiver.scripts;

import android.app.*;
import android.content.*;
import android.os.*;
import android.preference.*;
import android.view.*;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.File;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;

public final class ScriptHooks {
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ThreadPoolExecutor WORK=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(32),new ThreadPoolExecutor.AbortPolicy());
    private static WeakReference<Activity> activity=new WeakReference<>(null);
    private static FileObserver observer;
    private static volatile String directory="";
    private static volatile boolean running;
    private static final int MENU=0x6a030001;
    static void toast(Context c,String text){MAIN.post(()->Toast.makeText(c.getApplicationContext(),text,Toast.LENGTH_SHORT).show());}
    static void submit(Context c,Runnable r){try{WORK.execute(r);}catch(RejectedExecutionException e){ScriptStore.log(c,"QUEUE_FULL","Event dropped");}}
    static JSONObject event(String type,String path,String cwd){
        JSONObject e=new JSONObject();try{e.put("type",type).put("path",path).put("directory",cwd).put("name",new File(path).getName());}catch(Exception ignored){}return e;
    }
    static void run(Context c,ScriptFile s,String cwd,JSONObject e,boolean manual){
        try { if(!new ScriptFile(s.file).hash.equals(s.hash)) { ScriptStore.scan(c); toast(c,"Script changed; approve it again"); return; } } catch(Exception ex){ScriptStore.log(c,"FAILED",ex.toString());return;}
        if(!ScriptStore.approved(c,s)){
            ScriptStore.log(c,"PENDING",s.name);toast(c,"Go to Settings > Scripts to customize permissions");return;
        }
        if(!manual&&!ScriptStore.enabled(c,s))return;
        running=true;
        try{
            ScriptStore.log(c,"RUN",s.name+" "+e.optString("type"));
            ScriptHost h=new ScriptHost(c,s,cwd,e);
            ScriptEngine.run(c,h,h.prelude()+s.source);
            ScriptStore.log(c,"SUCCESS",s.name);
        }catch(Exception|LinkageError ex){ScriptStore.log(c,"FAILED",s.name+" "+ex);toast(c,s.name+": "+ex.getMessage());}
        finally{running=false;}
    }
    private static void trigger(Context c,String type,String path,String cwd){
        submit(c,()->{try{for(ScriptFile s:ScriptStore.scan(c))if(s.triggers.contains(type))run(c,s,cwd,event(type,path,cwd),false);}
            catch(Exception ex){ScriptStore.log(c,"SCAN_FAILED",ex.toString());}});
    }
    public static void settings(PreferenceFragment f){
        try{
            if(f.getPreferenceScreen()==null||f.getActivity()==null||f.findPreference("zu.scripts")!=null)return;
            Preference p=new Preference(f.getActivity());p.setKey("zu.scripts");p.setTitle("Scripts");p.setSummary("Manage QuickJS scripts, permissions and debug logs");
            p.setOnPreferenceClickListener(pref->{open(f.getActivity());return true;});f.getPreferenceScreen().addPreference(p);
        }catch(Exception e){android.util.Log.w("ZuScripts","Settings hook",e);}
    }
    static String currentDirectory(){return directory.isEmpty()?Environment.getExternalStorageDirectory().getPath():directory;}
    static void open(Activity a){a.startActivity(new Intent(a,ScriptActivity.class));}
    public static void menu(Activity a,Menu m){
        if(m.findItem(MENU)==null)m.add(0,MENU,999,"Run script").setOnMenuItemClickListener(item->{choose(a);return true;});
    }
    private static void choose(Activity a){
        update(a);
        try{
            List<ScriptFile> scripts=ScriptStore.scan(a);String[] labels=new String[scripts.size()];
            for(int i=0;i<labels.length;i++)labels[i]=scripts.get(i).name;
            if(labels.length==0){toast(a,"No valid scripts. Open Settings > Scripts");return;}
            final String cwd=directory.isEmpty()?Environment.getExternalStorageDirectory().getPath():directory;
            new AlertDialog.Builder(a).setTitle("Run script").setItems(labels,(d,i)->submit(a.getApplicationContext(),()->run(a.getApplicationContext(),scripts.get(i),cwd,event("manual",cwd,cwd),true))).setNegativeButton("Cancel",null).show();
        }catch(Exception e){toast(a,e.getMessage());}
    }
    private static Object field(Object o,String f)throws Exception{return o.getClass().getField(f).get(o);}
    private static Object call(Object o,String m)throws Exception{return o.getClass().getMethod(m).invoke(o);}
    public static void changed(Activity a){MAIN.post(()->update(a));}
    private static void update(Activity a){
        try{
            activity=new WeakReference<>(a);
            Object panel=call(field(a,"h"),"c"), path=field(panel,"c");
            String scheme=(String)field(path,"a");String next="";
            if("file".equals(scheme)||"root".equals(scheme)){
                File f=((File)call(path,"toFile")).getCanonicalFile();
                File root=Environment.getExternalStorageDirectory().getCanonicalFile();
                if(f.isDirectory()&&(f.equals(root)||f.getPath().startsWith(root.getPath()+"/")))next=f.getPath();
            }
            if(next.equals(directory))return;
            if(observer!=null){observer.stopWatching();observer=null;}
            directory=next;if(next.isEmpty())return;
            final String cwd=next; Context c=a.getApplicationContext();
            observer=new FileObserver(cwd,FileObserver.CREATE|FileObserver.MOVED_TO|FileObserver.DELETE){
                @Override public void onEvent(int event,String name){
                    if(name==null||running)return;
                    boolean dir=(event&0x40000000)!=0 || new File(cwd,name).isDirectory();
                    String type=(event&FileObserver.DELETE)!=0?(dir?"onDirectoryDelete":"onFileDelete"):(dir?"onDirectoryCreate":"onFileCreate");
                    trigger(c,type,new File(cwd,name).getPath(),cwd);
                }
            };observer.startWatching();
            trigger(c,"onDirectoryOpen",cwd,cwd);
        }catch(Exception e){android.util.Log.w("ZuScripts","Directory observer",e);}
    }
    static void refresh(){
        MAIN.post(()->{Activity a=activity.get();if(a==null||a.isFinishing())return;
            try{Object[] panels=(Object[])field(field(a,"h"),"f");
                for(int i=0;i<panels.length;i++)if(panels[i]!=null)a.getClass().getMethod("T",int.class,boolean.class,boolean.class,boolean.class).invoke(a,i,true,true,false);
            }catch(Exception e){ScriptStore.log(a,"REFRESH_FAILED",e.toString());}});
    }
}
