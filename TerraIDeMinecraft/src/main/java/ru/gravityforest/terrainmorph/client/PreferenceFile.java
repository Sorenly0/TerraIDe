package ru.gravityforest.terrainmorph.client;
import java.io.*;
import java.nio.file.*;
import java.util.Properties;

/** Single client-thread writer, with content-based deduplication. */
final class PreferenceFile {
    private Properties previous;
    private Path previousPath;
    private java.nio.file.attribute.FileTime modified;
    private long size;
    void invalidate(){previous=null;previousPath=null;}
    boolean save(Path path,Properties values) throws IOException {
        if(previous!=null&&path.equals(previousPath)&&previous.equals(values)&&Files.exists(path)
                && Files.size(path)==size && Files.getLastModifiedTime(path).equals(modified))return false;
        Path directory=path.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path temporary=Files.createTempFile(directory,"editor-",".tmp");
        try {
            try(Writer writer=Files.newBufferedWriter(temporary)){values.store(writer,"TerraIDE editor preferences");}
            try {Files.move(temporary,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException ex){Files.move(temporary,path,StandardCopyOption.REPLACE_EXISTING);}
            previous=new Properties();previous.putAll(values);previousPath=path;
            modified=Files.getLastModifiedTime(path);size=Files.size(path);
            return true;
        } finally {Files.deleteIfExists(temporary);}
    }
}
