package za.co.edgeswitch.sidebar;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class NotificationArchiveWire {
    static final int MAGIC = 0x454E4131;
    static final int MAX_ROWS = 4096;
    static final int MAX_FIELD = 1024;

    static final class Row {
        final int user, uid;
        final long time;
        final String pkg, channel, title, body;
        Row(int user, int uid, long time, String pkg, String channel, String title, String body) {
            this.user=user;this.uid=uid;this.time=time;this.pkg=pkg;
            this.channel=channel;this.title=title;this.body=body;
        }
    }

    static void write(DataOutputStream out, List<Row> rows) throws IOException {
        if (rows.size() > MAX_ROWS) throw new IOException("Row limit");
        out.writeInt(MAGIC);
        out.writeInt(rows.size());
        for (Row r : rows) {
            out.writeInt(r.user);out.writeInt(r.uid);out.writeLong(r.time);
            field(out,r.pkg);field(out,r.channel);field(out,r.title);field(out,r.body);
        }
        out.writeInt(MAGIC);
        out.flush();
    }

    static List<Row> read(DataInputStream in) throws IOException {
        if(in.readInt()!=MAGIC) throw new IOException("No history response");
        int count=in.readInt();
        if(count<0||count>MAX_ROWS) throw new IOException("Invalid record count");
        List<Row> rows=new ArrayList<>(count);
        for(int i=0;i<count;i++) {
            int user=in.readInt(),uid=in.readInt();long posted=in.readLong();
            String pkg=field(in),channel=field(in),title=field(in),body=field(in);
            if(user!=0||uid<0||uid>=100000||posted<=0||pkg==null||pkg.isEmpty())
                throw new IOException("Record outside owner profile");
            rows.add(new Row(user,uid,posted,pkg,channel,title,body));
        }
        if(in.readInt()!=MAGIC) throw new IOException("Incomplete history response");
        return rows;
    }

    private static void field(DataOutputStream out, String s) throws IOException {
        out.writeBoolean(s!=null);
        if(s!=null) out.writeUTF(s.substring(0,Math.min(MAX_FIELD,s.length())));
    }

    private static String field(DataInputStream in) throws IOException {
        if(!in.readBoolean())return null;
        String field=in.readUTF();
        if(field.length()>MAX_FIELD)throw new IOException("Field limit");
        return field;
    }
}
