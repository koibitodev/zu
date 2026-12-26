package app.hxreborn.extension.zarchiver.scripts;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

final class ScriptFile {
    static final int MAX=256*1024;
    static final Set<String> TRIGGERS=new HashSet<>(Arrays.asList("manual","onDirectoryCreate","onFileCreate","onDirectoryOpen","onFileDelete","onDirectoryDelete"));
    final File file; final String source, hash, name, description, version;
    final Set<String> triggers=new LinkedHashSet<>();
    ScriptFile(File f) throws Exception {
        file=f;
        byte[] bytes=read(f,MAX);
        String decoded=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        source=decoded.startsWith("\uFEFF")?decoded.substring(1):decoded;
        hash=hex(MessageDigest.getInstance("SHA-256").digest(bytes));
        String[] lines=source.split("\\r?\\n",-1);
        if(lines.length<3 || !lines[0].trim().equals("// ===START===")) throw new IOException("Missing metadata start");
        Map<String,String> tags=new LinkedHashMap<>(); boolean end=false;
        for(int i=1;i<Math.min(lines.length,65);i++) {
            String line=lines[i].trim();
            if(line.equals("// ===END===")){end=true;break;}
            if(!line.startsWith("// @")) throw new IOException("Invalid metadata line "+(i+1));
            int space=line.indexOf(' ',4);
            if(space<0)throw new IOException("Missing metadata value");
            String key=line.substring(4,space), value=line.substring(space+1).trim();
            if(!Arrays.asList("name","description","version","author","trigger","api").contains(key) || value.isEmpty() || tags.put(key,value)!=null)
                throw new IOException("Unknown, empty or duplicate metadata: "+key);
        }
        if(!end)throw new IOException("Missing metadata end");
        name=tags.get("name"); if(name==null || name.length()>100)throw new IOException("Invalid @name");
        description=tags.containsKey("description")?tags.get("description"):"";
        version=tags.containsKey("version")?tags.get("version"):"1.0.0";
        if(tags.containsKey("api") && !"1".equals(tags.get("api")))throw new IOException("Unsupported API version");
        String trigger=tags.containsKey("trigger")?tags.get("trigger"):"manual";
        for(String t:trigger.split("[,\\s]+")) {if(!TRIGGERS.contains(t))throw new IOException("Unknown trigger "+t);triggers.add(t);}
    }
    static byte[] read(File f,int max) throws IOException {
        try(InputStream in=new FileInputStream(f); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1){if(out.size()+n>max)throw new IOException("File exceeds "+max+" bytes");out.write(buf,0,n);}
            return out.toByteArray();
        }
    }
    static String hex(byte[] data){StringBuilder s=new StringBuilder();for(byte b:data)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
}
