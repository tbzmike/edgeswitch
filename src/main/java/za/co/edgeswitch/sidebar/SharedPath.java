package za.co.edgeswitch.sidebar;

final class SharedPath {
    static boolean visible(String relative) {
        if(relative.isEmpty()||relative.length()>4096||relative.indexOf(0)>=0)return false;
        String[] parts=relative.split("/",-1);
        for(String part:parts)if(part.isEmpty()||part.equals(".")||part.equals(".."))return false;
        return !parts[0].equalsIgnoreCase("Android")||parts.length==1||parts[1].equalsIgnoreCase("media");
    }
    private SharedPath(){}
}
