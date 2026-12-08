package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Last successful Files view, stored locally. No file metadata, contents or search queries. */
final class FilesViewMemory {
    private static final String KEY="last_view";
    private static final int MAX_SIZE=128*1024, MAX_DEPTH=100;
    private FilesViewMemory(){}

    static Bundle load(Context c) {
        Bundle b=new Bundle();
        try {
            String saved=prefs(c).getString(KEY,"");
            if(saved.isEmpty()||saved.length()>MAX_SIZE)return b;
            JSONObject data=new JSONObject(saved);
            b.putString("tree",data.getString("tree"));
            b.putString("type",data.optString("type","ALL"));
            b.putString("sort",data.optString("sort","NAME"));
            b.putBoolean("asc",data.optBoolean("asc",true));
            JSONArray rows=data.getJSONArray("folders");
            if(rows.length()>MAX_DEPTH)return b;
            ArrayList<String> paths=new ArrayList<>(),labels=new ArrayList<>();
            for(int i=0;i<rows.length();i++) {
                JSONArray row=rows.getJSONArray(i);
                paths.add(row.getString(0));labels.add(row.getString(1));
            }
            b.putStringArrayList("paths",paths);
            b.putStringArrayList("names",labels);
        } catch(JSONException|RuntimeException invalid) { /* Ignore invalid saved navigation. */ }
        return b;
    }

    static void save(Context c,Uri tree,List<Uri> paths,List<String> names,
                     FilesCatalog.Kind type,FilesCatalog.Order sort,boolean ascending) {
        if(tree==null||paths.isEmpty()||paths.size()>MAX_DEPTH||paths.size()!=names.size())return;
        try {
            JSONObject data=new JSONObject().put("tree",tree.toString()).put("type",type.name())
                    .put("sort",sort.name()).put("asc",ascending);
            JSONArray rows=new JSONArray();
            for(int i=0;i<paths.size();i++)rows.put(new JSONArray().put(paths.get(i).toString()).put(names.get(i)));
            String value=data.put("folders",rows).toString();
            SharedPreferences p=prefs(c);
            if(value.length()<=MAX_SIZE&&!value.equals(p.getString(KEY,"")))p.edit().putString(KEY,value).apply();
        } catch(JSONException|RuntimeException unavailable) { /* Navigation still works. */ }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("files_view",Context.MODE_PRIVATE);
    }
}
