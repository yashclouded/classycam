# ClassyCam • camera and color notes

26 December 2026 • pre-build research for milestone 1

**Decision.** Start with Five. Use a fixed 33³ color table, a strength control and a separate date layer. There are zero paired shots from this app. Nothing here is a calibrated match to a device. In these notes, measurements describe individual files, reviews describe the reviewers' experience, and recipes are guesses. Proposed features and tests follow the product brief.

## Camera path

* **Version check.** [Google Maven metadata](https://dl.google.com/dl/android/maven2/androidx/camera/camera-core/maven-metadata.xml) dated 2026-12-16 lists 1.7.0 as the latest stable CameraX and 1.8.0-alpha01 as a preview. The [1.7.0 AAR](https://dl.google.com/dl/android/maven2/androidx/camera/camera-core/1.7.0/camera-core-1.7.0.aar) declares compile SDK ≥36 and AGP ≥8.9.1. Pin all camera artifacts together. See the [release history](https://developer.android.com/jetpack/androidx/releases/camera) and [Google's agent guide](https://github.com/android/skills/tree/main/camera/camerax).
* **Framing.** Bind Preview and ImageCapture together with one [SessionConfig](https://developer.android.com/reference/androidx/camera/core/SessionConfig) and [ViewPort](https://developer.android.com/reference/androidx/camera/core/ViewPort). Aim for 4:3, around 1440×1080 live and 3264×2448 for Five. Let hardware negotiate lower sizes. Use the [output transform](https://developer.android.com/reference/androidx/camera/core/SurfaceOutput) for the display and the still's [crop rectangle and rotation](https://developer.android.com/media/camera/camerax/transform-output) for export. Mirror the selfie scene on both paths before drawing the text.
* **Processing.** The [CameraEffect contract](https://developer.android.com/reference/androidx/camera/core/CameraEffect) excludes a surface effect targeting exactly PREVIEW | IMAGE_CAPTURE. Use a PREVIEW [SurfaceProcessor](https://developer.android.com/reference/androidx/camera/core/SurfaceProcessor) on an EGL thread. Keep the full-resolution [ImageCapture](https://developer.android.com/media/camera/camerax/take-photo) callback, upload its decoded pixels, and run the same GLES 3 fragment source off screen. Only the input sampler and coordinate transform should differ. This allows a real still and flash. A camera JPEG already passed through the ISP, so expect some difference from preview even at equal settings. Compare identical pixels separately from live captures.
* **Request versus result.** Use [Camera2Interop](https://developer.android.com/reference/androidx/camera/camera2/interop/Camera2Interop) and check [request keys and available modes](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics) per lens. Prefer noise reduction OFF, then MINIMAL, edge OFF and effect OFF. Leave AE, AF and AWB automatic. Request SDR, ordinary still JPEG and no [HDR or retouch extension](https://developer.android.com/media/camera/camerax/extensions-api). Compare [request](https://developer.android.com/reference/android/hardware/camera2/CaptureRequest) to [result](https://developer.android.com/reference/android/hardware/camera2/CaptureResult). Those keys cannot certify the absence of undisclosed vendor processing. The F54 needs an actual capture check.
* **Storage.** Use [MediaStore](https://developer.android.com/training/data-storage/shared/media) for JPEGs. On API 29+ insert with RELATIVE_PATH and IS_PENDING, publish after closing, remove incomplete entries on failure. On 26–28 request legacy write access. Use quality 90. No network, location or account required. Android 10+ needs no storage permission for these captures. Legacy write access on 26–28 can imply read access. For later imports use the [system picker](https://developer.android.com/training/data-storage/shared/photopicker).
* **Date.** [DSEG7 Classic](https://www.keshikan.net/fonts-e.html) is available under the SIL OFL 1.1. Bundle the [v0.46 font and license](https://github.com/keshikan/DSEG/releases/tag/v0.46). Design choice for every look is a glowing orange numeric date at lower right. Use local shutter time or the selected date. Keep it separate from LUT intensity.

## What to borrow from the experience

[Dazz's listing](https://apps.apple.com/hr/app/dazz-cam-vintage-camera/id1422471180) presents a choice of camera types. Its [developer replies](https://apps.apple.com/hr/app/dazz-cam-vintage-camera/id1422471180?platform=iphone&see-all=reviews) describe camera-specific timestamp controls. [1998 Cam](https://apps.apple.com/kz/app/1998-cam-vintage-camera/id1450480287) describes live effects, date/time, timer, autosave and library import. Design inference for ClassyCam — show a finished preview, keep the shutter prominent, make the date switch visible and save immediately. No decompilation, copied UI, artwork, LUT or proprietary recipe.

## Reference files

[Ars Technica's interviews](https://arstechnica.com/gadgets/2024/11/vintage-digicams-arent-just-a-fad-theyre-an-artistic-statement/) caution against attributing a palette to CCD alone. See also [sensor history](https://www.dpreview.com/articles/3812881860/tech-timeline-milestones-in-sensor-development/). Working hypothesis from the brief — emulate the combined JPEG tone and hue decisions, lens, direct flash, clipping and noise. Two cameras with the same readout technology need separate recipes.

Eight candidates selected via the [Commons category API](https://www.mediawiki.org/wiki/API:Categorymembers) and [image metadata API](https://www.mediawiki.org/wiki/API:Imageinfo). The [reference manifest](references.json) lists source pages, originals, authors, licenses and relevant EXIF in table order. The initial pass checked the model, ISO, dimensions, EXIF software, license and thumbnails. A 0.4 XMP recheck found an Apple Fade effect in the lake photo. It is flagged in the manifest and excluded below. Seven references remain. Hidden processing is still possible. See the [unpaired comparison](calibration/README.md) for the split.

Measured on a point-sampled 512×384 grid per original using ImageMagick `-sample 512x384! -depth 8 rgb:-`. Y′ is rounded 0.2126R + 0.7152G + 0.0722B in encoded bytes. Spread is median max(R,G,B) minus min(R,G,B) per pixel. Clip is percent with any channel at 255. These numbers include the scene and exposure. They cannot identify a response curve, skin bias, noise level or white point on their own.

| Camera / subject | ISO | Y′ p05 / p50 / p95 | Spread | Clip |
|---|---:|---:|---:|---:|
| 5 · red fungi | 100 | 11 / 83 / 190 | 10 | 7.40% |
| 6 · rail bridge | 32 | 19 / 140 / 185 | 22 | 0.19% |
| 6 · sacristy | 125 | 43 / 124 / 207 | 27 | 0.01% |
| IXUS · cathedral | 80 | 28 / 106 / 188 | 26 | 1.49% |
| IXUS · stone interior, flash | 250 | 47 / 71 / 98 | 25 | 0.13% |
| S210 · motocross | 64 | 60 / 135 / 182 | 69 | 0.72% |
| S210 · church choir | 800 | 17 / 137 / 253 | 26 | 5.77% |

**Evidence for the cards**

* **iPhone 5.** [DPReview](https://www.dpreview.com/reviews/1343713337/apple-iphone-5-review/) reports 8 MP, f/2.4, about 33 mm equivalent, crisp daylight and a loss of detail above ISO 1000. [DxOMark](https://www.dxomark.com/apple-iphone-5/) observed yellow in dim tungsten. The brief gives 31–33 mm. The retained file reports 33 mm, so use 33 for later framing. The fungi show why a global red boost risks clipping.
* **iPhone 6.** [DxOMark](https://www.dxomark.com/apple-iphone-6-retested-new-dxomark-mobile-protocol/) reports 8 MP, f/2.2 and good color. [HardwareZone](https://www.hardwarezone.com.sg/mobile/smartphones/feature-camera-showdown-apple-iphone-6-vs-sony-xperia-z3) and both files give 29 mm. Both files leave considerable luma headroom at p95.
* **Canon Digital IXUS 70.** [Canon's SD1000 / IXUS guide and specs](https://www.usa.canon.com/support/p/powershot-sd1000) describe a 7.1 MP CCD compact with built-in flash. The ISO 250 file records a fired flash and still has a very dark distant wall. Avoid a global exposure lift for a flash simulation.
* **Nikon Coolpix S210.** [Nikon](https://www.nikon.com/company/news/2008/0129_06/) specifies 8 MP and 38–114 mm equivalent. [DPReview](https://www.dpreview.com/reviews/1823281726/q408slimgroup/) describes its processing options. The blue-sky motocross scene has much greater channel spread than the high-ISO interior. Neither gives a neutral chart.

### Look cards • all recipes below are guesses

Noise bands are desired visual strength by ISO, not sensor measurements. Date patterns are our styling for the app. None of the eight references has visible burned-in digits. There is no controlled skin-tone evidence yet.

| Parameter | Five · 5 | Six · 6 | Amber · IXUS | Silver · S210 |
|---|---|---|---|---|
| White balance | mildly yellow | daylight neutral | warm gold | cool neutral |
| Tone | gentle S, slight black lift | open midtones, short shoulder | punchy mids, early shoulder | darker toe, bright whites |
| Saturation by hue | limit reds, shift green toward yellow, temper cyan | near neutral, preserve blues | rich red and orange, lower cyan | boost blue, moderate green, hold red |
| Shadow / highlight tint | faint cool / cream | neutral / faint warm | brown / yellow | steel / neutral |
| Skin | warm mids, hold red detail | neutral, preserve texture | guard orange highlights | keep warmth in red-orange |
| Sharpening | modest, small radius | crisp, sparse halos | medium | higher edges |
| Noise ≤100 / 101–400 / >400 | fine / visible shadows / coarse, soften >1000 | slight / fine / moderate | fine / mottled / coarse | fine / visible / chroma flecks |
| Vignette | very mild | minimal | mild | mild |
| Date | ’YY MM DD | ’YY MM DD | ’YY MM DD | ’YY MM DD |

## Next experiments, gated by the build order

* **Milestone 1 evidence.** The [three contact inputs](contact-sources.json) are CC BY 4.0 Galaxy F54 5G JPEGs. They report 23 mm equivalent. Use the same cropped or scaled input on both sides of each comparison, with only Five and the date enabled at right. These files are separate from the target samples. They cannot validate device speed, actual preview parity, color accuracy or faces.
* **Milestone 2.** Add the other seven JSON presets including Party, Glow, Midnight and Throwback. Per brief, keep spatial effects out of the color table. Target about 8 MP or 5 MP before grading. Order is color, reserved face stage, bloom/vignette/fringing, shadow-weighted luminance and low-light chroma noise, mild sharpening, date, JPEG.
* **Milestone 3.** For a 35 mm diagonal estimate use focal length × hypot(36,24) / active sensor diagonal from [CameraCharacteristics](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics). Account for aspect crop and lens switching. Check actual framing with a chart. 33/23 ≈ 1.43 and 29/23 ≈ 1.26 are sanity checks only. For [Face Landmarker](https://ai.google.dev/edge/mediapipe/solutions/vision/face_landmarker/android), bundle local assets, track multiple faces, smooth feathered masks over time and exclude eyes, lips and hair. Test linear RGB gains of 2^0.15 to 2^0.35 with gentle bloom, strength 40/100, zero change without detections. Test light, medium and dark skin in backlight and groups.
* **Milestone 4.** Aim for 300–500 simultaneous pairs per target with this app, fixed settings, lighting variety, people with consent and occasional charts. Separate photographers or whole sessions before alignment. Reject motion, clipping and misregistered or textured patches. Use only reliable flat regions. Supplement only with license-checked, EXIF-screened images. Exclude NC for commercial use. [DPED](https://people.ee.ethz.ch/~ihnatova/dped.html) used a 3GS, so use its [method](https://arxiv.org/abs/1704.02470) only.
* Compare a 33³ histogram transfer baseline, smooth paired LUT, and [Zeng et al.](https://arxiv.org/abs/2009.14468) small-image blending of learned tables on paired or unpaired data. The [repository license](https://github.com/HuiZeng/Image-Adaptive-3DLUT/blob/master/LICENSE) is Apache 2.0. Treat dataset and weight rights separately. Prefer independent interpolation over old native extensions. [CycleGAN](https://arxiv.org/abs/1703.10593) is an offline unpaired comparator only. Ship no generative image model. Compare held-out paired ΔE2000, separate skin errors, randomized blind preference on 30 images and phone speed. Retain hand tuning without enough evidence. If a network wins, use [LiteRT](https://ai.google.dev/edge/litert) with a static fallback.
* **Milestone 5 gates from the brief.** Measure ≥30 fps at 1080p and shutter to published JPEG ≤2 s on the F54. Compare noise-off preview and export at equal scale. Check rotation, mirroring, permissions and low storage on actual hardware before release.
