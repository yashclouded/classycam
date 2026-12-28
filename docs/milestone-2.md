# ClassyCam 0.2

[Install the debug APK](../artifacts/ClassyCam-M2-debug.apk) · [Compare all eight looks](../artifacts/ClassyCam-M2-contact-sheet.jpg) · [Compare Face glow](../artifacts/ClassyCam-M2-face-glow.jpg)

This personal feedback build combines milestone 2 with the face and zoom features requested after [version 0.1](milestone-1.md). It uses the same app ID and signing certificate. Install over the previous build. Android 8.0 and OpenGL ES 3.0 are the minimum targets. Photos save as JPEGs in **Pictures/ClassyCam** on Android 10 and later. Android 8–9 use the system photo collection and request legacy storage permission.

## Taking a photo

* Swipe the row below the viewfinder for all eight looks. **Intensity** remembers a value for each look during the session. **Face glow** starts at 40 and applies across looks. Set it to 0 to disable detection. The date and framing switches operate independently of intensity.
* Tap the **mm / ×** readout to alternate between the preset and native framing. The camera estimates the 35 mm equivalent from the active sensor size, lens focal length and 4:3 viewport. It uses CameraX zoom first, then a matching center crop in both renderers if needed. A wider target stops at native 1×. Missing lens data leaves framing unchanged.
* Tap the viewfinder to focus. The flash cycles through off, on and auto where available. Selecting Party turns flash on and switching to a different preset turns it off. The timer cycles through off, 3 seconds and 10 seconds. Press the shutter again to cancel a countdown. **FLIP** switches cameras and mirrors selfies.
* Tap **DATE** to toggle the stamp. The top-right settings button opens date order, time, custom date, grain and camera status. A custom date changes only the printed digits.
* The picture icon opens the system [photo picker](https://developer.android.com/training/data-storage/shared/photopicker). Gallery photos keep their framing. **Save copy** writes a separate JPEG with the current settings and stamp. **Close** returns to the camera.

| Look | Target | Pixel budget | Character |
|---|---:|---:|---|
| Five | 33 mm | 8 MP | Original warm grade, crisp shadows |
| Six | 29 mm | 8 MP | Cleaner daylight, less grain |
| Amber | 35 mm | 5 MP | Golden highlights, rich reds |
| Silver | 38 mm | 5 MP | Cooler blues, sharper edges |
| Party | 28 mm | 5 MP | Flash, hard highlights, darker edges |
| Glow | 32 mm | 8 MP | Strongest portrait lift, soft bloom, low grain |
| Midnight | 29 mm | 8 MP | Lifted blacks and stronger low-light noise |
| Throwback | 31 mm | 5 MP | Faded blacks, light leaks and grain |

## Processing and privacy

All looks are hand-tuned. Edit the [JSON presets](../app/src/main/assets) and rebuild to adjust them. Each builds a 33³ RGB table. The [color pass](../app/src/main/assets/grade.frag) and [finishing pass](../app/src/main/assets/finish.frag) run on the GPU in both paths. Small inputs retain their resolution. After color and face lighting come bloom, vignette, fringing, optional leaks, shadow-weighted luminance and chroma noise, mild sharpening and the [DSEG](../app/src/main/assets/DSEG-LICENSE.txt) stamp. The final JPEG uses quality 90.

[MediaPipe Face Landmarker](https://developers.google.com/edge/mediapipe/solutions/vision/face_landmarker) runs locally on a reduced, ungraded frame up to 512 pixels long. The app scans overlapping crops to find smaller faces in groups and merges duplicate detections. It handles up to 12 faces. A feathered inset contour avoids the hairline and masks out eyebrows, eyes and lips. The preview blends the current mask with the previous one and discards missed detections. Still capture detects afresh. The shader lifts linear RGB together, protects highlights and adds faint bloom. At full intensity and glow 40 the peak lift is about 0.20 EV on Five and 0.22 EV on Glow. Glow reaches 0.35 EV at 100. There is no geometry change or skin smoothing.

The APK includes the [float16 model bundle, revision 1](https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task) with SHA-256 `64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff`. See the [model card](https://huggingface.co/litert-community/MediaPipe-FaceLandmarker), [MediaPipe license](https://github.com/google-ai-edge/mediapipe/blob/master/LICENSE) and [research and look cards](research.md). No network permissions or statistics transport services are enabled. MediaPipe can log a missing transport backend locally. Gallery backup settings belong to the device.

## Checks on 26 December 2026

Used a temporary Android 15 arm64 emulator. The debug build and all six instrumentation tests passed, including the optional comparisons. Lint reported 0 errors, 13 warnings and 2 hints. The warnings concern dependency versions, backup configuration and Kotlin extensions. APK signature scheme v2 verified. The emulator accepted an upgrade from 0.1.

* Visually checked the [live preview](../artifacts/ClassyCam-M2-preview.png) and [saved photo](../artifacts/ClassyCam-M2-capture.jpg). Checked both lenses, landscape and portrait captures, native framing, several preset zoom changes, intensity, grain, glow and gallery export. MediaStore published the JPEGs. A gallery original retained its SHA-256 after saving a 3455 × 2313 copy.
* The fixed-zoom rear camera used the shader crop. The front camera applied CameraX zoom, including 1.41× for Silver. The virtual cameras reported noise reduction, edge enhancement, effects and scene HDR off.
* With identical inputs and noise off, the mean absolute preview versus still error before JPEG encoding was 0.00015 per channel on a 0–255 scale for a stamped 640 × 480 ramp at 1.43×. On the portrait, 33,339 channel values increased by at least five levels with maximum glow. Mean error between preview and still across those values was 0.0.
* The three [Galaxy F54 samples](contact-sources.json) stayed pixel-identical when only glow changed. In the [four portrait tests](face-sources.json) the detector found one face, two foreground faces in snow, one of two backlit subjects and all four indoor musicians. A side profile and small or occluded background faces were missed. The tests are visual examples across skin tones and lighting, without a calibrated skin-color reference.

The eight-look sheet uses the valley JPEG's 23 mm EXIF value to simulate each crop. The portrait below it keeps its original framing. The before images have intensity zero and no date. The after images use intensity 100, glow 40 and a fixed stamp. Existing JPEGs cannot demonstrate hardware flash. The glow sheet compares matching crops from the Glow preset with noise and date off. Original files, credits and license links are recorded in the manifests. The examples are separate from the APK.

**Unverified on the Galaxy F54** are installation of this build, exact focal-length matching, physical flash, vendor retouching and HDR, camera preview versus actual capture, moving-face stability, sustained 1080p at 30 fps and saves within two seconds. Android 8–9, denied permission and full storage were not retested in 0.2. Model fitting and release work await feedback.

## Rebuild and check

Use JDK 21, Android SDK 36 and the Gradle wrapper. Set ANDROID_HOME to the SDK directory. Initial dependency resolution needs a network connection on the build machine.

```sh
./gradlew assembleDebug assembleDebugAndroidTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w dev.classycam.test/androidx.test.runner.AndroidJUnitRunner
```

For the two optional photo tests, put the three camera originals followed by the four portraits in manifest order under `/sdcard/Android/data/dev.classycam/files/`, named `input1.jpg` through `input7.jpg`. Add `-e contact true` before the runner name. The test writes 39 JPEGs into the adjacent `comparisons/` directory.
