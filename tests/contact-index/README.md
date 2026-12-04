# Manual contact snapshot tests

Run `bash tests/contact-index/host.sh` to check name, phone, scope and tag match behavior. For the Android Contacts provider integration, build the app, then run `bash tests/contact-index/build-device.sh` using the same local signer as the app for instrumentation. On a disposable emulator with the same signed app installed:

```sh
adb install -r --no-incremental build/contact-index-test.apk
adb shell am instrument -w -r za.co.edgeswitch.contactindextest/za.co.edgeswitch.sidebar.ContactIndexDeviceTest
```

The instrumented fixture temporarily adopts Android Shell Contacts permissions, creates and deletes two test contacts, and exercises the in-memory index used by manual refresh. It verifies that a previously returned index does not pick up a newly created contact. It does not require a WhatsApp account or test live WhatsApp actions.
