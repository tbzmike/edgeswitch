package za.co.tbzmike.pulseir;
import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;

public class Routes extends Activity {
    @Override public void onCreate(Bundle b){super.onCreate(b);render();}
    @Override public void onNewIntent(Intent in){super.onNewIntent(in);setIntent(in);render();}
    private void render(){
        TextView text=new TextView(this);
        text.setText("Exact route: "+getIntent().getDataString());
        text.setTextSize(24);setContentView(text);
    }
    public static class Links extends ContentProvider {
        public boolean onCreate(){return true;}
        public Cursor query(Uri uri,String[] p,String w,String[] a,String sort){
            if(!uri.toString().equals("content://za.co.tbzmike.pulseir.links/items"))throw new IllegalArgumentException();
            MatrixCursor rows=new MatrixCursor(new String[]{"id","name","type","uri"});
            rows.addRow(new Object[]{"feature-Haptics","Button haptics","Feature","pulseir://feature/Haptics"});
            rows.addRow(new Object[]{"feature-Category0","Smart TV","Feature","pulseir://feature/Category0"});
            rows.addRow(new Object[]{"remote-99999","Untrusted route","TV","https://example.invalid"});
            if("za.co.edgeswitch.sidebar".equals(getCallingPackage())){
                android.content.SharedPreferences prefs=getContext().getSharedPreferences("fixture",0);
                for(int i=0;i<100;i++){
                    if(i==0&&prefs.getBoolean("removed",false))continue;
                    String id=Integer.toString(50000+i), name=i==0?prefs.getString("name","Samsung Smart"):i==1?"Bedroom TV":i==2?"Bedroom TV":"Remote "+i;
                    rows.addRow(new Object[]{"remote-"+id,name,"TV","pulseir://open/"+id});
                }
                rows.addRow(new Object[]{"remote-scene-a1","Movie night","Scene","pulseir://open/scene-a1"});
                rows.addRow(new Object[]{"remote-tv-a1-b2","Bedroom Android TV","Android TV","pulseir://open/tv-a1-b2"});
            }
            return rows;
        }
        @Override public Bundle call(String method,String arg,Bundle extras){
            if(!"za.co.edgeswitch.sidebar".equals(getCallingPackage()))throw new SecurityException();
            if("rename".equals(method))getContext().getSharedPreferences("fixture",0).edit().putString("name","Lounge Samsung").commit();
            else if("remove".equals(method))getContext().getSharedPreferences("fixture",0).edit().putBoolean("removed",true).commit();
            else throw new IllegalArgumentException();
            return new Bundle();
        }
        public String getType(Uri u){return "vnd.android.cursor.dir/vnd.fixture.entry";}
        public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
        public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
        public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    }
}
