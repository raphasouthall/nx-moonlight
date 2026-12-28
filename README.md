# NX Moonlight

An Android app that streams games from a PC running Sunshine, drawn as a handheld console, for a folding phone first. This is a test version: it may break.

It is a modified version of two projects, and it is not made or endorsed by either:

- [NX Redux Mobile](https://github.com/nx-redux/nx-mobile) by the NX Redux project: the pages, the controller skins, the controls.
- [Moonlight for Android](https://github.com/moonlight-stream/moonlight-android) by Cameron Gutman and the Moonlight contributors: the streaming engine (`moonlight/`, see `moonlight/UPSTREAM.md`).

This branch, `moonlight-only`, holds the source of the versions from 1.0.0 on. The versions up to 0.1.11, which were NX Redux Mobile with Moonlight inside, are on `main`.

## What was changed

1.2.0, December 2026:

- the resolution list names a fold's two screens, how the phone is held, and whether the controller skin is there, with the size for each; the choice is stored as that place, and the app measures each screen when it is on it
- a stream in the skin on the front screen, and on the inner screen held sideways, has no empty band under the picture
- with HDR on, the View tab shows a part of the picture in its right brightness (it was far too dark); Android 14 or newer
- a stream's Menu tab says where HDR stands: the setting, the PC, the video and the screen

1.1.0, December 2026:

- the trackpad fills its panel;
- settings are chosen from a list or on a slider;
- a View tab shows a chosen part of the streamed picture, live, below the whole one;
- PC list says when the phone did not split the window.

1.0.0, December 2026, from NX Redux Mobile's commit `868e6b78` of 27 December 2026:

- a new app, `moonlightApp/`, with streaming only: no emulators, no ROM pages;
- Moonlight's engine, trimmed, with a panel for trackpad, keys and menu below the picture;
- its own settings and licences pages in NX Redux's design (`shared/.../ui/Moonlight*.kt`);
- a crescent instead of the NX logo, and the phone's own font instead of MiSans.

Left out of this branch because the app does not use it: the emulator cores and their runner, NX Redux's own app, its tests, and its pictures of consoles and layouts. Those pictures' names are still in the code, so each is an empty file here.

## Build

You need JDK 21 and the Android SDK with platform 37, NDK 29.0.14206865 and `sdk.dir` in `local.properties` (or `ANDROID_HOME`). There are no submodules: the source archive of a release is complete.

```
./gradlew :moonlightApp:assembleRelease
```

The APK is in `moonlightApp/build/outputs/apk/release/`. It is signed with your own Android debug key, so it does not install over a released one.

## Licence

GNU General Public License, version 3: `LICENSE`. Third parties: `LICENSES/`, `THIRD_PARTY_ART.md` and `moonlightApp/licences/`; the app shows them under Settings, Licences.
