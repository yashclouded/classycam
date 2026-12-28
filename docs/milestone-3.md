# ClassyCam 0.3

[Install the debug APK](../artifacts/ClassyCam-0.3-debug.apk) · [Version 0.2 versus 0.3](../artifacts/ClassyCam-0.3-comparison.jpg) · [All eight looks](../artifacts/ClassyCam-0.3-contact-sheet.jpg)

[Landscape controls](../artifacts/ClassyCam-0.3-landscape.png) · [Camera picker](../artifacts/ClassyCam-0.3-cameras.png) · [Gallery preview](../artifacts/ClassyCam-0.3-gallery.png)

This personal feedback build opens in landscape on Amber. It uses the same app ID and signing certificate as [version 0.2](milestone-2.md). Install over the previous build. Android 8.0 and OpenGL ES 3.0 are the minimum targets. Photos save as JPEGs in **Pictures/ClassyCam** on Android 10 and later. Android 8–9 use the system photo collection and request legacy storage permission.

## Taking a photo

* Hold the phone horizontally in either direction. Tap **Rotate** for portrait and again to return to landscape. The camera keeps the current look and slider values through rotation.
* Tap the miniature camera to see all eight choices. Use the arrows to go directly to the next or previous look. Press the orange shutter to shoot.
* Open **Tune** to adjust the live image and tap **Done** to return to the selector. **Intensity** remembers a value for each look during the session. **Face glow** starts at 40 and applies across looks. Set it to 0 to disable detection. The date and framing switches operate independently of intensity.
* Tap the **mm / ×** readout to alternate between the preset and native framing. The camera estimates the 35 mm equivalent from the active sensor size, lens focal length and 4:3 viewport. It uses CameraX zoom first, then a matching center crop in both renderers if needed. A wider target stops at native 1×. Missing lens data leaves framing unchanged.
* Tap the viewfinder to focus. The flash cycles through off, on and auto where available. Selecting Party turns flash on and switching to a different preset turns it off. The timer cycles through off, 3 seconds and 10 seconds. Press the shutter again to cancel a countdown. **FLIP** switches cameras and mirrors selfies.
* Tap **DATE** to toggle the stamp. **Menu** opens date order, time, custom date, grain and camera status. A custom date changes only the printed digits.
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

## Checks on 26 December 2026

On a temporary Android 15 arm64 emulator, the debug build and seven instrumentation tests passed. The packaged APK verified with signature scheme v2 and the emulator accepted the update over 0.2. Lint reported 0 errors, 15 warnings and 2 hints, covering versions, optional Kotlin extensions, backup configuration and orientation.

* Launched in landscape, switched between both landscape directions and portrait, and tested the compact controls at 535 dpi. Checked camera selection, Tune, native framing and gallery export. The [landscape screenshot](../artifacts/ClassyCam-0.3-landscape.png) and [saved JPEG](../artifacts/ClassyCam-0.3-capture.jpg) show separate frames with Amber at native 1×. A gallery save created a 2744 × 1837 copy and the original retained its SHA-256. MediaStore also published rear landscape and portrait captures and a front landscape capture.
* The eight looks produced distinct tones on a three-patch chart. At intensity zero all eight reproduced that input exactly with the stamp disabled. With identical inputs and noise off, mean absolute preview versus still error before JPEG compression was 0.00011 per channel on a 0–255 scale on a stamped 640 × 480 ramp at 1.43×. The 34,155 channels lifted by at least five levels on the portrait matched exactly.
* The glow control left all three [Galaxy F54 scenes](contact-sources.json) unchanged. On the [four portrait inputs](face-sources.json) the model found one, two, one and four faces respectively. Side profiles and small or partially obscured faces can be missed.

The two-version comparison uses the same sources, preset, framing and intensity in each pair. Both builds rendered the samples on Android. The all-camera sheet includes ungraded originals. The valley and sunset use the 23 mm EXIF value to simulate the crop. The portrait retains its original framing. The styled images use intensity 100 and glow 40. Photo credits and license links are in the source manifests. These files are separate from the APK.

**Unverified on the Galaxy F54** are the new build, actual focal-length matching, physical flash, vendor processing, moving-face stability, sustained 1080p at 30 fps and saves within two seconds. [Android 16 on larger displays](https://developer.android.com/about/versions/16/behavior-changes-16) can ignore orientation requests. Android 8–9, permission denial and full storage were not retested in 0.3. Model fitting and release work await feedback.

## Rebuild and check

Use JDK 21, Android SDK 36 and the Gradle wrapper. Set ANDROID_HOME to the SDK directory. Initial dependency resolution needs a network connection on the build machine.

```sh
./gradlew assembleDebug assembleDebugAndroidTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w dev.classycam.test/androidx.test.runner.AndroidJUnitRunner
```

For the two optional photo tests, put the three camera originals followed by the four portraits in manifest order under `/sdcard/Android/data/dev.classycam/files/`, named `input1.jpg` through `input7.jpg`. Add `-e contact true` before the runner name. The test writes 57 JPEGs into the adjacent `comparisons/` directory.
