# QR and barcode scanner

Hold the EdgeSwitch handle still and release to open its camera. Hold and move to drag the handle as before. Normal taps and swipes are unchanged. Allow camera access for live scanning or choose an existing image without camera access. The scanner decodes locally and offers a torch when the camera supports one. It never automatically opens a code. Open a recognized web/email link using the EdgeSwitch chooser, which can enable a compatible frozen app with an already configured freezer permission. Other payloads can be copied; retail codes can be searched if Web search is enabled.

Scan history is off by default. In the scanner, open **Scan history → Save future scans on this device** to save the latest 50 unique results, each up to 4,096 characters. Known Wi-Fi and authenticator setup codes aren't saved. Opening a saved result just previews it. Turning history off stops adding results without deleting older ones; clear the history or delete an individual item to remove it.

The pinned ZXing library handles standard QR, Data Matrix, Aztec, PDF417, MaxiCode, EAN/UPC, Code 39/93/128, Codabar, ITF, and GS1 DataBar/RSS formats. This does not promise support for proprietary or low-quality codes.

`tests/barcode-scanner-host.sh` checks offline decoding, history filtering, and link validation. `TEST_BARCODE_SCANNER=1 bash tests/saved-enable-device.sh` tests the real handle gestures, emulator camera initialization, import through the Android picker contract, and a frozen handler's exact URL. Use an Android emulator with a virtual camera enabled. These tests do not cover physical camera focus or torch behavior.
