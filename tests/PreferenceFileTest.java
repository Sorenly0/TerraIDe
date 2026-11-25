package ru.gravityforest.terrainmorph.client;
import java.nio.file.*;
import java.util.*;
public final class PreferenceFileTest {
    static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("terraide-prefs");
        Path path=dir.resolve("editor.properties");
        try{
            var writer=new PreferenceFile();var p=new Properties();
            p.setProperty("tool","gradient_brush");p.setProperty("label","Кисть");
            check(writer.save(path,p),"first save");
            byte[] first=Files.readAllBytes(path);
            for(int i=0;i<1000;i++)check(!writer.save(path,p),"unchanged save");
            check(Arrays.equals(first,Files.readAllBytes(path)),"file unchanged");
            p.setProperty("tool","single_brush");check(writer.save(path,p),"changed save");
            var read=new Properties();try(var reader=Files.newBufferedReader(path)){read.load(reader);}
            check(read.equals(p),"roundtrip");
            writer.invalidate();check(writer.save(path,p),"invalidate");
            Files.delete(path);check(writer.save(path,p),"recreate");
            try(var files=Files.list(dir)){check(files.count()==1,"temporary cleanup");}
        }finally{Files.deleteIfExists(path);Files.deleteIfExists(dir);}
        System.out.println("PreferenceFileTest OK: 1000 redundant saves avoided; roundtrip and invalidation");
    }
}
