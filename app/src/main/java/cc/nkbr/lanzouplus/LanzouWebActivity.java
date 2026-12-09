package cc.nkbr.lanzouplus;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.annotation.SuppressLint;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.webkit.*;
import android.widget.*;
import android.window.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

public final class LanzouWebActivity extends Activity{
  @Override public android.content.Context createDeviceProtectedStorageContext(){
    return BackupPreferences.wrapContext(super.createDeviceProtectedStorageContext());
  }
  @Override public android.content.Context createConfigurationContext(android.content.res.Configuration configuration){
    return BackupPreferences.wrapContext(super.createConfigurationContext(configuration));
  }  @Override public android.content.SharedPreferences getSharedPreferences(String name,int mode){
    return BackupPreferences.wrap(name,super.getSharedPreferences(name,mode));
  }
    static final String EXTRA_URL="u",EXTRA_HISTORY_SCROLL="history_scroll",EXTRA_CHALLENGE="challenge",EXTRA_VERIFICATION_URL="verification_url",EXTRA_VERIFICATION_COOKIE="verification_cookie",PREFS="web-browser-v2",HISTORY="history",SEARCH_HISTORY="search_queries",HOME_URL=WebNavigationPolicy.HOME_URL,TIMING_TAG="LanzouWeb182"; static final int FILE_PICK=401,MAX_HISTORY=120,MAX_SEARCH_HISTORY=30,TOOLBAR_COMPACT_WIDTH_DP=480,MENU_ROW_HEIGHT_DP=48,MENU_MIN_HEIGHT_DP=160,TIMING_SAMPLES=8;

    WebView web;EditText address,suggestionInput;TextView title;ImageView siteIcon;ProgressBar progress;FrameLayout shell,noticeLayer,suggestionLayer,contextLayer;LinearLayout suggestionResults;PopupWindow menuPopup;String currentUrl="",currentTitle="";int BG,SURFACE,TEXT,MUTED,DIV,PRIMARY,topInset,bottomInset;float lastTouchX,lastTouchY;ValueCallback<Uri[]> fileCallback;boolean syncingSuggestionInput,challengeMode,verificationFinishing,automaticVerificationAttempted;int pendingHistoryScroll;String pendingHistoryUrl="";LanzouSliderVerification automaticVerification;
    final long activityCreatedAtMs=SystemClock.elapsedRealtime();final ArrayList<LoadTiming> loadTimings=new ArrayList<>();LoadTiming activeTiming;
  ImageButton verificationDone;int automaticVerificationRun;static final int AUTO_VERIFICATION_TRIES=3;static final long AUTO_VERIFICATION_TRY_MS=8000L;
    LinearLayout webToolbar;HorizontalScrollView titleTrack;ImageButton navClose,navBack,navForward,navRefresh,navHome,navFavorite,navHistory,navOverflow;boolean toolbarCompact;int toolbarMeasuredWidth=-1;

    final ThreadPoolExecutor webIo=suggestionExecutor();final ArrayList<Entry> history=new ArrayList<>(),favorites=new ArrayList<>();final ArrayList<String> searchQueries=new ArrayList<>();volatile int suggestionGeneration;Future<?> pendingSuggestion;Runnable pendingSuggestionDispatch;final Handler suggestionUi=new Handler(Looper.getMainLooper());SuggestionFetcher suggestionFetcher=(query,userAgent)->fetchSharedBingSuggestions(query,userAgent);


  @SuppressLint("SetJavaScriptEnabled")
    public void onCreate(Bundle b){super.onCreate(b);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);challengeMode=getIntent()!=null&&getIntent().getBooleanExtra(EXTRA_CHALLENGE,false);applyPalette();if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::handleBack);

        web=new WebView(this);WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);settings.setLoadWithOverviewMode(true);settings.setUseWideViewPort(true);settings.setBuiltInZoomControls(true);settings.setDisplayZoomControls(false);settings.setSupportMultipleWindows(false);settings.setAllowFileAccess(true);if(challengeMode)settings.setUserAgentString(LanzouCore.verificationUserAgent());android.webkit.CookieManager cookieManager=android.webkit.CookieManager.getInstance();cookieManager.setAcceptCookie(true);if(Build.VERSION.SDK_INT>=21)cookieManager.setAcceptThirdPartyCookies(web,true);

    web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,String u){if(redirectToSecure(v,u))return true;return handleNavigation(v,u);}@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){if(r==null||!r.isForMainFrame())return false;String u=r.getUrl()==null?"":r.getUrl().toString();if(redirectToSecure(v,u))return true;return handleNavigation(v,u);}@Override public void onPageStarted(WebView v,String u,Bitmap favicon){currentUrl=u==null?"":u;markPageStarted();setAddress(currentUrl,false);if(progress!=null){progress.setVisibility(View.VISIBLE);progress.setProgress(5);}updateNavigationState();}@Override public void onPageCommitVisible(WebView v,String u){markPageCommitted();}@Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r!=null&&r.isForMainFrame())markPageFailed(e==null?-1:e.getErrorCode());}@Override public void onPageFinished(WebView v,String u){currentUrl=u==null?"":u;currentTitle=cleanTitle(v.getTitle(),currentUrl);if(title!=null)title.setText(currentTitle);setAddress(currentUrl,false);if(!challengeMode)pushHistory(currentTitle,currentUrl);restoreHistoryScroll();if(progress!=null)progress.setVisibility(View.GONE);updateNavigationState();updateFavoriteState();markPageFinished();recoverShareDomain(v,currentUrl);if(challengeMode)maybeFinishVerificationAfterPage();}});
    web.setWebChromeClient(new WebChromeClient(){@Override public void onReceivedIcon(WebView view,Bitmap icon){if(icon!=null&&siteIcon!=null){WebsiteIcons.remember(LanzouWebActivity.this,view.getUrl(),icon);siteIcon.clearColorFilter();siteIcon.setImageBitmap(icon);}}@Override public void onProgressChanged(WebView view,int value){if(progress!=null){progress.setProgress(value);progress.setVisibility(value>=100?View.GONE:View.VISIBLE);}}@Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){if(fileCallback!=null)fileCallback.onReceiveValue(null);fileCallback=callback;try{Intent i=params==null?new Intent(Intent.ACTION_OPEN_DOCUMENT):params.createIntent();i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,FILE_PICK);return true;}catch(Exception error){fileCallback=null;notice("无法打开系统文件选择器",true);return false;}}});
    web.setDownloadListener((u,ua,d,m,z)->download(u,d,m,z));web.setOnTouchListener((v,e)->{lastTouchX=e.getRawX();lastTouchY=e.getRawY();return false;});web.setOnLongClickListener(v->{showHitMenu();return true;});
        if(!challengeMode&&getIntent()!=null){
      pendingHistoryScroll=Math.max(0,getIntent().getIntExtra(EXTRA_HISTORY_SCROLL,0));
      if(pendingHistoryScroll>0)pendingHistoryUrl=WebNavigationPolicy.resolveInput(getIntent().getStringExtra(EXTRA_URL));
    }
    navigateTo(WebNavigationPolicy.resolveInput(getIntent()==null?null:getIntent().getStringExtra(EXTRA_URL)));

    shell=new FrameLayout(this);LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);shell.addView(root,new FrameLayout.LayoutParams(-1,-1));noticeLayer=new FrameLayout(this);shell.addView(noticeLayer,new FrameLayout.LayoutParams(-1,-1));suggestionLayer=new FrameLayout(this);suggestionLayer.setVisibility(View.GONE);shell.addView(suggestionLayer,suggestionParams());contextLayer=new FrameLayout(this);contextLayer.setVisibility(View.GONE);shell.addView(contextLayer,new FrameLayout.LayoutParams(-1,-1));
        if(Build.VERSION.SDK_INT>=20)shell.setOnApplyWindowInsetsListener((v,insets)->{topInset=insets.getSystemWindowInsetTop();bottomInset=insets.getSystemWindowInsetBottom();root.setPadding(0,topInset,0,bottomInset);if(suggestionLayer!=null)suggestionLayer.setLayoutParams(suggestionParams());return insets;});

    root.addView(buildToolbar(),new LinearLayout.LayoutParams(-1,toolbarHeight()));progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setVisibility(View.GONE);root.addView(progress,new LinearLayout.LayoutParams(-1,dp(2)));
    root.addView(web,new LinearLayout.LayoutParams(-1,0,1));root.addView(buildAddressBar(),new LinearLayout.LayoutParams(-1,addressBarHeight()));setContentView(shell);loadState();updateNavigationState();updateFavoriteState();setAddress(currentUrl,false);
  }

  void recoverShareDomain(WebView view,String pageUrl){
    if(!WebNavigationPolicy.isLanzouVerificationUrl(pageUrl))return;
    view.evaluateJavascript("(function(){var off=document.querySelector('.off');var text=off?off.innerText:'';return !!off&&(text.indexOf('文件地址或个性域名')>=0||document.documentElement.outerHTML.indexOf('folderufolder')>=0);})()",answer->{
      if(!"true".equals(answer)||!pageUrl.equals(currentUrl))return;
      String recovered=LanzouCore.recoverCustomShareUrl(pageUrl);
      if(!recovered.isEmpty())load(recovered);
    });
  }

    int toolbarHeight(){return dp(50);}
  int addressBarHeight(){return dp(50);}
    View buildToolbar(){
      webToolbar=new LinearLayout(this);webToolbar.setOrientation(LinearLayout.HORIZONTAL);webToolbar.setGravity(Gravity.CENTER_VERTICAL);webToolbar.setPadding(dp(2),0,dp(2),0);webToolbar.setBackgroundColor(SURFACE);webToolbar.setTag("web-toolbar");
      navClose=toolIcon(R.drawable.ic_close,TEXT,false,"关闭网页，返回应用");navClose.setOnClickListener(v->finish());
      navBack=toolIcon(R.drawable.ic_back,TEXT,false,"网页后退");navBack.setOnClickListener(v->{if(web!=null&&web.canGoBack())web.goBack();});
      navForward=toolIcon(R.drawable.ic_forward,TEXT,false,"网页前进");navForward.setOnClickListener(v->{if(web!=null&&web.canGoForward())web.goForward();});
      navRefresh=toolIcon(R.drawable.ic_refresh,TEXT,false,"刷新网页");navRefresh.setOnClickListener(v->{if(web!=null)web.reload();});
      navHome=toolIcon(R.drawable.ic_home,TEXT,false,"浏览器主页");navHome.setOnClickListener(v->load(HOME_URL));
      navFavorite=toolIcon(R.drawable.ic_star,TEXT,false,"收藏当前网页");navFavorite.setOnClickListener(v->favoriteCurrent());navFavorite.setOnLongClickListener(v->{showFavoritesDialog();return true;});
      navHistory=toolIcon(R.drawable.ic_history,TEXT,false,"浏览历史");navHistory.setOnClickListener(v->showHistoryDialog());
      navOverflow=toolIcon(R.drawable.ic_more,TEXT,false,"网页菜单");navOverflow.setOnClickListener(v->menu(navOverflow));
      webToolbar.addView(navClose,toolbarButtonParams());
      webToolbar.addView(navBack,toolbarButtonParams());
      webToolbar.addView(navForward,toolbarButtonParams());
      webToolbar.addView(navRefresh,toolbarButtonParams());
      webToolbar.addView(navHome,toolbarButtonParams());
      LinearLayout titleCluster=new LinearLayout(this);titleCluster.setOrientation(LinearLayout.HORIZONTAL);titleCluster.setGravity(Gravity.CENTER_VERTICAL);
      siteIcon=new ImageView(this);siteIcon.setImageResource(R.drawable.ic_globe);siteIcon.setColorFilter(MUTED);siteIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);siteIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      titleCluster.addView(siteIcon,new LinearLayout.LayoutParams(dp(20),dp(20)));
      title=new TextView(this);title.setTextColor(TEXT);title.setTextSize(12);title.setSingleLine(true);title.setGravity(Gravity.CENTER_VERTICAL);title.setPadding(dp(6),0,dp(8),0);
      titleTrack=new HorizontalScrollView(this);titleTrack.setHorizontalScrollBarEnabled(false);titleTrack.setFillViewport(false);titleTrack.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);titleTrack.setContentDescription("网页标题，可左右滑动");titleTrack.addView(title,new FrameLayout.LayoutParams(-2,dp(50)));
      titleCluster.addView(titleTrack,new LinearLayout.LayoutParams(0,dp(50),1));
      webToolbar.addView(titleCluster,new LinearLayout.LayoutParams(0,dp(50),1));
      webToolbar.addView(navFavorite,toolbarButtonParams());
      webToolbar.addView(navHistory,toolbarButtonParams());
      if(challengeMode){verificationDone=toolIcon(R.drawable.ic_check,PRIMARY,false,"完成验证并继续解析");verificationDone.setOnClickListener(v->checkVerificationCompletion(true));verificationDone.setVisibility(View.GONE);webToolbar.addView(verificationDone,toolbarButtonParams());}
      webToolbar.addView(navOverflow,toolbarButtonParams());
      webToolbar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{int width=r-l;if(width!=toolbarMeasuredWidth){toolbarMeasuredWidth=width;applyToolbarMode(width);}});
      return webToolbar;
    }
  LinearLayout.LayoutParams toolbarButtonParams(){return new LinearLayout.LayoutParams(dp(48),dp(48));}
  ImageButton toolIcon(int icon,int tint,boolean mirror,String description){ImageButton button=new ImageButton(this);button.setImageResource(icon);button.setColorFilter(tint);button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);button.setPadding(dp(12),dp(12),dp(12),dp(12));button.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT)));button.setContentDescription(description);button.setMinimumWidth(dp(48));button.setMinimumHeight(dp(48));if(mirror&&!isRtlLayout())button.setScaleX(-1f);return button;}
  boolean isRtlLayout(){return getResources().getConfiguration().getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;}
  void applyToolbarMode(int widthPx){boolean compact=widthPx>0&&widthPx<dp(TOOLBAR_COMPACT_WIDTH_DP);toolbarCompact=compact;if(navHome!=null)navHome.setVisibility(compact?View.GONE:View.VISIBLE);if(navHistory!=null)navHistory.setVisibility(compact?View.GONE:View.VISIBLE);if(navFavorite!=null)navFavorite.setVisibility(compact?View.GONE:View.VISIBLE);if(webToolbar!=null)webToolbar.setContentDescription(compact?"网页工具栏，紧凑模式，主页、收藏和历史在菜单中":"网页工具栏，完整模式");}
  void updateNavigationState(){if(web==null){applyNavigationState(false,false);return;}applyNavigationState(web.canGoBack(),web.canGoForward());}
  void applyNavigationState(boolean canGoBack,boolean canGoForward){setToolEnabled(navBack,canGoBack,"网页后退");setToolEnabled(navForward,canGoForward,"网页前进");}
  void setToolEnabled(ImageButton button,boolean enabled,String label){if(button==null)return;button.setEnabled(enabled);button.setAlpha(enabled?1f:.38f);button.setColorFilter(enabled?TEXT:MUTED);button.setContentDescription(enabled?label:label+"，不可用");}
  void updateFavoriteState(){if(navFavorite==null)return;boolean saved=SharedBrowserPopup.isFavorite(this,currentUrl);navFavorite.setImageResource(saved?R.drawable.ic_star_filled:R.drawable.ic_star);navFavorite.setContentDescription(saved?"当前网页已加入列表，选择更多路径":"将当前网页加入列表路径");}
  LinearLayout overflowRow(int icon,String label){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),0,dp(12),0);row.setMinimumHeight(dp(48));row.setClickable(true);row.setFocusable(true);row.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT)));row.setContentDescription(label);ImageView image=new ImageView(this);image.setImageResource(icon);image.setColorFilter(PRIMARY);image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(image,new LinearLayout.LayoutParams(dp(24),dp(24)));TextView labelView=text(label,14,TEXT);labelView.setPadding(dp(14),0,0,0);row.addView(labelView,new LinearLayout.LayoutParams(0,dp(48),1));return row;}
    View buildAddressBar(){LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(6),dp(2),dp(4),dp(2));bar.setBackgroundColor(SURFACE);address=new EditText(this);address.setSingleLine(true);address.setHorizontallyScrolling(true);address.setTextColor(TEXT);address.setHintTextColor(MUTED);address.setTextSize(12);address.setHint("输入链接或 Bing 搜索");address.setPadding(dp(10),0,dp(10),0);address.setBackground(addressBackground(false));address.setImeOptions(EditorInfo.IME_ACTION_GO|EditorInfo.IME_FLAG_NO_EXTRACT_UI);address.setSelectAllOnFocus(false);bar.addView(address,new LinearLayout.LayoutParams(0,dp(48),1));ImageButton go=toolIcon(R.drawable.ic_search,PRIMARY,false,"打开链接或搜索");go.setOnClickListener(v->navigateInput(address.getText().toString()));bar.addView(go,new LinearLayout.LayoutParams(dp(48),dp(48)));
    address.setOnFocusChangeListener((v,focused)->{address.setBackground(addressBackground(focused));if(focused)address.post(this::openSuggestionIndex);});address.setOnClickListener(v->openSuggestionIndex());address.setOnEditorActionListener((v,action,event)->{if(action==EditorInfo.IME_ACTION_GO||(event!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ENTER)){navigateInput(address.getText().toString());return true;}return false;});return bar;}

  Drawable addressBackground(boolean focused){GradientDrawable g=shape(focused?Color.argb(18,Color.red(PRIMARY),Color.green(PRIMARY),Color.blue(PRIMARY)):Color.TRANSPARENT,15);g.setStroke(dp(focused?2:1),focused?PRIMARY:DIV);return g;}
      FrameLayout.LayoutParams suggestionParams(){return new FrameLayout.LayoutParams(-1,-1,Gravity.FILL);}
  boolean motionEnabled(){try{return android.provider.Settings.Global.getFloat(getContentResolver(),android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,1f)!=0f;}catch(Exception ignored){return true;}}
  void openSuggestionIndex(){if(address==null||suggestionLayer==null)return;if(suggestionLayer.getVisibility()==View.VISIBLE&&suggestionInput!=null){suggestionInput.requestFocus();return;}final String initial=address.getText()==null?"":address.getText().toString();suggestionGeneration++;suggestionLayer.animate().cancel();suggestionLayer.setAlpha(1f);suggestionLayer.setTranslationY(0f);suggestionLayer.removeAllViews();LinearLayout screen=new LinearLayout(this);screen.setOrientation(LinearLayout.VERTICAL);screen.setBackgroundColor(SURFACE);screen.setPadding(0,topInset,0,bottomInset);
                        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(16),0,dp(8),0);TextView heading=text("索引",20,TEXT);heading.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);heading.setContentDescription("链接与搜索索引");header.addView(heading,new LinearLayout.LayoutParams(0,dp(52),1));TextView cancel=text("取消",14,PRIMARY);cancel.setGravity(Gravity.CENTER);cancel.setClickable(true);cancel.setFocusable(true);cancel.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT)));cancel.setContentDescription("取消链接索引");cancel.setOnClickListener(v->cancelSuggestionIndex());header.addView(cancel,new LinearLayout.LayoutParams(dp(64),dp(52)));screen.addView(header,new LinearLayout.LayoutParams(-1,dp(52)));




    suggestionInput=new EditText(this);suggestionInput.setSingleLine(false);suggestionInput.setMaxLines(2);suggestionInput.setHorizontallyScrolling(false);suggestionInput.setTextColor(TEXT);suggestionInput.setHintTextColor(MUTED);suggestionInput.setTextSize(15);suggestionInput.setHint("输入链接或搜索内容");suggestionInput.setPadding(dp(14),0,dp(14),0);suggestionInput.setBackground(addressBackground(true));suggestionInput.setImeOptions(EditorInfo.IME_ACTION_GO|EditorInfo.IME_FLAG_NO_EXTRACT_UI);LinearLayout.LayoutParams inputParams=new LinearLayout.LayoutParams(-1,dp(48));inputParams.setMargins(dp(12),0,dp(12),dp(8));screen.addView(suggestionInput,inputParams);
    ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);suggestionResults=new LinearLayout(this);suggestionResults.setOrientation(LinearLayout.VERTICAL);suggestionResults.setPadding(dp(8),dp(2),dp(8),dp(24));scroll.addView(suggestionResults,new ScrollView.LayoutParams(-1,-2));screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));suggestionLayer.addView(screen,new FrameLayout.LayoutParams(-1,-1));suggestionLayer.setVisibility(View.VISIBLE);suggestionLayer.bringToFront();
    suggestionInput.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){if(syncingSuggestionInput)return;String value=s==null?"":s.toString();syncingSuggestionInput=true;address.setText(value);address.setSelection(address.length());syncingSuggestionInput=false;updateSuggestions(value);}public void afterTextChanged(android.text.Editable e){}});suggestionInput.setOnEditorActionListener((v,action,event)->{if(action==EditorInfo.IME_ACTION_GO||(event!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ENTER)){navigateInput(suggestionInput.getText().toString());return true;}return false;});suggestionInput.setText(initial);suggestionInput.setSelection(0,suggestionInput.length());address.clearFocus();suggestionInput.requestFocus();((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(suggestionInput,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);updateSuggestions(initial);if(motionEnabled()){screen.setAlpha(0f);screen.setTranslationY(dp(18));screen.animate().alpha(1f).translationY(0f).setDuration(180).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}}
    void updateSuggestions(String raw){if(suggestionLayer==null||suggestionLayer.getVisibility()!=View.VISIBLE||suggestionResults==null)return;final int generation=++suggestionGeneration;String query=raw==null?"":raw.trim();ArrayList<String> queries=matchingQueries(query,6);ArrayList<Entry> recent=matching(history,query,4),fav=matching(favorites,query,4);renderSuggestions(generation,query,queries,recent,fav,Collections.emptyList());cancelPendingSuggestion();if(query.isEmpty()||webIo.isShutdown())return;final String userAgent=webUserAgent();pendingSuggestionDispatch=()->{pendingSuggestionDispatch=null;if(generation!=suggestionGeneration)return;pendingSuggestion=webIo.submit(()->{if(generation!=suggestionGeneration)return;List<String> bing=suggestionFetcher.fetch(query,userAgent);if(generation!=suggestionGeneration)return;runOnUiThread(()->{if(generation==suggestionGeneration&&suggestionLayer!=null&&suggestionLayer.getVisibility()==View.VISIBLE)renderSuggestions(generation,query,queries,recent,fav,bing);});});};suggestionUi.postDelayed(pendingSuggestionDispatch,120);}
  String webUserAgent(){return web==null?"":web.getSettings().getUserAgentString();}
  void cancelPendingSuggestion(){if(pendingSuggestionDispatch!=null){suggestionUi.removeCallbacks(pendingSuggestionDispatch);pendingSuggestionDispatch=null;}Future<?> pending=pendingSuggestion;pendingSuggestion=null;if(pending!=null)pending.cancel(true);webIo.purge();}

    ArrayList<Entry> matching(List<Entry> source,String query,int limit){String key=query.toLowerCase(Locale.ROOT);ArrayList<Entry> out=new ArrayList<>();for(Entry e:source){if(key.isEmpty()||(e.title+" "+e.url).toLowerCase(Locale.ROOT).contains(key)){out.add(e);if(out.size()>=limit)break;}}return out;}
  ArrayList<String> matchingQueries(String query,int limit){String key=query.toLowerCase(Locale.ROOT);ArrayList<String> out=new ArrayList<>();for(String value:searchQueries){if(key.isEmpty()||value.toLowerCase(Locale.ROOT).contains(key)){out.add(value);if(out.size()>=limit)break;}}return out;}
  void addSuggestionHeader(String label){TextView header=text(label,12,MUTED);header.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);header.setPadding(dp(12),dp(8),dp(12),0);suggestionResults.addView(header,new LinearLayout.LayoutParams(-1,dp(36)));}
  void addSuggestionRow(View row){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,dp(2));suggestionResults.addView(row,p);}

    void renderSuggestions(int generation,String query,List<String> queries,List<Entry> recent,List<Entry> fav,List<String> bing){if(generation!=suggestionGeneration||suggestionResults==null||suggestionLayer.getVisibility()!=View.VISIBLE)return;suggestionResults.removeAllViews();int rows=0;if(!queries.isEmpty()){addSuggestionHeader("历史搜索");for(String value:queries){String target=value;addSuggestionRow(suggestionRow(value,"再次搜索",()->navigateInput(target)));rows++;}}if(!recent.isEmpty()){addSuggestionHeader("最近浏览");for(Entry e:recent){Entry target=e;addSuggestionRow(suggestionRow(e.title,e.url,()->navigateInput(target.url)));rows++;}}if(!fav.isEmpty()){addSuggestionHeader("收藏");for(Entry e:fav){Entry target=e;addSuggestionRow(suggestionRow(e.title,e.url,()->navigateInput(target.url)));rows++;}}if(!bing.isEmpty()){addSuggestionHeader("Bing 建议");int count=0;for(String s:bing){if(count++>=8)break;String target=s;addSuggestionRow(suggestionRow(s,"搜索建议",()->navigateInput(target)));rows++;}}if(rows==0){String label=query.isEmpty()?"输入关键词、网址或域名":"使用 Bing 搜索："+query;addSuggestionRow(suggestionRow(label,query.isEmpty()?"历史搜索会保留在这里":"按回车立即搜索",()->navigateInput(query)));}}
  View suggestionRow(String main,String sub,Runnable action){LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),dp(7),dp(14),dp(7));row.setMinimumHeight(dp(64));TextView a=text(main,14,TEXT);a.setMaxLines(2);a.setEllipsize(android.text.TextUtils.TruncateAt.END);TextView b=text(sub,11,MUTED);b.setMaxLines(2);b.setEllipsize(android.text.TextUtils.TruncateAt.END);row.addView(a,new LinearLayout.LayoutParams(-1,-2));if(sub!=null&&!sub.isEmpty())row.addView(b,new LinearLayout.LayoutParams(-1,-2));row.setClickable(true);row.setFocusable(true);row.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT)));row.setOnClickListener(v->action.run());return row;}

    List<String> fetchBingSuggestions(String query){return fetchSharedBingSuggestions(query,webUserAgent());}
  String read(HttpURLConnection c)throws Exception{try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];for(int n;(n=in.read(b))>0&&out.size()<256*1024;)out.write(b,0,n);return out.toString("UTF-8");}}
      void cancelSuggestionIndex(){hideSuggestions();if(address!=null){address.clearFocus();setAddress(currentUrl,false);}}
  void hideSuggestions(){final int closing=++suggestionGeneration;if(suggestionInput!=null){suggestionInput.clearFocus();((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(suggestionInput.getWindowToken(),0);}if(suggestionLayer.getVisibility()!=View.VISIBLE){suggestionLayer.removeAllViews();suggestionInput=null;suggestionResults=null;return;}suggestionLayer.animate().cancel();Runnable finish=()->{if(closing!=suggestionGeneration)return;suggestionLayer.removeAllViews();suggestionLayer.setVisibility(View.GONE);suggestionLayer.setAlpha(1f);suggestionLayer.setTranslationY(0f);suggestionInput=null;suggestionResults=null;};if(!motionEnabled()){finish.run();return;}suggestionLayer.animate().alpha(0f).translationY(dp(18)).setDuration(150).withEndAction(finish).start();}


  /** Keep Lanzou share links on HTTPS so the cleartext-blocked WebView never shows an error page. */
  boolean redirectToSecure(WebView view,String raw){String secure=WebNavigationPolicy.secureWebUrl(raw);if(secure.isEmpty()||secure.equals(raw==null?"":raw.trim())||view==null)return false;view.loadUrl(secure);return true;}
  boolean handleNavigation(WebView view,String raw){String value=raw==null?"":raw.trim();if(value.isEmpty())return false;Uri uri=WebNavigationPolicy.parse(value);WebNavigationPolicy.Route route=WebNavigationPolicy.routeFor(uri);if(route==WebNavigationPolicy.Route.WEB)return false;if(route==WebNavigationPolicy.Route.EXTERNAL_INTENT){Intent external;try{external=Intent.parseUri(value,Intent.URI_INTENT_SCHEME);}catch(Exception error){notice("无法解析应用跳转",false);return true;}String fallback=webFallback(external);sanitizeExternalIntent(external);confirmExternal(external,fallback);return true;}Intent external=new Intent(Intent.ACTION_VIEW,uri);external.addCategory(Intent.CATEGORY_BROWSABLE);external.setFlags(0);confirmExternal(external,nestedWebUrl(uri));return true;}
  void confirmExternal(Intent external,String fallback){String label=external.getData()==null?"外部应用":external.getData().toString();LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(12),dp(20),dp(8));TextView note=text("网页请求打开外部应用：\n"+label,13,TEXT);note.setMaxLines(4);panel.addView(note,new LinearLayout.LayoutParams(-1,-2));AlertDialog d=new AlertDialog.Builder(this).setTitle("是否离开内置网页？").setView(panel).setNegativeButton("取消",null).setNeutralButton(fallback==null||fallback.isEmpty()?"留在网页":"打开网页备用链接",(x,w)->{if(fallback!=null&&!fallback.isEmpty())web.loadUrl(fallback);}).setPositiveButton("允许打开",(x,w)->{try{startActivity(external);}catch(Exception error){if(fallback!=null&&!fallback.isEmpty())web.loadUrl(fallback);else notice("未找到可处理此跳转的应用",true);}}).create();showRounded(d);}
  void sanitizeExternalIntent(Intent intent){intent.setAction(Intent.ACTION_VIEW);intent.addCategory(Intent.CATEGORY_BROWSABLE);intent.setComponent(null);intent.setSelector(null);intent.setFlags(0);intent.removeExtra("browser_fallback_url");}
  String webFallback(Intent intent){String fallback=intent==null?"":safeWebUrl(intent.getStringExtra("browser_fallback_url"));if(!fallback.isEmpty())return fallback;return intent==null?"":nestedWebUrl(intent.getData());}
  String nestedWebUrl(Uri uri){return WebNavigationPolicy.nestedWebUrl(uri);}
  String safeWebUrl(String raw){return WebNavigationPolicy.safeWebUrl(raw);}

    boolean isSearchInput(String raw){return WebNavigationPolicy.isSearchInput(raw);}
  void saveSearchQuery(String raw){String value=raw==null?"":raw.trim();if(value.isEmpty())return;saveSharedSearchQuery(this,value);searchQueries.removeIf(x->x.equalsIgnoreCase(value));searchQueries.add(0,value);while(searchQueries.size()>MAX_SEARCH_HISTORY)searchQueries.remove(searchQueries.size()-1);}
  void navigateInput(String raw){String value=raw==null?"":raw.trim();if(isSearchInput(value))saveSearchQuery(value);hideSuggestions();address.clearFocus();navigateTo(resolveInput(value));}

  String resolveInput(String raw){return WebNavigationPolicy.resolveInput(raw);}
  void load(String raw){navigateTo(resolveInput(raw));}
  void navigateTo(String url){final String target=url==null?"":url.trim();if(target.isEmpty())return;currentUrl=target;setAddress(target,false);markNavigationIssued(target);if(web!=null)web.loadUrl(target);}
  void markNavigationIssued(String url){LoadTiming timing=new LoadTiming(WebNavigationPolicy.displayHost(url),activityCreatedAtMs,SystemClock.elapsedRealtime());activeTiming=timing;loadTimings.add(timing);while(loadTimings.size()>TIMING_SAMPLES)loadTimings.remove(0);}
  void markPageStarted(){if(activeTiming!=null&&activeTiming.startedAtMs==0)activeTiming.startedAtMs=SystemClock.elapsedRealtime();}
  void markPageCommitted(){if(activeTiming!=null&&activeTiming.commitAtMs==0)activeTiming.commitAtMs=SystemClock.elapsedRealtime();}
  void markPageFinished(){if(activeTiming==null)return;activeTiming.finishedAtMs=SystemClock.elapsedRealtime();android.util.Log.i(TIMING_TAG,"load "+activeTiming.line());}
  void markPageFailed(int errorCode){if(activeTiming==null||activeTiming.finishedAtMs!=0)return;activeTiming.finishedAtMs=SystemClock.elapsedRealtime();android.util.Log.i(TIMING_TAG,"error code="+errorCode+" "+activeTiming.line());}
  List<String> timingLines(){ArrayList<String> out=new ArrayList<>();for(LoadTiming timing:loadTimings)out.add(timing.line());return out;}
  void setAddress(String value,boolean select){if(address==null||address.hasFocus())return;address.setText(value==null?"":value);if(select)address.selectAll();else address.setSelection(address.length());}
    static String cleanTitle(String value,String fallback){String v=value==null?"":value.trim();return v.isEmpty()?fallback:v;}
  String safeCookie(String raw){try{String target=raw==null?"":raw.trim();if(target.isEmpty())return"";android.webkit.CookieManager.getInstance().flush();String cookie=android.webkit.CookieManager.getInstance().getCookie(target);return cookie==null?"":cookie.trim();}catch(Throwable ignored){return"";}}
  void checkVerificationCompletion(boolean userInitiated){
    if(!challengeMode||verificationFinishing||web==null)return;
    web.evaluateJavascript("(function(){return document.documentElement?document.documentElement.outerHTML:'';})()",value->{
      if(verificationFinishing||web==null)return;
      try{
        LanzouCore.DirectLink page=new LanzouCore.DirectLink();page.html=value==null?"":new JSONArray('['+value+']').optString(0);
        if(LanzouCore.browserUseful(page))finishVerification();
        else if(userInitiated)notice("验证仍未完成，请先完成页面中的滑动验证",false);
      }catch(JSONException error){if(userInitiated)notice("未能读取验证页面",false);}
    });
  }
  void maybeFinishVerificationAfterPage(){
    if(!challengeMode||verificationFinishing||web==null)return;final String loaded=currentUrl;
    web.postDelayed(()->{
      if(!challengeMode||verificationFinishing||web==null||!Objects.equals(loaded,currentUrl))return;
      checkVerificationCompletion(false);
      if(automaticVerificationAttempted||!isLanzouVerificationUrl(currentUrl))return;
      automaticVerificationAttempted=true;
      notice("正在自动完成验证…",false);
      runAutomaticVerification(0);
    },650);
  }
  /**
   * Silent ladder: one background drag per round, each on a reloaded challenge and a slightly
   * different gesture shape. Only when every round misses does the manual button appear.
   */
  void runAutomaticVerification(int attempt){
    if(!challengeMode||verificationFinishing||web==null)return;
    if(attempt>=AUTO_VERIFICATION_TRIES){showVerificationFallback();return;}
    LanzouSliderVerification previous=automaticVerification;automaticVerification=null;
    if(previous!=null)try{previous.close();}catch(Throwable ignored){}
    final int run=++automaticVerificationRun;
    LanzouSliderVerification transaction=new LanzouSliderVerification(web,System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(AUTO_VERIFICATION_TRY_MS),passed->{
      if(!challengeMode||verificationFinishing||web==null||run!=automaticVerificationRun)return;
      LanzouSliderVerification source=automaticVerification;
      if(passed){
        LanzouCore.DirectLink page=source==null?null:source.verifiedPage();
        if(page!=null){page.cookie=safeCookie(page.url);LanzouCore.importUserVerificationPage(page);}
        finishVerification();return;
      }
      if(source==null||!source.gestureAttempted()){showVerificationFallback();return;}
      web.postDelayed(()->{
        if(!challengeMode||verificationFinishing||web==null||run!=automaticVerificationRun)return;
        if(isLanzouVerificationUrl(currentUrl))web.loadUrl(currentUrl);
        runAutomaticVerification(attempt+1);
      },260);
    },MainActivity.verificationAutoTuning(attempt));
    automaticVerification=transaction;
    try{transaction.start();}catch(Throwable error){automaticVerification=null;try{transaction.close();}catch(Throwable ignored){}showVerificationFallback();}
  }
  /** Every silent round missed: restore touch tracking and surface the manual completion path. */
  void showVerificationFallback(){
    if(!challengeMode||verificationFinishing)return;
    if(web!=null)web.setOnTouchListener((v,e)->{lastTouchX=e.getRawX();lastTouchY=e.getRawY();return false;});
    if(verificationDone!=null)verificationDone.setVisibility(View.VISIBLE);
    notice("自动验证未通过，可手动滑动后点右上角“完成验证”",true);
  }

    boolean isLanzouVerificationUrl(String raw){return WebNavigationPolicy.isLanzouVerificationUrl(raw);}
  String verificationTarget(){String entered=getIntent()==null?"":getIntent().getStringExtra(EXTRA_URL);if(isLanzouVerificationUrl(currentUrl))return currentUrl;return entered==null?"":entered;}
  void finishVerification(){if(!challengeMode||verificationFinishing)return;String target=verificationTarget();String cookie=safeCookie(target);if(cookie.isEmpty())cookie=safeCookie(currentUrl);verificationFinishing=true;Intent result=new Intent().putExtra(EXTRA_VERIFICATION_URL,target).putExtra(EXTRA_VERIFICATION_COOKIE,cookie.trim());setResult(RESULT_OK,result);finish();}



  void showHitMenu(){WebView.HitTestResult hit=web.getHitTestResult();int type=hit==null?WebView.HitTestResult.UNKNOWN_TYPE:hit.getType();String extra=hit==null?"":hit.getExtra();ArrayList<Action> actions=new ArrayList<>();if(extra!=null&&!extra.isEmpty()&&(type==WebView.HitTestResult.SRC_ANCHOR_TYPE||type==WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE||type==WebView.HitTestResult.ANCHOR_TYPE)){String link=extra;actions.add(new Action("打开链接",()->load(link)));actions.add(new Action("复制链接",()->copy("网页链接",link)));}if(extra!=null&&!extra.isEmpty()&&(type==WebView.HitTestResult.IMAGE_TYPE||type==WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE)){String image=extra;actions.add(new Action("保存图片",()->saveImage(image)));actions.add(new Action("复制图片链接",()->copy("图片链接",image)));}actions.add(new Action("复制文本",this::copySelectedText));actions.add(new Action("分享当前页",()->share(currentUrl)));showContext(actions);}
  void showContext(List<Action> actions){contextLayer.removeAllViews();contextLayer.setVisibility(View.VISIBLE);contextLayer.setClickable(true);contextLayer.setOnClickListener(v->hideContext());LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(6),dp(6),dp(6),dp(6));card.setBackground(shape(SURFACE,18));card.setElevation(dp(12));for(Action a:actions){TextView row=menuRow(a.label);row.setOnClickListener(v->{a.run.run();hideContext();});card.addView(row,new LinearLayout.LayoutParams(dp(220),dp(46)));}int w=dp(232);int h=Math.max(dp(220),actions.size()*dp(46)+dp(12));int x=Math.max(dp(8),Math.min((int)lastTouchX-w/2,getResources().getDisplayMetrics().widthPixels-w-dp(8)));int y=Math.max(dp(112),Math.min((int)lastTouchY-dp(24),getResources().getDisplayMetrics().heightPixels-h-dp(8)));FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(w,-2,Gravity.TOP|Gravity.START);p.leftMargin=x;p.topMargin=y;contextLayer.addView(card,p);card.setClickable(true);card.setOnClickListener(v->{});contextLayer.setAlpha(0f);contextLayer.animate().alpha(1f).setDuration(140).start();}
  void hideContext(){if(contextLayer.getVisibility()!=View.VISIBLE)return;contextLayer.animate().alpha(0f).setDuration(130).withEndAction(()->{contextLayer.removeAllViews();contextLayer.setVisibility(View.GONE);contextLayer.setAlpha(1f);}).start();}
  void copySelectedText(){web.evaluateJavascript("(function(){return String(window.getSelection?window.getSelection().toString():'')})()",value->{String s=value==null?"":value;try{s=new JSONArray("["+s+"]").optString(0);}catch(Exception ignored){}if(s.trim().isEmpty())notice("没有选中的文本",false);else copy("网页文本",s);});}
  void saveImage(String url){String name=URLUtil.guessFileName(url,null,null);if(MainActivity.enqueueWebDownload(url,name))notice("已加入图片下载："+name,false);else notice("主页面暂不可用，无法保存图片",true);}
  void copy(String label,String value){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(label,value));notice("已复制",false);}
  void share(String value){try{startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,value),"分享网页"));}catch(Exception error){notice("没有可用的分享应用",true);}}

  void menu(View anchor){if(menuPopup!=null&&menuPopup.isShowing()){menuPopup.dismiss();return;}ArrayList<MenuAction> actions=new ArrayList<>();actions.add(new MenuAction(R.drawable.ic_refresh,"刷新",()->{if(web!=null)web.reload();}));if(web!=null&&web.canGoBack())actions.add(new MenuAction(R.drawable.ic_back,"后退",()->{if(web!=null)web.goBack();}));if(web!=null&&web.canGoForward())actions.add(new MenuAction(R.drawable.ic_forward,"前进",()->{if(web!=null)web.goForward();}));actions.add(new MenuAction(R.drawable.ic_home,"主页",()->load(HOME_URL)));boolean saved=SharedBrowserPopup.isFavorite(this,currentUrl);if(toolbarCompact)actions.add(new MenuAction(saved?R.drawable.ic_star_filled:R.drawable.ic_star,saved?"当前网页已加入列表，选择更多路径":"将当前网页加入列表路径",this::favoriteCurrent));actions.add(new MenuAction(R.drawable.ic_history,"浏览历史",this::showHistoryDialog));actions.add(new MenuAction(R.drawable.ic_download,"下载历史",()->SharedDownloadHistoryPopup.show(this)));actions.add(new MenuAction(R.drawable.ic_open_with,"系统浏览器打开",()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(currentUrl)));}catch(Exception e){notice("无法打开系统浏览器",true);}}));actions.add(new MenuAction(R.drawable.ic_copy,"复制链接",()->copy("网页链接",currentUrl)));actions.add(new MenuAction(R.drawable.ic_share,"分享链接",()->share(currentUrl)));LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);for(MenuAction action:actions){LinearLayout row=overflowRow(action.icon,action.label);row.setOnClickListener(v->{if(menuPopup!=null)menuPopup.dismiss();action.run.run();});panel.addView(row,new LinearLayout.LayoutParams(-1,dp(MENU_ROW_HEIGHT_DP)));}int menuWidth=Math.min(dp(268),Math.max(dp(196),getResources().getDisplayMetrics().widthPixels-dp(48)));int contentHeight=actions.size()*dp(MENU_ROW_HEIGHT_DP)+dp(12);int menuHeight=Math.min(contentHeight,menuMaxHeight(anchor));ScrollView surface=new ScrollView(this);surface.setFillViewport(false);surface.setClipToPadding(true);surface.setVerticalScrollBarEnabled(contentHeight>menuHeight);surface.setPadding(dp(6),dp(6),dp(6),dp(6));surface.setBackground(menuShape());surface.setElevation(dp(10));surface.addView(panel,new ScrollView.LayoutParams(-1,-2));menuPopup=new PopupWindow(surface,menuWidth,menuHeight,true);menuPopup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));menuPopup.setOutsideTouchable(true);menuPopup.setElevation(dp(8));menuPopup.showAsDropDown(anchor,0,0,Gravity.END);if(motionEnabled()){surface.setAlpha(0f);surface.setTranslationY(-dp(8));surface.animate().alpha(1f).translationY(0f).setDuration(130).start();}}
  static final class MenuAction{final int icon;final String label;final Runnable run;MenuAction(int i,String l,Runnable r){icon=i;label=l;run=r;}}

  /** Autocomplete lookup, replaceable so the scheduling behaviour can be driven from host tests. */
  interface SuggestionFetcher{List<String> fetch(String query,String userAgent);}

  /**
   * Lookup slots the address bar asks for: one for an older query that is still in flight and one for
   * the newest keystroke. The real width comes from {@link LanzouCore#adaptiveUiIoWorkers(int)}, so a
   * small or memory-tight device gets a single slot instead of a fixed pair.
   */
  static final int SUGGESTION_WORKER_BUDGET=2;

  /**
   * The adaptive width keeps one stalled autocomplete request from delaying the newest keystroke, and
   * the removable queue drops cancelled work so a typing burst never replays every intermediate query
   * on Bing while the user is still typing.
   */
  static ThreadPoolExecutor suggestionExecutor(){int workers=Math.max(1,LanzouCore.adaptiveUiIoWorkers(SUGGESTION_WORKER_BUDGET));ThreadPoolExecutor pool=new QuietExecutors.Pool(workers,workers,30L,TimeUnit.SECONDS,new LinkedBlockingQueue<>(),run->{Thread worker=new Thread(run,"web-suggestions");worker.setDaemon(true);return worker;});pool.allowCoreThreadTimeOut(true);return pool;}

  GradientDrawable menuShape(){GradientDrawable g=new GradientDrawable();g.setColor(SURFACE);g.setCornerRadii(new float[8]);g.setStroke(dp(1),DIV);return g;}
  int menuMaxHeight(View anchor){int[] location=new int[2];if(anchor!=null)anchor.getLocationOnScreen(location);int screenHeight=Math.max(dp(320),getResources().getDisplayMetrics().heightPixels);int anchorBottom=location[1]+(anchor==null?0:anchor.getHeight());int below=screenHeight-bottomInset-anchorBottom-dp(8);int above=location[1]-topInset-dp(8);return Math.max(dp(MENU_MIN_HEIGHT_DP),Math.max(below,above));}

    /*
     * Favourite means "add this page to the list sources": the star still records the page in the
     * shared web collection, and adding it now opens the real path picker of
     * {@link SourceDestinationPopup} so the chosen source category or self-built directory is
     * written for real. The picker runs on this Web page, so a favourite never leaves it.
     */
    void favoriteCurrent(){if(currentUrl==null||currentUrl.isEmpty()){notice("当前没有可收藏的网页",false);return;}SourceDestinationPopup.showWebFavorite(this,currentUrl,cleanTitle(currentTitle,currentUrl));}
    void showHistoryDialog(){showBrowserCollectionDialog(false);}
  void showFavoritesDialog(){showBrowserCollectionDialog(true);}
    void showBrowserCollectionDialog(boolean favoritesMode){SharedBrowserPopup.show(this,favoritesMode,this::openHistoryEntry);}
  void openHistoryEntry(BrowserHistory.Entry entry){
    if(entry.type==BrowserHistory.Type.WEB){pendingHistoryUrl=entry.url;pendingHistoryScroll=entry.scroll;load(entry.url);return;}
    Intent intent=new Intent(this,MainActivity.class).setAction(MainActivity.ACTION_OPEN_HISTORY)
        .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    intent.putExtra(MainActivity.EXTRA_HISTORY_ID,entry.id);startActivity(intent);
  }
  void restoreHistoryScroll(){
    if(!currentUrl.equals(pendingHistoryUrl)||web==null)return;
    int target=pendingHistoryScroll;pendingHistoryUrl="";pendingHistoryScroll=0;
    if(target>0)web.postDelayed(()->{if(web!=null)web.scrollTo(0,target);},100);
  }
  void pushHistory(String title,String url){if(url==null||url.isEmpty()||url.startsWith("about:"))return;BrowserHistory.record(this,BrowserHistory.web(title,url));history.clear();readEntries(getSharedPreferences(PREFS,MODE_PRIVATE).getString(HISTORY,"[]"),history);}
    void loadState(){history.clear();favorites.clear();searchQueries.clear();android.content.SharedPreferences p=getSharedPreferences(PREFS,MODE_PRIVATE);readEntries(p.getString(HISTORY,"[]"),history);readSourceFavorites(this,favorites);readQueries(p.getString(SEARCH_HISTORY,"[]"),searchQueries);}

  void readEntries(String raw,List<Entry> out){readEntriesShared(raw,out);}
    
  void readQueries(String raw,List<String> out){try{JSONArray a=new JSONArray(raw);for(int i=0;i<a.length()&&out.size()<MAX_SEARCH_HISTORY;i++){String value=a.optString(i).trim();if(!value.isEmpty()&&!out.contains(value))out.add(value);}}catch(Exception ignored){}}
    String writeQueries(List<String> values){JSONArray a=new JSONArray();for(int i=0;i<Math.min(MAX_SEARCH_HISTORY,values.size());i++)a.put(values.get(i));return a.toString();}

  static final class SuggestionData{final ArrayList<String> queries;final ArrayList<Entry> recent,favorites;SuggestionData(ArrayList<String> q,ArrayList<Entry> r,ArrayList<Entry> f){queries=q;recent=r;favorites=f;}}
  static SuggestionData sharedSuggestionData(Context context,String rawQuery){String query=rawQuery==null?"":rawQuery.trim().toLowerCase(Locale.ROOT);ArrayList<String> queries=new ArrayList<>();ArrayList<Entry> recent=new ArrayList<>(),favorites=new ArrayList<>();android.content.SharedPreferences p=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);ArrayList<String> allQueries=new ArrayList<>();ArrayList<Entry> allRecent=new ArrayList<>(),allFavorites=new ArrayList<>();readQueriesShared(p.getString(SEARCH_HISTORY,"[]"),allQueries);readEntriesShared(p.getString(HISTORY,"[]"),allRecent);readSourceFavorites(context,allFavorites);for(String value:allQueries){if(query.isEmpty()||value.toLowerCase(Locale.ROOT).contains(query)){queries.add(value);if(queries.size()>=6)break;}}for(Entry e:allRecent){if(query.isEmpty()||(e.title+" "+e.url).toLowerCase(Locale.ROOT).contains(query)){recent.add(e);if(recent.size()>=4)break;}}for(Entry e:allFavorites){if(query.isEmpty()||(e.title+" "+e.url).toLowerCase(Locale.ROOT).contains(query)){favorites.add(e);if(favorites.size()>=4)break;}}return new SuggestionData(queries,recent,favorites);}
  /** Source catalog and its path members own favourites; the old bookmark preference is untouched. */
  static void readSourceFavorites(Context context,List<Entry> out){
    java.util.LinkedHashMap<String,Entry> unique=new java.util.LinkedHashMap<>();
    try{
      JSONObject root=new JSONObject(context.getSharedPreferences("user-sources-v1",Context.MODE_PRIVATE).getString("sources","{\"sources\":[]}"));
      JSONArray sources=root.optJSONArray("sources");
      if(sources!=null)for(int i=0;i<sources.length();i++){
        JSONObject source=sources.getJSONObject(i);addSourceFavorite(source,unique);
        JSONArray members=source.optJSONArray("members");if(members!=null)for(int j=0;j<members.length();j++)addSourceFavorite(members.getJSONObject(j),unique);
      }
    }catch(org.json.JSONException error){return;}
    out.addAll(unique.values());
  }
  static void addSourceFavorite(JSONObject source,java.util.Map<String,Entry> out){String url=source.optString("url").trim();if(url.startsWith("https://")||url.startsWith("http://"))out.putIfAbsent(url,new Entry(source.optString("title",url),url,source.optLong("createdAt")));}
  static void readEntriesShared(String raw,List<Entry> out){for(BrowserHistory.Entry visit:BrowserHistory.read(raw))if(visit.type==BrowserHistory.Type.WEB)out.add(new Entry(visit.title,visit.url,visit.at));}
    static void readQueriesShared(String raw,List<String> out){try{JSONArray a=new JSONArray(raw);for(int i=0;i<a.length()&&out.size()<MAX_SEARCH_HISTORY;i++){String value=a.optString(i).trim();if(!value.isEmpty()&&!out.contains(value))out.add(value);}}catch(Exception ignored){}}
  static void saveSharedSearchQuery(Context context,String raw){String value=raw==null?"":raw.trim();if(value.isEmpty())return;android.content.SharedPreferences p=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);ArrayList<String> values=new ArrayList<>();readQueriesShared(p.getString(SEARCH_HISTORY,"[]"),values);values.removeIf(x->x.equalsIgnoreCase(value));values.add(0,value);JSONArray out=new JSONArray();for(int i=0;i<Math.min(MAX_SEARCH_HISTORY,values.size());i++)out.put(values.get(i));p.edit().putString(SEARCH_HISTORY,out.toString()).apply();}
  static List<String> fetchSharedBingSuggestions(String query){return fetchSharedBingSuggestions(query,null);}
  private static final class CachedSuggestions{final long at=SystemClock.elapsedRealtime();final List<String> values;CachedSuggestions(List<String> values){this.values=Collections.unmodifiableList(new ArrayList<>(values));}}
  private static final android.util.LruCache<String,CachedSuggestions> suggestionCache=new android.util.LruCache<>(32);
  static List<String> fetchSharedBingSuggestions(String query,String userAgent){String agent=suggestionUserAgent(userAgent),key=agent+'\n'+query; synchronized(suggestionCache){CachedSuggestions cached=suggestionCache.get(key);if(cached!=null&&SystemClock.elapsedRealtime()-cached.at<120000L)return cached.values;}ArrayList<String> out=new ArrayList<>();HttpURLConnection c=null;try{String url="https://www.bing.com/osjson.aspx?query="+URLEncoder.encode(query,"UTF-8");c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(2500);c.setReadTimeout(3500);c.setRequestProperty("User-Agent",agent);String body;try(InputStream in=c.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){byte[] b=new byte[4096];for(int n;(n=in.read(b))>0&&bytes.size()<256*1024;)bytes.write(b,0,n);body=bytes.toString("UTF-8");}JSONArray root=new JSONArray(body),values=root.optJSONArray(1);if(values!=null)for(int i=0;i<values.length()&&out.size()<8;i++){String s=values.optString(i).trim();if(!s.isEmpty()&&!out.contains(s))out.add(s);}}catch(Exception ignored){}finally{if(c!=null)c.disconnect();}if(!out.isEmpty())synchronized(suggestionCache){suggestionCache.put(key,new CachedSuggestions(out));}return out;}
  static String suggestionUserAgent(String requested){String value=requested==null?"":requested.trim();if(value.length()>=32&&value.startsWith("Mozilla/"))return value;String platform=System.getProperty("http.agent");return platform==null||platform.trim().isEmpty()?"Mozilla/5.0 (Linux; Android)":platform.trim();}




  void download(String u,String d,String m,long z){String name=fileName(u,d,m);notice("已加入下载："+name,false);if(MainActivity.enqueueWebDownload(u,name))return;Intent i=new Intent(this,MainActivity.class).setAction(MainActivity.ACTION_WEB_DOWNLOAD).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);i.putExtra("url",u);i.putExtra("name",name);startActivity(i);}
  String fileName(String u,String d,String m){String name=contentDispositionName(d);if(name.isEmpty())name=URLUtil.guessFileName(u,d,m);name=cleanFileName(name.isEmpty()?"download":name);String mime=m==null?"":m.split(";",2)[0].trim().toLowerCase(java.util.Locale.ROOT),wanted=MainActivity.extensionForMime(mime),current=MainActivity.fileNameExtension(name);if(!wanted.isEmpty()&&(current.isEmpty()||current.equals("bin")||current.equals("dat")||current.equals("tmp")))name=MainActivity.replaceOrAppendExtension(name,wanted);return name;}
  String contentDispositionName(String d){if(d==null)return"";String value=d.trim();Matcher star=Pattern.compile("(?i)filename[*][ \\t]*=[ \\t]*(?:UTF-8''|utf-8'')?([^;]+)").matcher(value);if(star.find())return decodeName(star.group(1));Matcher normal=Pattern.compile("(?i)filename[ \\t]*=[ \\t]*(?:\"([^\"]+)\"|([^;]+))").matcher(value);if(normal.find())return decodeName(normal.group(1)!=null?normal.group(1):normal.group(2));return"";}
  String decodeName(String raw){try{return URLDecoder.decode(raw.replaceAll("^[\"']|[\"']$","").trim(),"UTF-8");}catch(Exception ignored){return raw==null?"":raw.trim();}}
  String cleanFileName(String raw){String value=raw==null?"":raw.trim();value=value.replaceAll("[\\\\/:*?\"<>|\\r\\n]+","_");return value.isEmpty()?"download":value;}

  void applyPalette(){int mode=getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK;boolean dark=mode==android.content.res.Configuration.UI_MODE_NIGHT_YES;BG=dark?Color.rgb(28,27,31):Color.rgb(255,251,254);SURFACE=dark?Color.rgb(33,31,38):Color.rgb(243,237,247);TEXT=dark?Color.rgb(230,225,229):Color.rgb(29,27,32);MUTED=dark?Color.rgb(202,196,208):Color.rgb(73,69,79);DIV=dark?Color.rgb(73,69,79):Color.rgb(202,196,208);PRIMARY=dark?Color.rgb(208,188,255):Color.rgb(103,80,164);}
    
  TextView text(String s,int sp,int color){TextView v=new TextView(this);v.setText(s);v.setTextColor(color);v.setTextSize(sp);v.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);return v;}
  TextView menuRow(String label){TextView row=new TextView(this);row.setText(label);row.setTextColor(TEXT);row.setTextSize(14);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),0,dp(14),0);row.setClickable(true);row.setFocusable(true);row.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT)));return row;}
  void notice(String message,boolean longLived){TextView label=new TextView(this);label.setText(message);label.setTextColor(TEXT);label.setTextSize(12);label.setGravity(Gravity.CENTER_VERTICAL);label.setPadding(dp(14),0,dp(14),0);label.setSingleLine(false);label.setMaxLines(2);label.setBackground(shape(SURFACE,16));label.setElevation(dp(8));int noticeWidth=Math.min(dp(320),Math.max(dp(220),getResources().getDisplayMetrics().widthPixels-dp(24)));FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(noticeWidth,dp(52),Gravity.TOP|Gravity.END);lp.setMargins(dp(12),dp(112),dp(12),0);noticeLayer.addView(label,lp);label.setAlpha(0f);label.setTranslationY(dp(36));label.animate().alpha(1f).translationY(0).setDuration(160).withEndAction(()->label.postDelayed(()->label.animate().alpha(0f).translationY(dp(36)).setDuration(180).withEndAction(()->noticeLayer.removeView(label)).start(),longLived?5000:2600)).start();}
    void showRounded(AlertDialog dialog){SharedPopupSurface.styleDialog(this,dialog,new SharedPopupSurface.Theme(this),null);dialog.show();}
  Drawable ripple(Drawable content){if(Build.VERSION.SDK_INT>=21)return new RippleDrawable(android.content.res.ColorStateList.valueOf(DIV),content,null);return content;}
  GradientDrawable shape(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    void handleBack(){if(contextLayer!=null&&contextLayer.getVisibility()==View.VISIBLE){hideContext();return;}if(suggestionLayer!=null&&suggestionLayer.getVisibility()==View.VISIBLE){cancelSuggestionIndex();return;}if(web!=null&&web.canGoBack())web.goBack();else finish();}

  @SuppressLint("GestureBackNavigation") public void onBackPressed(){handleBack();}
  @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){super.onActivityResult(requestCode,resultCode,data);if(requestCode==FILE_PICK){ValueCallback<Uri[]> callback=fileCallback;fileCallback=null;if(callback!=null)callback.onReceiveValue(resultCode==RESULT_OK?WebChromeClient.FileChooserParams.parseResult(resultCode,data):null);}}
        @Override protected void onResume(){super.onResume();if(web!=null){loadState();updateFavoriteState();updateNavigationState();}}
  @Override protected void onPause(){if(!challengeMode&&web!=null&&!currentUrl.isEmpty())BrowserHistory.savePosition(this,BrowserHistory.web(currentTitle,currentUrl).withPosition("",web.getScrollY()));super.onPause();}
  @Override protected void onDestroy(){if(fileCallback!=null)fileCallback.onReceiveValue(null);cancelPendingSuggestion();webIo.shutdownNow();if(automaticVerification!=null){automaticVerification.close();automaticVerification=null;}if(web!=null){web.stopLoading();web.destroy();web=null;}super.onDestroy();}
  int dp(int v){return(int)(v*getResources().getDisplayMetrics().density+.5f);}
  static final class Entry{final String title,url;final long at;Entry(String t,String u,long a){title=t==null?"":t;url=u==null?"":u;at=a;}}
  static final class Action{final String label;final Runnable run;Action(String l,Runnable r){label=l;run=r;}}
  static final class LoadTiming{final String host;final long createdAtMs,issuedAtMs;long startedAtMs,commitAtMs,finishedAtMs;LoadTiming(String host,long createdAtMs,long issuedAtMs){this.host=host;this.createdAtMs=createdAtMs;this.issuedAtMs=issuedAtMs;}long delta(long from,long to){return from<=0||to<=0?-1:to-from;}String line(){return"host="+host+" create_to_issue_ms="+(issuedAtMs-createdAtMs)+" issue_to_start_ms="+delta(issuedAtMs,startedAtMs)+" start_to_commit_ms="+delta(startedAtMs,commitAtMs)+" commit_to_finish_ms="+delta(commitAtMs,finishedAtMs)+" create_to_finish_ms="+delta(createdAtMs,finishedAtMs);}}
}
