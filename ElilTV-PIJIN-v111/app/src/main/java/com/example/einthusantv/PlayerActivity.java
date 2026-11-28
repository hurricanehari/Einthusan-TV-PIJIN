package com.example.einthusantv;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.SeekBar;
import androidx.media3.datasource.DataSource;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Elil TV — native cinematic player. The system player renders only video;
 * the remote-first controls are owned by this activity, not an Android widget.
 * Fast-forward uses native forward playback speed when supported by the device;
 * reverse and held D-pad seek use a smooth preview timeline (one video seek on release).
 */
public final class PlayerActivity extends Activity {
    private static final int BG=0xff070c14, GOLD=0xfff0c47f, WHITE=0xfff7f8fa;
    private static final int MUTED=0xffc3cdd8;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private ExoPlayer player;
    private final ExecutorService qualityIo=Executors.newSingleThreadExecutor();
    private boolean qualityBusy=false;
    private boolean offlineMode=false,touchMode=false,touchDragging=false;
    private String listingReferer="";
    private PlayerView videoView;
    private LinearLayout controls;
    private TextView upperTitle;
    private TextView positionText,durationText,speedBadge,titleText;
    private ProgressBar timeline;
    private ViewingStore history;
    private Film film;
    private String profileId;
    private boolean ultra,ready=false,completed=false,foreground=false,wasPlayingAtStop=false;
    private boolean controlsVisible=false,holding=false,wasPlayingBeforeTrickplay=false,wasPlayingBeforeHold=false;
    private long previewMs=-1;
    private int holdDirection=0,trickDirection=0,trickStep=-1;
    private int targetSpeed=1;
    private boolean largeScrubIndicators=false;
    private long lastPersist=0;
    private long holdStartUptime=0L, holdBasePositionMs=0L, lastTrickTickUptime=0L;
    private int pendingArrowDirection=0;
    private long pendingArrowDownTime=0L;
    private static final long HOLD_TRIGGER_MS=330L;
    private float savedPlaybackVolume=1f;
    private static final int SCRUB_TICK_MS=60;
    private static final int REVERSE_TICK_MS=90;

    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable gradient(int[] colors){
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,colors);
    }
    private TextView label(String value,int sp,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(sp);t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        if(bold)t.setTypeface(null,Typeface.BOLD);
        return t;
    }
    private void refreshKeepScreenOn(){
        boolean playing=foreground&&player!=null&&!completed&&
            player.getPlayWhenReady()&&
            (player.getPlaybackState()==Player.STATE_READY ||
             player.getPlaybackState()==Player.STATE_BUFFERING);
        if(playing)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(videoView!=null)videoView.setKeepScreenOn(playing);
    }
    @Override @SuppressWarnings("unchecked") public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(5894);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        offlineMode=getIntent().getBooleanExtra("offline_mode",false);
        touchMode=getIntent().getBooleanExtra("touch_mode",false);
        String url=getIntent().getStringExtra("video_url");
        if(url==null||!url.startsWith("https://")){finish();return;}
        film=new Film(extra("film_id"),extra("film_language"),extra("video_title"),
            extra("film_poster"),extra("film_synopsis"),extra("film_url"),
            extra("film_quality"),extra("film_badge"));
        profileId=extra("profile_id");
        ultra=getIntent().getBooleanExtra("requested_ultra",false);
        listingReferer=extra("film_listing_referer");
        history=new ViewingStore(this);
        long start=Math.max(0L,getIntent().getLongExtra("start_position_ms",0));
        Map<String,String> headers=new HashMap<>();
        Object data=getIntent().getSerializableExtra("video_headers");
        if(data instanceof HashMap)headers.putAll((HashMap<String,String>)data);
        DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory()
            .setUserAgent(EinthusanClient.UA)
            .setAllowCrossProtocolRedirects(false)
            .setDefaultRequestProperties(headers)
            .setConnectTimeoutMs(14000)
            .setReadTimeoutMs(16000);
        DataSource.Factory mediaData=offlineMode
            ?OfflineLibrary.get(this).offlineDataSource()
            :new DefaultDataSource.Factory(this,http);
        player=new ExoPlayer.Builder(this)
            .setMediaSourceFactory(new DefaultMediaSourceFactory(mediaData)).build();
        videoView=new PlayerView(this);
        videoView.setUseController(false);
        videoView.setBackgroundColor(Color.BLACK);
        videoView.setShutterBackgroundColor(Color.BLACK);
        // Fire TV keeps the original Fit presentation. Ultrawide touch devices
        // default to Cinema to use more screen height when a stream contains
        // hard-coded letterboxing; the viewer can change this at any time.
        videoView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        applyPictureSize(initialPictureSize());
        videoView.setKeepScreenOn(false);
        FrameLayout root=new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.addView(videoView,new FrameLayout.LayoutParams(-1,-1));
        setContentView(root);
        setupOverlay(root);
        videoView.setPlayer(player);
        if(touchMode){
            videoView.setClickable(true);
            videoView.setOnClickListener(v->{
                if(controlsVisible)hideControls();else showControls();
            });
        }
        player.addListener(new Player.Listener(){
            @Override public void onPlaybackStateChanged(int state){
                if(state==Player.STATE_READY){ready=true;persist(false);}
                else if(state==Player.STATE_ENDED){completed=true;endTrickplay(false);persist(true);showControls();}
                refreshKeepScreenOn();updateProgress();
            }
            @Override public void onPlayWhenReadyChanged(boolean playWhenReady,int reason){
                refreshKeepScreenOn();updateProgress();
            }
            @Override public void onIsPlayingChanged(boolean playing){
                refreshKeepScreenOn();if(!playing)persist(completed);
                updateProgress();
            }
            @Override public void onPlayerError(PlaybackException error){
                endTrickplay(false);persist(false);refreshKeepScreenOn();
                showControls();
                Toast.makeText(PlayerActivity.this,
                    "Playback unavailable: "+error.getErrorCodeName(),Toast.LENGTH_LONG).show();
            }
        });
        MediaItem item=new MediaItem.Builder().setUri(url)
            .setMimeType(MimeTypes.APPLICATION_M3U8).build();
        player.setMediaItem(item);player.prepare();
        if(start>0)player.seekTo(start);
        player.play();
        hideControls();
        handler.post(ticker);
    }
    private String extra(String key){String s=getIntent().getStringExtra(key);return s==null?"":s;}
    /** Disney+-inspired information-only overlay. No focusable on-screen controls.
     * The Fire TV remote owns all playback commands.
     */
    private void setupOverlay(FrameLayout root){
        upperTitle=label(film.title,16,WHITE,true);
        upperTitle.setSingleLine(true);
        upperTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        upperTitle.setPadding(dp(38),dp(14),dp(38),0);
        upperTitle.setGravity(Gravity.CENTER_VERTICAL);
        upperTitle.setBackground(gradient(new int[]{0xaa080c14,0x00080c14}));
        FrameLayout.LayoutParams top=new FrameLayout.LayoutParams(-1,dp(58),Gravity.TOP);
        root.addView(upperTitle,top);
        upperTitle.setVisibility(View.GONE);
        upperTitle.setAlpha(0f);

        controls=new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(dp(touchMode?17:38),dp(touchMode?5:22),
            dp(touchMode?17:38),dp(touchMode?6:13));
        controls.setBackground(gradient(new int[]{0x00080c14,0x88080c14,0xe8080c14}));
        FrameLayout.LayoutParams bottom=new FrameLayout.LayoutParams(-1,dp(touchMode?116:88),Gravity.BOTTOM);
        root.addView(controls,bottom);

        LinearLayout upper=new LinearLayout(this);upper.setGravity(Gravity.CENTER_VERTICAL);
        controls.addView(upper,new LinearLayout.LayoutParams(-1,dp(24)));
        titleText=label("",12,MUTED,false);
        upper.addView(titleText,new LinearLayout.LayoutParams(0,-1,1));
        speedBadge=label("",12,GOLD,true);
        speedBadge.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        upper.addView(speedBadge,new LinearLayout.LayoutParams(dp(115),-1));

        timeline=touchMode?new SeekBar(this):new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        timeline.setMax(1000);
        if(touchMode){
            ((SeekBar)timeline).setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                @Override public void onStartTrackingTouch(SeekBar bar){touchDragging=true;handler.removeCallbacks(hide);}
                @Override public void onProgressChanged(SeekBar bar,int value,boolean fromUser){
                    if(fromUser&&player!=null){
                        long duration=player.getDuration();
                        if(duration>0 && duration!=C.TIME_UNSET)
                            positionText.setText(time(duration*value/1000));
                    }
                }
                @Override public void onStopTrackingTouch(SeekBar bar){
                    long duration=player==null?C.TIME_UNSET:player.getDuration();
                    if(duration>0 && duration!=C.TIME_UNSET)
                        player.seekTo(bounded(duration*bar.getProgress()/1000));
                    touchDragging=false;showControls();updateProgress();
                }
            });
        }
        timeline.setProgressTintList(ColorStateList.valueOf(GOLD));
        timeline.setProgressBackgroundTintList(ColorStateList.valueOf(0xff64717d));
        LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(touchMode?24:3));
        line.topMargin=dp(2);controls.addView(timeline,line);

        LinearLayout times=new LinearLayout(this);times.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams t=new LinearLayout.LayoutParams(-1,dp(24));
        t.topMargin=dp(2);controls.addView(times,t);
        positionText=label("0:00",12,WHITE,false);
        durationText=label("—",12,WHITE,false);
        durationText.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        times.addView(positionText,new LinearLayout.LayoutParams(0,-1,1));
        times.addView(durationText,new LinearLayout.LayoutParams(0,-1,1));
        if(touchMode){
            LinearLayout actions=new LinearLayout(this);
            actions.setGravity(Gravity.CENTER_HORIZONTAL|Gravity.CENTER_VERTICAL);
            controls.addView(actions,new LinearLayout.LayoutParams(-1,dp(40)));
            addTouchButton(actions,"✕  Close",()->finish());
            addTouchButton(actions,"↶  10s",()->seekBy(-10000L));
            addTouchButton(actions,"⏯  Play/Pause",()->toggleWithOk());
            addTouchButton(actions,"10s  ↷",()->seekBy(10000L));
            addTouchButton(actions,"⚙ Quality",()->choosePlaybackQuality());
            addTouchButton(actions,"⛶ Size",this::choosePictureSize);
        }
        controls.setFocusable(false);
        controls.setVisibility(View.GONE);
        controls.setAlpha(0f);
    }
    private void addTouchButton(LinearLayout row,String label,Runnable command){
        TextView b=label(label,12,WHITE,true);
        b.setSingleLine(true);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setGravity(Gravity.CENTER);
        b.setBackgroundColor(0x35232d42);
        b.setPadding(dp(8),0,dp(8),0);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(33),1);
        p.setMargins(dp(4),0,dp(4),0);
        row.addView(b,p);
        b.setClickable(true);b.setOnClickListener(v->command.run());
    }
    /**
     * Movie streams may include cinema letterbox bands in a 16:9 encoded
     * picture. Fit leaves BOTH the video frame and those bars visible on an
     * ultrawide 8:3 head unit, making the actual picture unnecessarily small.
     * Cinema scales only the PlayerView (not the control overlay), retaining
     * the stream's aspect ratio; Fill is an explicit crop-to-screen choice.
     * Default never changes the Fire TV layout or any standard-size device.
     */
    private String initialPictureSize(){
        if(!touchMode)return "fit";
        android.util.DisplayMetrics metrics=getResources().getDisplayMetrics();
        float ratio=metrics.heightPixels>0?
            (float)metrics.widthPixels/metrics.heightPixels:1f;
        String defaultMode=ratio>=2.35f?"cinema":"fit";
        String value=getSharedPreferences("elil_playback",MODE_PRIVATE)
            .getString("touch_picture_size",defaultMode);
        if(!"fit".equals(value)&&!"cinema".equals(value)&&!"fill".equals(value))
            return defaultMode;
        return value;
    }
    private void applyPictureSize(String choice){
        if(videoView==null)return;
        // Maintain original pixels and aspect ratio: no stretched faces.
        if(touchMode&&"fill".equals(choice)){
            videoView.setScaleX(1f);
            videoView.setScaleY(1f);
            videoView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_ZOOM);
        }else{
            videoView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
            float scale=touchMode&&"cinema".equals(choice)?1.25f:1f;
            videoView.setScaleX(scale);
            videoView.setScaleY(scale);
        }
    }
    private void choosePictureSize(){
        if(!touchMode||videoView==null)return;
        String current=initialPictureSize();
        final String[] modes={"fit","cinema","fill"};
        final String[] choices={
            "Fit · original picture, no cropping",
            "Cinema · 25% larger (recommended)",
            "Fill · edge-to-edge, may crop picture/subtitles"
        };
        int selected="cinema".equals(current)?1:"fill".equals(current)?2:0;
        new AlertDialog.Builder(this).setTitle("Picture size")
            .setSingleChoiceItems(choices,selected,(dialog,index)->{
                String mode=modes[index];
                getSharedPreferences("elil_playback",MODE_PRIVATE).edit()
                    .putString("touch_picture_size",mode).apply();
                applyPictureSize(mode);
                dialog.dismiss();
                if("fill".equals(mode))Toast.makeText(this,
                    "Fill can crop subtitles · switch to Fit if needed",
                    Toast.LENGTH_LONG).show();
                showControls();
            })
            .setNegativeButton("Cancel",null)
            .show();
    }
    private String time(long ms){
        if(ms<0)return "—";
        long sec=ms/1000;
        return String.format(Locale.UK,"%d:%02d:%02d",sec/3600,(sec/60)%60,sec%60);
    }
    private long bounded(long desired){
        if(player==null)return 0;
        long duration=player.getDuration();
        if(duration==C.TIME_UNSET||duration<=0)return Math.max(0,desired);
        return Math.max(0,Math.min(desired,duration-400));
    }
    private void seekBy(long ms){
        if(player==null)return;
        if(trickDirection!=0)endTrickplay(true);
        if(previewMs>=0)previewMs=bounded(previewMs+ms);
        else player.seekTo(bounded(player.getCurrentPosition()+ms));
        showControls();updateProgress();
    }
    private void updateProgress(){
        if(player==null||timeline==null)return;
        long duration=player.getDuration(),position=Math.max(0,
            previewMs>=0?previewMs:player.getCurrentPosition());
        boolean valid=duration!=C.TIME_UNSET&&duration>0;
        if(!touchDragging)timeline.setProgress(valid?(int)Math.min(1000,position*1000/duration):0);
        positionText.setText(time(position));durationText.setText(valid?time(duration):"—");
        // Enlarge only the live seek timestamp/speed, not the regular overlay.
        // Avoid repeated text layout work during the 60ms scrub redraw loop.
        if(largeScrubIndicators!=holding){
            largeScrubIndicators=holding;
            positionText.setTextSize(holding?18:12);
            positionText.setTypeface(null,holding?Typeface.BOLD:Typeface.NORMAL);
            speedBadge.setTextSize(holding?17:12);
        }
        boolean paused=!player.getPlayWhenReady();
        if(trickDirection!=0)speedBadge.setText((trickDirection>0?"▶▶ ":"◀◀ ")+targetSpeed+"×");
        else if(holding)speedBadge.setText((holdDirection>0?"▶ ":"◀ ")+
            scrubSpeed(SystemClock.uptimeMillis()-holdStartUptime)+"×");
        else speedBadge.setText(paused?"PAUSED":"");
    }
    private final Runnable ticker=new Runnable(){
        @Override public void run(){
            updateProgress();
            if(player!=null&&player.isPlaying()&&android.os.SystemClock.elapsedRealtime()-lastPersist>=10000){
                persist(false);lastPersist=android.os.SystemClock.elapsedRealtime();
            }
            handler.postDelayed(this,300);
        }
    };
    private final Runnable hide=new Runnable(){
        @Override public void run(){
            if(player!=null&&player.getPlayWhenReady()&&!holding&&trickDirection==0)hideControls();
        }
    };
    private void scheduleHide(){handler.removeCallbacks(hide);handler.postDelayed(hide,touchMode?3300:1050);}
    private void showControls(){
        handler.removeCallbacks(hide);
        if(controls==null)return;
        controls.animate().cancel();upperTitle.animate().cancel();
        controls.setVisibility(View.VISIBLE);upperTitle.setVisibility(View.VISIBLE);
        controls.animate().alpha(1f).setDuration(160).start();
        upperTitle.animate().alpha(1f).setDuration(160).start();
        controlsVisible=true;
        if(player!=null&&player.getPlayWhenReady()&&trickDirection==0&&!holding)
            scheduleHide();
    }
    private void hideControls(){
        handler.removeCallbacks(hide);
        if(controls==null)return;
        controlsVisible=false;
        controls.animate().cancel();upperTitle.animate().cancel();
        controls.animate().alpha(0f).setDuration(190)
            .withEndAction(()->{if(!controlsVisible)controls.setVisibility(View.GONE);}).start();
        upperTitle.animate().alpha(0f).setDuration(190)
            .withEndAction(()->{if(!controlsVisible)upperTitle.setVisibility(View.GONE);}).start();
    }
    /** The held-D-pad seek is time-based, not decoder-driven. A short tap
     * remains exactly +/-10 seconds. Ramp up quickly to 240x after 1.5s:
     * 0-0.5s: 15x; 0.5-1.0s: 60x; 1.0-1.5s: 120x; >=1.5s: 240x.
     * Speed is measured from the original ACTION_DOWN, not the 330ms timer.
     */
    private int scrubSpeed(long heldMs){
        if(heldMs<500L)return 15;
        if(heldMs<1000L)return 60;
        if(heldMs<1500L)return 120;
        return 240;
    }
    /** Integrate each speed interval from initial key-down. Never multiply
     * a possibly delayed handler tick by the current speed: doing so makes
     * scrubbing slower when the Firestick's UI is busy. Film time is in ms.
     */
    private long scrubDistanceMs(long heldMs){
        long ms=Math.max(0L,Math.min(heldMs,60L*60L*1000L));
        long distance=Math.min(ms,500L)*15L;
        if(ms>500L)distance+=Math.min(ms-500L,500L)*60L;
        if(ms>1000L)distance+=Math.min(ms-1000L,500L)*120L;
        if(ms>1500L)distance+=(ms-1500L)*240L;
        return distance;
    }
    /** Detect a long press even when the Firestick does not emit auto-repeat. */
    private final Runnable beginPendingHold=new Runnable(){
        @Override public void run(){
            if(player!=null&&pendingArrowDirection!=0&&!holding)
                startHold(pendingArrowDirection,pendingArrowDownTime);
        }
    };
    private void cancelPendingHold(){
        handler.removeCallbacks(beginPendingHold);
        pendingArrowDirection=0;
        pendingArrowDownTime=0L;
    }
    private final Runnable scrub=new Runnable(){
        @Override public void run(){
            if(player==null||!holding||holdDirection==0)return;
            long elapsed=Math.max(0L,SystemClock.uptimeMillis()-holdStartUptime);
            previewMs=bounded(holdBasePositionMs+holdDirection*scrubDistanceMs(elapsed));
            updateProgress();
            handler.postDelayed(this,SCRUB_TICK_MS);
        }
    };
    /** Android/Media3 does not offer reliable negative-speed playback.
     * Rewind therefore scrubs the position at an accurate 2x/4x/8x rate.
     */
    private final Runnable trickTick=new Runnable(){
        @Override public void run(){
            if(player==null||trickDirection!=-1)return;
            long now=SystemClock.uptimeMillis();
            long delta=Math.min(250L,Math.max(0L,now-lastTrickTickUptime));
            lastTrickTickUptime=now;
            previewMs=bounded(previewMs-delta*targetSpeed);
            updateProgress();
            handler.postDelayed(this,REVERSE_TICK_MS);
        }
    };
    private void stopHold(){
        holding=false;holdDirection=0;handler.removeCallbacks(scrub);
        if(previewMs>=0&&player!=null){player.seekTo(previewMs);previewMs=-1;}
        if(player!=null){
            if(wasPlayingBeforeHold)player.play();else player.pause();
        }
        updateProgress();
        if(player!=null&&player.getPlayWhenReady())scheduleHide();
    }
    private void startHold(int direction,long downTime){
        if(holding||player==null)return;
        // A held arrow exits fast-forward/rewind and starts a precise timeline scrub.
        if(trickDirection!=0)endTrickplay(true);
        holding=true;holdDirection=direction;
        wasPlayingBeforeHold=player.getPlayWhenReady();
        holdBasePositionMs=bounded(player.getCurrentPosition());
        previewMs=holdBasePositionMs;
        player.pause();
        long now=SystemClock.uptimeMillis();
        holdStartUptime=(downTime>0&&downTime<=now)?downTime:now;
        handler.removeCallbacks(scrub);handler.post(scrub);
        showControls();
    }
    private void restoreNormalForwardSpeed(){
        if(player==null)return;
        player.setPlaybackParameters(new PlaybackParameters(1f));
        player.setVolume(savedPlaybackVolume);
    }
    private void endTrickplay(boolean resume){
        if(trickDirection==0)return;
        boolean acceleratedForward=trickDirection>0;
        trickDirection=0;trickStep=-1;targetSpeed=1;
        handler.removeCallbacks(trickTick);
        if(acceleratedForward)restoreNormalForwardSpeed();
        if(previewMs>=0&&player!=null){player.seekTo(previewMs);previewMs=-1;}
        if(resume&&player!=null){
            if(wasPlayingBeforeTrickplay)player.play();else player.pause();
        }
        updateProgress();
    }
    private void cycleTrickplay(int direction){
        if(player==null)return;
        if(holding)stopHold();
        if(trickDirection==0){
            wasPlayingBeforeTrickplay=player.getPlayWhenReady();
            savedPlaybackVolume=player.getVolume();
        }
        boolean wasForward=trickDirection>0;
        trickStep=trickDirection==direction?(trickStep+1)%3:0;
        trickDirection=direction;
        targetSpeed=new int[]{2,4,8}[trickStep];
        handler.removeCallbacks(trickTick);
        if(direction>0){
            // Unlike the old frozen-frame preview, forward FF really plays video
            // faster (subject to decoder/bandwidth limits at higher speeds).
            if(previewMs>=0){player.seekTo(previewMs);previewMs=-1;}
            player.setVolume(0f); // no sped-up / distorted audio
            player.setPlaybackParameters(new PlaybackParameters((float)targetSpeed));
            player.play();
        }else{
            if(wasForward)restoreNormalForwardSpeed();
            if(previewMs<0)previewMs=bounded(player.getCurrentPosition());
            player.pause();
            lastTrickTickUptime=SystemClock.uptimeMillis();
            handler.post(trickTick);
        }
        showControls();updateProgress();
    }
    private void toggleWithOk(){
        if(player==null)return;
        if(trickDirection!=0){
            endTrickplay(false);
            player.play();
            showControls();
        }else if(player.getPlayWhenReady()){
            player.pause();
            showControls(); // Keep visible while paused with OK.
        }else{
            player.play();
            showControls(); // Hides after one second of playback.
        }
        updateProgress();
    }
    private void hardwarePlayback(int key){
        if(player==null)return;
        if(trickDirection!=0){
            endTrickplay(false);
            if(key==KeyEvent.KEYCODE_MEDIA_PAUSE)player.pause();
            else player.play(); // PLAY/PAUSE exits trick-play to normal 1x playback
            hideControls();updateProgress();return;
        }
        if(key==KeyEvent.KEYCODE_MEDIA_PLAY)player.play();
        else if(key==KeyEvent.KEYCODE_MEDIA_PAUSE)player.pause();
        else if(player.getPlayWhenReady())player.pause();
        else player.play();
        // Physical Play/Pause must never summon an overlay.
        hideControls();updateProgress();
    }
    /** Remote Menu (☰) opens the only playback settings panel. The timeline
     * stays button-free; no persistent controls obstruct the film.
     */
    private void choosePlaybackQuality(){
        cancelPendingHold();
        if(player==null||qualityBusy)return;
        String pref=getSharedPreferences("elil_playback",MODE_PRIVATE)
            .getString("preferred_quality","auto");
        int selected="standard".equals(pref)?1:"ultra".equals(pref)?2:0;
        final String[] names={"Auto (best available)","Standard","Ultra HD (when available)"};
        new AlertDialog.Builder(this)
            .setTitle("Playback quality")
            .setSingleChoiceItems(names,selected,(dialog,which)->{
                dialog.dismiss();
                String next=new String[]{"auto","standard","ultra"}[which];
                switchQuality(next);
            })
            .setNegativeButton("Cancel",null)
            .show();
    }
    private void switchQuality(String preference){
        if(player==null||qualityBusy)return;
        final boolean labelUhd="uhd".equals(film.quality);
        if("ultra".equals(preference)&&!labelUhd){
            Toast.makeText(this,"Ultra HD isn't listed for this film",Toast.LENGTH_LONG).show();
            return;
        }
        // Standard remains selectable without a membership.
        boolean wantUltra=labelUhd && !"standard".equals(preference);
        if(wantUltra==ultra){
            getSharedPreferences("elil_playback",MODE_PRIVATE)
                .edit().putString("preferred_quality",preference).apply();
            Toast.makeText(this,"Quality preference saved",Toast.LENGTH_SHORT).show();
            return;
        }
        qualityBusy=true;
        final boolean wasPlaying=player.getPlayWhenReady();
        final long at=Math.max(0,player.getCurrentPosition());
        final String referer=listingReferer;
        final boolean askingUltra=wantUltra;
        Toast.makeText(this,"Switching playback quality…",Toast.LENGTH_SHORT).show();
        qualityIo.submit(()->{
            try{
                EinthusanClient client=new EinthusanClient();client.initialize(getApplicationContext());
                // This explicitly validates the current login or restores an
                // optionally remembered encrypted login. Never bypass entitlement.
                if(askingUltra && !client.restoreSession(film.language) &&
                    "ultra".equals(preference))
                    throw new Exception("Ultra HD requires a verified Premium session");
                boolean selectedUltra=askingUltra && client.isSignedIn();
                EinthusanClient.Stream stream;
                try{
                    stream=client.resolve(film,referer,selectedUltra);
                }catch(Exception first){
                    if(!"auto".equals(preference) || !selectedUltra)throw first;
                    selectedUltra=false;
                    stream=client.resolve(film,referer,false);
                }
                final boolean resolvedUltra=selectedUltra;
                final EinthusanClient.Stream resolvedStream=stream;
                runOnUiThread(()->{
                    if(isFinishing()||player==null){qualityBusy=false;return;}
                    try{
                        if(trickDirection!=0)endTrickplay(false);
                        if(holding)stopHold();
                        DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory()
                            .setUserAgent(EinthusanClient.UA)
                            .setAllowCrossProtocolRedirects(false)
                            .setDefaultRequestProperties(resolvedStream.headers)
                            .setConnectTimeoutMs(14000).setReadTimeoutMs(16000);
                        player.setMediaSource(new DefaultMediaSourceFactory(
                            new DefaultDataSource.Factory(this,http)).createMediaSource(
                            new MediaItem.Builder().setUri(resolvedStream.url)
                                .setMimeType(MimeTypes.APPLICATION_M3U8).build()),at);
                        player.prepare();
                        if(wasPlaying)player.play();else player.pause();
                        ultra=resolvedUltra;
                        getSharedPreferences("elil_playback",MODE_PRIVATE)
                            .edit().putString("preferred_quality",preference).apply();
                        Toast.makeText(this,resolvedUltra?"Ultra HD selected":"Standard stream selected",Toast.LENGTH_SHORT).show();
                        showControls();
                    }catch(Exception error){
                        Toast.makeText(this,"Could not switch quality: "+error.getMessage(),Toast.LENGTH_LONG).show();
                    }finally{qualityBusy=false;}
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    qualityBusy=false;
                    if(!isFinishing())Toast.makeText(this,"Quality unavailable: "+e.getMessage(),Toast.LENGTH_LONG).show();
                });
            }
        });
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(player==null)return super.dispatchKeyEvent(event);
        int key=event.getKeyCode(),action=event.getAction();
        if(key==KeyEvent.KEYCODE_MENU){
            if(action==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)
                choosePlaybackQuality();
            return true;
        }
        if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){
            int dir=key==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1;
            if(action==KeyEvent.ACTION_DOWN){
                if(event.getRepeatCount()==0){
                    cancelPendingHold();
                    pendingArrowDirection=dir;
                    pendingArrowDownTime=event.getDownTime();
                    handler.postDelayed(beginPendingHold,HOLD_TRIGGER_MS);
                    showControls();
                }else if(!holding&&pendingArrowDirection==dir&&
                        event.getEventTime()-pendingArrowDownTime>=HOLD_TRIGGER_MS){
                    handler.removeCallbacks(beginPendingHold);
                    startHold(dir,pendingArrowDownTime);
                }
                return true;
            }
            if(action==KeyEvent.ACTION_UP){
                boolean shouldSeek=pendingArrowDirection==dir&&!holding;
                cancelPendingHold();
                if(holding&&holdDirection==dir)stopHold();
                else if(shouldSeek)seekBy(dir*10000L);
                return true;
            }
        }
        if(key==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD||key==KeyEvent.KEYCODE_MEDIA_REWIND){
            if(action==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)
                cycleTrickplay(key==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD?1:-1);
            return true;
        }
        if(key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||key==KeyEvent.KEYCODE_MEDIA_PLAY||
           key==KeyEvent.KEYCODE_MEDIA_PAUSE){
            if(action==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)
                hardwarePlayback(key);
            return true;
        }
        if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER){
            if(action==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)
                toggleWithOk();
            return true;
        }
        if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){
            if(action==KeyEvent.ACTION_DOWN)showControls();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    private void persist(boolean ended){
        if(player==null||!ready||history==null||film.id.isEmpty())return;
        long duration=player.getDuration();if(duration==C.TIME_UNSET||duration<0)duration=0;
        long pos=Math.max(0,player.getCurrentPosition());
        history.savePosition(profileId,film,pos,duration,ultra,ended);
    }
    @Override public void onBackPressed(){
        cancelPendingHold();
        if(holding)stopHold();
        if(trickDirection!=0)endTrickplay(true);
        if(controlsVisible&&!touchMode){hideControls();return;}
        super.onBackPressed();
    }
    @Override protected void onStart(){super.onStart();}
    @Override protected void onResume(){
        super.onResume();foreground=true;
        if(wasPlayingAtStop&&player!=null){player.play();wasPlayingAtStop=false;}
        refreshKeepScreenOn();
    }
    @Override protected void onPause(){
        cancelPendingHold();
        if(holding)stopHold();
        if(trickDirection!=0)endTrickplay(false);
        foreground=false;refreshKeepScreenOn();persist(completed);super.onPause();
    }
    @Override protected void onStop(){
        if(player!=null){
            wasPlayingAtStop=player.isPlaying();persist(completed);player.pause();
        }
        foreground=false;refreshKeepScreenOn();super.onStop();
    }
    @Override protected void onDestroy(){
        qualityIo.shutdownNow();
        handler.removeCallbacksAndMessages(null);
        if(player!=null){persist(completed);player.release();player=null;}
        foreground=false;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        super.onDestroy();
    }
}
