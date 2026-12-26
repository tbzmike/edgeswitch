package za.co.edgeswitch.sidebar;

/** Empty by design: operator must review/configure and publish a verified HTTPS origin.
 * No user-supplied endpoint or provider credentials are accepted. */
final class ScreenAiCloudConfig {
    static final String HTTPS_ORIGIN="";
    static final boolean VISION_PROVIDER_VERIFIED=false;
    static final boolean AUDIO_PROVIDER_VERIFIED=false;
    private ScreenAiCloudConfig(){}
    static String origin(){return ScreenAiCloudPolicy.origin(HTTPS_ORIGIN);}
    static boolean configured(){return !origin().isEmpty();}
}
