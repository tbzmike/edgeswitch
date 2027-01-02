package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;

/** Independently written, local Android shell command reference. Selecting a preset never runs it. */
final class LocalShellPresets {
    static final String ALL = "All categories", PREFIX="adb-preset:";
    static final class Preset {
        final String category, title, command, explanation;
        final String titleKey,commandKey,scopeKey,descriptionKey;
        Preset(String category,String title,String command,String explanation){
            this.category=category;this.title=title;this.command=command;this.explanation=explanation;
            titleKey=SearchRank.key(title);commandKey=SearchRank.key(command);
            scopeKey=SearchRank.key(title+" ADB Shell "+category);
            descriptionKey=SearchRank.key(title+" "+category+" "+explanation+" "+command+" ADB Shell");
        }
        String key(){return PREFIX+title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","-");}
        String semanticText(){return title+". "+category+". "+explanation+". Command: "+command;}
        String argument(){
            if(command.contains("{package}"))return "package";
            if(command.contains("{path}"))return "path";
            return "";
        }
        String fill(String value){
            if(argument().isEmpty())return command;
            if(value==null||value.trim().isEmpty()||value.indexOf(0)>=0||value.contains("\n")||value.contains("\r"))throw new IllegalArgumentException("Enter a valid value");
            if(argument().equals("package")&&!value.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*"))throw new IllegalArgumentException("Choose a valid Android package");
            if(argument().equals("path")&&!value.startsWith("/"))throw new IllegalArgumentException("Enter an absolute file path beginning with /");
            return command.replace("{"+argument()+"}",quote(value));
        }
    }
    static String quote(String value){return "'"+value.replace("'","'\\''")+"'";}
    private static final Preset[] DATA={
        new Preset("Device basics", "Shell identity", "id", "Shows which account is running the terminal, including the shell user ID."),
        new Preset("Device basics", "Android version", "getprop ro.build.version.release", "Shows the installed Android release."),
        new Preset("Device basics", "Android API level", "getprop ro.build.version.sdk", "Shows the Android compatibility API number."),
        new Preset("Device basics", "Device model", "getprop ro.product.model", "Shows the phone or tablet model."),
        new Preset("Device basics", "Manufacturer", "getprop ro.product.manufacturer", "Shows the device manufacturer."),
        new Preset("Device basics", "Device brand", "getprop ro.product.brand", "Shows the brand name reported by Android."),
        new Preset("Device basics", "Device codename", "getprop ro.product.device", "Shows the internal hardware or ROM codename."),
        new Preset("Device basics", "Product name", "getprop ro.product.name", "Shows the configured Android product name."),
        new Preset("Device basics", "Build number", "getprop ro.build.display.id", "Shows the installed ROM build identifier."),
        new Preset("Device basics", "Build type", "getprop ro.build.type", "Shows whether the operating system is a production or development build."),
        new Preset("Device basics", "Security patch date", "getprop ro.build.version.security_patch", "Shows the installed Android security patch date."),
        new Preset("Device basics", "Build fingerprint", "getprop ro.build.fingerprint", "Shows the complete ROM build fingerprint for troubleshooting."),
        new Preset("Device basics", "Kernel version", "uname -a", "Shows the Linux kernel release and architecture."),
        new Preset("Device basics", "Uptime", "uptime", "Shows how long the phone has been running since boot."),
        new Preset("Device basics", "Current date and time", "date", "Shows the clock used by Android."),
        new Preset("Device basics", "Time zone", "getprop persist.sys.timezone", "Shows the time zone configured on this phone."),
        new Preset("Device basics", "Language and locale", "getprop persist.sys.locale", "Shows the configured language and region when reported by the ROM."),
        new Preset("Device basics", "CPU architecture", "getprop ro.product.cpu.abilist", "Shows supported processor instruction sets."),
        new Preset("Device basics", "Boot completed", "getprop sys.boot_completed", "Checks whether Android reports that startup is finished."),
        new Preset("Device basics", "Available shell tools", "ls /system/bin", "Lists command-line utilities provided by the ROM."),
        new Preset("Battery and power", "Battery status", "dumpsys battery", "Shows battery level, temperature, voltage, health status and charging state."),
        new Preset("Battery and power", "Battery usage since charge", "dumpsys batterystats --charged", "Shows power usage statistics collected since the last full charge."),
        new Preset("Battery and power", "Battery statistics summary", "dumpsys batterystats --checkin", "Shows machine-readable battery use counters for diagnosis."),
        new Preset("Battery and power", "Charging capacity", "cat /sys/class/power_supply/battery/capacity", "Shows the battery percentage from the kernel when readable."),
        new Preset("Battery and power", "Battery voltage", "cat /sys/class/power_supply/battery/voltage_now", "Shows battery voltage, usually in microvolts; availability varies."),
        new Preset("Battery and power", "Battery temperature", "cat /sys/class/power_supply/battery/temp", "Shows battery temperature, commonly in tenths of a degree Celsius."),
        new Preset("Battery and power", "Battery current", "cat /sys/class/power_supply/battery/current_now", "Shows instantaneous battery current when exposed by the hardware."),
        new Preset("Battery and power", "Battery charging status", "cat /sys/class/power_supply/battery/status", "Shows whether the battery is charging, discharging or full."),
        new Preset("Battery and power", "Power management", "dumpsys power", "Shows wakefulness, power state and wake locks."),
        new Preset("Battery and power", "Battery saver setting", "settings get global low_power", "Shows whether Android's battery saver setting is active."),
        new Preset("Battery and power", "Doze status", "dumpsys deviceidle", "Shows idle-mode state and battery optimization information."),
        new Preset("Battery and power", "Standby buckets", "am get-standby-bucket", "Lists standby classifications that control background activity."),
        new Preset("Battery and power", "Battery optimization list", "cmd deviceidle whitelist", "Lists packages exempted from some idle restrictions without modifying them."),
        new Preset("Battery and power", "Scheduled background jobs", "dumpsys jobscheduler", "Shows background jobs waiting or running."),
        new Preset("Battery and power", "Scheduled alarms", "dumpsys alarm", "Shows scheduled alarms and wakeup statistics."),
        new Preset("Battery and power", "Thermal status", "dumpsys thermalservice", "Shows operating temperature and thermal throttling information."),
        new Preset("Battery and power", "Power supply devices", "ls /sys/class/power_supply", "Lists battery and charging hardware exposed by the kernel."),
        new Preset("CPU and memory", "Memory", "free -m", "Shows RAM and swap totals in megabytes."),
        new Preset("CPU and memory", "Detailed RAM", "cat /proc/meminfo", "Shows Linux memory counters such as available RAM and cached memory."),
        new Preset("CPU and memory", "Android memory report", "dumpsys meminfo", "Shows memory use for processes and Android services."),
        new Preset("CPU and memory", "Memory by application", "dumpsys meminfo {package}", "Shows memory use for the selected application."),
        new Preset("CPU and memory", "CPU snapshot", "top -b -n 1", "Shows a one-time list of processes and CPU activity."),
        new Preset("CPU and memory", "CPU usage by process", "dumpsys cpuinfo", "Shows recent CPU usage attributed to processes."),
        new Preset("CPU and memory", "Running processes", "ps -A", "Lists currently running processes."),
        new Preset("CPU and memory", "Process details", "ps -A -o USER,PID,PPID,VSZ,RSS,NAME", "Lists process IDs, parent IDs and approximate memory sizes."),
        new Preset("CPU and memory", "Find application process", "pidof {package}", "Shows the process IDs matching the application process name."),
        new Preset("CPU and memory", "CPU cores", "cat /proc/cpuinfo", "Shows CPU core and processor details."),
        new Preset("CPU and memory", "CPU core count", "nproc", "Shows the number of processors available to the shell."),
        new Preset("CPU and memory", "CPU online cores", "cat /sys/devices/system/cpu/online", "Shows which processor cores are online."),
        new Preset("CPU and memory", "CPU load", "cat /proc/loadavg", "Shows recent average system load."),
        new Preset("CPU and memory", "CPU scheduling statistics", "cat /proc/stat", "Shows accumulated CPU time and kernel counters."),
        new Preset("CPU and memory", "Swap usage", "cat /proc/swaps", "Lists configured swap devices and their used sizes."),
        new Preset("CPU and memory", "Compressed RAM statistics", "cat /sys/block/zram0/mm_stat", "Shows zRAM usage statistics on devices exposing zRAM."),
        new Preset("CPU and memory", "Memory pressure", "cat /proc/pressure/memory", "Shows time spent stalled waiting for memory."),
        new Preset("CPU and memory", "CPU pressure", "cat /proc/pressure/cpu", "Shows time that tasks spend waiting for CPU."),
        new Preset("CPU and memory", "Storage I/O pressure", "cat /proc/pressure/io", "Shows system task stalls caused by storage I/O."),
        new Preset("CPU and memory", "Process resource limits", "ulimit -a", "Shows resource limits applied to the current shell."),
        new Preset("Apps and packages", "Packages", "pm list packages", "Lists installed package identifiers."),
        new Preset("Apps and packages", "User-installed apps", "pm list packages -3", "Lists non-system packages, applications downloaded or installed by the phone owner."),
        new Preset("Apps and packages", "System apps", "pm list packages -s", "Lists built-in system apps preinstalled on the phone, applications that came with the device or operating system."),
        new Preset("Apps and packages", "Enabled apps", "pm list packages -e", "Lists packages which are currently enabled."),
        new Preset("Apps and packages", "Disabled apps", "pm list packages -d", "Lists packages currently disabled."),
        new Preset("Apps and packages", "Packages with APK paths", "pm list packages -f", "Lists installed APK locations and package names."),
        new Preset("Apps and packages", "Packages with installers", "pm list packages -i", "Shows which installer is associated with each package."),
        new Preset("Apps and packages", "Packages with UIDs", "pm list packages -U", "Shows application user IDs with package names."),
        new Preset("Apps and packages", "Package version codes", "pm list packages --show-versioncode", "Lists internal version codes for installed packages."),
        new Preset("Apps and packages", "Application APK location", "pm path {package}", "Shows where Android stores the selected application's APK and splits."),
        new Preset("Apps and packages", "Application details", "dumpsys package {package}", "Shows version, components and other package-manager information."),
        new Preset("Apps and packages", "Application operations", "appops get {package}", "Shows current app-operation permission states reported by Android."),
        new Preset("Apps and packages", "App standby category", "am get-standby-bucket {package}", "Shows the selected application's background standby classification."),
        new Preset("Apps and packages", "App usage statistics", "dumpsys usagestats", "Shows local Android usage-statistics diagnostics; may contain app names and usage times."),
        new Preset("Apps and packages", "Android system features", "pm list features", "Lists available Android hardware and software features."),
        new Preset("Apps and packages", "Shared system libraries", "pm list libraries", "Lists shared libraries known to the package manager."),
        new Preset("Apps and packages", "Available Android users", "pm list users", "Shows Android user and profile identifiers."),
        new Preset("Apps and packages", "Current user", "am get-current-user", "Shows the ID of the currently active Android user."),
        new Preset("Apps and packages", "App standby status", "am get-inactive {package}", "Checks whether Android considers the selected application inactive."),
        new Preset("Apps and packages", "Open app information", "am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:{package}", "Opens Android's normal app information screen; it makes no settings changes itself."),
        new Preset("Apps and packages", "Open application launcher", "monkey -p {package} -c android.intent.category.LAUNCHER 1", "Asks Android to launch the selected app once using its launcher entry."),
        new Preset("Apps and packages", "Activity stack overview", "dumpsys activity activities", "Shows Android's current activity and task list."),
        new Preset("Apps and packages", "Running service summary", "dumpsys activity services", "Shows currently tracked Android services."),
        new Preset("Apps and packages", "Recent task summary", "dumpsys activity recents", "Shows Android's recent task records."),
        new Preset("Apps and packages", "App package manager help", "pm help", "Shows supported package commands on this Android version."),
        new Preset("Storage and files", "Storage usage", "df -h", "Shows available and used space on mounted filesystems."),
        new Preset("Storage and files", "Internal storage space", "df -h /data", "Shows available space in Android's data partition."),
        new Preset("Storage and files", "Shared storage space", "df -h /sdcard", "Shows the filesystem capacity of the shared internal storage."),
        new Preset("Storage and files", "Mounted filesystems", "mount", "Lists mounted partitions and filesystem types."),
        new Preset("Storage and files", "Volume list", "sm list-volumes all", "Shows known internal and removable storage volumes."),
        new Preset("Storage and files", "Disk list", "sm list-disks", "Shows disks recognized by Android's storage manager."),
        new Preset("Storage and files", "Storage manager status", "dumpsys mount", "Shows Android's storage mount state and recognized volumes."),
        new Preset("Storage and files", "Storage statistics", "dumpsys diskstats", "Shows Android's disk usage statistics."),
        new Preset("Storage and files", "Shared storage folders", "ls -lah /sdcard", "Lists accessible files and folders in shared phone storage."),
        new Preset("Storage and files", "Download files", "ls -lah /sdcard/Download", "Lists files in the Downloads folder with sizes."),
        new Preset("Storage and files", "Camera folders", "ls -lah /sdcard/DCIM", "Lists accessible camera folders and files."),
        new Preset("Storage and files", "Folder contents", "ls -lah {path}", "Lists accessible files in the supplied path with sizes and dates."),
        new Preset("Storage and files", "Folder size", "du -sh {path}", "Estimates the total space used by the selected file or folder."),
        new Preset("Storage and files", "File information", "stat {path}", "Shows file size, timestamps and filesystem attributes."),
        new Preset("Storage and files", "File type", "file {path}", "Identifies the selected file format if the ROM includes the file utility."),
        new Preset("Storage and files", "File SHA-256", "sha256sum {path}", "Calculates a file checksum to verify an identical download."),
        new Preset("Storage and files", "File MD5", "md5sum {path}", "Calculates a legacy file checksum for comparison, not security."),
        new Preset("Storage and files", "Count file lines", "wc -l {path}", "Counts lines in a selected text file."),
        new Preset("Storage and files", "Filesystem list", "cat /proc/filesystems", "Lists filesystems supported by the Linux kernel."),
        new Preset("Storage and files", "Disk I/O counters", "cat /proc/diskstats", "Shows kernel disk and partition I/O statistics."),
        new Preset("Networking", "Network status", "ip addr", "Shows interfaces and their IP addresses."),
        new Preset("Networking", "Network interfaces", "ip link", "Lists interface names, states and link properties."),
        new Preset("Networking", "IPv4 routing", "ip -4 route", "Shows IPv4 routes used to send traffic."),
        new Preset("Networking", "IPv6 routing", "ip -6 route", "Shows IPv6 routes used to send traffic."),
        new Preset("Networking", "Routing rules", "ip rule", "Shows policy routing rules."),
        new Preset("Networking", "Neighbor table", "ip neigh", "Shows local network neighbor discovery entries."),
        new Preset("Networking", "Network traffic counters", "cat /proc/net/dev", "Shows transmitted and received bytes per network interface."),
        new Preset("Networking", "Connectivity status", "dumpsys connectivity", "Shows connections known to Android and the active network."),
        new Preset("Networking", "Wi-Fi diagnostics", "dumpsys wifi", "Shows Wi-Fi connection and radio diagnostics; may include network names."),
        new Preset("Networking", "Wi-Fi radio status", "cmd wifi status", "Shows Wi-Fi state and available connection details."),
        new Preset("Networking", "Wi-Fi configuration state", "settings get global wifi_on", "Shows the system Wi-Fi setting."),
        new Preset("Networking", "Mobile data setting", "settings get global mobile_data", "Shows the global mobile data setting where available; multiple SIMs may differ."),
        new Preset("Networking", "Airplane mode", "settings get global airplane_mode_on", "Shows whether Android reports airplane mode enabled."),
        new Preset("Networking", "Bluetooth setting", "settings get global bluetooth_on", "Shows the system Bluetooth setting."),
        new Preset("Networking", "Data saver status", "cmd netpolicy get restrict-background", "Shows whether background data is restricted globally."),
        new Preset("Networking", "Network policy report", "dumpsys netpolicy", "Shows Android's data restrictions and network policy."),
        new Preset("Networking", "Network usage statistics", "dumpsys netstats", "Shows historical network traffic counters; may contain app identifiers."),
        new Preset("Networking", "Private DNS mode", "settings get global private_dns_mode", "Shows the configured Private DNS mode."),
        new Preset("Networking", "Private DNS hostname", "settings get global private_dns_specifier", "Shows the custom Private DNS provider if configured."),
        new Preset("Networking", "Local connectivity ping", "ping -c 3 127.0.0.1", "Checks the phone's own loopback networking; no internet connection is needed."),
        new Preset("Networking", "Open Wi-Fi settings", "am start -a android.settings.WIFI_SETTINGS", "Opens the normal Wi-Fi settings screen."),
        new Preset("Networking", "Open Bluetooth settings", "am start -a android.settings.BLUETOOTH_SETTINGS", "Opens the normal Bluetooth settings screen."),
        new Preset("Networking", "Open data usage settings", "am start -a android.settings.DATA_USAGE_SETTINGS", "Opens Android's normal mobile data usage screen."),
        new Preset("Networking", "Open wireless settings", "am start -a android.settings.WIRELESS_SETTINGS", "Opens the normal wireless and network settings screen."),
        new Preset("Display and graphics", "Screen resolution", "wm size", "Shows physical and currently overridden screen resolution."),
        new Preset("Display and graphics", "Screen density", "wm density", "Shows original and current display density."),
        new Preset("Display and graphics", "Display details", "dumpsys display", "Shows connected displays, refresh rates and display modes."),
        new Preset("Display and graphics", "Display rotation", "settings get system user_rotation", "Shows the selected fixed rotation value."),
        new Preset("Display and graphics", "Auto rotate state", "settings get system accelerometer_rotation", "Shows whether automatic screen rotation is enabled."),
        new Preset("Display and graphics", "Screen brightness", "settings get system screen_brightness", "Shows the current configured screen brightness value."),
        new Preset("Display and graphics", "Brightness mode", "settings get system screen_brightness_mode", "Shows whether adaptive brightness is enabled."),
        new Preset("Display and graphics", "Screen timeout", "settings get system screen_off_timeout", "Shows the screen sleep delay in milliseconds."),
        new Preset("Display and graphics", "Font scaling", "settings get system font_scale", "Shows the configured text size scale."),
        new Preset("Display and graphics", "Window animation scale", "settings get global window_animation_scale", "Shows the speed of window animations."),
        new Preset("Display and graphics", "Transition animation scale", "settings get global transition_animation_scale", "Shows the speed of activity transition animations."),
        new Preset("Display and graphics", "Animator scale", "settings get global animator_duration_scale", "Shows the speed factor for property animations."),
        new Preset("Display and graphics", "Preferred peak refresh rate", "settings get system peak_refresh_rate", "Shows the requested maximum display refresh rate if the ROM exposes it."),
        new Preset("Display and graphics", "Preferred minimum refresh rate", "settings get system min_refresh_rate", "Shows the requested minimum display refresh rate if available."),
        new Preset("Display and graphics", "Application graphics performance", "dumpsys gfxinfo {package}", "Shows rendering statistics and frames associated with the application."),
        new Preset("Display and graphics", "Window overview", "dumpsys window windows", "Shows active Android window records and focus."),
        new Preset("Display and graphics", "Surface compositor", "dumpsys SurfaceFlinger --list", "Lists rendering surfaces currently tracked by the display compositor."),
        new Preset("Display and graphics", "Open display settings", "am start -a android.settings.DISPLAY_SETTINGS", "Opens the normal display configuration screen."),
        new Preset("Audio and media", "Audio state", "dumpsys audio", "Shows volume streams, routing and audio focus."),
        new Preset("Audio and media", "Audio policy", "dumpsys media.audio_policy", "Shows Android's sound routing policy and connected devices."),
        new Preset("Audio and media", "Audio mixer", "dumpsys media.audio_flinger", "Shows audio mixer tracks and output information."),
        new Preset("Audio and media", "Media sessions", "dumpsys media_session", "Shows active media playback sessions; may include media titles."),
        new Preset("Audio and media", "Media codecs", "dumpsys media.codec", "Shows available or active Android media codec diagnostics."),
        new Preset("Audio and media", "Camera service", "dumpsys media.camera", "Shows Android camera service and sensor/client information."),
        new Preset("Audio and media", "Sensor service diagnostics", "dumpsys sensorservice", "Shows available sensors and sensor service use where reported."),
        new Preset("Audio and media", "Ringer mode", "settings get global mode_ringer", "Shows the stored ringer mode setting if supported."),
        new Preset("Audio and media", "Sound effects", "settings get system sound_effects_enabled", "Shows whether interface sound effects are enabled."),
        new Preset("Audio and media", "Haptic feedback", "settings get system haptic_feedback_enabled", "Shows whether touch vibration feedback is enabled."),
        new Preset("Audio and media", "Open sound settings", "am start -a android.settings.SOUND_SETTINGS", "Opens Android's normal sound settings screen."),
        new Preset("Audio and media", "Open music player selection", "am start -a android.intent.action.MUSIC_PLAYER", "Asks Android to open an installed music player if supported."),
        new Preset("Hardware and system", "Sensor list", "dumpsys sensorservice --list", "Lists sensors if this Android build supports the list option."),
        new Preset("Hardware and system", "USB diagnostics", "dumpsys usb", "Shows USB connection mode and accessory state."),
        new Preset("Hardware and system", "Bluetooth service", "dumpsys bluetooth_manager", "Shows Bluetooth adapter and connection diagnostics; may contain device names."),
        new Preset("Hardware and system", "NFC service", "dumpsys nfc", "Shows NFC hardware and connection state when present."),
        new Preset("Hardware and system", "Location state", "dumpsys location", "Shows location provider status; may include sensitive location diagnostics."),
        new Preset("Hardware and system", "Location enabled", "cmd location is-location-enabled", "Shows whether location services are enabled for the active user on supported releases."),
        new Preset("Hardware and system", "Location mode setting", "settings get secure location_mode", "Shows the legacy location mode setting when exposed by Android."),
        new Preset("Hardware and system", "Biometric service status", "dumpsys biometric", "Shows biometric hardware/service diagnostic information when exposed."),
        new Preset("Hardware and system", "Vibration service", "dumpsys vibrator_manager", "Shows vibrator service status on compatible Android versions."),
        new Preset("Hardware and system", "Input devices", "dumpsys input", "Shows connected keyboards, touch devices and input dispatch state."),
        new Preset("Hardware and system", "Input device list", "getevent -lp", "Lists input devices and their capabilities without recording input events."),
        new Preset("Hardware and system", "Hardware identifier", "getprop ro.hardware", "Shows Android's hardware platform identifier."),
        new Preset("Hardware and system", "SoC manufacturer", "getprop ro.soc.manufacturer", "Shows chipset manufacturer if provided by the ROM."),
        new Preset("Hardware and system", "SoC model", "getprop ro.soc.model", "Shows chipset model if provided by the ROM."),
        new Preset("Hardware and system", "Available system services", "dumpsys -l", "Lists Android services that support diagnostics."),
        new Preset("Hardware and system", "Binder services", "service list", "Lists registered Android system Binder services."),
        new Preset("Hardware and system", "Shell command services", "cmd -l", "Lists services which expose command-line interfaces."),
        new Preset("Hardware and system", "Open location settings", "am start -a android.settings.LOCATION_SOURCE_SETTINGS", "Opens the normal location settings screen."),
        new Preset("Logs and troubleshooting", "Recent system log", "logcat -d -t 300", "Shows the latest 300 system log lines and exits; logs may include sensitive text."),
        new Preset("Logs and troubleshooting", "Recent warnings and errors", "logcat -d -t 300 '*:W'", "Shows only recent warning and error messages."),
        new Preset("Logs and troubleshooting", "Recent errors", "logcat -d -t 300 '*:E'", "Shows recent error-level log entries."),
        new Preset("Logs and troubleshooting", "Recent fatal errors", "logcat -d -t 300 '*:F'", "Shows recent fatal-level log entries."),
        new Preset("Logs and troubleshooting", "Crash buffer", "logcat -b crash -d -t 200", "Shows recent application crash logs."),
        new Preset("Logs and troubleshooting", "System buffer", "logcat -b system -d -t 300", "Shows recent logs from Android system services."),
        new Preset("Logs and troubleshooting", "Main log buffer", "logcat -b main -d -t 300", "Shows recent app and system main-buffer logs."),
        new Preset("Logs and troubleshooting", "Event buffer", "logcat -b events -d -t 200", "Shows recent structured Android system events."),
        new Preset("Logs and troubleshooting", "Log buffer sizes", "logcat -g", "Shows log buffer capacity and usage."),
        new Preset("Logs and troubleshooting", "Live system log", "logcat", "Streams live system logs continuously until stopped."),
        new Preset("Logs and troubleshooting", "Live warnings and errors", "logcat '*:W'", "Streams warnings and errors until Stop is pressed."),
        new Preset("Logs and troubleshooting", "Native crash diagnostics", "dumpsys dropbox --print system_app_crash", "Shows available system-app crash records; logs may contain sensitive details."),
        new Preset("Logs and troubleshooting", "Application exit history", "dumpsys activity exit-info {package}", "Shows recorded process exits and reasons for the selected app where supported."),
        new Preset("Logs and troubleshooting", "Android process state", "dumpsys activity processes", "Shows Android process state and recorded crash context."),
        new Preset("Logs and troubleshooting", "Android runtime settings", "getprop dalvik.vm.heapgrowthlimit", "Shows the configured standard application heap growth limit."),
        new Preset("Logs and troubleshooting", "Dalvik heap size", "getprop dalvik.vm.heapsize", "Shows the configured maximum virtual-machine heap size."),
        new Preset("Logs and troubleshooting", "System load summary", "dumpsys procstats --hours 3", "Shows process runtime and memory summaries over a recent period."),
        new Preset("Logs and troubleshooting", "System log help", "logcat --help", "Shows the logcat arguments supported by this phone."),
        new Preset("Android settings and utilities", "Open Android settings", "am start -a android.settings.SETTINGS", "Opens the main system Settings screen."),
        new Preset("Android settings and utilities", "Open app settings", "am start -a android.settings.APPLICATION_SETTINGS", "Opens the Android applications settings screen."),
        new Preset("Android settings and utilities", "Open date and time settings", "am start -a android.settings.DATE_SETTINGS", "Opens Android's date and time settings."),
        new Preset("Android settings and utilities", "Open language settings", "am start -a android.settings.LOCALE_SETTINGS", "Opens the system language and locale settings."),
        new Preset("Android settings and utilities", "Open storage settings", "am start -a android.settings.INTERNAL_STORAGE_SETTINGS", "Opens the normal Android storage usage screen."),
        new Preset("Android settings and utilities", "Open battery settings", "am start -a android.settings.BATTERY_SAVER_SETTINGS", "Opens the normal battery saver settings screen."),
        new Preset("Android settings and utilities", "Open notification settings", "am start -a android.settings.NOTIFICATION_SETTINGS", "Opens the normal notification settings screen if supported."),
        new Preset("Android settings and utilities", "Open device information", "am start -a android.settings.DEVICE_INFO_SETTINGS", "Opens Android's About phone screen."),
        new Preset("Android settings and utilities", "Open keyboard settings", "am start -a android.settings.INPUT_METHOD_SETTINGS", "Opens the normal input-method settings page."),
        new Preset("Android settings and utilities", "Open home app settings", "am start -a android.settings.HOME_SETTINGS", "Opens Android's default Home app selection."),
        new Preset("Android settings and utilities", "Open accessibility settings", "am start -a android.settings.ACCESSIBILITY_SETTINGS", "Opens the Android accessibility settings page, without changing any permission."),
        new Preset("Android settings and utilities", "Open default apps settings", "am start -a android.settings.MANAGE_DEFAULT_APPS_SETTINGS", "Opens Android's ordinary default-app settings screen."),
        new Preset("Android settings and utilities", "Open search settings", "am start -a android.settings.SEARCH_SETTINGS", "Opens system search settings when provided by the ROM."),
        new Preset("Android settings and utilities", "Automatic network time", "settings get global auto_time", "Shows whether the system clock is automatically synchronized."),
        new Preset("Android settings and utilities", "Automatic time zone", "settings get global auto_time_zone", "Shows whether Android chooses the time zone automatically."),
        new Preset("Android settings and utilities", "Current keyboard", "settings get secure default_input_method", "Shows the selected keyboard service identifier."),
        new Preset("Android settings and utilities", "Available keyboards", "ime list -s", "Lists known Android keyboard services."),
        new Preset("Android settings and utilities", "24-hour clock", "settings get system time_12_24", "Shows the configured 12-hour or 24-hour time display."),
        new Preset("Android settings and utilities", "Show shell help", "toybox --help", "Shows general help for the built-in command-line toolkit."),
        new Preset("Android settings and utilities", "Show Android activity help", "am help", "Shows available Android activity manager commands."),
        new Preset("Android settings and utilities", "Show Android settings command help", "settings help", "Shows the settings command syntax supported by the device."),
        new Preset("Android settings and utilities", "Show display command help", "wm help", "Shows Android window manager command syntax for the device."),
        new Preset("Android settings and utilities", "Show package operation help", "cmd appops help", "Shows app-operation command syntax provided by Android.")
    };
    static Map<String,String> corpus(){
        Map<String,String> out=new LinkedHashMap<>();for(Preset p:DATA)out.put(p.key(),p.semanticText());return out;
    }
    static int count(){return DATA.length;}
    static Preset byKey(String key){for(Preset p:DATA)if(p.key().equals(key))return p;return null;}
    static String[] categories(){
        LinkedHashSet<String> set=new LinkedHashSet<>();set.add(ALL);
        for(Preset p:DATA)set.add(p.category);
        return set.toArray(new String[0]);
    }
    static List<Preset> search(String category,String query){
        ArrayList<Preset> results=new ArrayList<>();
        String[] terms=query.trim().toLowerCase(Locale.ROOT).split("\\s+");
        for(Preset p:DATA){
            if(!ALL.equals(category)&&!p.category.equals(category))continue;
            String key=(p.category+" "+p.title+" "+p.command+" "+p.explanation).toLowerCase(Locale.ROOT);
            boolean match=true;
            for(String term:terms)if(!key.contains(term)){match=false;break;}
            if(match)results.add(p);
        }
        return results;
    }
}
