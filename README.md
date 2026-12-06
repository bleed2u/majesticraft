<div align="center">
  <img src="https://raw.githubusercontent.com/bleed2u/majesticraft/main/majesticraft-banner.png" alt="Majesticraft" width="100%">
</div>

<div align="center">

**Majesticraft** — a GTA-inspired gameplay overhaul for Minecraft Java Edition.

Bring a new third-person experience to Minecraft with shooter-style camera controls, custom movement, firearms, a minimap, navigation and a redesigned interface.

![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1-2ea043?style=for-the-badge&logo=minecraft&logoColor=white)
![Fabric](https://img.shields.io/badge/Loader-Fabric-dbd0a4?style=for-the-badge)
![Java](https://img.shields.io/badge/Java-17%2B-ed8b00?style=for-the-badge&logo=openjdk&logoColor=white)
![Status](https://img.shields.io/badge/Status-In%20Development-orange?style=for-the-badge)

[**Download**](https://github.com/bleed2u/majesticraft/releases) · [**Report a bug**](https://github.com/bleed2u/majesticraft/issues) · [**Source code**](https://github.com/bleed2u/majesticraft)

</div>

---

## Overview

Majesticraft transforms the familiar Minecraft experience into a more action-oriented sandbox inspired by GTA V. The project focuses on third-person gameplay, responsive movement, weapon handling, navigation and a custom game interface.

The mod is actively developed. Features and controls may change between builds.

## Features

### Third-person camera
- The world opens in third-person view by default.
- Over-the-shoulder camera with shoulder switching.
- Camera behaviour designed around aiming and firearm gameplay.
- Aim zoom support.

### Movement and animations
- Custom locomotion and player movement animations.
- Improved character posing while aiming.
- Support for Player Animator.
- Optional Bendy-lib integration for additional limb bending.

### Weapons and combat
- **Revolver MK2** — six-round magazine and single-shot firing.
- **Carbine Rifle** — 30-round magazine and automatic fire.
- Custom weapon models and first-person rendering.
- Reloading, ammunition management, recoil and bullet spread.
- Projectile-based shooting with hit detection and damage.
- Weapon sounds, reload sounds, muzzle smoke and bullet effects.
- Custom weapon HUD and configurable crosshair.

### World navigation
- GTA-style rotating minimap.
- Explored-area map available through the pause menu.
- Map markers and route guidance.
- Terrain-aware route calculation using explored map data.

### Inventory and interface
- Custom grid-based inventory.
- Three quick-access slots instead of the standard nine-slot hotbar.
- Redesigned main menu and pause menu.
- Custom loading screens and interface sounds.
- Dedicated settings panel with control and crosshair options.
- Latest GitHub release notes displayed in the main menu when available.

### Whistle
- Press `V` to whistle.
- Other nearby players can hear the sound and see the animation.
- Cooldown prevents repeated use.

---

## Controls

| Key / Input | Action |
|---|---|
| Left Mouse Button | Fire weapon |
| `R` | Reload |
| `V` | Whistle |
| `X` | Switch camera shoulder |
| `I` | Open inventory |
| `1` – `3` | Select quick slot |
| Mouse wheel | Switch quick slots |

You can review and change available bindings in Minecraft's Controls menu. Some actions may depend on the current game state or equipped item.

---

## Requirements

| Component | Version |
|---|---|
| Minecraft | Java Edition 1.20.1 |
| Mod loader | Fabric |
| Fabric Loader | 0.15.0 or newer |
| Fabric API | Required |
| Java | 17 or newer |
| Player Animator | Required |

**Optional:** Bendy-lib can be used for additional limb-bending animation support.

## Installation

1. Install **Minecraft Java Edition 1.20.1**.
2. Install **Fabric Loader 0.15.0 or newer**.
3. Download and install **Fabric API**.
4. Install **Player Animator** for Fabric 1.20.1.
5. Download the latest Majesticraft JAR from [GitHub Releases](https://github.com/bleed2u/majesticraft/releases).
6. Put the downloaded JAR files into your `.minecraft/mods` folder.
7. Launch the game using your Fabric 1.20.1 profile.

---

## Building from source

### Requirements
- JDK 17 or newer.
- Git.

Clone the repository:

```bash
git clone https://github.com/bleed2u/majesticraft.git
cd majesticraft
```

Build the mod:

**Windows**
```bat
gradlew.bat build
```

**Linux / macOS**
```bash
chmod +x ./gradlew
./gradlew build
```

The compiled JAR will be generated in:

```
build/libs/
```

### GitHub Actions

The repository includes a GitHub Actions workflow that builds the mod automatically when changes are pushed to the main branch. You can also start a build manually from the **Actions** tab.

After a successful run, download the compiled JAR from the workflow's **Artifacts** section.

---

## Project information

| Property | Value |
|---|---|
| Project | Majesticraft |
| Minecraft | 1.20.1 |
| Loader | Fabric |
| Language | Java |
| Java target | 17 |
| Mod ID | `majesticraft` |
| License | All Rights Reserved |

### Main technologies
- Minecraft Fabric API
- Fabric Loom
- Yarn mappings
- Player Animator
- Bendy-lib integration (optional)

---

## Disclaimer

Majesticraft is an independent fan-made project and is not affiliated with, endorsed by, or associated with Mojang Studios or Microsoft. Minecraft and all related trademarks are the property of their respective owners.

## License

**All Rights Reserved.** You may not redistribute, modify, or use this project's code or assets without permission from the author.

---

<div align="center">

**MAJESTICRAFT**  
*Made for Minecraft Java Edition*

</div>
