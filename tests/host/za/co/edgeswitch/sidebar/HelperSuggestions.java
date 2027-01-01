package za.co.edgeswitch.sidebar;

/** The launch-intent flag fixture neither records launches nor has a real Android Context. */
final class HelperSuggestions {
    private HelperSuggestions(){}
    static void launched(android.content.Context context,String packageName){
        throw new AssertionError("Not part of launch flags test");
    }
}
