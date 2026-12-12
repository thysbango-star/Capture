# Capture

Rovian's Photos and Photo AI app for Android: your albums, a photo editor, the Space's first AI tool (Lift subject), and **Frozen in Time**, your year in photos told like Spotify Wrapped.

Everything happens on the phone. Capture reads your library through MediaStore; nothing is uploaded.

## What's in 0.1

- **My Albums**: the phone's albums as cards, with filters (All, Recent, Videos, Pinned) and a heart to pin an album.
- **An album**: a carousel where the photo you're on, blurred, becomes the background; or a grid. The album's days sit underneath. Slide "Share now" to share a photo.
- **Viewer**: pinch to zoom, share, edit. Videos open in your video player.
- **Editor**: Brightness, Contrast, Saturation and Warmth on a ruler dial; Auto works out a starting point from the photo's own histogram; undo and redo. Saving writes a new copy to Pictures/Capture and leaves your original alone.
- **Lift subject** (the Space): cuts the subject out on the phone with ML Kit; save it as a PNG with a clear background.
- **Frozen in Time**: an intro in three pages, then the story: your count of photos, your busiest month, your biggest day, your longest run of days, the places your camera saved, your photo personality, your top moments, a receipt of how each number was counted, and a card to share. Tap to move on, hold to pause, swipe to go back.
- **Search** by album, month or year, and your **favourites**.

Every number in Frozen in Time is counted from your own photos on the phone. Nothing is compared with other people.

## Design

Capture follows the Rovian design pattern (the "Hey, Catherine" screens): a warm cream canvas, big light two-tone titles, pill chips, 48 dp round buttons, black pills for the main action, and Inter for type. See `app/src/main/java/com/rovian/capture/design/Rovian.kt`.

## Build

GitHub Actions builds the APK on every push and records a film of the screens to the `film` branch. A signed release needs a keystore at `signing/capture.jks` and the `CAPTURE_KEY_PASSWORD` secret.

Fonts: Inter (SIL Open Font License, `third_party/Inter-OFL.txt`).
