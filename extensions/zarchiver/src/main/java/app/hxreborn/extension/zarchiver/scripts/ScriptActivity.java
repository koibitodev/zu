package app.hxreborn.extension.zarchiver.scripts;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.graphics.Typeface;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class ScriptActivity extends Activity {
    private LinearLayout rows;
    private static final int EXPORT=4137;
    @Override public void onCreate(Bundle state){super.onCreate(state);setTitle("Scripts");render();}
    @Override public void onResume(){super.onResume();render();}
    private void button(LinearLayout parent,String text,Runnable action){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setOnClickListener(v->action.run());parent.addView(b);
    }
    private void label(String text){TextView t=new TextView(this);t.setText(text);t.setPadding(8,12,8,12);rows.addView(t);}
    private void render(){
        ScrollView scroll=new ScrollView(this); rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*getResources().getDisplayMetrics().density);rows.setPadding(pad,pad,pad,pad);
        scroll.addView(rows);setContentView(scroll);
        button(rows,"Create script",()->create());
        button(rows,"Rescan scripts",()->render());
        button(rows,"Debug logs",()->logs());
        try{
            List<ScriptFile> list=ScriptStore.scan(this);
            if(list.isEmpty())label("No valid scripts. Create a script or copy a .js file into "+ScriptStore.directory());
            Set<String> valid=new HashSet<>();
            for(ScriptFile s:list){
                valid.add(s.file.getName());
                boolean approved=ScriptStore.approved(this,s);
                label(s.name+"  •  "+s.version+"\n"+s.file.getName()+"\n"+(approved?(ScriptStore.enabled(this,s)?"Triggers enabled":"Triggers disabled"):"Pending permission approval")+"\n"+s.triggers);
                button(rows,"Manage "+s.name,()->manage(s));
            }
            File[] files=ScriptStore.directory().listFiles();
            if(files!=null)for(File f:files)if(f.getName().endsWith(".js")&&!valid.contains(f.getName())&&f.isFile()){
                label(f.getName()+" — invalid metadata");button(rows,"Edit "+f.getName(),()->edit(f,false));
            }
        }catch(Exception e){label("Unable to read scripts: "+e.getMessage());}
    }
    private void create(){
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("organize.js");
        new AlertDialog.Builder(this).setTitle("New script").setView(name).setNegativeButton("Cancel",null)
          .setPositiveButton("Create",(d,w)->{
            try{
                String n=name.getText().toString().trim();if(!n.endsWith(".js"))n+=".js";
                if(!n.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,100}\\.js"))throw new IOException("Invalid filename");
                File f=new File(ScriptStore.directory(),n);if(f.exists())throw new IOException("Script exists");edit(f,true);
            }catch(Exception e){error(e);}
          }).show();
    }
    private void manage(ScriptFile s){
        String[] options={"Permissions and triggers","Edit script","Run now","Delete script"};
        new AlertDialog.Builder(this).setTitle(s.name).setItems(options,(d,i)->{
            if(i==0)permissions(s);else if(i==1)edit(s.file,false);
            else if(i==2){
                String cwd=ScriptHooks.currentDirectory();
                ScriptHooks.submit(getApplicationContext(),()->ScriptHooks.run(getApplicationContext(),s,cwd,ScriptHooks.event("manual",cwd,cwd),true));
            }else new AlertDialog.Builder(this).setTitle("Delete "+s.file.getName()+"?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(x,y)->{
                if(s.file.delete()){ScriptStore.config(this).edit().remove(ScriptStore.key(s)+"approved").remove(ScriptStore.key(s)+"seen").remove(ScriptStore.key(s)+"grants").remove(ScriptStore.key(s)+"enabled").apply();ScriptStore.log(this,"DELETED",s.file.getName());render();}
                else error(new IOException("Delete failed"));
            }).show();
        }).setNegativeButton("Close",null).show();
    }
    private void permissions(ScriptFile s){
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        TextView info=new TextView(this);info.setText("Approve this exact script version. Sudo enables every exposed API permission, not Android root.");body.addView(info);
        CheckBox[] checks=new CheckBox[ScriptStore.PERMISSIONS.length];
        Set<String> old=ScriptStore.approved(this,s)?ScriptStore.config(this).getStringSet(ScriptStore.key(s)+"grants",Collections.emptySet()):Collections.emptySet();
        for(int i=0;i<checks.length;i++){CheckBox b=new CheckBox(this);b.setText(ScriptStore.LABELS[i]);b.setChecked(old.contains(ScriptStore.PERMISSIONS[i]));checks[i]=b;body.addView(b);}
        CheckBox enabled=new CheckBox(this);enabled.setText("Enable automatic triggers");enabled.setChecked(ScriptStore.approved(this,s)&&ScriptStore.enabled(this,s));body.addView(enabled);
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        new AlertDialog.Builder(this).setTitle("Permissions: "+s.name).setView(scroll).setNegativeButton("Cancel",null).setNeutralButton("Revoke",(d,w)->{
            ScriptStore.config(this).edit().remove(ScriptStore.key(s)+"approved").remove(ScriptStore.key(s)+"grants").putBoolean(ScriptStore.key(s)+"enabled",false).apply();ScriptStore.log(this,"REVOKED",s.name);render();
        }).setPositiveButton("Approve",(d,w)->{
            try{
                ScriptFile current=new ScriptFile(s.file);if(!current.hash.equals(s.hash))throw new IOException("Script changed. Rescan and approve again.");
                Set<String> grants=new HashSet<>();for(int i=0;i<checks.length;i++)if(checks[i].isChecked())grants.add(ScriptStore.PERMISSIONS[i]);
                if(grants.contains("sudo"))new AlertDialog.Builder(this).setTitle("Grant Sudo?").setMessage("This script can read, write, rename and delete files in accessible primary storage. Approve only scripts you trust.").setNegativeButton("Cancel",null).setPositiveButton("Grant Sudo",(x,y)->{ScriptStore.save(this,s,grants,enabled.isChecked());render();}).show();
                else {ScriptStore.save(this,s,grants,enabled.isChecked());render();}
            }catch(Exception e){error(e);}
        }).show();
    }
    private void edit(File file,boolean fresh){
        try{
            if(!file.getCanonicalFile().equals(file.getAbsoluteFile()))throw new IOException("Symlink rejected");
            EditText code=new EditText(this);code.setTypeface(Typeface.MONOSPACE);code.setGravity(Gravity.TOP|Gravity.START);
            code.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            code.setMinLines(12);code.setText(fresh?"// ===START===\n// @name "+file.getName().replace(".js","")+"\n// @version 1.0.0\n// @api 1\n// @trigger manual\n// ===END===\n\n":new String(ScriptFile.read(file,ScriptFile.MAX),StandardCharsets.UTF_8));
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle(file.getName()).setView(code).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
            dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{
                File temp=null;
                try{
                    byte[] bytes=code.getText().toString().getBytes(StandardCharsets.UTF_8);if(bytes.length>ScriptFile.MAX)throw new IOException("Script exceeds 256 KiB");
                    if(fresh&&file.exists())throw new IOException("File exists");
                    temp=File.createTempFile("zu-edit-",".tmp",ScriptStore.directory());
                    try(FileOutputStream out=new FileOutputStream(temp)){out.write(bytes);}
                    new ScriptFile(temp);
                    if(!temp.renameTo(file))throw new IOException("Cannot save script");
                    ScriptStore.scan(this);ScriptStore.log(this,"SAVED",file.getName());dialog.dismiss();render();
                }catch(Exception ex){error(ex);}finally{if(temp!=null)temp.delete();}
            }));dialog.show();
        }catch(Exception e){error(e);}
    }
    private void logs(){
        String message="No logs yet";
        try{File f=ScriptStore.logFile(this);if(f.exists())message=new String(ScriptFile.read(f,1024*1024),StandardCharsets.UTF_8);}catch(Exception e){message=e.toString();}
        TextView view=new TextView(this);view.setTypeface(Typeface.MONOSPACE);view.setTextIsSelectable(true);view.setText(message);ScrollView s=new ScrollView(this);s.addView(view);
        new AlertDialog.Builder(this).setTitle("Debug logs").setView(s).setNegativeButton("Close",null)
          .setPositiveButton("Export",(d,w)->{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("text/plain");i.putExtra(Intent.EXTRA_TITLE,"zu-scripts.log");startActivityForResult(i,EXPORT);}).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==EXPORT&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"w")){
                if(out==null)throw new IOException("Cannot open chosen document");
                File previous=new File(getFilesDir(),"zu-scripts.previous.log");
                synchronized(ScriptStore.class){for(File f:new File[]{previous,ScriptStore.logFile(this)})if(f.exists())out.write(ScriptFile.read(f,1024*1024));}
                ScriptHooks.toast(this,"Logs exported");
            }catch(Exception e){error(e);}
        }
    }
    private void error(Exception e){new AlertDialog.Builder(this).setTitle("Scripts").setMessage(String.valueOf(e.getMessage())).setPositiveButton("OK",null).show();}
}
