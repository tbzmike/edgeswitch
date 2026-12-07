package za.co.edgeswitch.sidebar;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Exported, parameter-free Settings wrappers paired with their preference XML names.
 * Associations verified against PixelOS sweet 16.2 Settings manifest and fragment
 * resource loads; target metadata and resources are checked again on the phone.
 * Data entries are symbolic identifiers, not copied ROM resources or code.
 */
final class SystemSettingsRoutes {
    static final String PKG="com.android.settings";
    static final String FRAGMENT_META="com.android.settings.FRAGMENT_CLASS";
    static final String FRAGMENT_ARGUMENTS=":settings:show_fragment_args";
    static final String HIGHLIGHT_KEY=":settings:fragment_args_key";
    static final class Route {
        final String name, fragment, xml, action, label;
        Route(String name,String fragment,String xml,String action,String label){
            this.name=name;this.fragment=fragment;this.xml=xml;this.action=action;this.label=label;
        }
        String component(){return PKG+".Settings$"+name;}
    }
    static final Map<String,Route> MAP=new LinkedHashMap<>();
    private static void put(String n,String f,String x,String a,String label){
        MAP.put(n,new Route(n,PKG+"."+f,x,a,label));
    }
    static {
        put("AdvancedConnectedDeviceActivity","connecteddevice.AdvancedConnectedDeviceDashboardFragment","connected_devices_advanced","com.android.settings.ADVANCED_CONNECTED_DEVICE_SETTINGS","Connection preferences");
        put("ColorContrastActivity","display.ColorContrastFragment","accessibility_color_contrast","android.settings.ACCESSIBILITY_COLOR_CONTRAST_SETTINGS","Colour contrast");
        put("ConfigureNotificationSettingsActivity","notification.ConfigureNotificationSettings","configure_notification_settings","android.settings.NOTIFICATION_SETTINGS","Notifications");
        put("ConnectedDeviceDashboardActivity","connecteddevice.ConnectedDeviceDashboardFragment","connected_devices","android.settings.BLUETOOTH_SETTINGS","Connected devices");
        put("DarkThemeSettingsActivity","display.darkmode.DarkModeSettingsFragment","dark_mode_settings","android.settings.DARK_THEME_SETTINGS","Dark theme");
        put("DataSaverSummaryActivity","datausage.DataSaverSummary","data_saver","android.settings.DATA_SAVER_SETTINGS","Data Saver");
        put("DevelopmentSettingsActivity","development.DevelopmentSettingsDashboardFragment","development_settings","android.settings.APPLICATION_DEVELOPMENT_SETTINGS","Developer options");
        put("DisplaySettingsActivity","DisplaySettings","display_settings","android.settings.DISPLAY_SETTINGS","Display");
        put("LiveDisplaySettingsActivity","livedisplay.LiveDisplaySettings","livedisplay","com.android.settings.LIVEDISPLAY_SETTINGS","LiveDisplay");
        put("MobileNetworkListActivity","network.MobileNetworkListFragment","network_provider_sims_list","android.settings.MOBILE_NETWORK_LIST","SIMs");
        put("MyDeviceInfoActivity","deviceinfo.aboutphone.MyDeviceInfoFragment","my_device_info","android.settings.DEVICE_INFO_SETTINGS","About phone");
        put("NetworkDashboardActivity","network.NetworkDashboardFragment","network_provider_internet","android.settings.WIRELESS_SETTINGS","Network & internet");
        put("NetworkProviderSettingsActivity","network.NetworkProviderSettings","network_provider_settings","android.settings.NETWORK_PROVIDER_SETTINGS","Internet");
        put("PrintSettingsActivity","print.PrintSettingsFragment","print_settings","android.settings.ACTION_PRINT_SETTINGS","Printing");
        put("PrivacyControlsActivity","privacy.PrivacyControlsFragment","privacy_controls_settings","android.settings.PRIVACY_CONTROLS","Privacy controls");
        put("PrivacyDashboardActivity","privacy.PrivacyDashboardFragment","privacy_dashboard_settings","android.settings.PRIVACY_SETTINGS","Privacy dashboard");
        put("RefreshRateSettingsActivity","display.RefreshRateSettings","refresh_rate_settings","android.settings.REFRESH_RATE_SETTINGS","Refresh rate");
        put("ScreenTimeoutActivity","display.ScreenTimeoutSettings","screen_timeout_settings","android.settings.SCREEN_TIMEOUT_SETTINGS","Screen timeout");
        put("SystemDashboardActivity","system.SystemDashboardFragment","system_dashboard_fragment",null,"System");
        put("TetherSettingsActivity","network.tether.TetherSettings","tether_prefs","android.settings.TETHER_SETTINGS","Hotspot and tethering");
        put("TextReadingSettingsActivity","accessibility.TextReadingPreferenceFragment","accessibility_text_reading_options","android.settings.TEXT_READING_SETTINGS","Display size and text");
        put("VpnSettingsActivity","vpn2.VpnSettings","vpn_settings2","android.settings.VPN_SETTINGS","VPN");
        put("WifiDisplaySettingsActivity","wfd.WifiDisplaySettings","wifi_display_settings","android.settings.CAST_SETTINGS","Cast");
        put("WifiTetherSettingsActivity","wifi.tether.WifiTetherSettings","wifi_tether_settings","com.android.settings.WIFI_TETHER_SETTINGS","Wi-Fi hotspot");
        put("AccessibilityDaltonizerSettingsActivity","accessibility.ToggleDaltonizerPreferenceFragment","accessibility_daltonizer_settings","com.android.settings.ACCESSIBILITY_COLOR_SPACE_SETTINGS",null);
        put("AccessibilityInversionSettingsActivity","accessibility.ToggleColorInversionPreferenceFragment","accessibility_color_inversion_settings","android.settings.COLOR_INVERSION_SETTINGS",null);
        put("AccessibilitySettingsActivity","accessibility.AccessibilitySettings","accessibility_settings","android.settings.ACCESSIBILITY_SETTINGS",null);
        put("AdaptiveBrightnessActivity","display.AutoBrightnessSettings","auto_brightness_detail","android.settings.ADAPTIVE_BRIGHTNESS_SETTINGS",null);
        put("AdaptiveConnectivitySettingsActivity","network.AdaptiveConnectivitySettings","adaptive_connectivity_settings",null,null);
        put("ApnSettingsActivity","network.apn.ApnSettings","apn_settings","android.settings.APN_SETTINGS",null);
        put("AppDashboardActivity","applications.AppDashboardFragment","apps",null,null);
        put("AppManageExternalStorageActivity","applications.appinfo.ManageExternalStorageDetails","manage_external_storage_permission_details","android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION",null);
        put("AppMediaManagementAppsActivity","applications.appinfo.MediaManagementAppsDetails","media_management_apps","android.settings.REQUEST_MANAGE_MEDIA",null);
        put("AppMemoryUsageActivity","applications.ProcessStatsUi","process_stats_ui","android.settings.APP_MEMORY_USAGE",null);
        put("AppWriteSettingsActivity","applications.appinfo.WriteSettingsDetails","write_system_settings_permissions_details","android.settings.action.MANAGE_WRITE_SETTINGS",null);
        put("AvailableVirtualKeyboardActivity","inputmethod.AvailableVirtualKeyboardFragment","available_virtual_keyboard","android.settings.INPUT_METHOD_SETTINGS",null);
        put("BatterySaverScheduleSettingsActivity","fuelgauge.batterysaver.BatterySaverScheduleSettings","battery_saver_schedule_settings","com.android.settings.BATTERY_SAVER_SCHEDULE_SETTINGS",null);
        put("BatterySaverSettingsActivity","fuelgauge.batterysaver.BatterySaverSettings","battery_saver_settings","android.settings.BATTERY_SAVER_SETTINGS",null);
        put("BubbleNotificationSettingsActivity","notification.BubbleNotificationSettings","bubble_notification_settings","android.settings.NOTIFICATION_BUBBLE_SETTINGS",null);
        put("BugReportHandlerPickerActivity","bugreporthandler.BugReportHandlerPicker","bug_report_handler_settings","android.settings.BUGREPORT_HANDLER_SETTINGS",null);
        put("ButtonNavigationSettingsActivity","gestures.ButtonNavigationSettingsFragment","button_navigation_settings","com.android.settings.BUTTON_NAVIGATION_SETTINGS",null);
        put("CaptioningSettingsActivity","accessibility.CaptioningPropertiesFragment","captioning_settings","android.settings.CAPTIONING_SETTINGS",null);
        put("ColorAndMotionActivity","accessibility.ColorAndMotionFragment","accessibility_color_and_motion","android.settings.ACCESSIBILITY_COLOR_MOTION_SETTINGS",null);
        put("CombinedBiometricSettingsActivity","biometrics.combination.CombinedBiometricSettings","security_settings_combined_biometric","android.settings.COMBINED_BIOMETRICS_SETTINGS",null);
        put("CommunalSettingsActivity","communal.CommunalDashboardFragment","communal_settings","android.settings.COMMUNAL_SETTINGS",null);
        put("ConfigureWifiSettingsActivity","wifi.ConfigureWifiSettings","wifi_configure_settings","android.settings.WIFI_IP_SETTINGS",null);
        put("ContactsStorageSettingsActivity","applications.contacts.ContactsStorageSettings","contacts_storage_settings",null,null);
        put("ConversationListSettingsActivity","notification.app.ConversationListSettings","conversation_list_settings","android.settings.CONVERSATION_SETTINGS",null);
        put("DataUsageSummaryActivity","datausage.DataUsageSummary","data_usage","android.settings.DATA_USAGE_SETTINGS",null);
        put("DateTimeSettingsActivity","datetime.DateTimeSettings","date_time_prefs","android.settings.DATE_SETTINGS",null);
        put("DeviceAdminSettingsActivity","applications.specialaccess.deviceadmin.DeviceAdminSettings","device_admin_settings",null,null);
        put("DndCallsSettingsActivity","notification.modes.ZenModeCallsFragment","modes_calls_settings","com.android.settings.DND_CALLS_SETTINGS",null);
        put("DndDisplaySettingsActivity","notification.modes.ZenModeDisplayFragment","modes_display_settings","com.android.settings.DND_DISPLAY_SETTINGS",null);
        put("DndPeopleSettingsActivity","notification.modes.ZenModePeopleFragment","modes_people_settings","com.android.settings.DND_PEOPLE_SETTINGS",null);
        put("DreamSettingsActivity","dream.DreamSettings","dream_fragment_overview","android.settings.DREAM_SETTINGS",null);
        put("FaceSettingsActivity","biometrics.face.FaceSettings","security_settings_face","android.settings.FACE_SETTINGS",null);
        put("FirstDayOfWeekSettingsActivity","regionalpreferences.FirstDayOfWeekItemFragment","regional_preferences_first_day_of_week","android.settings.FIRST_DAY_OF_WEEK_SETTINGS",null);
        put("FlashNotificationsActivity","accessibility.FlashNotificationsPreferenceFragment","flash_notifications_settings","android.settings.FLASH_NOTIFICATIONS_SETTINGS",null);
        put("GestureNavigationSettingsActivity","gestures.GestureNavigationSettingsFragment","gesture_navigation_settings","com.android.settings.GESTURE_NAVIGATION_SETTINGS",null);
        put("HearingDevicesActivity","accessibility.AccessibilityHearingAidsFragment","accessibility_hearing_aids","android.settings.HEARING_DEVICES_SETTINGS",null);
        put("InteractAcrossProfilesSettingsActivity","applications.specialaccess.interactacrossprofiles.InteractAcrossProfilesSettings","interact_across_profiles","android.settings.MANAGE_CROSS_PROFILE_ACCESS",null);
        put("KeyboardSettingsActivity","inputmethod.KeyboardSettings","keyboard_settings",null,null);
        put("LanguageAndRegionSettingsActivity","language.LanguageAndRegionSettings","language_and_region_settings","android.settings.LANGUAGE_SETTINGS",null);
        put("LanguageSettingsActivity","language.LanguageSettings","language_settings","android.settings.LANGUAGE_SETTINGS",null);
        put("LocalePickerActivity","localepicker.LocaleListEditor","languages","android.settings.LOCALE_SETTINGS",null);
        put("LocationSettingsActivity","location.LocationSettings","location_settings","android.settings.LOCATION_SOURCE_SETTINGS",null);
        put("LockScreenNotificationsSettingsActivity","notification.LockScreenNotificationsPreferencePageFragment","lock_screen_notifications_settings","android.settings.LOCK_SCREEN_NOTIFICATIONS_SETTINGS",null);
        put("LockScreenSettingsActivity","security.LockscreenDashboardFragment","security_lockscreen_settings","android.settings.LOCK_SCREEN_SETTINGS",null);
        put("MagnificationActivity","accessibility.screenmagnification.ui.MagnificationPreferenceFragment","accessibility_magnification_screen","android.settings.MAGNIFICATION_SETTINGS",null);
        put("ManageAdaptiveNotificationsActivity","notification.PoliteNotificationsPreferenceFragment","polite_notifications_settings","android.settings.MANAGE_ADAPTIVE_NOTIFICATIONS",null);
        put("ManageAssistActivity","applications.assist.ManageAssist","manage_assist","android.settings.VOICE_INPUT_SETTINGS",null);
        put("ManageDomainUrlsActivity","applications.managedomainurls.ManageDomainUrls","manage_domain_url_settings","android.settings.MANAGE_DOMAIN_URLS",null);
        put("MeasurementSystemSettingsActivity","regionalpreferences.MeasurementSystemItemFragment","regional_preferences_measurement_system","android.settings.MEASUREMENT_SYSTEM_SETTINGS",null);
        put("MediaControlsSettingsActivity","sound.MediaControlsSettings","media_controls_settings","android.settings.ACTION_MEDIA_CONTROLS_SETTINGS",null);
        put("MemtagPageActivity","security.MemtagPage","memtag_page","android.settings.ADVANCED_MEMORY_PROTECTION_SETTINGS",null);
        put("MobileDataUsageListActivity","datausage.DataUsageList","data_usage_list","android.settings.MOBILE_DATA_USAGE",null);
        put("MobileNetworkActivity","network.telephony.MobileNetworkSettings","mobile_network_settings","android.settings.NETWORK_OPERATOR_SETTINGS",null);
        put("MoreSecurityPrivacySettingsActivity","safetycenter.MoreSecurityPrivacyFragment","more_security_privacy_settings","android.settings.PRIVACY_ADVANCED_SETTINGS",null);
        put("NavigationModeSettingsActivity","gestures.SystemNavigationGestureSettings","system_navigation_gesture_settings","com.android.settings.NAVIGATION_MODE_SETTINGS",null);
        put("NfcSettingsActivity","connecteddevice.NfcAndPaymentFragment","nfc_and_payment_settings","android.settings.NFC_SETTINGS",null);
        put("NotificationAccessSettingsActivity","notification.NotificationAccessSettings","notification_access_settings","android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS",null);
        put("NotificationBundlesActivity","notification.BundlePreferenceFragment","bundle_notifications_settings","android.settings.NOTIFICATION_BUNDLES",null);
        put("NotificationSummarizationActivity","notification.SummarizationPreferenceFragment","summarization_notifications_settings","android.settings.NOTIFICATION_SUMMARIZATION",null);
        put("NumberingSystemSettingsActivity","regionalpreferences.NumberingSystemLocaleListFragment","regional_preference_numbering_system_page","android.settings.NUMBERING_SYSTEM_SETTINGS",null);
        put("OneHandedSettingsActivity","gestures.OneHandedSettings","one_handed_settings","android.settings.action.ONE_HANDED_SETTINGS",null);
        put("PaymentSettingsActivity","nfc.PaymentSettings","nfc_payment_settings","android.settings.NFC_PAYMENT_SETTINGS",null);
        put("PhysicalKeyboardActivity","inputmethod.PhysicalKeyboardFragment","physical_keyboard_settings","android.settings.HARD_KEYBOARD_SETTINGS",null);
        put("PhysicalKeyboardLayoutPickerActivity","inputmethod.NewKeyboardLayoutEnabledLocalesFragment","keyboard_settings_enabled_locales_list","android.settings.HARD_KEYBOARD_LAYOUT_PICKER_SETTINGS",null);
        put("PowerMenuSettingsActivity","gestures.PowerMenuSettings","power_menu_settings","android.settings.ACTION_POWER_MENU_SETTINGS",null);
        put("PowerUsageAdvancedActivity","fuelgauge.batteryusage.PowerUsageAdvanced","power_usage_advanced","com.android.settings.battery.action.POWER_USAGE_ADVANCED",null);
        put("PowerUsageSummaryActivity","fuelgauge.batteryusage.PowerUsageSummary","power_usage_summary",null,null);
        put("PremiumSmsAccessActivity","applications.specialaccess.premiumsms.PremiumSmsAccess","premium_sms_settings","android.settings.PREMIUM_SMS_SETTINGS",null);
        put("PrivacySettingsActivity","backup.PrivacySettings","privacy_settings",null,null);
        put("ReduceBrightColorsSettingsActivity","accessibility.ToggleReduceBrightColorsPreferenceFragment","accessibility_extra_dim_settings","android.settings.REDUCE_BRIGHT_COLORS_SETTINGS",null);
        put("RegionSettingsActivity","regionalpreferences.RegionPickerFragment","system_region_picker","android.settings.REGION_SETTINGS",null);
        put("RegionalPreferencesActivity","regionalpreferences.RegionalPreferencesEntriesFragment","regional_preference_main_page","android.settings.REGIONAL_PREFERENCES_SETTINGS",null);
        put("SafetyCenterActivity","safetycenter.ui.SafetyCenterFragment","safety_center_main_page",null,null);
        put("SavedAccessPointsSettingsActivity","wifi.savedaccesspoints2.SavedAccessPointsWifiSettings2","wifi_display_saved_access_points2","android.settings.WIFI_SAVED_NETWORK_SETTINGS",null);
        put("ScanningSettingsActivity","location.LocationServices","location_services","android.settings.LOCATION_SCANNING_SETTINGS",null);
        put("SecurityAdvancedSettings","security.SecurityAdvancedSettings","security_advanced_settings","com.android.settings.security.SECURITY_ADVANCED_SETTINGS",null);
        put("SecurityDashboardActivity","security.SecuritySettings","security_dashboard_settings","android.settings.SECURITY_SETTINGS",null);
        put("ShadeSettingsActivity","system.ShadePanelsFragment","shade_panels_settings","com.android.settings.SHADE_SETTINGS",null);
        put("SmartAutoRotateSettingsActivity","display.SmartAutoRotatePreferenceFragment","auto_rotate_settings","android.settings.AUTO_ROTATE_SETTINGS",null);
        put("SoundSettingsActivity","notification.SoundSettings","sound_settings","android.settings.SOUND_SETTINGS",null);
        put("SpellCheckersSettingsActivity","inputmethod.SpellCheckersSettings","spellchecker_prefs",null,null);
        put("StorageDashboardActivity","deviceinfo.StorageDashboardFragment","storage_dashboard_fragment","android.settings.INTERNAL_STORAGE_SETTINGS",null);
        put("TemperatureUnitSettingsActivity","regionalpreferences.TemperatureUnitFragment","regional_preferences_temperature","android.settings.TEMPERATURE_UNIT_SETTINGS",null);
        put("TextToSpeechSettingsActivity","tts.TextToSpeechSettings","tts_settings","com.android.settings.TTS_SETTINGS",null);
        put("UserDictionarySettingsActivity","inputmethod.UserDictionaryList","user_dictionary_list_fragment","android.settings.USER_DICTIONARY_SETTINGS",null);
        put("UserSettingsActivity","users.UserSettings","user_settings","android.settings.USER_SETTINGS",null);
        put("VrListenersSettingsActivity","applications.specialaccess.vrlistener.VrListenerSettings","vr_listeners_settings","android.settings.VR_LISTENER_SETTINGS",null);
        put("WallpaperSettingsActivity","wallpaper.WallpaperTypeSettings","wallpaper_settings",null,null);
        put("WifiP2pSettingsActivity","wifi.p2p.WifiP2pSettings","wifi_p2p_settings",null,null);
        put("ZenAccessSettingsActivity","notification.zen.ZenAccessSettings","zen_access_settings","android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS",null);
    }
    private SystemSettingsRoutes(){}
}
