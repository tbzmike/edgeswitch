package fr.neamar.kiss.freeform;

import java.util.List;

/** Select one freshly focused, visible task after an ordinary Android start request. */
final class ActionTaskPolicy {
    private ActionTaskPolicy() {}

    static final class Row {
        final int id,user,display,type,mode;
        final boolean visible,focused;
        final String component,top;
        final long active;
        Row(int id,int user,int display,int type,int mode,boolean visible,boolean focused,
            String component,String top,long active) {
            this.id=id;this.user=user;this.display=display;this.type=type;this.mode=mode;
            this.visible=visible;this.focused=focused;this.component=component;this.top=top;this.active=active;
        }
    }

    private static boolean inPackage(String component,String pkg) {
        return component!=null&&component.startsWith(pkg+"/");
    }

    static int select(List<Row> before,List<Row> now,String pkg,int user) {
        Row found=null;
        if(before==null||now==null||pkg==null||pkg.isEmpty())return FreeformTaskPolicy.NONE;
        for(Row row:now) {
            if(row.user!=user||row.display!=0||row.type!=1||(row.mode!=1&&row.mode!=5)||!row.visible||!row.focused
                    ||!inPackage(row.component,pkg)||!inPackage(row.top,pkg))continue;
            if(found!=null)return FreeformTaskPolicy.AMBIGUOUS;
            found=row;
        }
        if(found==null)return FreeformTaskPolicy.NONE;
        for(Row prior:before) {
            if(prior.id!=found.id)continue;
            if(prior.user!=user||!found.component.equals(prior.component))return FreeformTaskPolicy.NONE;
            boolean changed=!prior.focused||!prior.visible||prior.display!=0
                    ||!found.top.equals(prior.top)||(prior.active>=0&&found.active>prior.active);
            return changed?found.id:FreeformTaskPolicy.NONE;
        }
        return found.id;
    }
}
