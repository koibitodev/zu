package app.hxreborn.extension.zarchiver.scripts;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
public class MetadataTest {
    public static void main(String[] args) throws Exception {
        ScriptFile sample=new ScriptFile(new File(args[0]));
        if(!sample.name.equals("Rust project")||!sample.triggers.contains("onDirectoryCreate"))throw new AssertionError();
        Path file=Files.createTempFile("zu-test",".js");
        try{
            Files.write(file,"// ===START===\n// @name X\n// ===END===\n".getBytes(StandardCharsets.UTF_8));
            ScriptFile first=new ScriptFile(file.toFile());
            if(!first.triggers.contains("manual"))throw new AssertionError();
            Files.write(file,"// changed".getBytes(StandardCharsets.UTF_8),StandardOpenOption.APPEND);
            if(first.hash.equals(new ScriptFile(file.toFile()).hash))throw new AssertionError();
            for(String bad:new String[]{"console.log(1)","// ===START===\n// @name X\n// @permissions sudo\n// ===END===","// ===START===\n// @name X\n// @trigger bogus\n// ===END==="}){
                Files.write(file,bad.getBytes(StandardCharsets.UTF_8));
                try{new ScriptFile(file.toFile());throw new AssertionError("Accepted invalid metadata");}catch(IOException expected){}
            }
        }finally{Files.delete(file);}
        System.out.println("Metadata and hash tests passed");
    }
}
