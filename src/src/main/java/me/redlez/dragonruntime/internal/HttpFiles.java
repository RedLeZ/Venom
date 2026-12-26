package me.redlez.dragonruntime.internal;

import me.redlez.dragonruntime.RuntimeListener;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;

public final class HttpFiles {
    private final HttpClient client;
    private final RuntimeListener listener;
    public HttpFiles(HttpClient client, RuntimeListener listener) { this.client=client; this.listener=listener; }

    // Venom patch: the app may point at an identical file already on this PC (null if there is none).
    public static volatile java.util.function.BiFunction<Path,String,Path> localCopy;

    public String getText(String url) throws IOException, InterruptedException {
        HttpRequest req=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(2))
                .header("User-Agent", "DragonRuntime/0.1 (https://github.com/RedLeZ)").GET().build();
        HttpResponse<String> response=client.send(req,HttpResponse.BodyHandlers.ofString());
        if(response.statusCode()<200||response.statusCode()>=300)throw new IOException("HTTP "+response.statusCode()+" while fetching "+url);
        return response.body();
    }

    public void download(String url, Path destination, String expectedSha1, long expectedSize, String task)
            throws IOException, InterruptedException {
        for (int attempt = 1; ; attempt++) {
            try { downloadOnce(url, destination, expectedSha1, expectedSize, task); return; }
            catch (IOException e) {
                if (attempt == 3) throw e;
                listener.onLog("Retrying " + task + " (" + attempt + "/2): " + e.getMessage());
                Thread.sleep(500L * attempt);
            }
        }
    }

    private void downloadOnce(String url, Path destination, String expectedSha1, long expectedSize, String task)
            throws IOException, InterruptedException {
        Files.createDirectories(destination.toAbsolutePath().getParent());
        if (isValid(destination, expectedSha1, expectedSize)) {
            long cachedSize=Files.size(destination);
            listener.onTaskStarted(task,expectedSize>0?expectedSize:cachedSize);
            listener.onTaskCompleted(task);
            return;
        }
        Path temp=Files.createTempFile(destination.toAbsolutePath().getParent(),"dl-",".part");
        Path found=localCopy==null?null:localCopy.apply(destination,expectedSha1);
        if(found!=null){
            try{
                Files.copy(found,temp,StandardCopyOption.REPLACE_EXISTING);
                if(isValid(temp,expectedSha1,expectedSize)){
                    Files.move(temp,destination,StandardCopyOption.REPLACE_EXISTING);
                    listener.onLog("Reused "+task+" from "+found);
                    listener.onTaskCompleted(task);
                    return;
                }
            }catch(IOException e){listener.onLog("Couldn't reuse "+found+", downloading instead: "+e.getMessage());}
        }
        HttpRequest req=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(10))
                .header("User-Agent", "DragonRuntime/0.1 (https://github.com/RedLeZ)").GET().build();
        HttpResponse<InputStream> response=client.send(req,HttpResponse.BodyHandlers.ofInputStream());
        if(response.statusCode()<200||response.statusCode()>=300){Files.deleteIfExists(temp);response.body().close();throw new IOException("HTTP "+response.statusCode()+" downloading "+url);}
        long copied=0; long total=expectedSize>0?expectedSize:response.headers().firstValueAsLong("Content-Length").orElse(-1);
        listener.onTaskStarted(task,total);
        try(InputStream in=response.body();OutputStream out=Files.newOutputStream(temp)){
            byte[] buffer=new byte[64*1024];int read;while((read=in.read(buffer))!=-1){out.write(buffer,0,read);copied+=read;listener.onProgress(task,copied,total);}
        }catch(IOException | RuntimeException t){Files.deleteIfExists(temp);listener.onError(task,t);throw t;}
        if(expectedSize>0&&copied!=expectedSize){Files.deleteIfExists(temp);IOException e=new IOException("Size mismatch for "+task+": expected "+expectedSize+", got "+copied);listener.onError(task,e);throw e;}
        if(expectedSha1!=null&&!expectedSha1.isBlank()){
            String actual=sha1(temp);if(!actual.equalsIgnoreCase(expectedSha1)){Files.deleteIfExists(temp);IOException e=new IOException("SHA-1 mismatch for "+task+": expected "+expectedSha1+", got "+actual);listener.onError(task,e);throw e;}
        }
        try{Files.move(temp,destination,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(temp,destination,StandardCopyOption.REPLACE_EXISTING);}
        listener.onTaskCompleted(task);
    }

    public static boolean isValid(Path file,String sha1,long size)throws IOException{
        if(!Files.isRegularFile(file))return false;
        if(size>0&&Files.size(file)!=size)return false;
        if(sha1==null||sha1.isBlank())return Files.size(file)>0;
        return sha1(file).equalsIgnoreCase(sha1);
    }
    public static String sha1(Path file)throws IOException{
        try(InputStream in=Files.newInputStream(file)){MessageDigest digest=MessageDigest.getInstance("SHA-1");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)digest.update(b,0,n);return HexFormat.of().formatHex(digest.digest());}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-1 unavailable",e);}
    }
}
