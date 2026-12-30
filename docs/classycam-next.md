# ClassyCam next: capture, cameras and memories

This development branch is based on `383cb67`, the photo-booth fixes on main. Existing camera modes, eight built-in looks, night assist, original-source saving and gallery import remain in place.

## What changed

- The camera deck and camera shelf use a quiet charcoal viewfinder, lighter editorial cards and locally bundled, attributed previews of the eight existing looks. Camera controls remain accessible in portrait and landscape.
- Memory rolls organize newly saved ClassyCam media with covers, names and membership. New captures, styled imports, booth prints and completed videos can be indexed without duplicating the media. Removing a roll or forgetting a memory never deletes the original from Android Photos. The library does not silently scan older photos.
- Personal cameras store a named reusable snapshot of the existing settings. Choose a base look, adjust actual available controls such as intensity and face glow, compare sample previews, then save and use the recipe. Older captured settings stay unchanged.
- Motion is an optional photo-mode toggle. While ready, a bounded silent H.264 preview buffer captures roughly 1.5 seconds before and after the shutter. The full-resolution styled JPEG and motion MP4 are placed in one Android-format `_MP.jpg`. A codec or capture failure falls back to a plain still; no microphone permission is required. A keyframe can extend the pre-roll slightly. The memory gallery can play the embedded clip.

## Build and check

With the project's normal Android SDK 36 and Java development environment, run:

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
```

On a connected Android device, run `./gradlew :app:connectedDebugAndroidTest`. The motion buffer, container, memory persistence and launch tests were added for this branch. A debug APK signed by a different key may not install over a personal release. Do not uninstall an existing app just to test it without backing up its local data; use a matching signing setup or separate test device.

### Physical-device acceptance

- Open the camera in both orientations; test all previous modes, flash, timer, gallery import, pinch zoom, focus and the booth's countdown and layouts.
- With Motion on, wait until ready. Wave before tapping the shutter and move again afterward. Tap and hold/play the motion in memories; verify both moments, correct front/rear orientation, and a sharp full-resolution still. Check the warmup, mode/lens/look switches, background interruption, and ordinary-still fallback. Check Android Photos recognition on devices that support Motion Photos.
- Create a roll, shoot several photos, choose a cover, add/remove a memory, and reopen the app. Verify original photos remain after deleting a roll and that saved camera recipes survive restart.
- Background while a video is preparing, and rotate while a save is underway: playback must not start in the background, and completed media must remain indexed.

The cloud environment did not have physical camera hardware. Host-side tests and source checks do not certify the real camera pipeline or on-device behavior.
