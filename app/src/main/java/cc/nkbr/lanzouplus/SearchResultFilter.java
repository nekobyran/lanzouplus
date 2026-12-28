package cc.nkbr.lanzouplus;

import android.app.AlertDialog;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class SearchResultFilter {
  private static final String[] TYPES={"全部","文件夹","文件","安装包","压缩包","索引命中"};
  private int session, mode;

  void begin(int generation){
    if(session!=generation){
      session=generation;
      mode=0;
    }
  }

  void attach(MainActivity owner, LinearLayout row){
    TextView button=owner.toolbarTextButton(mode==0?"筛选":"筛选 •");
    button.setContentDescription("筛选搜索结果，当前"+TYPES[mode]);
    int generation=session;
    button.setOnClickListener(view->owner.showRounded(new AlertDialog.Builder(owner)
        .setTitle("筛选搜索结果")
        .setSingleChoiceItems(TYPES,mode,(dialog,which)->{
          dialog.dismiss();
          if(generation!=owner.searchGeneration||which==mode)return;
          mode=which;
          owner.renderSearchResults();
        }).setNegativeButton("取消",null).create()));
    row.addView(button,new LinearLayout.LayoutParams(owner.dp(62),owner.dp(44)));
  }

  String summary(String original,int shown){
    return mode==0?original:TYPES[mode]+" · "+shown+" 项";
  }

  boolean membershipChanged(List<Models.Item> updates,Set<String> shown){
    if(mode!=0)for(Models.Item item:updates)
      if(matches(item)!=shown.contains(item.url))return true;
    return false;
  }

  boolean matches(Models.Item item){
    switch(mode){
      case 1:return item.folder;
      case 2:return !item.folder;
      case 3:case 4:
        if(item.folder)return false;
        String title=item.title.toLowerCase(Locale.ROOT);
        int dot=title.lastIndexOf('.');
        if(dot<0)return false;
        String ext=title.substring(dot+1);
        return mode==3
            ?ext.equals("apk")||ext.equals("apks")||ext.equals("xapk")||ext.equals("apkm")||ext.equals("aab")
            :ext.equals("zip")||ext.equals("rar")||ext.equals("7z")||ext.equals("gz")||ext.equals("xz")||ext.equals("tar");
      case 5:return item.indexHit;
      default:return true;
    }
  }
}
