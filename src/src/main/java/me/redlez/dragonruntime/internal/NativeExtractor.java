package me.redlez.dragonruntime.internal;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class NativeExtractor {
    private NativeExtractor() { }
    public static void extract(Path archive, Path target) throws IOException {
        Files.createDirectories(target);
        try(ZipFile zip=new ZipFile(archive.toFile())){
            Enumeration<? extends ZipEntry> entries=zip.entries();
            while(entries.hasMoreElements()){
                ZipEntry entry=entries.nextElement();String name=entry.getName();
                if(entry.isDirectory()||name.startsWith("META-INF/"))continue;
                Path output=target.resolve(name).normalize();if(!output.startsWith(target.normalize()))throw new IOException("Unsafe native archive entry: "+name);
                Files.createDirectories(output.getParent());
                try(InputStream in=zip.getInputStream(entry)){Files.copy(in,output,StandardCopyOption.REPLACE_EXISTING);}
            }
        }
    }
}
