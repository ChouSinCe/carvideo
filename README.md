# CarVideo

Plays videos stored on your phone on the **Android Auto** car screen.

## How it works
- Registers with Android Auto as a navigation-category app, the only kind that gets a drawing surface.
- That surface becomes a virtual display showing a Media3 player, with correct aspect ratio. Sound goes through the car speakers as media.
- Car-screen buttons: **Videos** (your chosen folder or a YouTube chart), **Play/Pause**, **Next**, **Shuffle On/Off**; side icons: **Previous**, **-10s**, **+10s**.
- Auto-play: all videos in the chosen folder form one playlist; when a video ends the next one starts, looping at the end.
- Shuffle: random order, setting remembered.
- YouTube charts: **Videos** → English hits / Chinese hits / K-pop hits streams YouTube chart playlists in the official embedded player (quality adapts to connection speed; YouTube's ads play as normal, tap Skip Ad on the car screen). Playlists can be changed in the phone app.
- Resume: remembers the last video and position; on the next connection it continues there and starts playing by itself.

## Build
Push to GitHub. The **Build APK** action produces `CarVideo-apk` (app-debug.apk) under Actions → latest run → Artifacts.

## Install
1. Install the APK on the phone (allow "install unknown apps" for your browser/file manager).
2. Open CarVideo on the phone and tap **Choose video folder** (e.g. a "Kids videos" folder). Only videos in that folder and its subfolders are shown.
3. Android Auto settings → tap **Version** ~10 times → ⋮ → **Developer settings** → enable **Unknown sources**.
4. Connect to the car. CarVideo appears in the launcher (or add it via **Customise launcher**).

## Notes
- The APK is debug-signed with a key that changes on each CI build. Uninstall the old version before installing a new build.
- Android Auto updates may change behaviour for sideloaded apps.
