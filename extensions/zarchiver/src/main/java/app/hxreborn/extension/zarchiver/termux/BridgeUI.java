package app.hxreborn.extension.zarchiver.termux;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;
import java.util.List;
import java.util.Locale;

public final class BridgeUI {
    private static final int PROPERTIES=10401, FAVORITE=10402, TERMINAL=10403, LINK=10404;
    private static final String MARKER="termux-bridge:";
    private static Object field(Object o,String name) throws Exception { return o.getClass().getField(name).get(o); }
    private static Object call(Object o,String name,Class<?>[] types,Object... values) throws Exception { return o.getClass().getMethod(name,types).invoke(o,values); }
    private static Object call(Object o,String name) throws Exception { return call(o,name,new Class<?>[0]); }
    private static Uri path(Object o) throws Exception {
        if(!BridgeClient.ours((String)field(o,"b"))) return null;
        return new Uri.Builder().scheme("content").authority(BridgeClient.AUTHORITY).fragment("termux").path((String)field(o,"c")).build();
    }
    private static Uri selection(Object selected) throws Exception {
        if(selected==null || (Integer)call(selected,"h")!=1) return null;
        return path(call(selected,"a",new Class<?>[]{int.class},0));
    }
    public static boolean restoreFavorite(Object object,String raw) {
        if(raw==null || !raw.startsWith(MARKER)) return false;
        try {
            String path=Uri.decode(raw.substring(MARKER.length()));
            if(!path.equals("/home") && !path.equals("/usr") && !path.startsWith("/home/") && !path.startsWith("/usr/")) return false;
            object.getClass().getField("a").set(object,"plugin");
            object.getClass().getField("b").set(object,BridgeClient.AUTHORITY);
            object.getClass().getField("c").set(object,path);
            object.getClass().getField("d").set(object,null);
            object.getClass().getField("e").set(object,"termux");
            object.getClass().getField("f").setInt(object,0);
            return true;
        } catch(Exception e) { throw new IllegalStateException(e); }
    }
    public static String serializePath(Object object) {
        try {
            Uri uri=path(object);
            if(uri!=null) return MARKER+Uri.encode(uri.getPath());
            return (String)call(object,"r");
        } catch(Exception e) { throw new IllegalStateException(e); }
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    public static void menu(Object builder,List items,Object panel,int[] indices) {
        try {
            if(indices==null || indices.length!=1) return;
            Object selected=call(panel,"a",new Class<?>[]{int[].class},indices);
            Uri uri=selection(selected);
            if(uri==null || "/".equals(uri.getPath())) return;
            Context context=(Context)field(builder,"a");
            boolean dir=(Boolean)call(selected,"e",new Class<?>[]{int.class},0);
            Class<?> item=Class.forName("b0.h");
            java.lang.reflect.Constructor<?> ctor=item.getConstructor(int.class,String.class,Drawable.class);
            items.add(ctor.newInstance(PROPERTIES,"Linux permissions",context.getDrawable(android.R.drawable.ic_menu_info_details)));
            if(dir) {
                items.add(ctor.newInstance(FAVORITE,"Add Termux favorite",context.getDrawable(android.R.drawable.btn_star_big_off)));
                items.add(ctor.newInstance(TERMINAL,"Open terminal here",context.getDrawable(android.R.drawable.ic_menu_directions)));
                items.add(ctor.newInstance(LINK,"Create symbolic link",context.getDrawable(android.R.drawable.ic_menu_add)));
            }
        } catch(Exception e) { android.util.Log.w("TermuxBridge","Cannot extend context menu",e); }
    }
    public static boolean action(Object controller,Activity activity,int id) {
        if(id!=PROPERTIES && id!=FAVORITE && id!=TERMINAL && id!=LINK) return false;
        try {
            Uri uri=selection(field(controller,"d"));
            if(uri==null) throw new IllegalStateException("Select one Termux file or folder");
            if(id==FAVORITE) {
                String label=uri.getLastPathSegment().replace("|","_").replace("]","_");
                Class.forName("s0.a").getMethod("a",int.class,Class.forName("ru.zdevs.zarchiver.ZArchiver"),String.class,String.class).invoke(null,4,activity,label,MARKER+Uri.encode(uri.getPath()));
                activity.getClass().getMethod("R",int.class).invoke(activity,2);
                toast(activity,"Favorite saved");
            } else if(id==LINK) {
                EditText input=new EditText(activity);
                input.setHint("name -> relative target");
                new AlertDialog.Builder(activity).setTitle("Create symbolic link").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Create",(d,w)->{
                    String[] pair=input.getText().toString().split(" -> ",2);
                    if(pair.length!=2 || pair[0].isEmpty() || pair[0].contains("/")) { toast(activity,"Use name -> relative target"); return; }
                    Bundle args=new Bundle(); args.putString("target",pair[1]);
                    run(activity,uri.buildUpon().appendPath(pair[0]).build(),"symlink",args,b->toast(activity,"Symbolic link created"));
                }).show();
            } else if(id==TERMINAL) {
                run(activity,uri,"terminal",new Bundle(),b->{
                    try { PendingIntent pending=b.getParcelable("launch"); if(pending==null) throw new IllegalStateException(); pending.send(); }
                    catch(Exception e) { toast(activity,"Unable to start terminal"); }
                });
            } else {
                run(activity,uri,"stat",new Bundle(),b->properties(activity,uri,b));
            }
        } catch(Exception e) { toast(activity,e.getMessage()==null?"Termux operation failed":e.getMessage()); }
        return true;
    }
    private interface Result { void accept(Bundle b); }
    private static void run(Activity activity,Uri uri,String method,Bundle extras,Result result) {
        new Thread(()->{
            try {
                extras.putParcelable("_uri",uri);
                extras.putString("_account","termux");
                Bundle response=activity.getContentResolver().call(uri,method,null,extras);
                if(response==null || response.getInt("_ret",1)!=0) throw new IllegalStateException(response==null?"Termux unavailable":response.getString("_text","Access denied"));
                activity.runOnUiThread(()->{ if(!activity.isFinishing()) result.accept(response); });
            } catch(Exception e) { activity.runOnUiThread(()->toast(activity,e.getMessage()==null?"Termux operation failed":e.getMessage())); }
        }).start();
    }
    private static void properties(Activity activity,Uri uri,Bundle info) {
        String link=info.getString("link");
        EditText mode=new EditText(activity);
        mode.setSingleLine(true);
        mode.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        mode.setText(String.format(Locale.ROOT,"%03o",info.getInt("mode")&0777));
        mode.setEnabled(link==null);
        AlertDialog.Builder dialog=new AlertDialog.Builder(activity).setTitle("Linux permissions")
            .setMessage(uri.getPath()+(link==null?"":"\nSymbolic link → "+link)+"\nSize: "+info.getLong("size")+" bytes")
            .setView(mode).setNegativeButton("Close",null);
        if(link==null) dialog.setPositiveButton("Apply",(d,w)->{
            String value=mode.getText().toString();
            if(!value.matches("[0-7]{3}")) { toast(activity,"Enter three octal digits"); return; }
            Bundle args=new Bundle(); args.putInt("mode",Integer.parseInt(value,8));
            run(activity,uri,"chmod",args,b->toast(activity,"Permissions updated"));
        });
        dialog.setNeutralButton("Calculate size",(d,w)->run(activity,uri,"size",new Bundle(),b->new AlertDialog.Builder(activity).setTitle("Total size").setMessage(b.getLong("size")+" bytes").setPositiveButton("OK",null).show()));
        dialog.show();
    }
    private static void toast(Activity activity,String text) { Toast.makeText(activity,text,Toast.LENGTH_LONG).show(); }
}
