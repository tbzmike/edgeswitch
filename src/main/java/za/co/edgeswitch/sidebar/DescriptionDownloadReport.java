package za.co.edgeswitch.sidebar;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class DescriptionDownloadReport {
    static final int FULL=0, PARTIAL=1, UNLISTED=2, FAILED=3, SKIPPED=4;
    static final String[] LABELS={"Full descriptions","Partial descriptions","No listing found","Couldn’t check","System resources skipped"};
    final JSONArray rows=new JSONArray();
    final int[] counts=new int[LABELS.length];
    int total,notes,saved;
    String message="";
    static boolean onlyMissing(int missing,int attempted){
        return attempted==DescriptionStores.values().length&&missing==attempted;
    }
    static boolean resourceOnly(int flags){
        return (flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM)!=0
                &&(flags & android.content.pm.ApplicationInfo.FLAG_HAS_CODE)==0;
    }
    int done(){return rows.length();}
    String coverage(){return done()+" / "+total+" packages processed";}
    void add(String label,String pkg,int group,String info,String detail){
        try{
            rows.put(new JSONObject().put("app",label).put("pkg",pkg).put("group",group)
                    .put("info",info).put("detail",detail));
            counts[group]++;
        }catch(JSONException impossible){throw new IllegalStateException(impossible);}
    }
    String encode(){
        try{return new JSONObject().put("total",total).put("notes",notes).put("saved",saved)
                .put("message",message).put("rows",rows).toString();}
        catch(JSONException impossible){throw new IllegalStateException(impossible);}
    }
    static DescriptionDownloadReport decode(String value){
        try{
            JSONObject object=new JSONObject(value);
            DescriptionDownloadReport report=new DescriptionDownloadReport();
            report.total=object.getInt("total");
            report.notes=object.getInt("notes");
            report.saved=object.getInt("saved");
            report.message=object.getString("message");
            JSONArray rows=object.getJSONArray("rows");
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                report.add(row.getString("app"),row.getString("pkg"),row.getInt("group"),
                        row.getString("info"),row.getString("detail"));
            }
            return report;
        }catch(JSONException|IndexOutOfBoundsException invalid){return null;}
    }
}
