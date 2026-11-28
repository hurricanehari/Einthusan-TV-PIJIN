package com.example.einthusantv;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.database.StandaloneDatabaseProvider;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.cache.CacheDataSource;
import androidx.media3.datasource.cache.NoOpCacheEvictor;
import androidx.media3.datasource.cache.SimpleCache;
import androidx.media3.exoplayer.offline.DefaultDownloadIndex;
import androidx.media3.exoplayer.offline.DefaultDownloaderFactory;
import androidx.media3.exoplayer.offline.Download;
import androidx.media3.exoplayer.offline.DownloadCursor;
import androidx.media3.exoplayer.offline.DownloadManager;
import androidx.media3.exoplayer.offline.DownloadRequest;
import androidx.media3.exoplayer.offline.DownloadService;
import androidx.media3.exoplayer.offline.DownloaderFactory;
import org.json.JSONObject;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Locally stored, authorised HLS downloads using Media3's persistent cache/index.
 * No DRM decryption, stream capture or credential bypass. Request headers that
 * may contain cookies live encrypted in Android Keystore backed preferences.
 * Downloaded media is app-private and erased by deleting the download/app.
 */
@androidx.media3.common.util.UnstableApi
final class OfflineLibrary {
    private static OfflineLibrary singleton;
    private final Context app;
    private final SimpleCache cache;
    private final DownloadManager manager;
    private final SecureAuthStore secrets;

    private OfflineLibrary(Context context){
        app=context.getApplicationContext();
        secrets=new SecureAuthStore(app);
        StandaloneDatabaseProvider db=new StandaloneDatabaseProvider(app);
        cache=new SimpleCache(new File(app.getFilesDir(),"offline_hls_v1"),new NoOpCacheEvictor(),db);
        DownloaderFactory downloaders=request->{
            Map<String,String> headers=secrets.loadDownloadHeaders(request.id);
            DefaultHttpDataSource.Factory network=new DefaultHttpDataSource.Factory()
                .setUserAgent(EinthusanClient.UA)
                .setAllowCrossProtocolRedirects(false)
                .setDefaultRequestProperties(headers);
            CacheDataSource.Factory factory=new CacheDataSource.Factory()
                .setCache(cache).setUpstreamDataSourceFactory(network)
                .setFlags(CacheDataSource.FLAG_BLOCK_ON_CACHE);
            return new DefaultDownloaderFactory(factory,Runnable::run).createDownloader(request);
        };
        manager=new DownloadManager(app,new DefaultDownloadIndex(db),downloaders);
        manager.setMaxParallelDownloads(1);
        manager.resumeDownloads();
    }
    static synchronized OfflineLibrary get(Context context){
        if(singleton==null)singleton=new OfflineLibrary(context);
        return singleton;
    }
    DownloadManager manager(){return manager;}
    DataSource.Factory offlineDataSource(){
        // Never use mobile data or the network when the user chooses Watch Offline.
        return new CacheDataSource.Factory().setCache(cache)
            .setUpstreamDataSourceFactory(new androidx.media3.datasource.DummyDataSource.Factory())
            .setFlags(CacheDataSource.FLAG_BLOCK_ON_CACHE);
    }
    static String id(Film f){return f.language+":"+f.id;}
    static Film film(Download d){
        try{
            JSONObject row=new JSONObject(new String(d.request.data,StandardCharsets.UTF_8));
            return new Film(row.optString("id"),row.optString("language"),
                row.optString("title","Film"),row.optString("poster"),
                row.optString("synopsis"),row.optString("detailUrl"),
                row.optString("quality","hd"),row.optString("badge"));
        }catch(Exception ignored){return null;}
    }
    void enqueue(Film film,EinthusanClient.Stream stream,boolean ultra){
        if(film==null||stream==null||!stream.url.startsWith("https://"))
            throw new IllegalArgumentException("An HTTPS media stream is required");
        String key=id(film);
        try{
            JSONObject data=new JSONObject();
            data.put("id",film.id);data.put("language",film.language);
            data.put("title",film.title);data.put("poster",film.poster);
            data.put("synopsis",film.synopsis);data.put("detailUrl",film.detailUrl);
            data.put("quality",film.quality);data.put("badge",film.badge);
            data.put("ultra",ultra);
            // Header values are encrypted separately; never placed in the
            // DownloadRequest metadata, an Intent, a log, or an APK.
            if(!secrets.saveDownloadHeaders(key,stream.headers))
                throw new IllegalStateException("Unable to secure download session");
            DownloadRequest request=new DownloadRequest.Builder(key,Uri.parse(stream.url))
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .setData(data.toString().getBytes(StandardCharsets.UTF_8)).build();
            DownloadService.sendAddDownload(app,OfflineDownloadService.class,request,true);
        }catch(RuntimeException e){throw e;}
         catch(Exception e){throw new IllegalStateException("Could not queue download",e);}
    }
    List<Download> all(){
        List<Download> out=new ArrayList<>();
        try(DownloadCursor cursor=manager.getDownloadIndex().getDownloads()){
            while(cursor.moveToNext())out.add(cursor.getDownload());
        }catch(Exception ignored){}
        out.sort(Comparator.comparingLong((Download d)->d.startTimeMs).reversed());
        return out;
    }
    Download find(Film film){
        for(Download d:all())if(d.request.id.equals(id(film)))return d;
        return null;
    }
    void delete(String id){
        DownloadService.sendRemoveDownload(app,OfflineDownloadService.class,id,true);
        secrets.clearDownloadHeaders(id);
    }
    Intent playbackIntent(Context context,Download d,ViewingStore history){
        if(d==null||d.state!=Download.STATE_COMPLETED)
            throw new IllegalStateException("Finish the download before offline playback");
        Film f=film(d);
        if(f==null)throw new IllegalStateException("Download metadata missing");
        Intent i=new Intent(context,PlayerActivity.class);
        i.putExtra("offline_mode",true);
        i.putExtra("video_url",d.request.uri.toString());
        i.putExtra("video_title",f.title);i.putExtra("film_id",f.id);
        i.putExtra("film_language",f.language);i.putExtra("film_poster",f.poster);
        i.putExtra("film_synopsis",f.synopsis);i.putExtra("film_url",f.detailUrl);
        i.putExtra("film_quality",f.quality);i.putExtra("film_badge",f.badge);
        i.putExtra("profile_id",history.activeId());
        ViewingStore.Entry progress=history.entry(f);
        i.putExtra("start_position_ms",progress!=null&&progress.canResume()?progress.positionMs:0L);
        boolean actualUltra=false;
        try{
            JSONObject metadata=new JSONObject(new String(d.request.data,StandardCharsets.UTF_8));
            actualUltra=metadata.optBoolean("ultra",false);
        }catch(Exception ignored){}
        i.putExtra("requested_ultra",actualUltra);
        return i;
    }
    static String status(Download d){
        long bytes=Math.max(0,d.getBytesDownloaded());
        String amount=bytes>=1073741824L?
            String.format(java.util.Locale.UK,"%.1f GB",bytes/1073741824.0):
            String.format(java.util.Locale.UK,"%.0f MB",bytes/1048576.0);
        switch(d.state){
            case Download.STATE_COMPLETED:return "Ready offline · "+amount;
            case Download.STATE_DOWNLOADING:return d.getPercentDownloaded()<0?
                "Downloading · "+amount:
                "Downloading "+Math.max(0,(int)d.getPercentDownloaded())+"% · "+amount;
            case Download.STATE_QUEUED:return "Queued / waiting for network";
            case Download.STATE_STOPPED:return "Paused";
            case Download.STATE_FAILED:return "Failed · retry by deleting and downloading again";
            case Download.STATE_REMOVING:return "Deleting…";
            case Download.STATE_RESTARTING:return "Restarting…";
            default:return "Preparing download…";
        }
    }
}
