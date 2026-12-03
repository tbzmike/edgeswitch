package za.co.edgeswitch.sidebar;

public final class CatalogActions {
    public static void main(String[] args) {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for(SystemPages.Page p:SystemPages.ALL) {
            if(!ids.add(p.id)||p.title.trim().isEmpty()||p.actions.length==0)
                throw new AssertionError("Broken Settings page");
            if(args.length==0) for(String action:p.actions) System.out.println(action);
        }
        if(ids.size()<80) throw new AssertionError("Expected at least 80 Settings entries");
    }
}
