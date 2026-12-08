package cc.nkbr.lanzouplus;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

/** The shared category contract used by source storage, export and the market. */
final class SourceCategories {
  static final String LANZOU="蓝奏云源",OTHER="非蓝奏云源";
  private static final Pattern SPACE=Pattern.compile("[\\p{Z}\\p{javaWhitespace}]+");

  static String name(String value){
    if(value==null)return "";
    return SPACE.matcher(Normalizer.normalize(value,Normalizer.Form.NFKC)).replaceAll(" ").trim();
  }

  static List<String> normalized(Iterable<String> values){
    LinkedHashMap<String,String> names=new LinkedHashMap<>();
    for(String value:values){
      String label=name(value);
      if(!label.isEmpty())names.putIfAbsent(label.toLowerCase(Locale.ROOT),label);
    }
    return new ArrayList<>(names.values());
  }

  static boolean builtIn(String value){String label=name(value);return LANZOU.equals(label)||OTHER.equals(label);}

  static void replace(List<String> target,Iterable<String> values){
    List<String> labels=normalized(values);
    target.clear();target.addAll(labels);
  }

  static void automatic(List<String> target,int types){
    List<String> labels=normalized(target);
    labels.removeIf(label->LANZOU.equals(label)&&(types&1)==0||OTHER.equals(label)&&(types&2)==0);
    if((types&1)!=0&&!labels.contains(LANZOU))labels.add(LANZOU);
    if((types&2)!=0&&!labels.contains(OTHER))labels.add(OTHER);
    target.clear();target.addAll(labels);
  }

  /**
   * Reads the category list from user, repository and cache data written by every released
   * client. 2.1.10 briefly wrote the value in more than one shape, and a single legacy row with
   * a string/object/null entry must never make the whole source list disappear.
   */
  static List<String> read(JSONObject value){
    List<String> labels=new ArrayList<>();
    if(value==null)return labels;
    Object raw=value.opt("categories");
    if(raw==null||raw==JSONObject.NULL)raw=value.opt("category");
    if(raw==null||raw==JSONObject.NULL)return labels;
    appendValue(labels,raw,0);
    return normalized(labels);
  }

  private static void appendValue(List<String> labels,Object raw,int depth){
    if(raw==null||raw==JSONObject.NULL||depth>2)return;
    if(raw instanceof JSONArray){
      JSONArray values=(JSONArray)raw;
      for(int i=0;i<values.length();i++)appendValue(labels,values.opt(i),depth+1);
      return;
    }
    if(raw instanceof JSONObject){
      JSONObject object=(JSONObject)raw;
      Object nested=object.opt("categories");
      if(nested!=null&&nested!=JSONObject.NULL){appendValue(labels,nested,depth+1);return;}
      for(String key:new String[]{"name","label","title","category"}){
        String text=object.optString(key,"").trim();
        if(!text.isEmpty()){labels.add(text);return;}
      }
      for(Iterator<String> keys=object.keys();keys.hasNext();)labels.add(keys.next());
      return;
    }
    if(raw instanceof String){
      String text=((String)raw).trim();
      if(text.isEmpty())return;
      if(text.startsWith("[")&&text.endsWith("]")){
        try{appendValue(labels,new JSONArray(text),depth+1);return;}catch(JSONException ignored){}
      }
      for(String part:text.split("[,，;；\\n\\r\\t|]+")){
        if(!part.trim().isEmpty())labels.add(part.trim());
      }
      return;
    }
    String text=String.valueOf(raw).trim();
    if(!text.isEmpty()&&!"null".equalsIgnoreCase(text))labels.add(text);
  }

  static boolean matches(Iterable<String> values,Collection<String> selected){
    List<String> filters=normalized(selected);
    if(filters.isEmpty())return true;
    for(String value:normalized(values))for(String filter:filters)if(value.equalsIgnoreCase(filter))return true;
    return false;
  }

  static List<Models.Source> filterSources(Collection<Models.Source> sources,Collection<String> selected){
    List<Models.Source> out=new ArrayList<>();
    for(Models.Source source:sources)if(matches(source.categories,selected))out.add(source);
    return out;
  }

  static List<Models.SourceMember> filterMembers(Collection<Models.SourceMember> members,Collection<String> selected){
    List<Models.SourceMember> out=new ArrayList<>();
    for(Models.SourceMember member:members)if(matches(member.categories,selected))out.add(member);
    return out;
  }

  static List<String> collect(Collection<Models.Source> sources){
    List<String> labels=new ArrayList<>();
    for(Models.Source source:sources){labels.addAll(source.categories);for(Models.SourceMember member:source.members)labels.addAll(member.categories);}
    return normalized(labels);
  }
}
