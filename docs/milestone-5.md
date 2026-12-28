# ClassyCam 0.5

[Install the universal APK](../artifacts/ClassyCam-0.5-release.apk) · [Before and after](../artifacts/ClassyCam-0.5-contact-sheet.jpg) · [Gallery](../artifacts/ClassyCam-0.5-gallery.png) · [Camera menu](../artifacts/ClassyCam-0.5-menu.png) · [Compact layout](../artifacts/ClassyCam-0.5-compact.png)

This personal release build opens in landscape on Amber. It keeps the [0.4 colors, blind test and votes](../docs/milestone-4.md). Adaptive color and additional source JPEGs remain optional. Install the update over your existing copy. Photos save as JPEGs in **Pictures/ClassyCam** on Android 10 and later. Android 8–9 use the system photo collection and request legacy storage permission.

## Device compatibility

* Requires Android 8.0 or later, a camera and OpenGL ES 3.0. One APK contains native libraries for ARM64, ARMv7, x86 and x86-64. The app needs no network permission.
* The camera starts on the rear lens where available. If a phone only exposes a front camera it opens that camera and mirrors selfies. The switch is disabled unless both directions exist. Missing focal-length data leaves native framing in place.
* Resolution is negotiated with CameraX. Normal targets are a 1440 × 1080 preview and up to 8 MP stills. Devices flagged as low RAM, or reporting a memory class of 128 MB or less, request a 960 × 720 preview and up to 2048 × 1536 stills. Gallery decoding uses a matching pixel budget. Smaller GPU texture and offscreen surface limits can lower the output size further.
* When the viewfinder is at most 640 pixels on its long edge, the app requests a 640 × 480 preview. This size choice leaves photo resolution alone.
* If camera configuration or preview setup fails, ClassyCam retries once with reduced resolution, native framing and the vendor's processing defaults. **Menu** identifies this mode. Older drivers that cannot sample the camera in a GLSL ES 3 shader use an extra GPU pass before the normal grade. Actual flash, manual processing controls and stream sizes vary by phone.
* Open **Menu** after a few seconds of preview. The resolution and fps line measures distinct camera frames submitted to the preview surface over about two seconds. It does not measure the display refresh rate. After taking a photo the same line shows the last successful capture duration, from requesting the shot through publishing the JPEGs. The timer countdown is excluded.

## Try the color test

Open **Menu → Color test** on Amber. Choose A, B or Tie for each of 30 shots. Tap either image for 2×, drag to inspect a face or shadow, then tap to swap views. Tap **Show both** to vote. Leave at any time and reopen the test on the same camera to resume. The final screen shows your preferences and median render times. Keep a screenshot for feedback. Results stay on the phone.

* **Adaptive color** adjusts tone, warmth and green casts as the light changes. It applies to preview, capture and gallery. This is a hand-tuned experiment. All eight original looks remain the default.
* **Save original JPEG** writes a second photo ending in `_source.jpg` with camera metadata, before ClassyCam styling, selfie mirroring and software cropping. This can show areas outside the finder and uses extra gallery space. Gallery imports never create this extra file.
* The [calibration notes](../docs/calibration/README.md) cover the offline comparison, the limits of unpaired data and how to capture and evaluate matched photographs.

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

The APK includes the [float16 model bundle, revision 1](https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task) with SHA-256 `64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff`. See the [model card](https://huggingface.co/litert-community/MediaPipe-FaceLandmarker), [MediaPipe license](https://github.com/google-ai-edge/mediapipe/blob/master/LICENSE) and [research and look cards](../docs/research.md). No network permissions or statistics transport services are enabled. MediaPipe can log a missing transport backend locally. Gallery backup settings belong to the device.

## Verification

All 14 Android instrumentation tests passed on both hardware-accelerated and software-rendered Android 15 ARM64 emulators with the optional photo datasets. The suite covers framing, mirroring, tone, glow, date placement, the color trial, resolution limits and a simulated write failure. That failure left no pending photo in MediaStore. Debug lint reported 0 errors, 16 warnings and 2 hints.

On the same hardware-accelerated emulator, 43 of 71 comparison JPEGs matched 0.4 byte for byte after the sampling correction. All 71 retained their dimensions. Mean absolute channel difference across all decoded images was 0.045 on a 0–255 scale. All 12 calibration PNGs matched 0.4 exactly.

On a 640 × 480 test ramp at 1.43× with noise off, mean absolute channel error between preview and still was 0.00011 on a 0–255 scale. Adaptive color measured 0.00010, or 0.13831 when forcing the older GPU sampling path. These compare two renders of identical input. Real camera streams can differ in exposure, sharpening or sensor crop.

### Release checks

On a 1280 × 720 emulator with a single rear camera and SwiftShader software graphics, the signed update from 0.4 kept camera access and resumed a scripted test vote at photo 2 of 30. Four Amber shots under each configuration gave the following results. Both saved 1856 × 1392 JPEGs.

| Software graphics run | Preview sample | Median save | Range |
|---|---|---:|---:|
| Before sizing the preview to the viewfinder | 1024 × 768 at 8–12 fps | 2750 ms | 1555–3666 ms |
| Delivered APK | 640 × 480 at 20–21 fps | 975 ms | 805–1550 ms |

The final renderer reads the exact pixel in the finishing pass and uses nearest sampling for unscaled, right-angle crops at intensity zero. That corrected a two-level color shift on a single red test pixel with SwiftShader. The side assignments in the resumed test stayed the same. Tiny sampling differences remain between graphics drivers.

Each run below used six Amber photos on an Android 15 ARM64 emulator with host graphics. Measurements include the first save in the session, default glow 40, grain and date on, and one JPEG per shutter press. The compact front-only tests preceded the changes to small preview selection and pixel sampling. The preview column shows short samples from the camera menu.

| Emulator and camera | Preview | JPEG | Median save | Range |
|---|---|---|---:|---:|
| 2400 × 1080, rear, delivered APK | 1280 × 960 at 30 fps | 1280 × 960 | 255 ms | 229–471 ms |
| 854 × 480, front only | 640 × 480 at 30 fps | 1920 × 1440 | 326 ms | 296–483 ms |
| 854 × 480, front only, after gallery | 640 × 480 at 25–29 fps | 1920 × 1440 | 548 ms | 347–1535 ms |

The larger emulator switched lenses, saved a 1440 × 1920 portrait, then returned to landscape with a 1440 × 1080 front preview sampled at 30 fps. The compact emulator opened its only camera. It also showed the permission screen after a denial in the debug build. An earlier debug capture on that emulator took 2.17 seconds while the host was under load.

To check face detection after shrinking, I saved the same [gallery portrait](../artifacts/ClassyCam-0.5-gallery.png) in Amber at glow 0 and 40. Mean RGB in a 230 × 240 face patch rose from 80.14 to 83.64 on a 0–255 scale. A sky patch stayed at 213.07. The [release rules](../app/proguard-rules.pro) preserve the message fields, native callbacks and logging stack frames that MediaPipe uses. Recheck this portrait after changing optimization or model dependencies.

All three offline calibration tests passed. The release APK passed signature and [16 KB alignment](https://developer.android.com/guide/practices/page-sizes) checks, including the load segments of all 16 native libraries.

**Still unverified** are physical phones including the F54, Android 8–9 storage, low-RAM and 16 KB hardware, actual flash, vendor processing, automatic recovery from a real camera driver failure, a physically full disk, and sustained 1080p at 30 fps or sub-two-second saves on a phone. The blind test and paired color measurements are pending.

### Photo sources

The [comparison sheet](../artifacts/ClassyCam-0.5-contact-sheet.jpg) shows the original and all eight looks at intensity 100 with face glow at 40. [Main Kullu valley by Himalayanvision](../docs/contact-sources.json) uses simulated lens framing. The [public-domain portrait by Maria Lohmeyer](../docs/face-sources.json) retains its original framing.

The included [30 test photographs](../app/src/main/assets/trial/credits.json) have individual author, source, EXIF and license records. They are separate from the calibration fit. See the [0.4 calibration notes](../docs/calibration/README.md) for results and limitations.

## Personal release and rebuilding

The release configuration enables [R8 and resource shrinking](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization). For this private update, the command below uses the existing local debug signing identity to preserve the installation, saved votes and photo access. The release app is non-debuggable. Protect the existing keystore. A different certificate will prevent installing over the old version. Use a dedicated [release signing key](https://developer.android.com/studio/publish/app-signing) before distributing publicly. Without the opt-in signing property the release output is unsigned.

Use JDK 21, Android SDK 36 and the Gradle wrapper. Set ANDROID_HOME to the SDK directory. Initial dependency resolution needs a network connection on the build machine.

```sh
./gradlew assembleRelease -PpersonalSigning=true
./gradlew assembleDebug assembleDebugAndroidTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w dev.classycam.test/androidx.test.runner.AndroidJUnitRunner
```

For the optional contact tests, put the three camera originals followed by the four portraits in manifest order under `/sdcard/Android/data/dev.classycam/files/`, named `input1.jpg` through `input7.jpg`. Add `-e contact true` before the runner name. The test writes 71 JPEGs into the adjacent `comparisons/` directory.

The separate [histogram benchmark](../docs/calibration/README.md) needs the four RGB tables and the `-e benchmark true` instrumentation argument.
