package com.example.einthusantv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.media3.exoplayer.offline.Download;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 1280x480 landscape touch interface. TV remote UI remains in MainActivity. */
@androidx.media3.common.util.UnstableApi
public final class TouchHomeActivity extends Activity {
    private static final int BG=0xff090e18, PANEL=0xff151f2c, GOLD=0xffefc680,
        WHITE=0xfff8f9fb, MUTED=0xffa6b3c5;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final EinthusanClient source=new EinthusanClient();
    private final PosterLoader posters=new PosterLoader();
    private ViewingStore viewing;
    private LinearLayout content,nav;
    private ScrollView scroll;
    private String language="tamil", section="Home", searchTerm="";
    private String nextPage="";
    private int generation=0;
    private boolean loading=false;
    private int posterWidth,posterHeight,navHeight;
    private boolean onDownloads=false;
    private boolean returningFromPlayer=false;
    private final Runnable downloadsPoll=new Runnable(){
        @Override public void run(){
            if(onDownloads&&!isFinishing()){
                showDownloads(false);
                handler.postDelayed(this,1800);
            }
        }
    };
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(1);return v;}
    private LinearLayout row(){LinearLayout v=new LinearLayout(this);v.setOrientation(0);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private LinearLayout.LayoutParams size(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    private GradientDrawable background(int color,int r){GradientDrawable v=new GradientDrawable();v.setColor(color);v.setCornerRadius(dp(r));return v;}
    private TextView text(String label,int font,int color,boolean bold){
        TextView v=new TextView(this);v.setText(label);v.setTextSize(font);v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        v.setSingleLine(true);v.setEllipsize(TextUtils.TruncateAt.END);return v;
    }
    private TextView button(String s,Runnable tap,boolean gold){
        TextView b=text(s,12,gold?BG:WHITE,true);
        b.setGravity(Gravity.CENTER);b.setPadding(dp(13),dp(3),dp(13),dp(3));
        b.setBackground(background(gold?GOLD:PANEL,10));
        b.setClickable(true);b.setFocusable(true);b.setOnClickListener(v->tap.run());return b;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(5894);
        viewing=new ViewingStore(this);source.initialize(this);
        float heightDp=getResources().getDisplayMetrics().heightPixels/
            getResources().getDisplayMetrics().density;
        // Deliberately do not assume 480 physical pixels equal 480 dp.
        navHeight=Math.max(37,Math.min(53,Math.round(heightDp*.16f)));
        posterHeight=Math.max(62,Math.min(125,Math.round(heightDp*.38f)));
        posterWidth=Math.max(66,Math.round(posterHeight*.77f));
        createShell();showHome();
        io.submit(()->{
            boolean signed=source.restoreSession(language);
            runOnUiThread(()->{
                if(!isFinishing())Toast.makeText(this,
                    signed?"Membership session restored":"Browse freely · sign in for Premium",Toast.LENGTH_SHORT).show();
            });
        });
    }
    @Override protected void onResume(){
        super.onResume();if(viewing!=null)viewing=new ViewingStore(this);
        if("Downloads".equals(section))showDownloads(true);
        else if(returningFromPlayer && "Home".equals(section))showHome();
        returningFromPlayer=false;
    }
    @Override protected void onDestroy(){
        onDownloads=false;handler.removeCallbacks(downloadsPoll);io.shutdownNow();super.onDestroy();
    }
    private void createShell(){
        LinearLayout root=column();root.setBackgroundColor(BG);
        setContentView(root);
        nav=row();nav.setPadding(dp(9),0,dp(9),0);
        nav.setBackgroundColor(0xff101723);
        root.addView(nav,size(-1,navHeight));
        ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.ezhil_header);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mark.setContentDescription("எழில் TV");
        nav.addView(mark,size(90,navHeight-3));
        addNav("Home",this::showHome);
        addNav("Movies",()->showCategory("Recently Added",""));
        addNav("Search",this::search);
        addNav("My List",this::showMyList);
        addNav("Downloads",()->showDownloads(true));
        addNav("Profile",this::profiles);
        addNav("⚙",this::settings);
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        content=column();content.setPadding(dp(14),dp(10),dp(14),dp(16));
        scroll.addView(content);
    }
    private void addNav(String t,Runnable open){
        TextView b=text(t,11,WHITE,false);b.setPadding(dp(12),0,dp(12),0);
        b.setGravity(Gravity.CENTER);b.setClickable(true);b.setOnClickListener(v->open.run());
        nav.addView(b,new LinearLayout.LayoutParams(-2,-1));
    }
    private void begin(String name){
        ++generation;section=name;onDownloads=false;loading=false;
        handler.removeCallbacks(downloadsPoll);
        content.removeAllViews();scroll.scrollTo(0,0);
    }
    private void heading(String text){
        TextView h=text(text,18,WHITE,true);
        content.addView(h,size(-1,29));
    }
    private void message(String message){
        TextView v=text(message,12,MUTED,false);
        v.setSingleLine(false);v.setPadding(0,dp(4),0,dp(7));
        content.addView(v,new LinearLayout.LayoutParams(-1,-2));
    }
    private void rail(String heading,List<Film> films){
        if(films==null||films.isEmpty())return;
        TextView title=text(heading,14,GOLD,true);
        LinearLayout.LayoutParams p=size(-1,26);p.topMargin=dp(7);
        content.addView(title,p);
        HorizontalScrollView horizontal=new HorizontalScrollView(this);
        horizontal.setHorizontalScrollBarEnabled(false);
        LinearLayout cards=row();cards.setGravity(Gravity.TOP);
        horizontal.addView(cards);
        content.addView(horizontal,size(-1,posterHeight+32));
        for(Film film:films){
            LinearLayout tile=column();
            LinearLayout.LayoutParams tp=size(posterWidth,posterHeight+30);
            tp.rightMargin=dp(10);cards.addView(tile,tp);
            ImageView img=new ImageView(this);img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setBackground(background(PANEL,7));img.setClipToOutline(true);
            tile.addView(img,size(posterWidth,posterHeight));
            posters.load(this,img,film.poster);
            TextView label=text(film.title,11,WHITE,false);tile.addView(label,size(posterWidth,26));
            tile.setClickable(true);tile.setOnClickListener(v->filmActions(film));
        }
    }
    private void showHome(){
        begin("Home");
        heading("Watch something great");
        List<Film> continueFilms=new ArrayList<>();
        for(ViewingStore.Entry e:viewing.continueWatching())continueFilms.add(e.film);
        rail("Continue Watching",continueFilms);
        List<Film> saved=new ArrayList<>();
        for(ViewingStore.Entry e:viewing.myList())saved.add(e.film);
        rail("My List",saved);
        int gen=generation;
        for(String category:new String[]{"Recently Added","Popular","Featured"}){
            // Each response is rendered without replacing the rest of the screen.
            io.submit(()->{
                try{
                    EinthusanClient.Page result=source.browse(source.listingUrl(language,category,""));
                    runOnUiThread(()->{if(!isFinishing()&&generation==gen)
                        rail(category,result.films);});
                }catch(Exception e){
                    runOnUiThread(()->{if(!isFinishing()&&generation==gen)
                        message(category+" unavailable — retry when connected");});
                }
            });
        }
    }
    private void showCategory(String category,String query){
        begin(query.isEmpty()?category:"Search");
        searchTerm=query;
        heading(query.isEmpty()?"Movies · "+category:"Results for “"+query+"”");
        LinearLayout tabs=row();
        for(String name:new String[]{"Recently Added","Popular","Featured","Staff Picks","Ultra HD"}){
            TextView b=button(name,()->showCategory(name,""),name.equals(category));
            LinearLayout.LayoutParams p=size(-2,32);p.rightMargin=dp(7);
            tabs.addView(b,p);
        }
        HorizontalScrollView tabScroll=new HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);tabScroll.addView(tabs);
        content.addView(tabScroll,size(-1,38));
        nextPage=source.listingUrl(language,category,query);
        loadMore(category,query);
    }
    private void loadMore(String category,String query){
        String cursor=nextPage;
        if(loading||cursor==null||cursor.isEmpty())return;
        loading=true;int gen=generation;
        message("Loading films…");
        io.submit(()->{
            try{
                EinthusanClient.Page page=source.browse(cursor);
                runOnUiThread(()->{
                    if(isFinishing()||generation!=gen)return;
                    loading=false;nextPage=page.next;
                    List<Film> entries=page.films;
                    if("Ultra HD".equals(category)){
                        entries=new ArrayList<>();
                        for(Film f:page.films)if("uhd".equals(f.quality))entries.add(f);
                    }
                    rail(query.isEmpty()?category:"Search results",entries);
                    if(!nextPage.isEmpty()){
                        TextView more=button("Load more films",()->loadMore(category,query),false);
                        content.addView(more,size(145,38));
                    }
                });
            }catch(Exception e){runOnUiThread(()->{
                if(generation==gen){loading=false;message("Unable to load: "+e.getMessage());}
            });}
        });
    }
    private void search(){
        EditText field=new EditText(this);field.setSingleLine(true);
        field.setHint("Film title");field.setInputType(InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(this).setTitle("Search films")
            .setView(field).setPositiveButton("Search",(d,w)->{
                String q=field.getText().toString().trim();
                if(!q.isEmpty())showCategory("Recently Added",q);
            }).setNegativeButton("Cancel",null).show();
    }
    private void showMyList(){
        begin("My List");heading("My List · "+viewing.activeName());
        List<Film> list=new ArrayList<>();
        for(ViewingStore.Entry e:viewing.myList())list.add(e.film);
        if(list.isEmpty())message("Films you save will appear here.");
        else rail("Saved films",list);
    }
    private void filmActions(Film film){
        ViewingStore.Entry entry=viewing.entry(film);
        boolean saved=viewing.isSaved(film);
        Download download=OfflineLibrary.get(this).find(film);
        String offline=download==null?"↓ Download for offline":
            download.state==Download.STATE_COMPLETED?"▶ Watch offline":"View download progress";
        String[] options={entry!=null&&entry.canResume()?"▶ Resume":"▶ Play",
            offline,saved?"Remove from My List":"Add to My List","Film information"};
        new AlertDialog.Builder(this).setTitle(film.title)
            .setItems(options,(d,index)->{
                if(index==0)stream(film,entry!=null&&entry.canResume());
                else if(index==1){
                    if(download==null)download(film);
                    else if(download.state==Download.STATE_COMPLETED){
                        Intent offlinePlaybackIntent=OfflineLibrary.get(this).playbackIntent(this,download,viewing);
                        offlinePlaybackIntent.putExtra("touch_mode",true);
                        returningFromPlayer=true;startActivity(offlinePlaybackIntent);
                    }else showDownloads(true);
                }else if(index==2){viewing.setSaved(film,!saved);showHome();}
                else new AlertDialog.Builder(this).setTitle(film.title)
                    .setMessage(film.synopsis.isEmpty()?"No synopsis available":film.synopsis)
                    .setPositiveButton("Play",(dialog,which)->stream(film,false))
                    .setNegativeButton("Close",null).show();
            }).show();
    }
    private void stream(Film film,boolean resume){
        String ref=source.listingUrl(film.language,"Recently Added","");
        boolean ultra=source.isSignedIn()&&"uhd".equals(film.quality) &&
            !"standard".equals(getSharedPreferences("elil_playback",MODE_PRIVATE)
                .getString("preferred_quality","auto"));
        ViewingStore.Entry past=viewing.entry(film);
        long start=resume&&past!=null?past.positionMs:0L;
        String profile=viewing.activeId();
        Toast.makeText(this,"Preparing "+film.title,Toast.LENGTH_SHORT).show();
        io.submit(()->{
            try{
                boolean useUltra=ultra;EinthusanClient.Stream result;
                try{result=source.resolve(film,ref,useUltra);}
                catch(Exception e){if(!useUltra)throw e;useUltra=false;result=source.resolve(film,ref,false);}
                final boolean chosen=useUltra;final EinthusanClient.Stream s=result;
                runOnUiThread(()->{
                    if(isFinishing())return;
                    viewing.begin(profile,film,chosen,!resume);
                    Intent i=new Intent(this,PlayerActivity.class);
                    i.putExtra("touch_mode",true);i.putExtra("video_url",s.url);
                    i.putExtra("video_headers",new HashMap<>(s.headers));
                    fillPlayerFilm(i,film,profile,chosen,start,ref);
                    returningFromPlayer=true;startActivity(i);
                });
            }catch(Exception e){runOnUiThread(()->error("Playback unavailable",e.getMessage()));}
        });
    }
    private static void fillPlayerFilm(Intent i,Film f,String profile,boolean ultra,long at,String referer){
        i.putExtra("video_title",f.title);i.putExtra("film_id",f.id);
        i.putExtra("film_language",f.language);i.putExtra("film_poster",f.poster);
        i.putExtra("film_synopsis",f.synopsis);i.putExtra("film_url",f.detailUrl);
        i.putExtra("film_quality",f.quality);i.putExtra("film_badge",f.badge);
        i.putExtra("film_listing_referer",referer);i.putExtra("profile_id",profile);
        i.putExtra("requested_ultra",ultra);i.putExtra("start_position_ms",at);
    }
    private void download(Film film){
        new AlertDialog.Builder(this).setTitle("Download "+film.title+"?")
            .setMessage("Save this film in எழில் TV's private offline library. Downloads use device storage and can be deleted at any time.")
            .setPositiveButton("Download",(d,w)->{
                Toast.makeText(this,"Preparing download…",Toast.LENGTH_SHORT).show();
                io.submit(()->{
                    try{
                        boolean ultra=source.isSignedIn()&&"uhd".equals(film.quality);
                        EinthusanClient.Stream stream;boolean chosen=ultra;
                        String ref=source.listingUrl(film.language,"Recently Added","");
                        try{stream=source.resolve(film,ref,chosen);}
                        catch(Exception e){if(!chosen)throw e;chosen=false;stream=source.resolve(film,ref,false);}
                        EinthusanClient.Stream s=stream;boolean u=chosen;
                        runOnUiThread(()->{
                            try{OfflineLibrary.get(this).enqueue(film,s,u);
                                Toast.makeText(this,"Download queued",Toast.LENGTH_SHORT).show();showDownloads(true);
                            }catch(Exception e){error("Download unavailable",e.getMessage());}
                        });
                    }catch(Exception e){runOnUiThread(()->error("Download unavailable",e.getMessage()));}
                });
            }).setNegativeButton("Cancel",null).show();
    }
    private void showDownloads(boolean reset){
        if(reset){begin("Downloads");}
        else if(!"Downloads".equals(section))return;
        onDownloads=true;content.removeAllViews();
        heading("My Downloads");
        message("Completed films play without internet · Files are kept inside எழில் TV");
        List<Download> all=OfflineLibrary.get(this).all();
        if(all.isEmpty())message("No downloads yet. Open a film and choose Download.");
        for(Download download:all){
            Film f=OfflineLibrary.film(download);if(f==null)continue;
            LinearLayout line=row();
            TextView label=text(f.title+"  ·  "+OfflineLibrary.status(download),12,WHITE,false);
            line.addView(label,new LinearLayout.LayoutParams(0,dp(40),1));
            if(download.state==Download.STATE_COMPLETED){
                TextView play=button("Watch Offline",()->{
                    Intent offline=OfflineLibrary.get(this).playbackIntent(this,download,viewing);
                    offline.putExtra("touch_mode",true);
                    returningFromPlayer=true;startActivity(offline);
                },true);
                line.addView(play,size(118,34));
            }
            TextView del=button("Delete",()->new AlertDialog.Builder(this)
                .setTitle("Delete "+f.title+"?")
                .setMessage("Remove the downloaded media and free its storage space? Watch history and My List will not be deleted.")
                .setPositiveButton("Delete",(dialog,which)->{
                    OfflineLibrary.get(this).delete(download.request.id);
                    handler.postDelayed(()->showDownloads(false),500);
                }).setNegativeButton("Cancel",null).show(),false);
            LinearLayout.LayoutParams deleteParams=size(83,34);deleteParams.leftMargin=dp(8);
            line.addView(del,deleteParams);
            content.addView(line,size(-1,46));
        }
        handler.removeCallbacks(downloadsPoll);
        handler.postDelayed(downloadsPoll,1800);
    }
    private void profiles(){
        List<ViewingStore.Profile> profiles=viewing.profiles();
        String[] labels=new String[profiles.size()];int current=0;
        for(int i=0;i<labels.length;i++){
            labels[i]=profiles.get(i).name;
            if(viewing.activeId().equals(profiles.get(i).id))current=i;
        }
        new AlertDialog.Builder(this).setTitle("Choose profile")
            .setSingleChoiceItems(labels,current,(dialog,which)->{
                viewing.switchTo(profiles.get(which).id);dialog.dismiss();showHome();
            }).setNegativeButton("Close",null).show();
    }
    private void settings(){
        final String[] opts={"Playback quality","Sign in / Membership",
            "Switch to TV mode","Language","App updates","Profile"};
        new AlertDialog.Builder(this).setTitle("எழில் TV · Settings")
            .setItems(opts,(d,i)->{
                if(i==0)quality();else if(i==1)login();
                else if(i==2){
                    getSharedPreferences("elil_ui",MODE_PRIVATE).edit()
                        .putString("mode","tv").apply();
                    startActivity(new Intent(this,MainActivity.class));finish();
                }else if(i==3)languages();
                else if(i==4)startActivity(new Intent(this,UpdateActivity.class));
                else profiles();
            }).show();
    }
    private void languages(){
        String[] names={"Tamil","Hindi","Telugu","Malayalam","Kannada","Bengali","Marathi","Punjabi"};
        new AlertDialog.Builder(this).setTitle("Catalogue language")
            .setItems(names,(d,i)->{language=names[i].toLowerCase(Locale.ROOT);showHome();})
            .show();
    }
    private void quality(){
        String[] opts={"Auto","Standard","Ultra HD when available"};
        String pref=getSharedPreferences("elil_playback",MODE_PRIVATE)
            .getString("preferred_quality","auto");
        int value="standard".equals(pref)?1:"ultra".equals(pref)?2:0;
        new AlertDialog.Builder(this).setTitle("Playback quality")
            .setSingleChoiceItems(opts,value,(d,i)->{
                getSharedPreferences("elil_playback",MODE_PRIVATE).edit()
                    .putString("preferred_quality",new String[]{"auto","standard","ultra"}[i]).apply();
                d.dismiss();
            }).setNegativeButton("Cancel",null).show();
    }
    private void login(){
        LinearLayout form=column();form.setPadding(dp(16),dp(6),dp(16),0);
        EditText email=new EditText(this);email.setHint("Email address");email.setSingleLine(true);
        email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText pass=new EditText(this);pass.setHint("Password");pass.setSingleLine(true);
        pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        android.widget.CheckBox remember=new android.widget.CheckBox(this);
        remember.setText("Remember login securely on this device");
        remember.setTextSize(12);
        form.addView(email,size(-1,47));form.addView(pass,size(-1,47));
        form.addView(remember,size(-1,37));
        new AlertDialog.Builder(this).setTitle("Membership sign-in")
            .setView(form).setPositiveButton("Sign in",(d,w)->{
                String mail=email.getText().toString(),password=pass.getText().toString();
                io.submit(()->{
                    try{
                        EinthusanClient.LoginResult res=source.login(mail,password,language);
                        if(res.verified&&remember.isChecked())source.rememberLogin(mail,password);
                        runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Account")
                            .setMessage(res.message).setPositiveButton("OK",null).show());
                    }catch(Exception e){runOnUiThread(()->error("Sign-in unavailable",e.getMessage()));}
                });
            }).setNegativeButton("Cancel",null).show();
    }
    private void error(String title,String body){
        if(!isFinishing())new AlertDialog.Builder(this).setTitle(title)
            .setMessage(body==null?"Please try again":body)
            .setPositiveButton("OK",null).show();
    }
}
