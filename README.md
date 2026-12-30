# ClassyCam 0.6

[Install the universal APK](https://github.com/yashclouded/classycam/releases/download/v0.6/ClassyCam-0.6-release.apk) · [Night and flash comparisons](artifacts/ClassyCam-0.6-night.jpg) · [All eight looks](artifacts/ClassyCam-0.6-contact-sheet.jpg) · [Video controls](artifacts/ClassyCam-0.6-video.png) · [Compact layout](artifacts/ClassyCam-0.6-compact.png)

Install this personal update over [0.5](docs/milestone-5.md). ClassyCam opens in landscape on Amber. All eight looks, face glow, date stamp and gallery editing stay offline.

## Shooting at night

* **Night assist** starts on. Use **Menu → Night assist** to compare with the original processing. Try **Midnight** for streetlights and **Party** for a close flash portrait. Party switches the flash on when selected in photo mode. For a softer effect, choose **Glow** and enable the flash yourself.
* The app meters shadows and overall brightness. It lifts dark detail, limits extra color noise, grain and sharpening, and keeps deep blacks. Bright color channels limit the lift so signs and stage lights retain more of their original color. The detector gets a brighter copy in low light. Face glow still respects the slider and the 0.35 EV cap.
* With flash, the grade reduces bloom and rolls off highlights before the color table. **Auto** responds to the camera reporting a fired flash for that exposure. **On** previews the flash grade, though the actual burst changes the lighting. On selfie cameras without a flash unit, **Screen** uses the [display as a light](https://developer.android.com/reference/androidx/camera/view/ScreenFlashView). Gallery imports use the flash-fired bit when the photo has EXIF.
* This is single-frame, hand-tuned processing. It cannot recover detail the sensor already clipped or freeze subject motion. The eight base color tables and the local face model are unchanged. A learned replacement still needs paired photographs and a blind-test win. Night assist stays off in the existing color trial and calibration benchmark to keep their comparisons consistent.

## Zoom and video

* Pinch the viewfinder, or tap **− W** to widen and **T +** to move closer in 0.25× steps. Tap the zoom readout to return to the preset framing. Changing the lens or the look clears the manual zoom. Switching between photo and video keeps it.
* The range starts at the camera's reported minimum and extends to 8×. Values below 1× require camera support. ClassyCam uses [camera zoom](https://developer.android.com/reference/androidx/camera/core/CameraControl) first, then a centered digital crop above the device limit. Digital zoom sacrifices detail.
* Tap **Video**, choose a look, then press the red shutter to start and the square to stop. You can zoom, tap to focus and toggle **Light** during a clip where the camera supports a torch. Choose the camera, orientation, look, stamp and sound before starting. Back or leaving the app stops the recording.
* **Mic off** is the initial setting. Tap it to enable audio and request microphone access. Permission denial leaves silent recording available. There is no background recorder.
* Android 10+ saves JPEGs to **Pictures/ClassyCam** and MP4s to **Movies/ClassyCam**. Android 8–9 use the system media collections and require legacy storage access. Gallery editing accepts stills.
* The [CameraX recorder](https://developer.android.com/media/camera/camerax/video-capture) requests HD, or SD on low-memory devices and on compatibility retry. The actual size depends on camera support and the 4:3 or 3:4 crop. A [shared camera effect](https://developer.android.com/reference/androidx/camera/core/CameraEffect) renders the preview and recording together, including the stamp. Photo mode and video mode each bind only the preview and their own capture output.

## Device compatibility

* Requires Android 8.0 or later, a camera and OpenGL ES 3.0. One APK contains native libraries for ARM64, ARMv7, x86 and x86-64. The app needs no network permission.
* The camera starts on the rear lens where available. If a phone only exposes a front camera it opens that camera and mirrors selfies. The switch is disabled unless both directions exist. Missing focal-length data leaves native framing in place.
* CameraX negotiates resolution. Normal photo mode targets are a 1440 × 1080 preview and up to 8 MP stills. Devices flagged as low RAM, or reporting a memory class of 128 MB or less, request a 960 × 720 preview and up to 2048 × 1536 stills. Gallery decoding uses a matching pixel budget. Smaller GPU texture and offscreen surface limits can lower the output size further.
* When the viewfinder is at most 640 pixels on its long edge, the app requests a 640 × 480 preview. This size choice leaves photo resolution alone.
* If camera configuration or preview setup fails, ClassyCam retries once with reduced resolution, native framing and the vendor's processing defaults. **Menu** identifies this mode. Older drivers that cannot sample the camera in a GLSL ES 3 shader use an extra GPU pass before the normal grade. Actual flash, manual processing controls and stream sizes vary by phone.
* Open **Menu** after a few seconds of preview. The resolution and fps line measures distinct camera frames submitted to the preview surface over about two seconds. It does not measure the display refresh rate. After taking a photo the same line shows the last successful capture duration, from requesting the shot through publishing the JPEGs. The timer countdown is excluded.

## Try the color test

Open **Menu → Color test** on Amber. Choose A, B or Tie for each of 30 shots. Tap either image for 2×, drag to inspect a face or shadow, then tap to swap views. Tap **Show both** to vote. Leave at any time and reopen the test on the same camera to resume. The final screen shows your preferences and median render times. Keep a screenshot for feedback. Results stay on the phone.

* **Adaptive color** adjusts tone, warmth and green casts as the light changes. It applies to photos, videos and gallery imports. This is a hand-tuned experiment. All eight original looks remain the default.
* **Save original JPEG** writes a second photo ending in `_source.jpg` with camera metadata, before ClassyCam styling, selfie mirroring and software cropping. This can show areas outside the finder and uses extra gallery space. Gallery imports never create this extra file.
* The [calibration notes](docs/calibration/README.md) cover the offline comparison, the limits of unpaired data and how to capture and evaluate matched photographs.

## Taking a photo

* Hold the phone horizontally in either direction. Tap **Rotate** for portrait and again to return to landscape. The camera keeps the current look and slider values through rotation.
* Tap the miniature camera to see all eight choices. Use the arrows to go directly to the next or previous look. Press the orange shutter to shoot.
* Open **Tune** to adjust the live image and tap **Done** to return to the selector. **Intensity** remembers a value for each look during the session. **Face glow** starts at 40 and applies across looks. Set it to 0 to disable detection. The date and framing switches operate independently of intensity.
* Tap the **mm / ×** readout to alternate between the preset and native framing. The camera estimates the 35 mm equivalent from the active sensor size, lens focal length and 4:3 viewport. It uses CameraX zoom first, then a matching center crop in both renderers if needed. Preset framing bottoms out at 1×. Manual zoom also works when the lens data is missing.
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

## Photo booth

Photo booth is available in [builds from source](#personal-release-and-rebuilding). The linked 0.6 APK predates this feature.

In **Photo** mode, open **Menu → Start booth** for a four-shot grid. The countdown starts immediately and runs for three seconds before each shot. Use **Options** to choose from 15 layouts with two to nine shots and set the countdown from 1 to 10 seconds. The regular shutter timer stays independent.

The camera saves each photo with your current look and makes a separate sepia print. Each cell crops from the center, so keep faces near the middle. **DATE** stamps the photo and its cropped cell separately. **Save original JPEG** adds one source file per shot.

During a countdown, tap **Cancel**, press the shutter, or use Back to stop. Leaving the app also stops the sequence. Completed photos stay in your gallery. Only a complete set produces a print.

## Processing and privacy

All looks are hand-tuned. Edit the [JSON presets](app/src/main/assets) and rebuild to adjust them. Each builds a 33³ RGB table. The red, green and blue arrays specify nine output levels for evenly spaced input luminances, in 8-bit units. Values above 255 let Party clip highlights early. Foliage and sky control the RGB shifts for green and blue subjects. Warm protection reduces color casts on muted orange tones, including skin. This adjustment is part of the grade. Face glow remains independent. Bloom samples two radii and halation adds a warm fringe to the darker side of bright edges. The [color pass](app/src/main/assets/grade.frag) and [finishing pass](app/src/main/assets/finish.frag) run on the GPU for preview, photos, gallery and video. Small inputs retain their resolution. After color and face lighting come bloom, vignette, fringing, optional leaks, shadow-weighted luminance and chroma noise, mild sharpening and the [DSEG](app/src/main/assets/DSEG-LICENSE.txt) stamp. The final JPEG uses quality 90.

[MediaPipe Face Landmarker](https://developers.google.com/edge/mediapipe/solutions/vision/face_landmarker) runs locally on a reduced, ungraded frame up to 512 pixels long. The app scans overlapping crops to find smaller faces in groups and merges duplicate detections. It handles up to 12 faces. A feathered inset contour avoids the hairline and masks out eyebrows, eyes and lips. The preview blends the current mask with the previous one and discards missed detections. Still capture detects afresh. The shader lifts linear RGB together, protects highlights and adds faint bloom. At full intensity and glow 40 the peak lift is about 0.20 EV on Five and 0.22 EV on Glow. Glow reaches 0.35 EV at 100. Night assist can increase the lift in dark faces up to the same cap. There is no geometry change or skin smoothing.

The APK includes the [float16 model bundle, revision 1](https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task) with SHA-256 `64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff`. See the [model card](https://huggingface.co/litert-community/MediaPipe-FaceLandmarker), [MediaPipe license](https://github.com/google-ai-edge/mediapipe/blob/master/LICENSE) and [research and look cards](docs/research.md). No network permissions or statistics transport services are enabled. MediaPipe can log a missing transport backend locally. Gallery backup settings belong to the device.

## Verification

The Photo booth build passed all 17 Android tests on an Android 15 ARM64 emulator, including the optional photo and calibration tests. The booth test checks frame order, date placement and saved JPEG dimensions for all 15 layouts. Camera checks covered Grid at 3 seconds, Nine-up at 1 second and Pair at 10 seconds, plus cancellation and saving original JPEGs.

### 0.6 release

The Android 15 ARM64 emulator with host graphics passed all 16 instrumentation tests, including the optional photo and calibration sets. Debug lint reported 0 errors, 16 warnings and 2 hints. All three offline Python calibration tests passed. Preview versus still tests with rotation, mirroring and the legacy sampler had mean errors below 0.01 on a 0–255 scale. Nine of twelve calibration PNGs matched 0.5 byte for byte. In each of the other three, one channel of one pixel changed by one level.

### Night and flash

The [night sheet](artifacts/ClassyCam-0.6-night.jpg) uses four existing test images, each processed with identical framing, intensity 100, grain on, face glow 40 and no new date stamp. Columns show the source, then the same look with Night assist off and on. Flash flags come from the original EXIF recorded in the [source manifest](app/src/main/assets/trial/credits.json). The first row is a flash-lit outdoor portrait in shade. The two F54 examples are existing photos.

Measurements below use decoded JPEGs resized to 320 pixels wide. Shadow and highlight groups use the same source pixels on each side. Brightness is 0.2126 R + 0.7152 G + 0.0722 B in encoded 8-bit RGB. Near clipping counts pixels with any channel at least 250.

| Scene and measurement | Off | On |
|---|---:|---:|
| Party, flash portrait, near clipping | 2.08% | 0.01% |
| Amber, group photo, mean brightness where source is between 12 and 64 | 47.1 | 60.5 |
| Amber, F54 festival, mean brightness where source exceeds 195 | 230.8 | 230.8 |
| Midnight, F54 dusk, mean brightness where source is between 12 and 64 | 27.4 | 33.3 |

These are examples of the processing effects. The face detector found four faces in the dim group and one of two in the flash portrait. On a separate stage-light sample, near clipping rose from 12.31% to 13.27% with Midnight. Strongly colored lights can still saturate.

### Release checks

On the signed 0.6 build a 1.25× Amber photo saved in 371 ms. Selecting Party enabled flash and saved a portrait in 1258 ms on the virtual camera. All five test clips decoded end to end. These short recordings used an Android 15 emulator with simulated input. The audio check covered the track and timestamps only.

| Recording | Format | Frames | Duration | Audio |
|---|---|---:|---:|---|
| Rear, muted | 960 × 720 H.264 | 592 | 19.74 s | None |
| Rear, [pinch from 1.25× to 2.21×](artifacts/ClassyCam-0.6-zoom.mp4) | 960 × 720 H.264 | 261 | 8.70 s | AAC |
| Front, portrait, video light on | 720 × 960 H.264 | 166 | 5.59 s | AAC |
| Rear, microphone permission denied | 960 × 720 H.264 | 178 | 5.93 s | None |
| Rear, compact display, zoom out while recording | 960 × 720 H.264 | 144 | 5.22 s | None |

The linked sample keeps the recorded video stream with the emulator audio removed. The stamped dates stayed upright in landscape and portrait. In a separate debug check, going Home during recording finalized the clip and turned off the torch.

The first four clips preceded a layout adjustment to fit the wordmark on narrow screens. All 16 Android tests passed again on the debug build at 854 × 480. At that size the final signed APK recorded the fifth clip and saved a Party shot with flash enabled in 1294 ms. The gallery also saved two 1024 × 768 copies of the original flash portrait. The EXIF flash value was 9. Near clipping measured 2.081% with Night assist off and 0.007% with it on. The source file kept its original SHA-256 hash.

A temporary debug build forced the screen-flash fallback on a virtual front camera that normally advertises a flash unit. The display turned white and restored its brightness. The first selfie took 2871 ms to save, followed by 1935, 1910 and 1937 ms. That first shot missed the two-second target. The release uses the camera's actual capabilities.

The APK passed signature verification and [16 KB alignment](https://developer.android.com/guide/practices/page-sizes) checks for the archive and all 16 native libraries. It uses the same certificate as 0.5 and contains no internet permission.

**Still unverified** are physical phones including the Galaxy F54, real flash and torch exposure, audio quality and lip sync, Android 8–9 storage, sustained recording under heat or low storage, and 1080p at 30 fps or consistent sub-two-second shutter times on hardware.

### Photo sources

The night sheet uses [Friendly discussion by Joe Zachs](https://commons.wikimedia.org/wiki/File:Friendly_discussion.jpg) under [CC BY 2.0](https://creativecommons.org/licenses/by/2.0/), [Lima e Ruy and friends selfie by Tonnyking Lima](https://commons.wikimedia.org/wiki/File:Lima_e_Ruy_and_friends_selfie_20180526.jpg) and a crop of [Puri Ratha Jatra by Liman Chandrakar](https://commons.wikimedia.org/wiki/File:Puri_Ratha_Jatra_2024_02.jpg) under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), and [Enchanted me by Gyany4273](https://commons.wikimedia.org/wiki/File:Enchanted_me.jpg) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The resized and graded images retain their respective licenses.

The [comparison sheet](artifacts/ClassyCam-0.6-contact-sheet.jpg) shows the original and all eight looks at intensity 100 with face glow at 40. [Main Kullu valley by Himalayanvision](docs/contact-sources.json) uses simulated lens framing. The [public-domain portrait by Maria Lohmeyer](docs/face-sources.json) retains its original framing.

The included [30 test photographs](app/src/main/assets/trial/credits.json) have individual author, source, EXIF and license records. They are separate from the calibration fit. See the [0.4 calibration notes](docs/calibration/README.md) for results and limitations.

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

For the optional contact tests, put the three camera originals followed by the four portraits in manifest order under `/sdcard/Android/data/dev.classycam/files/`, named `input1.jpg` through `input7.jpg`. Add `-e contact true` before the runner name. The test writes 71 JPEGs to `comparisons/` and 12 additional JPEGs to `night/` using six bundled samples with Night assist off and on.

The separate [histogram benchmark](docs/calibration/README.md) needs the four RGB tables and the `-e benchmark true` instrumentation argument.
