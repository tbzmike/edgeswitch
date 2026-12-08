package za.co.edgeswitch.sidebar;
final class PickerMatchTest {
    private static void match(String declared,String input,int expected){
        if(PickerMatch.specificity(declared,input)!=expected)
            throw new AssertionError(declared+" cannot be assigned "+input);
    }
    public static void main(String[] args){
        match("application/pdf","video/mp4",0);
        match("application","video/mp4",0);
        match("application/pdf","text/plain",0);
        match("video","video/mp4",2);
        match("video/*","video/mp4",2);
        match("video/mp4","video/mp4",3);
        match("image/jpeg","image/*",0);
        match("*","video/mp4",1);
        match("*/*","*/*",1);
        if(!PickerMatch.link("https://example.org/x")||PickerMatch.link("email https://example.org/x")
            ||PickerMatch.link("file:///test"))throw new AssertionError("Link classification");
        if(!PickerMatch.explanation(false,"application/pdf",false,3).contains("PDF document")
            ||!PickerMatch.explanation(true,"video/mp4",false,1).startsWith("Broad match only"))
            throw new AssertionError("Unverified or vague picker label");
        System.out.println("PASS: exact MIME, format family, wildcard isolation, link classification and capability labels.");
    }
}
