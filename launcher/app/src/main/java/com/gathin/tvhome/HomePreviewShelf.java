package com.gathin.tvhome;

import android.app.Activity;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.content.pm.PackageManager;
import android.graphics.PorterDuff;
import android.graphics.drawable.ColorDrawable;
import org.json.JSONObject;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
/** Screenshot-shaped preview presentation layer. The legacy grid remains untouched behind it. */
final class HomePreviewShelf {
    private static final int MAX_ITEMS = 12;
    private static long weatherAt;
    private static String weatherValue = "--°";
    private final MainActivity activity;
    private final FrameLayout root;
    private final float density;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final PosterLoader posters;
    private final Map<String,List<PreviewModels.CardItem>> cache = new HashMap<>();
    private final Map<String,List<WatchNextItem>> continueCache = new HashMap<>();
    private final FrameLayout panel;
    private final PreviewBackground previewBackground;
    private final LinearLayout content, tabs, cards, dock;
    private final TextView weather, time, date, empty, sourceLabel;
    private final List<TextView> tabViews = new ArrayList<>();
    private final List<View> contentViews = new ArrayList<>();
    private final List<View> utilityViews = new ArrayList<>();
    private final List<List<PreviewModels.CardItem>> tabItems = new ArrayList<>();
    private final List<List<WatchNextItem>> tabContinueItems = new ArrayList<>();
    private final Map<String,Integer> selectedTabs = new HashMap<>();
    private List<PreviewModels.ChannelRow> rows = Collections.emptyList();
    private List<PreviewModels.CardItem> items = Collections.emptyList();
    private String packageName;
    private String label;
    private int generation;
    private int lastTile = -1;
    private int selectedTab;
    private boolean released;
    private boolean gridMode;
    private boolean shelfContentVisible = true;
    private enum Region { UTILITY, TABS, CONTENT, DOCK }
    private Region region = Region.DOCK;
    private int utilityIndex;
    private int posterCount;

    HomePreviewShelf(MainActivity a, FrameLayout r, float d) {
        activity=a; root=r; density=d; posters=new PosterLoader(a, 8);
        panel=new FrameLayout(a); panel.setVisibility(View.GONE); panel.setFocusable(true); panel.setClipChildren(false);
        panel.setBackgroundColor(0xFF07091C);
        previewBackground=new PreviewBackground();
        panel.addView(previewBackground,new FrameLayout.LayoutParams(-1,-1));
        root.addView(panel,new FrameLayout.LayoutParams(-1,-1));
        content=new LinearLayout(a); content.setOrientation(LinearLayout.VERTICAL); content.setPadding(dp(24),dp(20),dp(24),0); content.setClipChildren(false);
        panel.addView(content,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout status=new LinearLayout(a); status.setGravity(Gravity.TOP); status.setClipChildren(false);
        LinearLayout left=new LinearLayout(a); left.setOrientation(LinearLayout.VERTICAL);
        weather=txt("--°",10,0xD6C2C7E4); weather.setLetterSpacing(.16f);
        LinearLayout row=new LinearLayout(a); row.setGravity(Gravity.BOTTOM);
        time=txt("",46,Color.WHITE); time.setTypeface(android.graphics.Typeface.create("sans-serif-light",android.graphics.Typeface.NORMAL));
        date=txt("",11,0xE6D7DAF2); date.setLetterSpacing(.14f); date.setGravity(Gravity.BOTTOM);
        View div=new View(a); div.setBackgroundColor(0x73AEB5D6);
        row.addView(time,new LinearLayout.LayoutParams(dp(230),dp(54))); row.addView(div,new LinearLayout.LayoutParams(dp(1),dp(34))); ((LinearLayout.LayoutParams)div.getLayoutParams()).setMargins(dp(10),0,dp(16),dp(2)); row.addView(date,new LinearLayout.LayoutParams(0,dp(34),1));
        left.addView(weather,new LinearLayout.LayoutParams(-1,dp(18))); left.addView(row,new LinearLayout.LayoutParams(dp(520),dp(58)));
        status.addView(left,new LinearLayout.LayoutParams(0,dp(94),1));
        LinearLayout utilities=new LinearLayout(a); utilities.setGravity(Gravity.TOP); utilities.setPadding(0,dp(4),0,0);
        int[] icons={R.drawable.ic_pv_inputs,R.drawable.ic_pv_settings,R.drawable.ic_pv_library}; String[] names={"Inputs","Settings","App library"}; String[] labels={"Inputs","Settings","Apps"};
        for(int i=0;i<3;i++){ LinearLayout b=utilityButton(icons[i],names[i],labels[i]); utilityViews.add(b); final int n=i; b.setOnClickListener(v->{ if(n==0) activity.findViewById(com.gathin.tvhome.R.id.btnInputs).performClick(); else if(n==1) activity.findViewById(com.gathin.tvhome.R.id.btnSettings).performClick(); else activity.findViewById(com.gathin.tvhome.R.id.btnLibraryTop).performClick(); }); utilities.addView(b,new LinearLayout.LayoutParams(-2,dp(42))); if(i<2)((LinearLayout.LayoutParams)b.getLayoutParams()).rightMargin=dp(10); }
        status.addView(utilities,new LinearLayout.LayoutParams(-2,dp(48)));
        content.addView(status,new LinearLayout.LayoutParams(-1,dp(94)));
        tabs=new LinearLayout(a); tabs.setGravity(Gravity.BOTTOM); tabs.setPadding(dp(66),dp(4),dp(66),0); content.addView(tabs,new LinearLayout.LayoutParams(-1,dp(36)));
        sourceLabel=txt("",11,0xFFBEC4E5); sourceLabel.setGravity(Gravity.RIGHT|Gravity.BOTTOM); sourceLabel.setSingleLine(true); sourceLabel.setEllipsize(TextUtils.TruncateAt.END);
        cards=new LinearLayout(a); cards.setGravity(Gravity.TOP); cards.setClipChildren(true); cards.setPadding(dp(66),0,dp(66),0); content.addView(cards,new LinearLayout.LayoutParams(-1,dp(220)));
        empty=txt("",18,Color.WHITE); empty.setGravity(Gravity.CENTER); empty.setPadding(dp(66),0,dp(66),0); empty.setVisibility(View.GONE); content.addView(empty,new LinearLayout.LayoutParams(-1,dp(220)));
        dock=new LinearLayout(a); dock.setGravity(Gravity.CENTER); dock.setPadding(dp(14),dp(14),dp(14),dp(14)); dock.setClipChildren(false); GradientDrawable db=bg(0xEB0C112B,0x3D6B77A8,22); dock.setBackground(db); FrameLayout.LayoutParams dl=new FrameLayout.LayoutParams(-1,dp(90),Gravity.BOTTOM); dl.setMargins(dp(34),0,dp(34),dp(18)); panel.addView(dock,dl);
        updateClock();
        loadWeather();
    }

    private void loadWeather(){
        weather.setText(weatherValue);
        if(System.currentTimeMillis()-weatherAt < 600000L)return;
        executor.execute(()->{
            String value=null; HttpURLConnection c=null;
            try { c=(HttpURLConnection)new URL("https://api.open-meteo.com/v1/forecast?latitude=43.7315&longitude=-79.7624&current=temperature_2m,weather_code&timezone=America%2FToronto").openConnection();
                c.setConnectTimeout(2500); c.setReadTimeout(2500); c.setRequestMethod("GET");
                if(c.getResponseCode()==200){ InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] b=new byte[512]; int n; while((n=in.read(b))>0)out.write(b,0,n);
                    JSONObject current=new JSONObject(out.toString("UTF-8")).optJSONObject("current");
                    if(current!=null && current.has("temperature_2m")){String cnd=condition(current.optInt("weather_code",-1));value=Math.round((float)current.getDouble("temperature_2m"))+"°"+(cnd.isEmpty()?"":" "+cnd);}
                }
            } catch(Exception ignored){} finally {if(c!=null)c.disconnect();}
            final String result=value; main.post(()->{ if(result!=null&&!result.isEmpty()){ weatherValue=result; weatherAt=System.currentTimeMillis(); weather.setText(result); } });
        });
    }
    private String condition(int c){if(c==0)return "CLEAR";if(c==1||c==2)return "CLOUDY";if(c==3)return "OVERCAST";if(c==45||c==48)return "FOG";if(c>=51&&c<=67||c>=80&&c<=82)return "SHOWERS";if(c>=71&&c<=77||c>=85&&c<=86)return "SNOW";if(c>=95)return "RAIN";return "";}
    private LinearLayout utilityButton(int res,String desc,String label){LinearLayout b=new LinearLayout(activity);b.setOrientation(LinearLayout.HORIZONTAL);b.setGravity(Gravity.CENTER_VERTICAL);b.setFocusable(true);b.setContentDescription(desc);b.setPadding(dp(13),0,dp(14),0);b.setBackground(ringDrawable(0x1F111630,0x526A70A2,21,1));ImageView ic=new ImageView(activity);ic.setImageResource(res);ic.setScaleType(ImageView.ScaleType.CENTER);ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);b.addView(ic,new LinearLayout.LayoutParams(dp(18),dp(18)));TextView tv=txt(label,12,0xFFE6E8FA);tv.setTypeface(null,1);tv.setLetterSpacing(.05f);tv.setSingleLine(true);tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-2,-2);tp.leftMargin=dp(7);b.addView(tv,tp);b.setOnFocusChangeListener((x,f)->{x.setScaleX(f?1.05f:1f);x.setScaleY(f?1.05f:1f);x.setBackground(ringDrawable(f?0xCC182A55:0x1F111630,f?0xFF50B7FF:0x526A70A2,21,f?2:1));if(f){region=Region.UTILITY;concealShelfContent();}});return b;}
    private TextView txt(String s,float size,int color){ TextView v=new TextView(activity); v.setText(s); v.setTextColor(color); v.setTextSize(size); v.setFontFeatureSettings("tnum"); v.setIncludeFontPadding(false); return v; }
    private GradientDrawable bg(int color,int stroke,float radius){ GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));if(stroke!=0)g.setStroke(dp(stroke==0?0:1),stroke);return g; }
    private int dp(float x){return Math.round(x*density);}

    private void updateShelfVisibility(){boolean show=shelfContentVisible;tabs.setVisibility(show?View.VISIBLE:View.INVISIBLE);if(!show){cards.setVisibility(View.GONE);empty.setVisibility(View.GONE);return;}boolean emptyState=items.isEmpty()&&continueItems.isEmpty()&&tabViews.isEmpty()&&label!=null&&!label.isEmpty();cards.setVisibility(emptyState?View.GONE:View.VISIBLE);empty.setVisibility(emptyState?View.VISIBLE:View.GONE);}
    private void concealShelfContent(){shelfContentVisible=false;updateShelfVisibility();previewBackground.setAmbientColor(0xFF3036E8);}
    private void revealShelfContent(){shelfContentVisible=true;updateShelfVisibility();if(packageName!=null&&!packageName.isEmpty())previewBackground.setAmbientColor(activity.previewAmbientColorAt(activity.previewDockPositionForPackage(packageName)));}
    void showForApp(String pkg,String appLabel,float ignored){
        if(released||pkg==null||pkg.isEmpty()||activity.checkSelfPermission(TvPreviewRepository.PERMISSION_READ_TV_LISTINGS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){hide();return;}
        packageName=pkg; label=appLabel==null?pkg:appLabel; gridMode=false; shelfContentVisible=true; final int request=++generation; panel.setVisibility(View.VISIBLE); activity.suppressPreviewHero(true); previewBackground.setAmbientColor(activity.previewAmbientColorAt(activity.previewDockPositionForPackage(pkg))); root.findViewById(R.id.grid).setVisibility(View.INVISIBLE);
        updateClock(); buildDock(); updateShelfVisibility();
        List<PreviewModels.CardItem> ready=cache.get(pkg); List<WatchNextItem> readyContinue=continueCache.get(pkg);
        if(ready!=null&&readyContinue!=null){items=ready;continueItems=readyContinue;build(request);return;}
        executor.execute(()->{List<PreviewModels.CardItem> result=new ArrayList<>();List<PreviewModels.ChannelRow> loaded=Collections.emptyList();List<WatchNextItem> cont=Collections.emptyList();try{TvPreviewRepository.LoadResult lr=TvPreviewRepository.load(activity);loaded=lr.rows;for(PreviewModels.ChannelRow r:loaded)if(pkg.equals(r.packageName))result.addAll(r.items);}catch(RuntimeException ignored2){} try{cont=ContinueHistory.mergeAll(activity,new WatchNextRepository(activity).queryAll(),System.currentTimeMillis());}catch(SecurityException ignored3){} catch(RuntimeException ignored4){} if(result.size()>MAX_ITEMS)result=new ArrayList<>(result.subList(0,MAX_ITEMS)); final List<PreviewModels.CardItem> out=result; final List<WatchNextItem> cc=perPackage(cont,pkg); final List<PreviewModels.ChannelRow> rr=loaded; main.post(()->{if(request!=generation||released||!pkg.equals(packageName))return;rows=rr;cache.put(pkg,out);continueCache.put(pkg,cc);items=out;continueItems=cc;build(request);});});
    }
    private List<WatchNextItem> continueItems=Collections.emptyList();
    private List<WatchNextItem> perPackage(List<WatchNextItem> all,String pkg){List<WatchNextItem> out=new ArrayList<>();for(WatchNextItem i:all)if(pkg.equals(i.packageName)&&out.size()<8)out.add(i);return out;}
    private void build(int request){ if(request!=generation)return; tabs.removeAllViews();tabViews.clear();tabItems.clear();tabContinueItems.clear(); cards.removeAllViews(); contentViews.clear(); posterCount=0; sourceLabel.setText(label+" · "+(items.size()+continueItems.size())); if(items.isEmpty()&&continueItems.isEmpty()){empty.setText("No previews available\nOpen "+label+" to browse");updateShelfVisibility();return;} Map<String,List<PreviewModels.CardItem>> by=new java.util.LinkedHashMap<>(); for(PreviewModels.ChannelRow r:rows)if(packageName.equals(r.packageName)&&!r.items.isEmpty())by.computeIfAbsent(r.channelTitle.isEmpty()?"Preview":r.channelTitle,k->new ArrayList<>()).addAll(r.items);
        if(!continueItems.isEmpty())addContinueTab(continueItems);
        if(by.isEmpty()&&!items.isEmpty())by.put("Preview",items); boolean single=by.size()==1; boolean youtube=label.toLowerCase(java.util.Locale.ROOT).contains("youtube")||packageName.toLowerCase(java.util.Locale.ROOT).contains("youtube");
        if(single){List<PreviewModels.CardItem> all=new ArrayList<>(items);addTab("Recommended",sorted(all,false,false));addTab("Trending",sorted(all,true,false));}
        else if(youtube){Map<String,List<PreviewModels.CardItem>> ordered=new java.util.LinkedHashMap<>();Map<String,String> fullNames=new HashMap<>();String[] pref={"recommended","trending","free movies","music","subscriptions"};for(String p:pref)for(Map.Entry<String,List<PreviewModels.CardItem>> e:by.entrySet())if(normalizeChannel(e.getKey()).equals(p)){ordered.put(shortChannel(e.getKey()),e.getValue());fullNames.put(shortChannel(e.getKey()),e.getKey());}for(Map.Entry<String,List<PreviewModels.CardItem>> e:by.entrySet())if(!ordered.containsKey(shortChannel(e.getKey()))){ordered.put(shortChannel(e.getKey()),e.getValue());fullNames.put(shortChannel(e.getKey()),e.getKey());}for(Map.Entry<String,List<PreviewModels.CardItem>> e:ordered.entrySet()){addTab(e.getKey(),e.getValue());tabViews.get(tabViews.size()-1).setContentDescription(fullNames.get(e.getKey())+" tab");}}
        else for(Map.Entry<String,List<PreviewModels.CardItem>> e:by.entrySet())addTab(e.getKey(),e.getValue()); tabs.addView(sourceLabel,new LinearLayout.LayoutParams(0,dp(28),1));
        selectedTab=Math.max(0,Math.min(selectedTabs.containsKey(packageName)?selectedTabs.get(packageName):0,tabViews.size()-1)); buildContentForTab(); if(!tabViews.isEmpty()){tabViews.get(selectedTab).setTextColor(Color.WHITE);tabViews.get(selectedTab).setTypeface(null,1);} updateShelfVisibility();}
    private List<PreviewModels.CardItem> sorted(List<PreviewModels.CardItem> in,boolean weight,boolean cont){java.util.ArrayList<PreviewModels.CardItem> out=new java.util.ArrayList<>(in);java.util.Collections.sort(out,(a,b)->{if(cont){int c=Long.compare(b.playbackPositionMillis,a.playbackPositionMillis);if(c!=0)return c;}if(weight){int c=Integer.compare(b.weight,a.weight);if(c!=0)return c;}return Integer.compare(a.order,b.order);});if(cont)out.removeIf(x->x.playbackPositionMillis<=0||(x.durationMillis>0&&x.playbackPositionMillis>=x.durationMillis));return out;}
    private String normalizeChannel(String s){String x=s.toLowerCase(java.util.Locale.ROOT).replace("from youtube","").replace("for you","").trim();if(x.startsWith("recommended"))return "recommended";if(x.startsWith("trending"))return "trending";if(x.startsWith("free movies"))return "free movies";if(x.contains("music"))return "music";if(x.startsWith("subscription"))return "subscriptions";return x;}
    private String shortChannel(String s){String n=normalizeChannel(s);if(n.equals("recommended"))return "Recommended";if(n.equals("trending"))return "Trending";if(n.equals("free movies"))return "Free movies";if(n.equals("music"))return "Music";if(n.equals("subscriptions"))return "Subscriptions";return s;}
    private void addTab(String name,List<PreviewModels.CardItem> source){TextView v=txt(name,14,0xB8A9AFD0);v.setFocusable(true);v.setPadding(0,0,dp(28),dp(2));v.setContentDescription(name+" tab");v.setOnFocusChangeListener((x,f)->{if(f&&!shelfContentVisible)revealShelfContent();region=Region.TABS;TextView t=(TextView)x;t.setTypeface(null,(f||tabViews.indexOf(t)==selectedTab)?1:0);t.setTextColor(f||tabViews.indexOf(t)==selectedTab?Color.WHITE:0xB8A9AFD0);t.setBackground(f?bg(0x00000000,0xFF55B7FF,0):null);});v.setOnClickListener(x->{selectedTab=tabViews.indexOf(v);selectedTabs.put(packageName,selectedTab);buildContentForTab();});tabs.addView(v,new LinearLayout.LayoutParams(-2,dp(28)));tabViews.add(v);tabItems.add(source);tabContinueItems.add(Collections.emptyList());}
    private void addContinueTab(List<WatchNextItem> source){TextView v=txt("Continue watching",14,0xB8A9AFD0);v.setFocusable(true);v.setPadding(0,0,dp(28),dp(2));v.setContentDescription("Continue watching tab");v.setOnFocusChangeListener((x,f)->{if(f&&!shelfContentVisible)revealShelfContent();region=Region.TABS;TextView t=(TextView)x;t.setTypeface(null,(f||tabViews.indexOf(t)==selectedTab)?1:0);t.setTextColor(f||tabViews.indexOf(t)==selectedTab?Color.WHITE:0xB8A9AFD0);t.setBackground(f?bg(0x00000000,0xFF55B7FF,0):null);});v.setOnClickListener(x->{selectedTab=tabViews.indexOf(v);selectedTabs.put(packageName,selectedTab);buildContentForTab();});tabs.addView(v,new LinearLayout.LayoutParams(-2,dp(28)));tabViews.add(v);tabItems.add(Collections.emptyList());tabContinueItems.add(source);}
    private void addContinueFeature(WatchNextItem item){addContinueCard(item,true);}
    private void addContinuePoster(WatchNextItem item){addContinueCard(item,false);}
    private void addContinueCard(WatchNextItem item,boolean feature){int w=feature?252:120,h=160;LinearLayout box=cardBox();FrameLayout tile=new FrameLayout(activity);ImageView im=continueImage(item,dp(w),dp(h));tile.addView(im,new FrameLayout.LayoutParams(dp(w),dp(h)));addProgress(tile,item,feature?4:3);View ring=new View(activity);ring.setBackground(ringDrawable(0x00000000,0xFF59C1FF,feature?12:10,2));ring.setVisibility(View.INVISIBLE);tile.addView(ring,new FrameLayout.LayoutParams(-1,-1));box.setTag(ring);box.addView(tile,new LinearLayout.LayoutParams(dp(w),dp(h)));TextView title=txt(item.displayTitle(),feature?17:12,Color.WHITE);title.setTypeface(null,1);title.setMaxLines(feature?1:2);title.setEllipsize(TextUtils.TruncateAt.END);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(dp(w),feature?21:31);tp.topMargin=dp(8);box.addView(title,tp);if(feature){TextView meta=txt(continueMetadata(item),11,0xD1B8BEDF);meta.setSingleLine(true);meta.setEllipsize(TextUtils.TruncateAt.END);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(dp(w),dp(14));mp.topMargin=dp(4);box.addView(meta,mp);}box.setContentDescription(item.displayTitle()+", "+item.applicationLabel+", continue watching");box.setOnClickListener(v->launch(item));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(feature?264:120),dp(207));if(!feature&&posterCount<4)lp.rightMargin=dp(12);if(!feature)posterCount++;cards.addView(box,lp);contentViews.add(box);}
    private ImageView continueImage(WatchNextItem item,int w,int h){ImageView im=new ImageView(activity);im.setScaleType(ImageView.ScaleType.CENTER_CROP);im.setBackground(bg(0xFF182044,0,12));im.setClipToOutline(true);Drawable icon=appIcon(item.packageName);if(icon!=null){im.setImageDrawable(icon);im.setPadding(dp(20),dp(12),dp(20),dp(12));im.setScaleType(ImageView.ScaleType.FIT_CENTER);}if(item.posterArtUri!=null&&!item.posterArtUri.trim().isEmpty()){im.setPadding(0,0,0,0);im.setScaleType(ImageView.ScaleType.CENTER_CROP);posters.load(item.posterArtUri,im);}return im;}
    private void addProgress(FrameLayout tile,WatchNextItem item,int thick){if(item.durationMillis<=0||item.lastPlaybackPositionMillis<=0)return;float f=Math.max(0,Math.min(1,item.lastPlaybackPositionMillis/(float)item.durationMillis));FrameLayout bar=new FrameLayout(activity);bar.setBackgroundColor(0x66000000);FrameLayout fill=new FrameLayout(activity);fill.setBackgroundColor(0xFF59C1FF);bar.addView(fill,new FrameLayout.LayoutParams(0,dp(thick)));FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,dp(thick),Gravity.BOTTOM);bp.leftMargin=dp(2);bp.rightMargin=dp(2);bp.bottomMargin=dp(2);tile.addView(bar,bp);bar.post(()->{FrameLayout.LayoutParams fp=(FrameLayout.LayoutParams)fill.getLayoutParams();fp.width=Math.round((bar.getWidth())*f);fill.setLayoutParams(fp);});}
    private String continueMetadata(WatchNextItem i){String ep="";if(i.seasonDisplayNumber!=null&&!i.seasonDisplayNumber.isEmpty())ep="S"+i.seasonDisplayNumber+(i.episodeDisplayNumber==null||i.episodeDisplayNumber.isEmpty()?"":" E"+i.episodeDisplayNumber);if(i.episodeTitle!=null&&!i.episodeTitle.isEmpty())ep=ep.isEmpty()?i.episodeTitle:ep+" · "+i.episodeTitle;String base=i.durationMillis>0?"Resume · "+Math.max(1,(long)Math.ceil((i.durationMillis-i.lastPlaybackPositionMillis)/60000.0))+"m left":"Resume";if(i.applicationLabel!=null&&!i.applicationLabel.isEmpty())base+=" · "+i.applicationLabel;return ep.isEmpty()?base:ep+" · "+base;}
    private void addFeature(PreviewModels.CardItem item){LinearLayout box=cardBox(); FrameLayout tile=new FrameLayout(activity);ImageView im=image(item,dp(252),dp(160));tile.addView(im,new FrameLayout.LayoutParams(dp(252),dp(160)));View ring=new View(activity);ring.setBackground(ringDrawable(0x00000000,0xFF59C1FF,12,2));ring.setVisibility(View.INVISIBLE);tile.addView(ring,new FrameLayout.LayoutParams(-1,-1));box.setTag(ring);box.addView(tile,new LinearLayout.LayoutParams(dp(252),dp(160)));TextView title=txt(item.title,17,Color.WHITE);title.setTypeface(null,1);title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(dp(252),dp(21));tp.topMargin=dp(8);box.addView(title,tp);TextView meta=txt(metadata(item),11,0xD1B8BEDF);meta.setSingleLine(true);meta.setEllipsize(TextUtils.TruncateAt.END);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(dp(252),dp(14));mp.topMargin=dp(4);box.addView(meta,mp);box.setContentDescription(item.title+", "+label+", featured preview");box.setOnClickListener(v->launch(item));cards.addView(box,new LinearLayout.LayoutParams(dp(264),dp(207)));contentViews.add(box);}
    private void addPoster(PreviewModels.CardItem item){posterCount++;LinearLayout box=cardBox();FrameLayout tile=new FrameLayout(activity);ImageView im=image(item,dp(120),dp(160));tile.addView(im,new FrameLayout.LayoutParams(dp(120),dp(160)));View ring=new View(activity);ring.setBackground(ringDrawable(0x00000000,0xFF59C1FF,10,2));ring.setVisibility(View.INVISIBLE);tile.addView(ring,new FrameLayout.LayoutParams(-1,-1));box.setTag(ring);box.addView(tile,new LinearLayout.LayoutParams(dp(120),dp(160)));TextView title=txt(item.title,12,Color.WHITE);title.setTypeface(null,1);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(dp(120),dp(31));tp.topMargin=dp(8);box.addView(title,tp);box.setContentDescription(item.title+", "+label+", preview");box.setOnClickListener(v->launch(item));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(120),dp(207));if(posterCount<4)lp.rightMargin=dp(12);cards.addView(box,lp);contentViews.add(box);}
    private LinearLayout cardBox(){LinearLayout b=new LinearLayout(activity);b.setOrientation(LinearLayout.VERTICAL);b.setFocusable(true);b.setPadding(0,0,0,0);b.setOnFocusChangeListener((v,f)->{if(f&&!shelfContentVisible)revealShelfContent();Object t=v.getTag();if(t instanceof View)((View)t).setVisibility(f?View.VISIBLE:View.INVISIBLE);});return b;}
    private ImageView image(PreviewModels.CardItem item,int w,int h){ImageView im=new ImageView(activity);im.setScaleType(ImageView.ScaleType.CENTER_CROP);im.setBackground(bg(0xFF182044,0,12));im.setClipToOutline(true);Drawable icon=appIcon(item.packageName);if(icon!=null)im.setImageDrawable(icon);String uri=item.poster.kind==PreviewModels.PosterSource.Kind.NONE?"":item.poster.uri;if(!uri.isEmpty())posters.load(uri,im);return im;}
    private String metadata(PreviewModels.CardItem i){return i.subtitle.isEmpty()?"Film · "+label:i.subtitle+" · "+label;}
    private void buildDock(){
        dock.removeAllViews(); int n=Math.min(6,activity.previewDockCount()); if(n==0)return;
        for(int i=0;i<n;i++){
            final int slot=i; String pkg=activity.previewAppPackageAt(activity.previewDockPositionAt(i));
            FrameLayout tile=new FrameLayout(activity);
            tile.setFocusable(true);
            tile.setContentDescription(activity.previewAppLabelAt(activity.previewDockPositionAt(i))+" app");
            tile.setBackground(bg(0xFF182044,0,14));
            ImageView art=new ImageView(activity);
            art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            art.setBackground(bg(0xFF182044,0,14));
            art.setClipToOutline(true);
            Drawable banner=appBanner(pkg); if(banner==null)banner=appIcon(pkg);
            if(banner!=null)art.setImageDrawable(banner);
            tile.addView(art,new FrameLayout.LayoutParams(-1,-1));
            View ring=new View(activity);
            ring.setBackground(ringDrawable(0x261E64BE,0xFFE8FBFF,14,2));
            ring.setVisibility(View.INVISIBLE);
            tile.addView(ring,new FrameLayout.LayoutParams(-1,-1));
            tile.setOnClickListener(x->{
                Intent li=activity.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
                if(li==null)li=activity.getPackageManager().getLaunchIntentForPackage(pkg);
                if(li!=null){li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);activity.startActivity(li);} else selectDock(slot);
            });
            tile.setOnFocusChangeListener((x,f)->{
                tile.setScaleX(f?1.05f:1f); tile.setScaleY(f?1.05f:1f);
                ring.setVisibility(f?View.VISIBLE:View.INVISIBLE);
                if(f){region=Region.DOCK;lastTile=slot;}
            });
            LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(dp(120),dp(60));
            if(i<n-1)tlp.rightMargin=dp(12);
            dock.addView(tile,tlp);
            if(pkg.equals(packageName)){lastTile=slot;tile.requestFocus();}
        }
    }
    private GradientDrawable ringDrawable(int fill,int stroke,float radius,float strokeDp){GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(radius));g.setStroke(Math.max(1,dp(strokeDp)),stroke);return g;}
    private Drawable appBanner(String pkg){try{android.content.pm.ApplicationInfo ai=activity.getPackageManager().getApplicationInfo(pkg,0);Drawable b=ai.loadBanner(activity.getPackageManager());if(b!=null)return b;}catch(Exception ignored){}return appIcon(pkg);}
    private Drawable appIcon(String pkg){try{return activity.getPackageManager().getApplicationIcon(pkg);}catch(Exception e){return null;}}
    private void launch(PreviewModels.CardItem item){try{Intent in=null;if(item.launch.uri!=null&&!item.launch.uri.isEmpty()&&PreviewLogic.isAllowedLaunchUri(item.launch.uri)){Uri u=Uri.parse(item.launch.uri);in=new Intent(Intent.ACTION_VIEW,u).setPackage(item.packageName);ResolveInfo ri=activity.getPackageManager().resolveActivity(in,0);if(ri==null||!PreviewLogic.canLaunch(ri.activityInfo.packageName,item.packageName,activity.getPackageName()))in=null;}if(in==null)in=activity.getPackageManager().getLeanbackLaunchIntentForPackage(item.packageName);if(in==null)in=activity.getPackageManager().getLaunchIntentForPackage(item.packageName);if(in==null)throw new Exception();activity.startActivity(in);}catch(Exception e){Toast.makeText(activity,"Can't open this title",Toast.LENGTH_SHORT).show();}}
    private void launch(WatchNextItem item){try{Intent in=null;if(item.intentUri!=null&&!item.intentUri.trim().isEmpty()){Intent parsed=Intent.parseUri(item.intentUri,Intent.URI_INTENT_SCHEME);String scheme=parsed.getData()==null?null:parsed.getData().getScheme();if(scheme!=null&&(scheme.equalsIgnoreCase("http")||scheme.equalsIgnoreCase("https")||scheme.equalsIgnoreCase("intent")||scheme.equalsIgnoreCase("youtube")||scheme.equalsIgnoreCase("vnd.youtube"))){parsed.setComponent(null);parsed.setSelector(null);parsed.setSourceBounds(null);parsed.setClipData(null);if(android.os.Build.VERSION.SDK_INT>=29)parsed.setIdentifier(null);parsed.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);parsed.setPackage(item.packageName);ResolveInfo ri=activity.getPackageManager().resolveActivity(parsed,0);if(ri!=null&&item.packageName.equals(ri.activityInfo.packageName))in=parsed;}}if(in==null)in=activity.getPackageManager().getLeanbackLaunchIntentForPackage(item.packageName);if(in==null)in=activity.getPackageManager().getLaunchIntentForPackage(item.packageName);if(in==null)throw new Exception();activity.startActivity(in);}catch(Exception e){Toast.makeText(activity,"Can't open this title",Toast.LENGTH_SHORT).show();}}
    void enterGrid(){if(!isShowing())return;gridMode=true;generation++;panel.setVisibility(View.GONE);root.findViewById(R.id.grid).setVisibility(View.VISIBLE);activity.restorePreviewHero();}
    void returnPreview(){if(!gridMode)return;gridMode=false;shelfContentVisible=true;panel.setVisibility(View.VISIBLE);root.findViewById(R.id.grid).setVisibility(View.INVISIBLE);activity.suppressPreviewHero(true);buildDock();updateShelfVisibility();if(packageName!=null&&!packageName.isEmpty())previewBackground.setAmbientColor(activity.previewAmbientColorAt(activity.previewDockPositionForPackage(packageName)));}
    private void selectDock(int slot){int pos=activity.previewDockPositionAt(slot);lastTile=slot;region=Region.DOCK;if(pos>=0)activity.previewFocusDock(pos);}
    boolean handleKey(KeyEvent e){if(!isShowing())return false;int c=e.getKeyCode();if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
        if(region==Region.UTILITY){if(c==KeyEvent.KEYCODE_DPAD_DOWN){revealShelfContent();region=Region.TABS;return !tabViews.isEmpty()&&tabViews.get(Math.min(selectedTab,tabViews.size()-1)).requestFocus();}if(c==KeyEvent.KEYCODE_DPAD_LEFT||c==KeyEvent.KEYCODE_DPAD_RIGHT){utilityIndex=Math.max(0,Math.min(utilityViews.size()-1,utilityIndex+(c==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1)));utilityViews.get(utilityIndex).requestFocus();return true;}}
        if(region==Region.DOCK){if(c==KeyEvent.KEYCODE_DPAD_DOWN){enterGrid();return true;}if(c==KeyEvent.KEYCODE_DPAD_UP){revealShelfContent();region=Region.CONTENT;return focusFirstCard();}if(c==KeyEvent.KEYCODE_DPAD_LEFT||c==KeyEvent.KEYCODE_DPAD_RIGHT){int n=dock.getChildCount();int next=lastTile+(c==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1);if(next>=0&&next<n){selectDock(next);return true;}}}
        else if(region==Region.CONTENT){if(c==KeyEvent.KEYCODE_DPAD_DOWN){region=Region.DOCK;buildDock();return true;}if(c==KeyEvent.KEYCODE_DPAD_UP){region=Region.TABS;return tabViews.size()>0&&tabViews.get(Math.min(selectedTab,tabViews.size()-1)).requestFocus();}}
        else if(region==Region.TABS){if(c==KeyEvent.KEYCODE_DPAD_DOWN){region=Region.CONTENT;return focusFirstCard();}if(c==KeyEvent.KEYCODE_DPAD_UP){region=Region.UTILITY;utilityIndex=0;return !utilityViews.isEmpty()&&utilityViews.get(0).requestFocus();}if(c==KeyEvent.KEYCODE_DPAD_LEFT||c==KeyEvent.KEYCODE_DPAD_RIGHT){int n=tabViews.size();int x=Math.max(0,Math.min(n-1,selectedTab+(c==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1)));if(x!=selectedTab){selectedTab=x;selectedTabs.put(packageName,x);buildContentForTab();tabViews.get(x).requestFocus();}return true;}if(c==KeyEvent.KEYCODE_DPAD_CENTER||c==KeyEvent.KEYCODE_ENTER){buildContentForTab();return true;}}
        return false;}
    private void buildContentForTab(){cards.removeAllViews();contentViews.clear();posterCount=0;if(tabItems.isEmpty())return;int idx=Math.max(0,Math.min(selectedTab,tabItems.size()-1));List<WatchNextItem> cont=tabContinueItems.get(idx);if(!cont.isEmpty()){addContinueFeature(cont.get(0));for(int i=1;i<cont.size()&&posterCount<4;i++)addContinuePoster(cont.get(i));return;}List<PreviewModels.CardItem> shown=tabItems.get(idx);if(shown.isEmpty())return;addFeature(shown.get(0));int count=0;for(int i=1;i<shown.size()&&count<4;i++)if(shown.get(i).poster.kind!=PreviewModels.PosterSource.Kind.NONE){addPoster(shown.get(i));count++;}}
    int gridPositionForLastTile(){return activity.previewDockPositionAt(lastTile<0?0:lastTile);}
    boolean isShowing(){return panel.getVisibility()==View.VISIBLE&&!gridMode;}
    boolean isGridMode(){return gridMode;}
    boolean isFocusInside(){View f=activity.getCurrentFocus();return f!=null&&isDescendant(panel,f);}
    boolean focusFirstCard(){if(contentViews.isEmpty())return false;return contentViews.get(0).requestFocus();}
    void rememberTile(int p){lastTile=p;} int lastTile(){return lastTile;}
    void hide(){generation++;continueCache.clear();if(panel.getVisibility()==View.VISIBLE){panel.setVisibility(View.GONE);root.findViewById(R.id.grid).setVisibility(View.VISIBLE);activity.restorePreviewHero();}}
    void release(){if(released)return;released=true;hide();posters.shutdown();executor.shutdownNow();cache.clear();}
    private boolean isDescendant(View p,View c){for(View v=c;v!=null;){if(v==p)return true;if(!(v.getParent() instanceof View))return false;v=(View)v.getParent();}return false;}
    private void updateClock(){java.text.SimpleDateFormat tf=new java.text.SimpleDateFormat("h:mm a",java.util.Locale.getDefault());java.text.SimpleDateFormat df=new java.text.SimpleDateFormat("EEEE d MMMM",java.util.Locale.getDefault());time.setText(tf.format(new java.util.Date()).toUpperCase(java.util.Locale.getDefault()));date.setText(df.format(new java.util.Date()).toUpperCase(java.util.Locale.getDefault()));}
    private final class PreviewBackground extends View{private final android.graphics.Paint p=new android.graphics.Paint(3);private int ambient=0xFF3036E8;private ValueAnimator animator;PreviewBackground(){super(activity);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}void setAmbientColor(int color){int target=color==0?0xFF3036E8:color|0xFF000000;if(target==ambient)return;int from=ambient;boolean animate=activity.previewAnimationsEnabled();if(animator!=null)animator.cancel();if(!animate){ambient=target;invalidate();return;}animator=ValueAnimator.ofObject(new ArgbEvaluator(),from,target);animator.setDuration(300);animator.addUpdateListener(v->{ambient=(Integer)v.getAnimatedValue();invalidate();});animator.start();}private int blend(int c,int navy,float amount){return Color.rgb((int)(Color.red(navy)+(Color.red(c)-Color.red(navy))*amount),(int)(Color.green(navy)+(Color.green(c)-Color.green(navy))*amount),(int)(Color.blue(navy)+(Color.blue(c)-Color.blue(navy))*amount));}protected void onDraw(android.graphics.Canvas c){int w=getWidth(),h=getHeight();int top=blend(ambient,0xFF07091C,.38f);p.setShader(new android.graphics.LinearGradient(0,0,0,h,top,0xFF060818,android.graphics.Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(new android.graphics.RadialGradient(dp(285),dp(120),dp(300),(ambient&0x00FFFFFF)|0x88000000,0x00000000,android.graphics.Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(new android.graphics.RadialGradient(dp(420),dp(230),dp(240),(ambient&0x00FFFFFF)|0x55200000,0x00000000,android.graphics.Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);}}
}
