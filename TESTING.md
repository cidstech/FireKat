# What has actually been run (1.0-beta4)

| Device | Android | Engine | Result |
|---|---|---|---|
| Emulator, ARM64 | 9 | Gecko 162 (Mozilla) | Starts, loads pages, uBlock Origin blocks and its popup works, night mode, settings |
| Emulator, ARM64 | 5.0 | Gecko 118 | Same |

The table was run on the beta 4 code just before its version number was raised. First-run unpacking, new tab page, tab
switcher, incognito, error page and About were last checked in beta 3; history, PDF viewing and the tablet tab strip in
beta 1 (emulators at 1280x800), as was TLS 1.3 as reported by howsmyssl.com on Android 5.0.

**The ported Gecko 162 (`p162`, ARMv7, Android 4.1-7.1) crashes in FireKat.** On an emulated ARMv7 Android 4.4.2 phone it
installs and unpacks, then dies with a segmentation fault (signal 11) within about 25 seconds of starting, every time after a
clean install. Beta 4 no longer loads Gecko's libraries early and gives extensions their own process on 32-bit devices.
That gets it further, but does not fix it. With uBlock Origin left out it stayed open for the 14-26 seconds it was watched.
The port's own app stays open on the same emulator, though its page was still blank after more than a minute.

The port's author reports a Galaxy S4 (4.4.2), a Galaxy S3 LTE (4.3) and a 4.1.2 x86 emulator working with that app, and has
open reports of trouble on a Galaxy Note (4.1.2) and a Galaxy Tab E. Logs from real devices running FireKat are very welcome.

Expected NOT to work: devices without NEON (Tegra 2: Xoom, Sony Tablet P/S, Galaxy Tab 10.1), and Android 4.0.x or 3.x.

Not run: any real device, 32-bit ARM on Android 8.0+, x86, root extras, downloads, file upload, camera/microphone, installing add-ons.

If it fails, `adb logcat -d > firekat.txt` straight after the crash helps most. If pages stay black or garbled, try
Settings > Page drawing > Processor.
