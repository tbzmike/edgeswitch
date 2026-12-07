package za.co.edgeswitch.sidebar;
public final class ArchiveRootOutput {
    public static void main(String[] a)throws Exception {
        java.util.List<NotificationArchiveWire.Row> records=NotificationArchiveWire.read(
                new java.io.DataInputStream(System.in));
        if(records.size()!=1||!"Owner sample".equals(records.get(0).title)||
                records.get(0).user!=0)throw new AssertionError("Owner filter");
    }
}
