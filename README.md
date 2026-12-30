<p align="center">
  <img src="docs/images/hero.webp" alt="Natalic on three phones: the home screen, a game with the pink theme and the same game with a Manic EMU theme" />
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B-151515?style=for-the-badge&logo=android&logoColor=F06BA8" alt="Android 8.0 or newer" />
  <img src="https://img.shields.io/badge/Kotlin-Compose-151515?style=for-the-badge&logo=kotlin&logoColor=F06BA8" alt="Kotlin and Jetpack Compose" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-151515?style=for-the-badge" alt="GPL-3.0 license" /></a>
</p>

Natalic is a free and open source Nintendo DS emulator for Android. It pairs the [melonDS DS](https://github.com/JesseTG/melonds-ds) core with a launcher that puts your games first, and it opens the same theme files as Manic EMU and Delta on iOS.

> [!NOTE]
> Natalic is in early development. There is no public release yet, so you need to [build it yourself](#build). The interface is in Brazilian Portuguese only.

## Features

| Feature | What you get |
| --- | --- |
| **Real HD** | 3D graphics are rendered at 4x the original resolution, not upscaled with a filter. Needs OpenGL ES 3.2. |
| **Themes** | Imports `.manicskin` and `.deltaskin` files. Choose one for every game or for a single game, separately for portrait and landscape. |
| **Save states** | Keep as many as you want, each with a screenshot. Natalic also saves when you pause and picks up where you left off. |
| **Fast forward** | Up to 4x speed, from the menu or straight from the screen. |
| **Screen layouts** | Stacked, side by side, focus (one large screen) or touch screen only. |
| **Controllers** | Connect a gamepad and the on-screen buttons get out of the way. |
| **Private** | No ads, no account, no BIOS files needed. The app does not even ask for internet access. |

## Themes

Five themes come with the app: three pink ones made for Natalic and the two official DS themes from Manic EMU. There is also Natalic's own look, which takes its colors from the game.

<p align="center">
  <img src="docs/images/themes.webp" alt="The same game with the Natalic, Natalic Pink Forte and Manic EMU DS Standard themes" />
</p>

## While you play

The menu opens over the paused game, so you can switch themes and see the result right away. In landscape, the focus layout makes one screen large and keeps the other beside it.

<p align="center">
  <img src="docs/images/play.webp" alt="The in-game menu, the theme picker and the focus layout in landscape" />
</p>

## How it works

The game runs in its own process. If the emulator core crashes, your library stays open.

```mermaid
flowchart LR
    subgraph launcher["Launcher process"]
        UI["Home, library and settings"]
    end
    subgraph game["Game process"]
        Screen["Game screen, controls and themes"] --> LD["LibretroDroid<br/>video, audio and input"] --> Core["melonDS DS<br/>OpenGL ES 3.2"]
    end
    Files[("Games, saves<br/>and themes")]
    UI -->|opens a game| Screen
    UI <--> Files
    Screen <--> Files
```

### How your progress is protected

In-game saves are checked every 2 seconds. Every file is written to a temporary copy first and swapped in at the end, so an interruption never damages the previous one. When you open a game, Natalic picks the safest point to resume from:

```mermaid
flowchart LR
    Open(["Open a game"]) --> Exists{"Is there an<br/>automatic state?"}
    Exists -->|No| Save["Start from the in-game save"]
    Exists -->|Yes| Crash{"Did it crash the app<br/>last time?"}
    Crash -->|Yes| Keep["Keep it as a saved state"] --> Save
    Crash -->|No| Newer{"Is the in-game<br/>save newer?"}
    Newer -->|Yes| Keep
    Newer -->|No| Resume["Resume exactly where you stopped"]
```

## Build

You need JDK 17 and Android SDK 36.

```sh
git clone https://github.com/noirelab/Natalic.git
cd Natalic
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Then tap the plus button and pick a `.nds` file. Natalic does not include any games: use copies of your own cartridges or homebrew.

<details>
<summary><b>Tests, native libraries and running on a PC</b></summary>

<br/>

Run the tests and the linter:

```sh
./gradlew testDebugUnitTest lintDebug
```

The native libraries are already in the repository. To rebuild them from source, with the patches used here:

```sh
terceiros/libretrodroid/compilar.sh
terceiros/melondsds/compilar.sh
```

The repository only includes the core for phones (arm64-v8a). To open games in the Android emulator on a PC, put an x86_64 `libmelondsds.so` in `app/src/debug/jniLibs/x86_64`. Git ignores that folder, and the file only goes into debug builds.

SHA-256 of the core in `app/src/main/jniLibs/arm64-v8a`:

```
e9eb1618fb3b77c3506ea2f26cef3800c1c35e71f4f965d34cbeaa33e1d64631
```

</details>

## Roadmap

- [x] Nintendo DS games with save states and fast forward
- [x] 4x resolution on OpenGL ES 3.2
- [x] Manic EMU and Delta themes
- [ ] First public release
- [ ] Editor for Manic EMU FLEX themes
- [ ] Other consoles

## Credits

| Component | Source | License |
| --- | --- | --- |
| melonDS DS 1.4.0 | commit `f394adba` of [JesseTG/melonds-ds](https://github.com/JesseTG/melonds-ds), with the patches in `terceiros/melondsds` that move the renderer to OpenGL ES 3.2 | GPL-3.0 |
| LibretroDroid | commit `ff29deb257` of [Swordfish90/LibretroDroid](https://github.com/Swordfish90/LibretroDroid), with the patch in `terceiros/libretrodroid` | GPL-3.0 |
| Official Manic EMU themes | commit `63c04f92` of [Manic-EMU/ManicEMUSkins](https://github.com/Manic-EMU/ManicEMUSkins) | CC BY 4.0 |
| Motmotmotus 1.03, the game in the screenshots and tests | [cr0issant/Motmotmotus](https://github.com/cr0issant/Motmotmotus) | GPL-3.0 |
| Figtree | [erikdkennedy/figtree](https://github.com/erikdkennedy/figtree) | OFL 1.1 |
| Lucide icons | [lucide.dev](https://lucide.dev) | ISC |

## License

Natalic is released under the [GPL-3.0](LICENSE). It is not affiliated with or endorsed by Nintendo. Nintendo DS is a trademark of Nintendo.
