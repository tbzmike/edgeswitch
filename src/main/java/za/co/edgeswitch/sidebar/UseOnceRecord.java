package za.co.edgeswitch.sidebar;

/** Local proof of the exact package state left by a verified session thaw. */
final class UseOnceRecord {
    final int uid, enabled;
    final long installed, updated;
    final boolean wasHidden;

    UseOnceRecord(int uid,long installed,long updated,int enabled,boolean wasHidden) {
        this.uid=uid;this.installed=installed;this.updated=updated;this.enabled=enabled;this.wasHidden=wasHidden;
    }

    String encode() {
        return uid+":"+installed+":"+updated+":"+enabled+":"+(wasHidden?1:0);
    }

    static UseOnceRecord decode(Object raw) {
        if(!(raw instanceof String)||((String)raw).length()>80)return null;
        String[] fields=((String)raw).split(":",-1);
        if(fields.length!=5)return null;
        try{
            int uid=Integer.parseInt(fields[0]), enabled=Integer.parseInt(fields[3]);
            long installed=Long.parseLong(fields[1]), updated=Long.parseLong(fields[2]);
            if(uid<0||installed<=0||updated<installed||enabled<0||enabled>1
                    ||!("0".equals(fields[4])||"1".equals(fields[4])))return null;
            boolean hidden="1".equals(fields[4]);
            return hidden||enabled==1?new UseOnceRecord(uid,installed,updated,enabled,hidden):null;
        }catch(NumberFormatException invalid){return null;}
    }

    boolean sameInstall(int uid,long installed,long updated) {
        return this.uid==uid&&this.installed==installed&&this.updated==updated;
    }

    boolean canRestore(int uid,long installed,long updated,int enabled,boolean frozen) {
        return !frozen&&this.enabled==enabled&&sameInstall(uid,installed,updated);
    }
}
