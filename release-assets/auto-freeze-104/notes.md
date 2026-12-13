This EdgeSwitch 0.1.104 build is the baseline for future development. It includes the restored handle, the split-screen visibility and device scan fixes, and a choice of **Shizuku**, **Root**, or **Dhizuku** in Auto Freeze. EdgeSwitch uses the existing app selections, screen-off delay, and exceptions.

The Android 16 emulator verified that the configured Auto Freeze timer hid a selected app through Dhizuku, waking left it frozen, and tapping it in EdgeSwitch defrosted and opened it. Dhizuku must already be configured as Device Owner for this provider to work. The HONOR X7e still needs physical-device verification.

[Source baseline](https://github.com/tbzmike/edgeswitch/tree/baseline/0.1.104-auto-freeze-providers) · [Android 16 test results](https://github.com/tbzmike/edgeswitch/actions/runs/49141716338)
