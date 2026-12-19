package app.hxreborn.extension.zarchiver.extras;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Environment;
import android.preference.EditTextPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceManager;
import android.view.Menu;
import android.view.MenuItem;
import android.view.SubMenu;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Hooks for ZArchiver 1.0.10 / 101035 only. No privileged shell commands. */
public final class FileManagerExtras {
    private static final String SHIZUKU = "moe.shizuku.privileged.api";
    private static final String KEY = "zu.shizuku.package";
    private static final int TRASH = 1001, TERMUX = 0x6a010001, TOOL_TRASH = 0x6a010002;
    private static final String[] GROUPS = {"file", "folder", "multiple", "overflow", "tools"};
    private static final String[] TITLES = {"File actions", "Folder actions", "Selected items", "Directory menu", "Tools menu"};
    private static final int[] CONTEXT_IDS = {1,3,5,6,7,8,9,10,11,12,18,20,22,23,TRASH,24,25,26,27,70,91,98};
    private static final String[] CONTEXT_LABELS = {"View","Open","Extract to","Extract here","Extract to folder","Compress to","Compress as ZIP","Compress as 7z","Test","Install","Open as archive","Share","Information","Delete","Trash","Copy","Cut","Paste","Rename","Add to favorites","Multi-select","Permissions"};
    private static final String[] OVERFLOW_NAMES = {"bAbout","bExit"};
    private static final String[] TOOL_NAMES = {"bCompress","bExtract","bTest","bCopy","bCut","bPast","bDelete"};

    private static SharedPreferences prefs(Context c) { return PreferenceManager.getDefaultSharedPreferences(c); }
    public static String packageName(Context c) {
        try { String s = prefs(c).getString(KEY, SHIZUKU); return validPackage(s) ? s : SHIZUKU; }
        catch(ClassCastException e){return SHIZUKU;}
    }
    private static boolean validPackage(String s) {
        return s != null && s.length() <= 255 && s.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");
    }
    public static void settings(PreferenceFragment f) {
        if (f.getPreferenceScreen() == null || f.getArguments() == null) return;
        Context c = f.getActivity();
        if (c == null) return;
        String section = f.getArguments().getString("settings");
        if ("root".equals(section)) {
            EditTextPreference p = new EditTextPreference(c);
            if(f.findPreference(KEY)!=null)return;
            p.setKey(KEY); p.setTitle("Shizuku package name"); p.setDialogTitle("Shizuku package name");
            p.setDefaultValue(SHIZUKU); p.setSummary(packageName(c));
            p.getEditText().setSingleLine(true);
            p.setOnPreferenceChangeListener((pref, value) -> {
                String s = value.toString().trim();
                if (!validPackage(s) || !s.equals(value.toString())) {
                    toast(c,"Enter a valid Android package name"); return false;
                }
                p.setSummary(s);
                return true;
            });
            f.getPreferenceScreen().addPreference(p);
        } else if ("gui".equals(section)) {
            for (int i=0;i<GROUPS.length;i++) {
                final String group=GROUPS[i], title=TITLES[i];
                if(f.findPreference("zu.menu."+group)!=null)continue;
                Preference p=new Preference(c); p.setKey("zu.menu."+group); p.setTitle(title); p.setSummary("Show, hide and reorder actions");
                p.setOnPreferenceClickListener(pref -> { editor(c,group,title); return true; });
                f.getPreferenceScreen().addPreference(p);
            }
        }
    }
    private static int res(Context c,String name) { return c.getResources().getIdentifier(name,"id",c.getPackageName()); }
    private static Map<Integer,String> choices(Context c,String group) {
        Map<Integer,String> result=new LinkedHashMap<>();
        if ("overflow".equals(group) || "tools".equals(group)) {
            String[] names="overflow".equals(group)?OVERFLOW_NAMES:TOOL_NAMES;
            String[] labels="overflow".equals(group)?new String[]{"About","Exit"}:new String[]{"Compress","Extract","Test","Copy","Cut","Paste","Delete"};
            for(int i=0;i<names.length;i++) { int id=res(c,names[i]); if(id!=0) result.put(id,labels[i]); }
            result.put("overflow".equals(group)?TERMUX:TOOL_TRASH,"overflow".equals(group)?"Open in Termux":"Trash");
        } else for(int i=0;i<CONTEXT_IDS.length;i++) result.put(CONTEXT_IDS[i],CONTEXT_LABELS[i]);
        return result;
    }
    private static List<Integer> order(Context c,String group,Map<Integer,String> defaults) {
        List<Integer> result=new ArrayList<>();
        for(String token:prefs(c).getString("zu.order."+group,"").split(",")) {
            try { int n=Integer.parseInt(token); if(defaults.containsKey(n)&&!result.contains(n))result.add(n); } catch(NumberFormatException ignored){}
        }
        for(int id:defaults.keySet()) if(!result.contains(id))result.add(id);
        return result;
    }
    private static boolean visible(Context c,String group,int id) { return !prefs(c).getBoolean("zu.hidden."+group+"."+id,false); }
    private static void editor(Context c,String group,String title) {
        Map<Integer,String> labels=choices(c,group); List<Integer> ids=order(c,group,labels);
        Map<Integer,Boolean> enabled=new LinkedHashMap<>();
        for(int id:ids) enabled.put(id,visible(c,group,id));
        LinearLayout rows=new LinearLayout(c); rows.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll=new ScrollView(c); scroll.addView(rows);
        render(c,rows,ids,labels,enabled);
        new AlertDialog.Builder(c).setTitle(title).setView(scroll)
            .setNegativeButton(android.R.string.cancel,null)
            .setNeutralButton("Reset",(d,w)->{
                SharedPreferences.Editor e=prefs(c).edit().remove("zu.order."+group);
                for(int id:labels.keySet()) e.remove("zu.hidden."+group+"."+id);
                e.apply();
            }).setPositiveButton(android.R.string.ok,(d,w)->{
                StringBuilder s=new StringBuilder(); SharedPreferences.Editor e=prefs(c).edit();
                for(int id:ids) { if(s.length()>0)s.append(','); s.append(id); e.putBoolean("zu.hidden."+group+"."+id,!enabled.get(id)); }
                e.putString("zu.order."+group,s.toString()).apply();
            }).show();
    }
    private static void render(Context c,LinearLayout rows,List<Integer> ids,Map<Integer,String> labels,Map<Integer,Boolean> enabled) {
        rows.removeAllViews();
        for(int i=0;i<ids.size();i++) {
            final int index=i,id=ids.get(i);
            LinearLayout row=new LinearLayout(c); row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            CheckBox check=new CheckBox(c); check.setText(labels.get(id)); check.setChecked(enabled.get(id));
            check.setOnCheckedChangeListener((b,on)->enabled.put(id,on));
            row.addView(check,new LinearLayout.LayoutParams(0,-2,1));
            Button up=new Button(c); up.setText("↑"); up.setContentDescription("Move up"); up.setEnabled(i>0);
            up.setOnClickListener(v->{Collections.swap(ids,index,index-1);render(c,rows,ids,labels,enabled);});
            Button down=new Button(c); down.setText("↓"); down.setContentDescription("Move down"); down.setEnabled(i+1<ids.size());
            down.setOnClickListener(v->{Collections.swap(ids,index,index+1);render(c,rows,ids,labels,enabled);});
            row.addView(up); row.addView(down); rows.addView(row);
        }
    }
    private static Object field(Object o,String name) throws Exception { return o.getClass().getField(name).get(o); }
    private static Object call(Object o,String name,Class<?>[] types,Object...args) throws Exception { return o.getClass().getMethod(name,types).invoke(o,args); }
    private static Object call(Object o,String name) throws Exception { return call(o,name,new Class<?>[0]); }
    private static Object panel(Activity a) throws Exception { return call(field(a,"h"),"c"); }
    private static File directory(Activity a) throws Exception {
        Object path=field(panel(a),"c");
        if(!"file".equals(field(path,"a")))return null;
        return (File)call(path,"toFile");
    }
    private static Object selected(Activity a) throws Exception {
        Object adapter=call(field(a,"k"),"getListAdapter");
        int[] indices=(int[])call(adapter,"d");
        if(indices==null||indices.length==0)return null;
        return call(panel(a),"a",new Class<?>[]{int[].class},indices);
    }
    private static List<File> files(Object selection) throws Exception {
        List<File> out=new ArrayList<>();
        if(selection==null)return out;
        int n=(Integer)call(selection,"h");
        for(int i=0;i<n;i++){
            Object p=call(selection,"a",new Class<?>[]{int.class},i);
            if(!"file".equals(field(p,"a")))return new ArrayList<>();
            File file=(File)call(p,"toFile"); if(file==null)return new ArrayList<>();
            out.add(file);
        }
        return out;
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    public static void contextMenu(Object builder,List items,Object panel,int[] indices) {
        try {
            Context c=(Context)field(builder,"a");
            Object selection=call(panel,"a",new Class<?>[]{int[].class},indices);
            String group=indices.length>1?"multiple":((Boolean)call(selection,"e",new Class<?>[]{int.class},0)?"folder":"file");
            List<File> files=files(selection);
            if(!files.isEmpty()&&visible(c,group,TRASH)) {
                for(Object item:new ArrayList<>(items)) if((Integer)field(item,"c")==23) {
                    Object extra=item.getClass().getConstructor(int.class,String.class,Drawable.class).newInstance(TRASH,"Trash",field(item,"b"));
                    items.add(items.indexOf(item)+1,extra);break;
                }
            }
            List<Integer> ordered=order(c,group,choices(c,group));
            Map<Object,Integer> ids=new LinkedHashMap<>();
            for(Object item:items) ids.put(item,(Integer)field(item,"c"));
            List<Object> filtered=new ArrayList<>();
            for(Object item:items) if(visible(c,group,ids.get(item)))filtered.add(item);
            if(prefs(c).contains("zu.order."+group)) Collections.sort(filtered,(x,y)->Integer.compare(rank(ordered,ids.get(x)),rank(ordered,ids.get(y))));
            items.clear();items.addAll(filtered);
        }catch(Exception ignored){}
    }
    private static int rank(List<Integer> order,int id){int i=order.indexOf(id);return i<0?Integer.MAX_VALUE:i;}
    public static boolean contextAction(Object controller,Activity activity,int id) {
        if(id!=TRASH)return false;
        if(activity!=null)try { trash(activity,files(field(controller,"d"))); }catch(Exception e){toast(activity,"Unable to access selection");}
        return true;
    }
    public static void mainMenu(Activity a,Menu m) {
        if(m==null)return;
        try {
            File dir=directory(a);
            if(dir!=null&&m.findItem(TERMUX)==null) m.add(0,TERMUX,100,"Open in Termux").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
            MenuItem term=m.findItem(TERMUX);
            if(term!=null){term.setVisible(dir!=null);term.setOnMenuItemClickListener(item->{openTermux(a);return true;});}
            reorder(a,m,"overflow");
        }catch(Exception ignored){}
    }
    public static void opened(Activity a,Menu m) {
        if(!(m instanceof SubMenu)||((SubMenu)m).getItem().getItemId()!=res(a,"bMenuTool"))return;
        try {
            MenuItem del=m.findItem(res(a,"bDelete"));
            if(del==null)return;
            if(m.findItem(TOOL_TRASH)==null)m.add(0,TOOL_TRASH,100,"Trash").setIcon(del.getIcon());
            MenuItem t=m.findItem(TOOL_TRASH);
            t.setVisible(directory(a)!=null);
            t.setEnabled(del.isEnabled() && !files(selected(a)).isEmpty());
            t.setOnMenuItemClickListener(i->{try{trash(a,files(selected(a)));}catch(Exception e){toast(a,"Unable to access selection");}return true;});
            reorder(a,m,"tools");
        }catch(Exception ignored){}
    }
    private static void reorder(Activity a,Menu m,String group) {
        Map<Integer,String> defaults=choices(a,group);
        List<Integer> ordering=order(a,group,defaults);
        // Only rebuild simple items. Preserve IDs, icons, enabled state and native handler.
        if(prefs(a).contains("zu.order."+group)) {
            Map<Integer,MenuItem> old=new LinkedHashMap<>();
            for(int id:ordering){MenuItem i=m.findItem(id);if(i!=null&&!i.hasSubMenu())old.put(id,i);}
            for(int id:old.keySet())m.removeItem(id);
            int index=0;
            for(int id:ordering){
                MenuItem i=old.get(id);if(i==null)continue;
                MenuItem n=m.add(i.getGroupId(),id,100+index++,i.getTitle()).setIcon(i.getIcon()).setEnabled(i.isEnabled()).setVisible(i.isVisible());
                n.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
                if(id==TERMUX)n.setOnMenuItemClickListener(v->{openTermux(a);return true;});
                if(id==TOOL_TRASH)n.setOnMenuItemClickListener(v->{try{trash(a,files(selected(a)));}catch(Exception e){toast(a,"Unable to access selection");}return true;});
            }
        }
        for(int id:defaults.keySet()){MenuItem i=m.findItem(id);if(i!=null&&!visible(a,group,id))i.setVisible(false);}
    }
    private static void openTermux(Activity a) {
        try {
            File dir=directory(a);if(dir==null||!dir.isDirectory()){toast(a,"Only accessible local directories are supported");return;}
            if(a.checkSelfPermission("com.termux.permission.RUN_COMMAND")!=PackageManager.PERMISSION_GRANTED){
                a.requestPermissions(new String[]{"com.termux.permission.RUN_COMMAND"},0x5a12);
                toast(a,"Grant Termux permission, then tap Open in Termux again");return;
            }
            Intent i=new Intent("com.termux.RUN_COMMAND").setClassName("com.termux","com.termux.app.RunCommandService");
            i.putExtra("com.termux.RUN_COMMAND_PATH","/data/data/com.termux/files/usr/bin/bash");
            i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS",new String[]{"-l"});
            i.putExtra("com.termux.RUN_COMMAND_WORKDIR",dir.getAbsolutePath());
            i.putExtra("com.termux.RUN_COMMAND_BACKGROUND",false);
            i.putExtra("com.termux.RUN_COMMAND_SESSION_ACTION","0");
            a.startService(i);
        }catch(Exception e){toast(a,"Termux unavailable. Enable allow-external-apps in Termux.");}
    }
    private static void trash(Activity a,List<File> selected) {
        if(selected.isEmpty()){toast(a,"No supported local files selected");return;}
        new AlertDialog.Builder(a).setTitle("Move to Trash?").setMessage("Move "+selected.size()+" item(s) to internal storage/.trashcan? No permanent deletion.")
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,(d,w)->{
                int moved=0;
                File root=Environment.getExternalStorageDirectory(), trash=new File(root,".trashcan");
                for(File source:selected)try{
                    File canonical=source.getCanonicalFile(), destRoot=trash.getCanonicalFile();
                    String src=canonical.getPath(), dst=destRoot.getPath();
                    if(!src.startsWith(root.getCanonicalPath()+"/")||src.equals(dst)||src.startsWith(dst+"/")||dst.startsWith(src+"/"))continue;
                    if(!trash.isDirectory()&&!trash.mkdir())continue;
                    if(!destRoot.equals(new File(root.getCanonicalFile(),".trashcan")))continue;
                    File bucket=new File(trash,UUID.randomUUID().toString());
                    if(!bucket.mkdir())continue;
                    File dest=new File(bucket,source.getName());
                    if(!dest.exists()&&source.renameTo(dest))moved++;else bucket.delete();
                }catch(Exception ignored){}
                toast(a,"Moved "+moved+" of "+selected.size()+" item(s). Unmoved items were kept.");
                try{call(a,"R",new Class<?>[]{int.class},8);}catch(Exception ignored){}
            }).show();
    }
    private static void toast(Context c,String message){Toast.makeText(c,message,Toast.LENGTH_LONG).show();}
}
