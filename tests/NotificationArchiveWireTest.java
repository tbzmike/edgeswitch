package za.co.edgeswitch.sidebar;

import java.io.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class NotificationArchiveWireTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        check(decode(encode(Collections.emptyList())).isEmpty());
        NotificationArchiveWire.Row r=new NotificationArchiveWire.Row(
                0,10123,1_797_000_000_000L,"com.example.test","messages",null,"Hello 🌄");
        byte[] bytes=encode(Collections.singletonList(r));
        check(decode(bytes).get(0).body.equals(r.body));
        check(decode(bytes).get(0).title==null);
        check(decode(bytes).get(0).pkg.equals(r.pkg));
        fail(()->decode(Arrays.copyOf(bytes,bytes.length-1)));
        byte[] corrupted=bytes.clone();corrupted[0]=0;
        fail(()->decode(corrupted));
        fail(()->decode(encode(Collections.singletonList(new NotificationArchiveWire.Row(
                10,1001234,r.time,r.pkg,r.channel,r.title,r.body)))));
        fail(()->decode(encode(Collections.singletonList(new NotificationArchiveWire.Row(
                0,101234,r.time,r.pkg,r.channel,r.title,r.body)))));
        fail(()->encode(Collections.nCopies(NotificationArchiveWire.MAX_ROWS+1,r)));
        String path="/data/app/~~good==/za.co.edgeswitch.sidebar-ab_CD9==/base.apk";
        check(NotificationArchiveImport.command(path).endsWith("za.co.edgeswitch.sidebar.NotificationArchiveRoot"));
        check(NotificationArchiveImport.command(path).contains("'"+path+"'"));
        fail(()->NotificationArchiveImport.command("/sdcard/base.apk"));
        fail(()->NotificationArchiveImport.command("/data/app/a/../b/base.apk"));
        fail(()->NotificationArchiveImport.command("/data/app/unsafe' && false/base.apk"));
        System.out.println("Notification archive protocol/root path: "+checks+" cases passed");
    }
    private static List<NotificationArchiveWire.Row> decode(byte[] b)throws IOException {
        return NotificationArchiveWire.read(new DataInputStream(new ByteArrayInputStream(b)));
    }
    private static byte[] encode(List<NotificationArchiveWire.Row> rows)throws IOException {
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        NotificationArchiveWire.write(new DataOutputStream(b),rows);
        return b.toByteArray();
    }
    private interface Checked {void run()throws IOException;}
    private static void fail(Checked body){try{body.run();throw new AssertionError("unexpected success");}catch(IOException ok){checks++;}}
    private static void check(boolean ok){if(!ok)throw new AssertionError("check "+(checks+1));checks++;}
}
