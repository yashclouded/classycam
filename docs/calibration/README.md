# Color comparison · 0.4

ClassyCam still uses the eight hand-tuned 0.3 presets. The test compares the current preset with a hand-tuned, scene-dependent adjustment. No learned color model has shipped.

## Results so far

There are **zero matched F54 and target-camera pairs**. The [three F54 files](../contact-sources.json) and [seven eligible target files](../references.json) are different scenes. Each comes from a different photographer. Per target we fit a histogram transfer with one F54 landscape and one device image. We reserved the second F54 file and used the third, a sunset, for Android rendering. We compared outputs with a second target photographer where available. An XMP check found `CIPhotoEffectFade` on the second iPhone 5 file. That image is excluded. Five has a fit but no eligible test image. There is no independent validation photographer for any target. These numbers only show how far the RGB distributions are apart. A dark church interior and a sunset can score similarly yet have completely different colors.

| Look | 0.3 | Adaptive | Histogram |
| --- | ---: | ---: | ---: |
| Five | — | — | — |
| Six | 60.90 | 54.73 | 72.82 |
| Amber | 47.66 | 46.83 | 41.36 |
| Silver | 57.79 | 48.25 | 72.59 |

The [raw report](unpaired.json) gives the photographer assignments. The score is the mean of the three one-dimensional Wasserstein distances in 8-bit channel values, using normalized cumulative histograms. Each comparison used the same input crop, full strength and identical lens effects, with glow, grain and date disabled. The histogram version of Amber scored closest here while putting a green cast on the sunset. None of these scores measures paired color accuracy, skin error or user preference.

* **Histogram transfer.** We match quantiles per sRGB channel on the fit images and sample the curves into four 33 × 33 × 33 tables. The files in this folder use RGB8 with red as the fastest axis. Only the instrumentation test loads them.
* **Smooth paired LUT.** The offline tool below runs on synthetic data. Real camera fits and paired ΔE2000 measurements require simultaneous images.
* **Adaptive color switch.** [SceneMeter](../../app/src/main/java/dev/classycam/SceneMeter.kt) estimates luminance, contrast, highlight fraction and color casts from a frame up to 64 pixels long. Unsaturated midtones carry the most weight in the cast estimate. In preview it samples at most once per 160 ms and smooths the signal. Stills meter afresh. A rapid lighting change can temporarily put preview and still out of step. The [grade shader](../../app/src/main/assets/grade.frag) adjusts midtones after the hand-tuned table, with reduced tint changes on warm colors. The intensity slider scales the combined adjustment.
* **Learned approaches.** The [image-adaptive LUT method](https://arxiv.org/abs/2009.14468) predicts weights for learned basis tables from a small input. The app's optional adjustment uses explicit rules. The sparse target sample leaves just one training photo per device. We have not trained a network, run an offline [CycleGAN](https://arxiv.org/abs/1703.10593) comparison or exported a LiteRT model. None of these experiments should replace a preset before photographer-disjoint testing and user preference results.

## Blind test on the phone

Choose a look, then open **Menu → Color test**. Thirty offline images each receive the same preset at full strength. Grain, face glow and the stamp are off. The only variable is the scene adjustment. Each version appears first 15 times, in shuffled order. Tap a photo for 2×, drag to a detail and tap again to swap grades at that position. Use **Show both** before voting. Ties count separately. Undo is available until the last vote. Closing the test stops rendering. Reopening it for the same preset resumes or shows the completed tally.

The [source list](../../app/src/main/assets/trial/credits.json) has 30 different photographers. Eleven frames are from Galaxy F54 phones, nine from other Samsung phones and ten from other cameras, including three more Android phones. No photographer overlaps the histogram fitting set. The blind test includes some previously reviewed demonstration images and some unpaired holdouts, so it is a preference exercise on mixed inputs. No claim of a fresh device-specific test set is made. The images came from Wikimedia Commons with their own reuse terms. We checked EXIF, additional metadata and previews, oriented the photographs, converted embedded profiles to sRGB, resized to a maximum of 1080 pixels on the long edge, stripped metadata and saved JPEG copies. Each photo and local grade retains its listed attribution and license. Consult the per-file links in **Credits** for reuse. Hidden camera processing may remain.

The median is wall time for an individual render including texture upload and readback on the test image. It excludes decoding the input, opening the renderer, live face detection, camera exposure and writing files. It cannot establish 1080p frame rate or shutter-to-save time. The result stays in app-private preferences. No account, telemetry, uploads or automatic preset changes.

## Collecting paired data

1. Use the rear camera, select the intended look and enable **Menu → Save original JPEG**. Each press saves the normal photo first and an extra file ending in `_source.jpg` with the same timestamp. The extra file contains camera processing and metadata, before ClassyCam's shader, mirror, software crop and date. It is a JPEG. Its edges can include more than the finder shows. System gallery backup may include both. Turn the switch off after collecting.
2. At the same moment, photograph the same scene on the target camera. Use a consistent viewpoint, align the frames and avoid movement. Collect 300–500 pairs per target across daylight, shade, fluorescent light, warm bulbs, night flash and consenting subjects with varied skin tones. Include some charts. Neither the styled companion nor a different device's unrelated photo is a valid target.
3. Work locally with one target model at a time. Check upright orientation, sRGB color, alignment and movement. Group by photographer, or by whole session for a single photographer. Put each group entirely into train, validation or test before fitting. Keep the blind test images out of training. Provide an optional black-and-white mask in upright source coordinates for skin-only measurement. Mark only confirmed skin with white, excluding hair, eyes and lips.

Example manifest structure, using illustrative file names and three different sessions.

```json
[
  {"group":"day-one","split":"train","source":"one_source.jpg","target":"one-camera.jpg"},
  {"group":"day-two","split":"validation","source":"two_source.jpg","target":"two-camera.jpg"},
  {"group":"day-three","split":"test","source":"three_source.jpg","target":"three-camera.jpg","skin":"three-skin.png"}
]
```

The [paired evaluator](../../tools/calibration/paired.py) estimates a homography with ORB correspondences and RANSAC. It rejects poorly supported fits and samples flat, unclipped areas near inliers. A global homography cannot correct motion, occlusion or strong parallax. Inspect and exclude such pairs before fitting. A smoothed residual over the identity table gives every pair equal total weight. Validation selects the smoothing width. It uses trilinear interpolation and reports mean [CIEDE2000](https://scikit-image.org/docs/stable/api/skimage.color.html#skimage.color.deltaE_ciede2000) over held-out pairs, averaging per-pair means. A missing skin score means no test patches were marked. The output is a candidate for offline review only.

## Reproduction

Use Python 3.12 in an isolated environment, starting at the project root. The command for pairs uses paths relative to the manifest. It refuses to overwrite an existing output.

```sh
python -m pip install -r tools/calibration/requirements.txt
python tools/calibration/test_calibration.py
python tools/calibration/paired.py /path/to/pairs.json /path/to/new-candidate.rgb
```

For the unpaired check put the 10 eligible originals from both linked manifests, skipping the record flagged `exclude`, in a local folder with their URL-decoded file names. Install the app and test APK as described in the [project README](../../README.md). Use the same emulator or phone for each rendering.

```sh
python tools/calibration/histogram.py originals tables
root=/sdcard/Android/data/dev.classycam/files
adb shell mkdir -p "$root"
adb push originals/Enchanted_me.jpg "$root/input3.jpg"
adb push tables/*.rgb "$root/"
adb shell am instrument -w -e benchmark true -e class 'dev.classycam.CalibrationTest#renderHeldOutSceneWhenSupplied' dev.classycam.test/androidx.test.runner.AndroidJUnitRunner
adb pull "$root/benchmark" benchmark
python tools/calibration/histogram.py originals tables --renders benchmark
```
