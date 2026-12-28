# ClassyCam 0.4

[Install 0.4](../artifacts/ClassyCam-0.4-debug.apk) · [Original and adaptive colors](../artifacts/ClassyCam-0.4-contact-sheet.jpg) · [Camera menu](../artifacts/ClassyCam-0.4-menu.png) · [Color test](../artifacts/ClassyCam-0.4-color-test.png)

This personal feedback build opens in landscape on Amber. It keeps the [0.3 looks and controls](milestone-3.md). The two new switches are off by default. Install over the previous debug build. Android 8.0 and OpenGL ES 3.0 are the minimum targets. Photos save as JPEGs in **Pictures/ClassyCam** on Android 10 and later. Android 8–9 use the system photo collection and request legacy storage permission.

## Try the color test

Open **Menu → Color test** on Amber. Choose A, B or Tie for each of 30 shots. Tap either image for 2×, drag to inspect a face or shadow, then tap to swap views. Tap **Show both** to vote. Leave at any time and reopen the test on the same camera to resume. The final screen shows your preferences and median render times. Keep a screenshot for feedback. Results stay on the phone.

* **Adaptive color** adjusts tone, warmth and green casts as the light changes. It applies to preview, capture and gallery. This is a hand-tuned experiment. All eight original looks remain the default.
* **Save original JPEG** writes a second photo ending in `_source.jpg` with camera metadata, before ClassyCam styling, selfie mirroring and software cropping. This can show areas outside the finder and uses extra gallery space. Gallery imports never create this extra file.
* The [calibration notes](calibration/README.md) cover the offline comparison, the limits of unpaired data and how to capture and evaluate matched photographs.

## Taking a photo

* Hold the phone horizontally in either direction. Tap **Rotate** for portrait and again to return to landscape. The camera keeps the current look and slider values through rotation.
* Tap the miniature camera to see all eight choices. Use the arrows to go directly to the next or previous look. Press the orange shutter to shoot.
* Open **Tune** to adjust the live image and tap **Done** to return to the selector. **Intensity** remembers a value for each look during the session. **Face glow** starts at 40 and applies across looks. Set it to 0 to disable detection. The date and framing switches operate independently of intensity.
* Tap the **mm / ×** readout to alternate between the preset and native framing. The camera estimates the 35 mm equivalent from the active sensor size, lens focal length and 4:3 viewport. It uses CameraX zoom first, then a matching center crop in both renderers if needed. A wider target stops at native 1×. Missing lens data leaves framing unchanged.
* Tap the viewfinder to focus. The flash cycles through off, on and auto where available. Selecting Party turns flash on and switching to a different preset turns it off. The timer cycles through off, 3 seconds and 10 seconds. Press the shutter again to cancel a countdown. **FLIP** switches cameras and mirrors selfies.
* Tap **DATE** to toggle the stamp. **Menu → Date, grain & camera info** opens date order, time, custom date, grain and camera status. A custom date changes only the printed digits.
* **Gallery** opens the system [photo picker](https://developer.android.com/training/data-storage/shared/photopicker). Gallery photos keep their framing. **Save copy** writes a separate JPEG with the current settings and stamp. **Close** returns to the camera.

| Look | Target | Pixel budget | Character |
|---|---:|---:|---|
| Five | 33 mm | 8 MP | Warm classic, crisp shadows |
| Six | 29 mm | 8 MP | Clean daylight, cool whites and light grain |
| Amber | 35 mm | 5 MP | Golden haze, blue-green shadows and luminous highlights |
| Silver | 38 mm | 5 MP | Sea glass, turquoise skies and sharp edges |
| Party | 28 mm | 5 MP | Flash, hard highlights, darker edges |
| Glow | 32 mm | 8 MP | Rose mist, strongest face glow and soft bloom |
| Midnight | 29 mm | 8 MP | Blue hour, cobalt shadows and peach highlights |
| Throwback | 31 mm | 5 MP | Sun-faded colors, a warm edge leak and coarse grain |

## Processing and privacy

All looks are hand-tuned. Edit the [JSON presets](../app/src/main/assets) and rebuild to adjust them. Each builds a 33³ RGB table. The red, green and blue arrays specify nine output levels for evenly spaced input luminances, in 8-bit units. Values above 255 let Party clip highlights early. Foliage and sky control the RGB shifts for green and blue subjects. Warm protection reduces color casts on muted orange tones, including skin. This adjustment is part of the grade. Face glow remains independent. Bloom samples two radii and halation adds a warm fringe to the darker side of bright edges. The [color pass](../app/src/main/assets/grade.frag) and [finishing pass](../app/src/main/assets/finish.frag) run on the GPU in both paths. Small inputs retain their resolution. After color and face lighting come bloom, vignette, fringing, optional leaks, shadow-weighted luminance and chroma noise, mild sharpening and the [DSEG](../app/src/main/assets/DSEG-LICENSE.txt) stamp. The final JPEG uses quality 90.

[MediaPipe Face Landmarker](https://developers.google.com/edge/mediapipe/solutions/vision/face_landmarker) runs locally on a reduced, ungraded frame up to 512 pixels long. The app scans overlapping crops to find smaller faces in groups and merges duplicate detections. It handles up to 12 faces. A feathered inset contour avoids the hairline and masks out eyebrows, eyes and lips. The preview blends the current mask with the previous one and discards missed detections. Still capture detects afresh. The shader lifts linear RGB together, protects highlights and adds faint bloom. At full intensity and glow 40 the peak lift is about 0.20 EV on Five and 0.22 EV on Glow. Glow reaches 0.35 EV at 100. There is no geometry change or skin smoothing.

The APK includes the [float16 model bundle, revision 1](https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task) with SHA-256 `64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff`. See the [model card](https://huggingface.co/litert-community/MediaPipe-FaceLandmarker), [MediaPipe license](https://github.com/google-ai-edge/mediapipe/blob/master/LICENSE) and [research and look cards](research.md). No network permissions or statistics transport services are enabled. MediaPipe can log a missing transport backend locally. Gallery backup settings belong to the device.

## Verification

On 27 December 2026 the debug APK passed signature verification with the same certificate as 0.3. The Android 15 emulator accepted the upgrade. The build has no internet permission. Lint reported 0 errors, 15 warnings and 2 hints.

* All 11 instrumentation tests passed with the optional inputs, including rendering every trial image both ways. All 57 original regression JPEGs matched 0.3 byte for byte with adaptive mode off. With adaptive color on and noise off, the 640 × 480 ramp at 1.43× averaged 0.000099 channel error on a 0–255 scale between live and still renderers. The 34,731 channels lifted by at least five levels on the portrait averaged 0.000029.
* Checked switching sides at 2×, dragging, Undo, resuming after reinstall, portrait and landscape layouts, and finishing the test with 30 scripted ties on the emulator. These were UI checks. User votes are pending.
* Verified paired JPEGs in landscape and portrait, the wider source frame at a software zoom, a single save with the option off and a 2744 × 1837 adaptive gallery export. The gallery original retained the same SHA-256 hash.
* Three offline tests passed covering table layout, split leakage and synthetic shifted color charts. The [unpaired benchmark](calibration/README.md) did not establish a winner.

The [contact sheet](../artifacts/ClassyCam-0.4-contact-sheet.jpg) compares both color paths in the 0.4 renderer on identical frames. Intensity is 100, face glow is 40, noise and date are off. The F54 images are [Main Kullu valley and Enchanted me](contact-sources.json), both CC BY 4.0. The portrait is [Kenyan navy Captain](face-sources.json), public domain. The [blind-test manifest](../app/src/main/assets/trial/credits.json) contains the separate test photographs’ authors, original URLs, EXIF, licenses and checksums. The test screenshot shows a resized and graded image by [Saddam19](https://commons.wikimedia.org/wiki/File:Kulekhanin_Dam_View_with_beautiful_mountain..jpg) under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).

**Still open** are user preferences, paired color and skin error, real Galaxy F54 camera behavior, vendor processing, sustained 1080p at 30 fps and two-second saves. Android 8–9, permission denial and full storage were not retested in 0.4. [Large displays](https://developer.android.com/about/versions/16/behavior-changes-16) may ignore orientation requests.

## Rebuild and check

Use JDK 21, Android SDK 36 and the Gradle wrapper. Set ANDROID_HOME to the SDK directory. Initial dependency resolution needs a network connection on the build machine.

```sh
./gradlew assembleDebug assembleDebugAndroidTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w dev.classycam.test/androidx.test.runner.AndroidJUnitRunner
```

For the two optional photo tests, put the three camera originals followed by the four portraits in manifest order under `/sdcard/Android/data/dev.classycam/files/`, named `input1.jpg` through `input7.jpg`. Add `-e contact true` before the runner name. The test writes 71 JPEGs into the adjacent `comparisons/` directory.
