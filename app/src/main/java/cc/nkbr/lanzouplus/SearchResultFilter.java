package cc.nkbr.lanzouplus;

import android.app.AlertDialog;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.view.View;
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

  private static final String[] SORTS={"智能排序","时间从新到旧","时间从旧到新","版本从高到低",
      "大小从大到小","大小从小到大","名称 A–Z","名称 Z–A"};
  SearchOrdering.Mode sort;

  void attach(MainActivity owner, LinearLayout row){
    if(sort==null){
      int saved=owner.getSharedPreferences("search-results",0).getInt("sort",0);
      sort=SearchOrdering.Mode.values()[saved];
    }
    boolean active=mode!=0||sort!=SearchOrdering.Mode.SMART;
    TextView button=owner.toolbarTextButton(active?"筛选 •":"筛选");
    button.setContentDescription("筛选与排序，"+TYPES[mode]+"，"+SORTS[sort.ordinal()]);
    button.setOnClickListener(view->show(owner,session));
    row.addView(button,new LinearLayout.LayoutParams(owner.dp(62),owner.dp(44)));
  }

  private RadioGroup choices(MainActivity owner,LinearLayout panel,String heading,String[] labels,int selected,float weight){
    LinearLayout column=new LinearLayout(owner);
    column.setOrientation(LinearLayout.VERTICAL);
    column.setPadding(owner.dp(6),0,owner.dp(6),0);
    column.addView(owner.text(heading,14,owner.PRIMARY));
    RadioGroup group=new RadioGroup(owner);
    for(String label:labels){
      RadioButton option=new RadioButton(owner);
      option.setId(View.generateViewId());
      option.setText(label);
      option.setTextColor(owner.TEXT);
      option.setTextSize(14);
      option.setMinHeight(owner.dp(48));
      group.addView(option,new RadioGroup.LayoutParams(-1,-2));
    }
    group.check(group.getChildAt(selected).getId());
    column.addView(group);
    panel.addView(column,new LinearLayout.LayoutParams(0,-2,weight));
    return group;
  }

  private void show(MainActivity owner,int generation){
    LinearLayout panel=new LinearLayout(owner);
    panel.setPadding(owner.dp(10),owner.dp(8),owner.dp(10),0);
    RadioGroup types=choices(owner,panel,"类型",TYPES,mode,1f);
    RadioGroup sorts=choices(owner,panel,"排序",SORTS,sort.ordinal(),1.35f);
    owner.showRounded(new AlertDialog.Builder(owner)
        .setTitle("筛选与排序")
        .setView(owner.limitedDialogScroll(panel,440))
        .setPositiveButton("应用",(dialog,which)->apply(owner,generation,
            types.indexOfChild(types.findViewById(types.getCheckedRadioButtonId())),
            sorts.indexOfChild(sorts.findViewById(sorts.getCheckedRadioButtonId()))))
        .setNeutralButton("重置",(dialog,which)->apply(owner,generation,0,0))
        .setNegativeButton("取消",null).create());
  }

  private void apply(MainActivity owner,int generation,int type,int order){
    if(generation!=owner.searchGeneration||type==mode&&order==sort.ordinal())return;
    mode=type;
    sort=SearchOrdering.Mode.values()[order];
    owner.getSharedPreferences("search-results",0).edit().putInt("sort",order).apply();
    owner.renderSearchResults();
  }

  void reset(MainActivity owner){
    mode=0;
    sort=SearchOrdering.Mode.SMART;
    owner.getSharedPreferences("search-results",0).edit().remove("sort").apply();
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
