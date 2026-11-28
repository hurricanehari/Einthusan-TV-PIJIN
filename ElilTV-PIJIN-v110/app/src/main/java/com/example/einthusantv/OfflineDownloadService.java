package com.example.einthusantv;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;
import androidx.media3.exoplayer.offline.Download;
import androidx.media3.exoplayer.offline.DownloadManager;
import androidx.media3.exoplayer.offline.DownloadService;
import androidx.media3.exoplayer.scheduler.Scheduler;
import java.util.List;

/** Foreground Media3 download service keeps downloads active while navigating. */
@androidx.media3.common.util.UnstableApi
public final class OfflineDownloadService extends DownloadService {
    private static final String CHANNEL="elil_offline_downloads";
    public OfflineDownloadService(){super(4313);}
    @Override public void onCreate(){
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel channel=new NotificationChannel(CHANNEL,"எழில் TV Downloads",
                NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE))
                .createNotificationChannel(channel);
        }
        super.onCreate();
    }
    @Override protected DownloadManager getDownloadManager(){
        return OfflineLibrary.get(this).manager();
    }
    @Override protected Notification getForegroundNotification(List<Download> downloads,int notMetRequirements){
        Notification.Builder b=Build.VERSION.SDK_INT>=26
            ?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("எழில் TV · Offline downloads")
            .setContentText(downloads.isEmpty()?"Preparing downloads":
                downloads.size()+" film download(s) in progress")
            .setOngoing(true).build();
    }
    @Override protected Scheduler getScheduler(){return null;}
}
