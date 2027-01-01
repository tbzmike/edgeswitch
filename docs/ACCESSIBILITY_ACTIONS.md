# Selected accessibility actions

EdgeSwitch's Accessibility Keep Alive has an additional **Allow on-demand controls**
button on each verified exact service. Android must have authorized that service already.
The permission selection is separate from the Keep Alive master and existing freezer
settings. Start or stop only the chosen service from the catalog using **Enable
accessibility now** / **Disable accessibility now**. EdgeSwitch itself, protected engine
packages, unknown identities and other profiles are excluded. An Android policy
restriction is never bypassed.

In **Enable rules**, choose an app and **Accessibility actions** to assign up to eight
exact previously authorized services. Each may be enabled or disabled after ordinary
configured helpers have been enabled. For a deliberate app launch, its own configured
service may wait for the normal target thaw; a rule test, passive event or service action
alone never unfreezes a package solely for accessibility. A service not authorized and
connected is not reported as verified.

An explicit stop pauses that service in Keep Alive. A separate proof of the exact
EdgeSwitch-authored stop exists only while this process continuously observes native
state. An external/manual revocation, lost observation, different signing identity,
changed authorization list, or process restart is not consent to restore a missing
service. If no verified stop or freeze proof remains, authorize again in Android Settings.
The user's explicit native grant plus separate on-demand consent are required; we don't
grant Android accessibility permission for the first time.

For a selected, armed service, optionally check **Revoke … when actually frozen**. It
runs only after the existing Freezer backend has confirmed a real package freeze and
the package is observed disabled. A skipped, excepted or failed freeze cannot cause a
permission change. If Android already removed the selected service, the existing
target-only freeze proof is used. If Android retains the service's authorization, the
new operation removes only the previously authorized, opted-in exact component and
the existing verified-thaw mechanism may restore it. No forced unfreeze or blanket
authorization reset.

Optionally also enable **Restore only through matching exact rules**. On a verified selected freeze, the exact prior authorization loss is handed off to the separate on-demand proof observer instead of ordinary Keep Alive restoration. An unrelated tool may thaw the same app without restoring this service. In Enable rules, select the exact Smart Select publisher ID (or other selected tool) as scope, enable the service and launch it from EdgeSwitch Search or Recents. The rule uses the normal selected-app thaw, restores and verifies the exact service, then dispatches the matching route. No broad package fallback. Explicit Enable now remains separate; a changed identity, missing observed proof or Android restriction remains a safe refusal.

If Android turns its global accessibility state off after the last service stops, the
master setting remains under framework control. Only an exact, continuously observed,
locally confirmed sole-service stop/freeze can authorize an append into a truly empty
list while native global state is off. EdgeSwitch never writes the master switch;
if Android doesn't reconnect the selected service or native global-off was not provably
caused by our own operation, use Android Settings. This is deliberately conservative.

The engine first uses the already-authorized built-in or external Shizuku; explicitly
configured root is a fallback only for known pre-write provider incompatibility. No
fallback is used for a policy denial, changed state, uncertain mutation or identity
failure. The native authorization list and actual service connection are checked
separately. There are no continuous service-status polling loops and no private
screen content/credentials read or stored by these controls. Android OEM binding
behaviors, especially Honor/Xiaomi/Samsung, still require physical testing.

A verified scoped thaw can still leave Android’s crashed-service suppression active. If you explicitly enabled the existing **Restart once if disconnected after verified thaw** option for this exact service, the scoped Enable may perform one bounded exact-service removal and re-add only after its own verified first append and while the service remains disconnected. Another authorized service must remain connected; no global Accessibility flag is changed. If connection, consent or exact native state cannot be verified, the operation stops and Android Settings may be required.

The cold Quick Freezer and direct Auto Freeze paths initialize the same configured event-driven observer before a new selected-package freeze. If a cold receiver has no registered monitor, it waits once for bounded registration before capturing the current authorized state. When registration, consent or native state cannot be verified, no proof or accessibility write is created; the normal freeze itself may still proceed. No previously missing authorization is reconstructed from saved preferences.

Consented accessibility rules are saved, changed and removed through a checked durable background commit. An editor using an outdated rule does not overwrite a newer one; the previous confirmed rule remains active until the commit succeeds. Ordinary helper-only rules retain their existing save behavior. If storage prevents confirmation, the editor reports failure rather than closing as if the new rule had been saved.
