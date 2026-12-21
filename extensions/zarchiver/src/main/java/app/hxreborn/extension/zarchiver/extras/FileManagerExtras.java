package app.hxreborn.extension.zarchiver.extras;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.IBinder;
import android.preference.CheckBoxPreference;
import android.util.Log;
import android.util.TypedValue;
import android.webkit.MimeTypeMap;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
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
    private static final String CONFIRM_TRASH = "zu.trash.confirm";
    private static final String EDITOR_EXCLUSIONS = "zu.editor.exclusions";
    private static final int TRASH = 1001, EDIT = 1002, TERMUX = 0x6a010001, TOOL_TRASH = 0x6a010002, TOOL_EDIT = 0x6a010003;
    private static final String[] GROUPS = {"file", "folder", "multiple", "tap", "overflow", "tools", "new", "add", "selection"};
    private static final String[] TITLES = {"File actions (long press)", "Folder actions (long press)", "Selected items", "File actions (single tap)", "Directory actions", "Tools menu", "New submenu", "Add submenu", "Selection submenu"};
    private static final int[] CONTEXT_IDS = {1,3,EDIT,5,6,7,8,9,10,11,12,14,15,16,18,20,22,23,TRASH,24,25,26,27,56,57,70,71,72,73,90,91,92,93,94,95,96,97,98};
    private static final String[] CONTEXT_LABELS = {"View","Open","Open Editor","Extract…","Extract here","Extract to folder","Compress…","Compress as ZIP","Compress as 7z","Test","Install","Select all","Clear selection","Invert selection","Open as archive","Share","Information","Delete","Trash","Copy","Cut","Paste","Rename","Delete from archive","Rename in archive","Add to favorites","Remove favorite","Rename favorite","Move favorite up","Settings","Multi-select","Extract to current directory","Paste here","New…","OK","Cancel","Exit","Permissions"};
    private static final String[] OVERFLOW_NAMES = {"bArchiveComment","bMenuTool","bMenuViewMode","bMultiSelect","bSearch","bMenuNew","bMenuAdd","bArchiveCommentAdd","bRemountRO","bRemountRW","bAbout","bExit"};
    private static final String[] OVERFLOW_LABELS = {"Archive comment","Tools","View mode","Multi-select","Search","New…","Add…","Add archive comment","Remount read-only","Remount read-write","About","Exit"};
    private static final String[] TOOL_NAMES = {"bCompress","bExtract","bTest","bCopy","bCut","bPast","bDelete"};
    private static final String[] TOOL_LABELS = {"Compress…","Extract…","Test","Copy","Cut","Paste","Delete"};
    private static final Set<String> BINARY_EXTENSIONS = new HashSet<>(Arrays.asList((
        "jpg jpeg jpe jfif png apng gif webp avif heic heif bmp dib ico cur tiff tif svg svgz psd xcf raw dng cr2 cr3 nef arw orf rw2 jxl " +
        "mp4 m4v mkv webm avi mov qt wmv flv f4v mpg mpeg m2v mts m2ts 3gp 3g2 vob ogv rm rmvb asf divx " +
        "mp3 wav flac aac m4a m4b ogg oga opus wma amr aiff aif alac ac3 eac3 mid midi mka au ra ape " +
        "pdf epub mobi azw azw3 djvu doc docx xls xlsx ppt pptx odt ods odp pages numbers xps oxps " +
        "zip zipx 7z rar tar gz gzip bz2 bzip2 xz zst zstd lz lz4 lzma cab ar deb rpm apk apks xapk apkm aab jar war ear iso img dmg wim esd vhd vhdx vmdk " +
        "exe dll so dylib o a lib bin dex odex vdex oat class pyc pyo wasm elf msi com sys " +
        "ttf otf woff woff2 eot fon db sqlite sqlite3 db3 mdb accdb realm kdbx keystore jks p12 pfx der " +
        "blend stl glb fbx 3ds pak unitypackage mcpack mcaddon mcworld mpp").split(" ")));

    private static SharedPreferences prefs(Context c) { return PreferenceManager.getDefaultSharedPreferences(c); }
    public static String packageName(Context c) {
        try { String s = prefs(c).getString(KEY, SHIZUKU); return validPackage(s) ? s : SHIZUKU; }
        catch(ClassCastException e){return SHIZUKU;}
    }
    private static boolean validPackage(String s) {
        return s != null && s.length() <= 255 && s.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");
    }
    // Test installation separately from binder readiness. Never grant permissions or fake a binder.
    public static boolean shizukuAvailable(Context c) {
        if(c==null)return false;
        try {
            PackageInfo info=c.getPackageManager().getPackageInfo(packageName(c),0);
            if(info.versionCode>=502)return true;
        } catch(PackageManager.NameNotFoundException ignored) {
        } catch(Exception e){Log.w("ZuExtras","Shizuku package lookup failed",e);}
        return binderReady();
    }
    private static boolean binderReady() {
        try {
            Field f=Class.forName("y.a").getField("a");
            IBinder binder=(IBinder)f.get(null);
            return binder!=null && binder.pingBinder();
        }catch(Exception e){return false;}
    }
    private static boolean shizukuAuthorized() {
        try {
            return binderReady() && Class.forName("y.a").getField("c").getBoolean(null);
        } catch(Exception e) { return false; }
    }

    // Change ONLY the color attribute selected by the stock header renderer.
    // Never change the actual directory access mode, root flags or permissions.
    public static int headerAttribute(Activity a, int stock) {
        if (stock != 0x7f030000 || !"ru.zdevs.zarchiver.ZArchiver".equals(a.getClass().getName())) return stock;
        try {
            Object p = panel(a);
            if (p == null) return stock;
            File folder = localPath(field(p,"c"));
            if (folder == null) return stock;
            String path = folder.getCanonicalPath();
            String root = Environment.getExternalStorageDirectory().getCanonicalPath();
            String data = root + "/Android/data", obb = root + "/Android/obb";
            if (!(path.equals(data) || path.startsWith(data+"/") || path.equals(obb) || path.startsWith(obb+"/"))) return stock;
            // Actual direct access or a live, authorized Shizuku connection; installation alone is insufficient.
            if ((folder.canRead() && folder.canWrite()) || shizukuAuthorized()) return 0x7f030008;
        } catch(Exception ignored) {}
        return stock;
    }
    private static String shizukuStatus(Context c) {
        return (!shizukuAvailable(c)?"Manager not found: "+packageName(c):
            shizukuAuthorized()?"Shizuku connected and authorized":binderReady()?"Shizuku connected; authorize ZArchiver":"Manager found; start Shizuku and authorize ZArchiver");
    }
    private static void log(String message,Exception e){Log.w("ZuExtras",message,e);}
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
                // Clear the native negative cache; enabling root again will use the new package.
                try { Class.forName("n0.e").getField("k").setByte(null,(byte)0); } catch(Exception ignored){}
                return true;
            });
            f.getPreferenceScreen().addPreference(p);
            Preference status=new Preference(c); status.setTitle("Shizuku connection status"); status.setSummary(shizukuStatus(c));
            status.setOnPreferenceClickListener(pref->{status.setSummary(shizukuStatus(c)); return true;});
            f.getPreferenceScreen().addPreference(status);
        } else if ("gui".equals(section)) {
            if(f.findPreference(CONFIRM_TRASH)==null){
                CheckBoxPreference confirm=new CheckBoxPreference(c);
                confirm.setKey(CONFIRM_TRASH);confirm.setTitle("Confirm before moving to Trash");
                confirm.setDefaultValue(false);confirm.setSummary("Ask before moving selected files to .trashcan");
                f.getPreferenceScreen().addPreference(confirm);
            }
            if(f.findPreference(EDITOR_EXCLUSIONS)==null){
                EditTextPreference excluded=new EditTextPreference(c);
                excluded.setKey(EDITOR_EXCLUSIONS);excluded.setTitle("Editor excluded extensions");
                excluded.setDialogTitle("Editor excluded extensions");
                excluded.setDefaultValue("");excluded.getEditText().setSingleLine(true);
                excluded.setSummary("Space-separated extensions, e.g. enc kbdx");
                excluded.setOnPreferenceChangeListener((pref,value)->{
                    String v=value.toString().trim();
                    if(v.length()>2048){toast(c,"Extension list is too long");return false;}
                    return true;
                });
                f.getPreferenceScreen().addPreference(excluded);
            }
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
        String[] names=null, labels=null;
        switch(group) {
            case "overflow": names=OVERFLOW_NAMES; labels=OVERFLOW_LABELS; break;
            case "tools": names=TOOL_NAMES; labels=TOOL_LABELS; break;
            case "new": names=new String[]{"bNewFolder","bNewArchive","bNewFile"}; labels=new String[]{"New folder","New archive","New file"}; break;
            case "add": names=new String[]{"bAddFile","bAddFolder"}; labels=new String[]{"Add files","Add folder"}; break;
            case "selection": names=new String[]{"bSelectAll","bSelectInvert","bSelectClear"}; labels=new String[]{"Select all","Invert selection","Clear selection"}; break;
        }
        if(names!=null) {
            for(int i=0;i<names.length;i++) {int id=res(c,names[i]);if(id!=0)result.put(id,labels[i]);}
            if("overflow".equals(group))result.put(TERMUX,"Open in Termux");
            if("tools".equals(group)){result.put(TOOL_TRASH,"Trash");result.put(TOOL_EDIT,"Open Editor");}
        } else {
            for(int i=0;i<CONTEXT_IDS.length;i++)result.put(CONTEXT_IDS[i],CONTEXT_LABELS[i]);
        }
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
    private static Object field(Object o,String name) throws Exception {
        Field f=o.getClass().getField(name); f.setAccessible(true); return f.get(o);
    }
    private static Object call(Object o,String name,Class<?>[] types,Object...args) throws Exception {
        Method m=o.getClass().getMethod(name,types);m.setAccessible(true);return m.invoke(o,args);
    }
    private static Object call(Object o,String name) throws Exception { return call(o,name,new Class<?>[0]); }
    private static Object panel(Activity a) throws Exception { return call(field(a,"h"),"c"); }
    private static File localPath(Object path) throws Exception {
        String scheme=(String)field(path,"a");
        if("file".equals(scheme)||"root".equals(scheme))return (File)call(path,"toFile");
        if("saf".equals(scheme)){
            String raw=(String)field(path,"c");
            // Only a mapped primary-storage SAF path can be translated to an actual filesystem path.
            if(raw.startsWith("/SAF/")){
                String decoded=Uri.decode(raw.substring(5));
                if(decoded.startsWith("primary:")){
                    String relative=decoded.substring("primary:".length());
                    while(relative.startsWith("/"))relative=relative.substring(1);
                    File root=Environment.getExternalStorageDirectory().getCanonicalFile();
                    File file=new File(root,relative).getCanonicalFile();
                    if(file.equals(root)||file.getPath().startsWith(root.getPath()+"/"))return file;
                }
            }
        }
        return null;
    }
    private static File directory(Activity a) throws Exception {return localPath(field(panel(a),"c"));}
    private static Object selected(Activity a) throws Exception {
        Object adapter=call(field(a,"k"),"getListAdapter");
        if(adapter==null)return null;
        int[] indices=(int[])call(adapter,"d");
        if(indices==null||indices.length==0)return null;
        // Select the panel belonging to the adapter, including dual-panel mode.
        Object controller=field(a,"h");
        Object[] panels=(Object[])field(controller,"f");
        int index=(Integer)field(adapter,"g");
        return call(panels[index],"a",new Class<?>[]{int[].class},indices);
    }
    private static List<File> files(Object selection) throws Exception {
        List<File> out=new ArrayList<>();
        if(selection==null)return out;
        int n=(Integer)call(selection,"h");
        for(int i=0;i<n;i++){
            File file=localPath(call(selection,"a",new Class<?>[]{int.class},i));
            if(file==null)return new ArrayList<>();
            out.add(file);
        }
        return out;
    }
    private static boolean trashAllowed(List<File> files) {
        if(files.isEmpty())return false;
        try {
            File root=Environment.getExternalStorageDirectory().getCanonicalFile();
            String base=root.getPath()+"/", trash=base+".trashcan";
            for(File file:files){
                String path=file.getCanonicalPath();
                if(!path.startsWith(base)||path.equals(trash)||path.startsWith(trash+"/")||
                    trash.startsWith(path+"/")||file.getParentFile()==null||!file.getParentFile().canWrite())return false;
            }
            return true;
        }catch(Exception e){return false;}
    }
    private static boolean editorAllowed(Context c,String name) {
        int dot=name.lastIndexOf('.');
        String ext=dot<0?"":name.substring(dot+1).toLowerCase(Locale.ROOT);
        if(BINARY_EXTENSIONS.contains(ext))return false;
        String mime="ts".equals(ext)?null:MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        if(mime!=null&&(mime.startsWith("image/")||mime.startsWith("audio/")||mime.startsWith("video/")))return false;
        for(String token:prefs(c).getString(EDITOR_EXCLUSIONS,"").toLowerCase(Locale.ROOT).split("\\s+")){
            while(token.startsWith("."))token=token.substring(1);
            if(!token.isEmpty()&&ext.equals(token))return false;
        }
        return true;
    }
    private static Uri editorUri(Context c,Object selection) throws Exception {
        if(selection==null||(Integer)call(selection,"h")!=1||(Boolean)call(selection,"e",new Class<?>[]{int.class},0))return null;
        String name=(String)call(selection,"b",new Class<?>[]{int.class},0);
        if(!editorAllowed(c,name))return null;
        Object path=call(selection,"a",new Class<?>[]{int.class},0);
        String scheme=(String)field(path,"a");
        if("saf".equals(scheme)) {
            return (Uri)Class.forName("ru.zdevs.zarchiver.io.SAF").getMethod("l",int.class,String.class).invoke(null,0,field(path,"c"));
        }
        if("file".equals(scheme)||"root".equals(scheme)){
            File file=localPath(path);if(file!=null)return Uri.fromFile(file);
        }
        return null;
    }
    private static void openEditor(Activity a,Object selection){
        try {
            Uri uri=editorUri(a,selection);
            if(uri==null){toast(a,"This item is not supported by Open Editor");return;}
            Intent i=new Intent(Intent.ACTION_EDIT).setClassName(a.getPackageName(),"ru.zdevs.zarchiver.ZTextEditor");
            i.setDataAndType(uri,"text/plain");
            if("content".equals(uri.getScheme()))i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            a.startActivity(i);
        }catch(Exception e){log("Unable to open editor",e);toast(a,"Unable to open text editor");}
    }
    private static Drawable icon(Context c,String name) {
        int id=c.getResources().getIdentifier(name,"drawable",c.getPackageName());
        if(id==0)return null;
        try { return c.getDrawable(id); } catch(Exception e){log("Unable to load menu icon "+name,e);return null;}
    }
    // Native framework menus sometimes suppress optional icons. Enable them before
    // presentation, including subclasses used by submenus; fail safely on OEM restrictions.
    private static void showIcons(Menu m) {
        for(Class<?> cls=m.getClass();cls!=null;cls=cls.getSuperclass()){
            try {
                Method method=cls.getDeclaredMethod("setOptionalIconsVisible",boolean.class);
                method.setAccessible(true);method.invoke(m,true);break;
            }catch(NoSuchMethodException ignored){}catch(Exception e){break;}
        }
    }
    private static boolean containsAction(List<?> items,int id) throws Exception {
        for(Object item:items)if((Integer)field(item,"c")==id)return true;
        return false;
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    public static void contextMenu(Object builder,List items,Object panel,int[] indices,int flags) {
        try {
            Context c=(Context)field(builder,"a");
            Context iconContext=(Context)field(builder,"b");
            if(indices==null||indices.length==0)return;
            Object selection=call(panel,"a",new Class<?>[]{int[].class},indices);
            String group=indices.length>1?"multiple":(flags&1)==0?"tap":((Boolean)call(selection,"e",new Class<?>[]{int.class},0)?"folder":"file");
            if(!items.isEmpty()){
                Class<?> type=items.get(0).getClass();
                if(trashAllowed(files(selection))&&containsAction(items,23)&&visible(c,group,TRASH)) {
                    for(Object item:new ArrayList<>(items))if((Integer)field(item,"c")==23){
                        Object extra=type.getConstructor(int.class,String.class,Drawable.class).newInstance(TRASH,"Trash",icon(iconContext,"ic_move_to_trash"));
                        items.add(items.indexOf(item)+1,extra);break;
                    }
                }
                if(editorUri(c,selection)!=null&&visible(c,group,EDIT)){
                    Object extra=type.getConstructor(int.class,String.class,Drawable.class).newInstance(EDIT,"Open Editor",icon(iconContext,"ic_open_editor"));
                    int insert=0;
                    while(insert<items.size()&&((Integer)field(items.get(insert),"c")==1||(Integer)field(items.get(insert),"c")==3))insert++;
                    items.add(insert,extra);
                }
            }
            filterContext(c,items,group);
        }catch(Exception e){log("Unable to customize context menu",e);}
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private static void filterContext(Context c,List items,String group) throws Exception {
        List<Integer> ordered=order(c,group,choices(c,group));
        Map<Object,Integer> ids=new LinkedHashMap<>();
        List<Object> filtered=new ArrayList<>();
        for(Object item:items){int id=(Integer)field(item,"c");ids.put(item,id);if(visible(c,group,id))filtered.add(item);}
        if(prefs(c).contains("zu.order."+group))Collections.sort(filtered,(x,y)->Integer.compare(rank(ordered,ids.get(x)),rank(ordered,ids.get(y))));
        items.clear();items.addAll(filtered);
    }
    private static int rank(List<Integer> order,int id){int i=order.indexOf(id);return i<0?Integer.MAX_VALUE:i;}
    public static boolean contextAction(Object controller,Activity activity,int id) {
        if(id!=TRASH&&id!=EDIT)return false;
        if(activity!=null)try {
            Object selection=field(controller,"d");
            if(id==TRASH)trash(activity,files(selection));else openEditor(activity,selection);
        }catch(Exception e){log("Unable to access selection",e);toast(activity,"Unable to access selection");}
        return true;
    }

    // Install actions even if directory lookup fails at menu-creation time. Resolve the current location on click.
    public static void mainMenu(Activity a,Menu m) {
        if(m==null)return;
        try{
            if(m.findItem(TERMUX)==null)m.add(0,TERMUX,100,"Open in Termux").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
            MenuItem term=m.findItem(TERMUX);
            term.setVisible(visible(a,"overflow",TERMUX));
            term.setIcon(icon(a,"ic_open_in_termux"));
            showIcons(m);
            term.setOnMenuItemClickListener(item->{openTermux(a);return true;});
            MenuItem tools=m.findItem(res(a,"bMenuTool"));
            if(tools!=null&&tools.hasSubMenu()){
                SubMenu sub=tools.getSubMenu();
                ensureTools(a,sub);
                reorder(a,sub,"tools",false);
            }
            configureSubmenu(a,m,"bMenuNew","new");
            configureSubmenu(a,m,"bMenuAdd","add");
            configureSubmenu(a,m,"bMenuSelect","selection");
            reorder(a,m,"overflow",true);
        }catch(Exception e){log("Unable to customize directory menu",e);}
    }
    private static void configureSubmenu(Activity a,Menu m,String item,String group){
        MenuItem parent=m.findItem(res(a,item));
        if(parent!=null&&parent.hasSubMenu())reorder(a,parent.getSubMenu(),group,false);
    }
    private static void ensureTools(Activity a,Menu m){
        showIcons(m);
        if(m.findItem(TOOL_TRASH)==null)m.add(0,TOOL_TRASH,100,"Trash").setIcon(icon(a,"ic_move_to_trash"));
        if(m.findItem(TOOL_EDIT)==null)m.add(0,TOOL_EDIT,101,"Open Editor").setIcon(icon(a,"ic_open_editor"));
        MenuItem trash=m.findItem(TOOL_TRASH),edit=m.findItem(TOOL_EDIT);
        trash.setOnMenuItemClickListener(i->menuAction(a,TOOL_TRASH));
        edit.setOnMenuItemClickListener(i->menuAction(a,TOOL_EDIT));
        try{
            Object selection=selected(a);
            trash.setVisible(visible(a,"tools",TOOL_TRASH)&&trashAllowed(files(selection)));
            edit.setVisible(visible(a,"tools",TOOL_EDIT)&&editorUri(a,selection)!=null);
            MenuItem del=m.findItem(res(a,"bDelete"));
            trash.setEnabled(del!=null&&del.isEnabled());
        }catch(Exception e){trash.setVisible(false);edit.setVisible(false);log("Unable to resolve tool selection",e);}
    }
    public static void opened(Activity a,Menu m) {
        if(m==null)return;
        try{
            showIcons(m);
            if(m instanceof SubMenu && ((SubMenu)m).getItem().getItemId()==res(a,"bMenuTool"))ensureTools(a,m);
            else {
                MenuItem term=m.findItem(TERMUX);
                if(term!=null)term.setVisible(visible(a,"overflow",TERMUX));
                MenuItem tools=m.findItem(res(a,"bMenuTool"));
                if(tools!=null&&tools.hasSubMenu())ensureTools(a,tools.getSubMenu());
            }
        }catch(Exception e){log("Unable to update menu",e);}
    }
    public static boolean menuAction(Activity a,int id){
        if(id==TERMUX){openTermux(a);return true;}
        if(id!=TOOL_TRASH&&id!=TOOL_EDIT)return false;
        try{Object selection=selected(a);if(id==TOOL_TRASH)trash(a,files(selection));else openEditor(a,selection);}
        catch(Exception e){log("Unable to access tool selection",e);toast(a,"Unable to access selection");}
        return true;
    }
    private static int actionFlags(Context c,int id){
        if(id==res(c,"bMenuTool")||id==res(c,"bMenuViewMode")||id==res(c,"bArchiveComment")||
           id==res(c,"bOk")||id==res(c,"bCreateArchive")||id==res(c,"bMenuSelect")||id==res(c,"bSelectPath")||id==res(c,"bPast"))return MenuItem.SHOW_AS_ACTION_ALWAYS;
        if(id==res(c,"bMultiSelect")||id==res(c,"bSearch")||id==res(c,"bMenuNew")||
           id==res(c,"bMenuAdd")||id==res(c,"bArchiveCommentAdd")||id==res(c,"bRemountRO")||
           id==res(c,"bRemountRW")||id==res(c,"bSettings"))return MenuItem.SHOW_AS_ACTION_IF_ROOM;
        return MenuItem.SHOW_AS_ACTION_NEVER;
    }
    private static List<MenuItem> snapshot(Menu m){
        List<MenuItem> items=new ArrayList<>();
        for(int i=0;i<m.size();i++)items.add(m.getItem(i));
        return items;
    }
    private static void copyItem(Activity a,Menu target,MenuItem old,int index,boolean top){
        MenuItem item;
        if(old.hasSubMenu()){
            SubMenu sub=target.addSubMenu(old.getGroupId(),old.getItemId(),index,old.getTitle());
            List<MenuItem> children=snapshot(old.getSubMenu());
            for(int i=0;i<children.size();i++)copyItem(a,sub,children.get(i),i,false);
            item=sub.getItem();
        }else item=target.add(old.getGroupId(),old.getItemId(),index,old.getTitle());
        item.setIcon(old.getIcon()).setVisible(old.isVisible()).setEnabled(old.isEnabled()).setCheckable(old.isCheckable()).setChecked(old.isChecked());
        if(top)item.setShowAsAction(actionFlags(a,item.getItemId()));
        int id=item.getItemId();
        if(id==TERMUX||id==TOOL_TRASH||id==TOOL_EDIT)item.setOnMenuItemClickListener(v->menuAction(a,id));
    }
    private static void reorder(Activity a,Menu m,String group,boolean top) {
        Map<Integer,String> defaults=choices(a,group);
        List<Integer> ordering=order(a,group,defaults);
        List<MenuItem> items=snapshot(m);
        if(prefs(a).contains("zu.order."+group)) {
            // Keep every stock item (including duplicate IDs and hidden nested items) so
            // subsequent native findItem calls keep working. Never rebuild at submenu open time.
            Collections.sort(items,(x,y)->Integer.compare(rank(ordering,x.getItemId()),rank(ordering,y.getItemId())));
            m.clear();
            for(int i=0;i<items.size();i++)copyItem(a,m,items.get(i),i,top);
        }
        for(MenuItem i:snapshot(m))if(defaults.containsKey(i.getItemId())&&!visible(a,group,i.getItemId()))i.setVisible(false);
    }
    private static void openTermux(Activity a) {
        try {
            File dir=directory(a);if(dir==null || !dir.isAbsolute()){toast(a,"Only accessible local directories are supported");return;}
            if(a.checkSelfPermission("com.termux.permission.RUN_COMMAND")!=PackageManager.PERMISSION_GRANTED){
                a.requestPermissions(new String[]{"com.termux.permission.RUN_COMMAND"},0x5a12);
                toast(a,"Grant Termux permission, then tap Open in Termux again");return;
            }
            Intent i=new Intent("com.termux.RUN_COMMAND").setClassName("com.termux","com.termux.app.RunCommandService");
            i.putExtra("com.termux.RUN_COMMAND_PATH","/data/data/com.termux/files/usr/bin/bash");
            i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS",new String[]{"-i"});
            i.putExtra("com.termux.RUN_COMMAND_WORKDIR",dir.getAbsolutePath());
            i.putExtra("com.termux.RUN_COMMAND_BACKGROUND",false);
            i.putExtra("com.termux.RUN_COMMAND_SESSION_ACTION","0");
            a.startService(i);
        }catch(Exception e){toast(a,"Termux unavailable. Enable allow-external-apps in Termux.");}
    }
    private static void trash(Activity a,List<File> selected) {
        if(selected.isEmpty()){toast(a,"No supported local files selected");return;}
        List<File> snapshot=new ArrayList<>(selected);
        if(!prefs(a).getBoolean(CONFIRM_TRASH,false)){moveToTrash(a,snapshot);return;}
        new AlertDialog.Builder(a).setTitle("Move to Trash?")
            .setMessage("Move "+snapshot.size()+" item(s) to internal storage/.trashcan? No permanent deletion.")
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(android.R.string.ok,(d,w)->moveToTrash(a,snapshot)).show();
    }
    private static File newTrashBucket(File trash) throws java.io.IOException {
        for(int i=0;i<128;i++){
            File bucket=new File(trash,UUID.randomUUID().toString().substring(0,6));
            if(bucket.mkdir())return bucket;
        }
        throw new java.io.IOException("Unable to allocate a Trash folder");
    }
    private static boolean occupied(File file) throws android.system.ErrnoException {
        try{android.system.Os.lstat(file.getAbsolutePath());return true;}
        catch(android.system.ErrnoException e){if(e.errno==android.system.OsConstants.ENOENT)return false;throw e;}
    }
    private static void moveToTrash(Activity a,List<File> selected){
        new Thread(()->{
            int moved=0;
            Set<File> changedDirs=new HashSet<>();
            File root=Environment.getExternalStorageDirectory(),trash=new File(root,".trashcan");
            synchronized(FileManagerExtras.class){
                File bucket=null;
                try{
                    File canonicalRoot=root.getCanonicalFile();
                    if(!trash.isDirectory()){
                        if(!trash.mkdir())throw new java.io.IOException("Unable to create Trash");
                        changedDirs.add(canonicalRoot);
                    }
                    File destRoot=trash.getCanonicalFile();
                    if(!destRoot.equals(new File(canonicalRoot,".trashcan")))throw new java.io.IOException("Invalid Trash path");
                    if(selected.size()>1)bucket=newTrashBucket(trash);
                    for(File source:selected)try{
                        File canonical=source.getCanonicalFile();
                        String src=canonical.getPath(),dst=destRoot.getPath();
                        if(!src.startsWith(canonicalRoot.getPath()+"/")||src.equals(dst)||src.startsWith(dst+"/")||dst.startsWith(src+"/"))continue;
                        File direct=new File(trash,source.getName());
                        if(bucket==null&&occupied(direct))bucket=newTrashBucket(trash);
                        File dest=bucket==null?direct:new File(bucket,source.getName());
                        for(int n=2;bucket!=null&&occupied(dest);n++)dest=new File(bucket,source.getName()+" ("+n+")");
                        if(android.os.Build.VERSION.SDK_INT>=26){
                            java.nio.file.Files.move(source.toPath(),dest.toPath());
                        }else if(occupied(dest)||!source.renameTo(dest))continue;
                        moved++;
                        changedDirs.add(source.getParentFile().getCanonicalFile());
                        changedDirs.add(destRoot);
                        if(bucket!=null)changedDirs.add(bucket.getCanonicalFile());
                    }catch(Exception e){log("Trash move failed",e);}
                }catch(Exception e){log("Trash setup failed",e);}
                finally{if(bucket!=null&&moved==0)bucket.delete();}
            }
            final int count=moved;
            a.runOnUiThread(()->{
                if(a.isFinishing()||a.isDestroyed())return;
                int failed=selected.size()-count;
                if(failed>0)toast(a,"Could not move "+failed+" item(s) to Trash. Unmoved originals were kept.");
                if(!changedDirs.isEmpty())refreshAfterTrash(a,changedDirs);
            });
        },"zu-trash").start();
    }
    private static void refreshAfterTrash(Activity a,Set<File> changedDirs){
        // Match the native file-operation completion callback (ZArchiver.T).
        // R(8), used previously, refreshes plugin/favorite state, not directory listings.
        try{
            Object[] panels=(Object[])field(field(a,"h"),"f");
            for(int index=0;index<panels.length;index++){
                Object p=panels[index];
                if(p==null)continue;
                try{
                    File path=localPath(field(p,"c"));
                    if(path==null)continue;
                    File current=path.getCanonicalFile();
                    boolean affected=changedDirs.contains(current);
                    if(!affected&&(Boolean)call(p,"i")){
                        // Search results may include files from nested directories.
                        String prefix=current.getPath();
                        if(!prefix.endsWith("/"))prefix+="/";
                        for(File changed:changedDirs)if(changed.getPath().startsWith(prefix)){affected=true;break;}
                    }
                    if(affected)call(a,"T",new Class<?>[]{int.class,boolean.class,boolean.class,boolean.class},index,true,true,false);
                }catch(Exception e){log("Unable to refresh affected panel "+index,e);}
            }
        }catch(Exception e){log("Unable to refresh file list",e);}
        a.invalidateOptionsMenu();
    }
    private static void toast(Context c,String message){Toast.makeText(c,message,Toast.LENGTH_LONG).show();}
}

