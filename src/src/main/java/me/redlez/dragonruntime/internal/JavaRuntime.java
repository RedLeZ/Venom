package me.redlez.dragonruntime.internal;

import me.redlez.dragonruntime.RuntimeListener;
import java.io.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;
import java.util.zip.*;

/** Java discovery and managed Adoptium runtime provisioning. */
public final class JavaRuntime {
    private JavaRuntime() { }

    // Venom patch: let the app ask before downloading Java, and hear how it ended (null means success).
    public static volatile java.util.function.IntPredicate consent;
    public static volatile java.util.function.Consumer<String> outcome;
    private static void report(String error){if(outcome!=null)outcome.accept(error);}

    public static Path select(Path requested, int requiredMajor, Path managedDirectory,
                              HttpFiles http, RuntimeListener listener) throws Exception {
        if (requested != null) {
            Path explicit=requested.toAbsolutePath().normalize();
            if(!Files.isRegularFile(explicit))throw new FileNotFoundException("Configured Java executable does not exist: "+explicit);
            int actual=major(explicit);
            if(actual<requiredMajor)throw new IOException("Configured Java is "+actual+", but Minecraft requires Java "+requiredMajor+" or newer: "+explicit);
            return explicit;
        }

        LinkedHashSet<Path> candidates=new LinkedHashSet<>();
        String javaHome=System.getenv("JAVA_HOME");if(javaHome!=null&&!javaHome.isBlank())candidates.add(javaPath(Path.of(javaHome)));
        candidates.add(javaPath(Path.of(System.getProperty("java.home"))));
        String path=System.getenv("PATH");if(path!=null)for(String entry:path.split(Pattern.quote(File.pathSeparator)))if(!entry.isBlank())candidates.add(Path.of(entry).resolve(Platform.executableName()).toAbsolutePath().normalize());
        List<Path> newerSystemRuntimes=new ArrayList<>();
        for(Path candidate:candidates){
            if(!Files.isRegularFile(candidate)||(Platform.os()!=Platform.OS.WINDOWS&&!Files.isExecutable(candidate)))continue;
            try{int actual=major(candidate);if(actual==requiredMajor)return candidate;if(actual>requiredMajor)newerSystemRuntimes.add(candidate);}catch(IOException ignored){}
        }

        Path managedRoot=managedDirectory.resolve("java").resolve(Integer.toString(requiredMajor));
        if(Files.isDirectory(managedRoot))try(var walk=Files.walk(managedRoot,8)){
            for(Path p:walk.filter(Files::isRegularFile).filter(p->p.getFileName().toString().equals(Platform.executableName())).toList())
                try{if(major(p)==requiredMajor)return p;if(major(p)>requiredMajor)newerSystemRuntimes.add(p);}catch(IOException ignored){}
        }

        listener.onLog("No Java "+requiredMajor+" runtime found; downloading a matching Eclipse Temurin runtime.");
        if(consent!=null&&!consent.test(requiredMajor))
            throw new IOException("Java "+requiredMajor+" is needed. Install it, then set its path in Settings.");
        try{Path installed=provision(requiredMajor,managedRoot,http,listener);report(null);return installed;}
        catch(Exception provisioningFailure){
            report(provisioningFailure.getMessage()+(newerSystemRuntimes.isEmpty()?"":"\nTrying a newer Java on this PC instead."));
            if(!newerSystemRuntimes.isEmpty()){
                listener.onLog("Could not provision Java "+requiredMajor+"; falling back to an installed newer Java runtime.");
                return newerSystemRuntimes.get(0);
            }
            throw provisioningFailure;
        }
    }

    private static Path javaPath(Path home){
        Path unix=home.resolve("bin").resolve(Platform.executableName());if(Files.isRegularFile(unix))return unix;
        return home.resolve("Contents/Home/bin").resolve(Platform.executableName());
    }

    private static Path provision(int major,Path installRoot,HttpFiles http,RuntimeListener listener)throws Exception{
        String os=switch(Platform.os()){case WINDOWS->"windows";case OSX->"mac";case LINUX->"linux";default->throw new IOException("Unsupported OS for automatic Java provisioning: "+System.getProperty("os.name"));};
        String arch=Platform.adoptiumArch();
        Map<String,Object> pkg=findAdoptiumPackage(major,os,arch,"jre",http);
        if(pkg.isEmpty())pkg=findAdoptiumPackage(major,os,arch,"jdk",http);
        if(pkg.isEmpty())throw new IOException("Adoptium does not provide a Java "+major+" runtime for "+os+"/"+arch);
        String link=Json.string(pkg.get("link"),null),checksum=Json.string(pkg.get("checksum"),null),name=Json.string(pkg.get("name"),"java-runtime.archive");
        long size=Json.longValue(pkg.get("size"),0);
        if(link==null||checksum==null)throw new IOException("Adoptium response is missing package link/checksum");
        Files.createDirectories(installRoot);Path archive=installRoot.resolve(name);
        if(Files.isRegularFile(archive)){
            boolean valid=(size<=0||Files.size(archive)==size)&&sha256(archive).equalsIgnoreCase(checksum);
            if(!valid)Files.delete(archive);
        }
        http.download(link,archive,null,size,"Java "+major+" runtime");
        String actual=sha256(archive);if(!actual.equalsIgnoreCase(checksum)){Files.deleteIfExists(archive);throw new IOException("Adoptium SHA-256 checksum mismatch for Java "+major);}
        Path extracted=installRoot.resolve("extracted");
        if(Files.exists(extracted))try(var walk=Files.walk(extracted)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        Files.createDirectories(extracted);
        if(name.toLowerCase(Locale.ROOT).endsWith(".zip"))extractZip(archive,extracted);else if(name.toLowerCase(Locale.ROOT).endsWith(".tar.gz"))extractTarGz(archive,extracted);else throw new IOException("Unsupported Adoptium archive: "+name);
        Files.deleteIfExists(archive);
        Path executable=findJava(extracted);
        if(executable==null)throw new IOException("Java executable not found after extracting Adoptium archive to "+extracted);
        if(Platform.os()!=Platform.OS.WINDOWS)executable.toFile().setExecutable(true,false);
        int actualMajor=major(executable);if(actualMajor<major)throw new IOException("Downloaded Java "+actualMajor+" but Minecraft requires "+major);
        listener.onLog("Installed managed Java "+actualMajor+" at "+executable);
        return executable;
    }

    private static Map<String,Object> findAdoptiumPackage(int major,String os,String arch,String image,HttpFiles http)throws Exception{
        String url="https://api.adoptium.net/v3/assets/latest/"+major+"/hotspot?architecture="+enc(arch)+"&image_type="+enc(image)+"&os="+enc(os)+"&vendor=eclipse";
        try{
            List<Object> assets=Json.array(Json.parse(http.getText(url)));if(assets.isEmpty())return Map.of();
            Map<String,Object> binary=Json.object(Json.get(assets.get(0),"binary"));return Json.object(binary.get("package"));
        }catch(IOException e){return Map.of();}
    }
    private static String enc(String s){return URLEncoder.encode(s,StandardCharsets.UTF_8);}

    private static Path findJava(Path root)throws IOException{
        try(var walk=Files.walk(root,10)){
            return walk.filter(Files::isRegularFile).filter(p->p.getFileName().toString().equals(Platform.executableName()))
                    .filter(p->p.toString().replace('\\','/').contains("/bin/"))
                    .min(Comparator.comparingInt(p->p.getNameCount())).orElse(null);
        }
    }

    private static void extractZip(Path archive,Path target)throws IOException{
        try(ZipInputStream zip=new ZipInputStream(Files.newInputStream(archive))){ZipEntry e;while((e=zip.getNextEntry())!=null){Path out=target.resolve(e.getName()).normalize();if(!out.startsWith(target.normalize()))throw new IOException("Unsafe ZIP entry: "+e.getName());if(e.isDirectory())Files.createDirectories(out);else{Files.createDirectories(out.getParent());Files.copy(zip,out,StandardCopyOption.REPLACE_EXISTING);}zip.closeEntry();}}
    }

    /** Minimal POSIX tar reader for Adoptium .tar.gz packages; accepts safe links and rejects path traversal. */
    private static void extractTarGz(Path archive,Path target)throws IOException{
        try(InputStream raw=Files.newInputStream(archive);GZIPInputStream gzip=new GZIPInputStream(raw);BufferedInputStream in=new BufferedInputStream(gzip)){
            String paxPath=null;
            while(true){byte[] header=in.readNBytes(512);if(header.length==0)break;if(header.length!=512)throw new EOFException("Truncated tar header");if(allZero(header))break;
                String name=field(header,0,100),prefix=field(header,345,155);if(!prefix.isEmpty())name=prefix+"/"+name;
                long size=octal(header,124,12);char type=(char)header[156];
                if(type=='x'||type=='g') {byte[] data=readN(in,size);String pax=new String(data,StandardCharsets.UTF_8);for(String line:pax.split("\\n")){int k=line.indexOf("path=");if(k>=0)paxPath=line.substring(k+5); }skipPadding(in,size);continue;}
                if(paxPath!=null){name=paxPath;paxPath=null;}
                Path out=target.resolve(name).normalize();if(!out.startsWith(target.normalize()))throw new IOException("Unsafe TAR entry: "+name);
                if(type=='5'){Files.createDirectories(out);}
                else if(type=='0'||type=='\0'||type=='7'){
                    Files.createDirectories(out.getParent());try(OutputStream file=Files.newOutputStream(out,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING)){copyN(in,file,size);}
                } else if(type=='2') {
                    String linkName=field(header,157,100);Path linkTarget=out.getParent().resolve(linkName).normalize();
                    if(!linkTarget.startsWith(target.normalize()))throw new IOException("Unsafe TAR symlink: "+name+" -> "+linkName);
                    Files.createDirectories(out.getParent());Files.deleteIfExists(out);Files.createSymbolicLink(out,Path.of(linkName));
                } else if(type=='1') {
                    String linkName=field(header,157,100);Path linkTarget=target.resolve(linkName).normalize();
                    if(!linkTarget.startsWith(target.normalize()))throw new IOException("Unsafe TAR hardlink: "+name+" -> "+linkName);
                    Files.createDirectories(out.getParent());if(Files.exists(linkTarget)){Files.deleteIfExists(out);Files.createLink(out,linkTarget);}
                } else { skipN(in,size); }
                skipPadding(in,size);
            }
        }
    }
    private static String field(byte[] h,int offset,int length){int end=offset;while(end<offset+length&&h[end]!=0)end++;return new String(h,offset,end-offset,StandardCharsets.UTF_8).trim();}
    private static long octal(byte[] h,int offset,int length)throws IOException{String s=field(h,offset,length).trim();if(s.isEmpty())return 0;try{return Long.parseLong(s,8);}catch(NumberFormatException e){throw new IOException("Invalid TAR size",e);}}
    private static byte[] readN(InputStream in,long length)throws IOException{if(length>Integer.MAX_VALUE)throw new IOException("Unexpectedly large TAR metadata entry");byte[] b=in.readNBytes((int)length);if(b.length!=length)throw new EOFException("Truncated TAR entry");return b;}
    private static void copyN(InputStream in,OutputStream out,long length)throws IOException{byte[] b=new byte[65536];long remaining=length;while(remaining>0){int n=in.read(b,0,(int)Math.min(b.length,remaining));if(n<0)throw new EOFException("Truncated TAR file");out.write(b,0,n);remaining-=n;}}
    private static void skipN(InputStream in,long length)throws IOException{long left=length;while(left>0){long n=in.skip(left);if(n<=0){if(in.read()<0)throw new EOFException("Truncated TAR entry");n=1;}left-=n;}}
    private static void skipPadding(InputStream in,long size)throws IOException{long padding=(512-(size%512))%512;skipN(in,padding);}
    private static boolean allZero(byte[] b){for(byte v:b)if(v!=0)return false;return true;}

    private static String sha256(Path file)throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");try(InputStream in=Files.newInputStream(file)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)digest.update(b,0,n);}return HexFormat.of().formatHex(digest.digest());
    }

    public static int major(Path executable)throws IOException,InterruptedException{
        Process p=new ProcessBuilder(executable.toString(),"-version").redirectErrorStream(true).start();
        String output;try(InputStream in=p.getInputStream()){output=new String(in.readAllBytes(),StandardCharsets.UTF_8);}
        if(!p.waitFor(8,TimeUnit.SECONDS)){p.destroyForcibly();throw new IOException("Timed out checking Java at "+executable);}
        Matcher m=Pattern.compile("version \\\"(\\d+)(?:\\.(\\d+))?.*").matcher(output);
        if(!m.find())throw new IOException("Could not identify Java version for "+executable+": "+output);
        int first=Integer.parseInt(m.group(1));if(first==1&&m.group(2)!=null)return Integer.parseInt(m.group(2));return first;
    }
}
