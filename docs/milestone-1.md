# ClassyCam • milestone 1

[Installable debug APK](../artifacts/ClassyCam-M1-debug.apk) · [Before and after](../artifacts/ClassyCam-M1-contact-sheet.jpg) · [Research and look cards](research.md)

This is the first feedback build for personal use. Open the APK on an Android 8.0+ device with OpenGL ES 3.0, grant camera access and press the round shutter. On Android 10+ the app saves JPEGs to **Pictures/ClassyCam**. On Android 8–9 it requests legacy storage access. The app has no network permission. Gallery apps have their own backup settings.

* Tap the viewfinder to focus. The flash control cycles through off, on and auto when a flash unit is available. The timer cycles through off, 3 seconds and 10 seconds. Tap the shutter again to cancel a countdown.
* Drag the Five slider to blend from the ungraded image to full strength. The date is independent. Tap **DATE** to toggle it. The upper-right sliders open date order, time, custom date and camera status. A custom date changes only the burned-in text. The clock uses local time.
* **FLIP** switches cameras. Selfies are mirrored in both outputs. The digits remain readable.
* The [Five preset](../app/src/main/assets/five.json) generates a 33³ RGB table. Edit it and rebuild to change the grade. The [GLES shader](../app/src/main/assets/grade.frag) handles preview and still pixels. [DSEG7 Classic Bold](../app/src/main/assets/DSEG-LICENSE.txt) and its OFL license are bundled.

## What the sheet shows

The [source manifest](contact-sources.json) gives the URLs, credits, CC BY 4.0 terms and EXIF for three existing Galaxy F54 5G JPEGs in row order. The test rendered matching approximately 16:9 crops at strength zero without a stamp and strength 100 with a fixed **’26 12 26** stamp. Both sides went through the Android renderer and JPEG quality 90. The sheet scales these outputs for display. The source photos are separate from the APK. These unpaired samples illustrate color only. Five is hand-tuned.

## Checks on 26 December 2026

Ran on a temporary Android 15 / API 35 arm64 emulator with virtual cameras at 1080×2400. No physical device was connected.

| Check | Result |
|---|---|
| Build, install and launch | Gradle debug build succeeded. APK Signature Scheme v2 verified. Installed with ADB. Lint reported 0 errors and 9 warnings about versions, backup rules and optional Kotlin extensions. |
| Four instrumentation tests | Passed date formatting including leap day, crop/rotation/mirroring and stamp placement, identical-input live versus still rendering, and rendering all three supplied JPEGs. |
| Permissions and controls | Denied and then granted camera access. Switched lenses, used tap focus, moved the slider, changed date order, set a custom date, included time, turned the stamp off and canceled/restarted a 3-second countdown. |
| Captures | Rear 960×1280 portrait and 1280×960 landscape, front 1440×1920 portrait. Saved photos became visible in MediaStore with IS_PENDING cleared. Both virtual cameras reported noise reduction, edge enhancement, color effects and HDR scene mode off. |
| Full storage | With 32 KiB remaining in the disposable emulator, JPEG writing failed. No partial photo appeared in MediaStore. The same app process saved successfully after space was restored. |
| Same input | A 640×480 RGB ramp and date passed through a SurfaceTexture into the preview shader and a bitmap into the still shader. The mean absolute RGB byte difference before encoding was 0.0. |
| Camera comparison | The [live view](../artifacts/emulator-preview.png) and [saved JPEG](../artifacts/emulator-capture.jpg) were separate frames. Cropped the 1080×1440 preview at (0,291) and resized it to 960×1280. Mean absolute channel difference was 11.67/255 overall and 6.40/255 excluding the animated TV area (x ≥ 490, y 320–730). This measurement applies only to that emulator scene. |

**Still unverified** on the F54 are installation, vendor HDR and retouching, physical flash, color on people, actual resolution and preview parity, 30 fps at 1080p and the two-second save target. The virtual cameras negotiated smaller stills than the 8 MP target. Android 8–9 storage and other GPU drivers also remain untested.

The next build awaits feedback. Additional filters, spatial effects, gallery imports, face glow, focal-length matching, training and release work are outside milestone 1.

## Rebuild and check

Used JDK 21, Android SDK 36 and the included Gradle wrapper. Set ANDROID_HOME to the SDK directory. Initial dependency resolution needs network access on the build machine.

```sh
./gradlew assembleDebug assembleDebugAndroidTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w dev.classycam.test/androidx.test.runner.AndroidJUnitRunner
```

For the optional contact rendering test, put the three originals from the source manifest in the app's external files directory at `/sdcard/Android/data/dev.classycam/files/` as `input1.jpg`, `input2.jpg` and `input3.jpg`. Run the instrumentation command with `-e contact true` before the runner name. This writes the six comparison JPEGs alongside the inputs. The test skips this step by default.
