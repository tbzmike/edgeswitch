package za.co.edgeswitch.sidebar;

/** Verified private pilot: operator-approved Supabase HTTPS function prefix; user consent remains off by default.
 * Format: https://<20-character-project-ref>.supabase.co/functions/v1/screen-ai
 * No user-supplied endpoint or provider credentials are accepted. */
final class ScreenAiCloudConfig {
    static final String HTTPS_ORIGIN="https://fhhzaxqxgmxatnkpvedm.supabase.co/functions/v1/screen-ai";
    // Public Supabase project key only; never a service_role, secret or provider key.
    static final String PUBLIC_GATEWAY_KEY="sb_publishable_apfmgltZMJIlumikEbWJpA_KbEbFHXX";
    static final boolean VISION_PROVIDER_VERIFIED=false;
    static final boolean AUDIO_PROVIDER_VERIFIED=false;
    private ScreenAiCloudConfig(){}
    static String origin(){return ScreenAiCloudPolicy.origin(HTTPS_ORIGIN);}
    static String gatewayKey(){return ScreenAiCloudPolicy.gatewayKey(PUBLIC_GATEWAY_KEY);}
    static boolean configured(){return !origin().isEmpty()&&!gatewayKey().isEmpty();}
}
