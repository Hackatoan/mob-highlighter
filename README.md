# Mob Highlighter

A client-side Fabric mod for Minecraft 26.3 that highlights nearby mobs of a chosen type with a see-through-walls glow box.

☕ **Support:** [Buy Me a Coffee](https://buymeacoffee.com/hackatoa)

## Overview

Select a mob type and Mob Highlighter draws a glow box around every nearby mob of that type, visible through walls — handy for finding specific mobs.

## Features

- See-through-walls glow-box highlight
- Choose which mob type to highlight
- Optional "Toggle Tracker HUD" keybind (unbound by default — set it in Controls) to hide the count overlay while keeping the glow
- Optional "Locate Nearest Tracked Mob" keybind (unbound by default) — prints distance, compass direction and coordinates of the closest tracked mob in chat
- Client-side only

## Tech Stack

Java · Fabric · Gradle (Minecraft 26.3)

## Build

```bash
./gradlew build
# jar is written to build/libs/
```

## Install

Requires Fabric Loader + Fabric API. Drop the built jar into your `mods/` folder.

## Support

If this project is useful to you, consider supporting development:

☕ **[Buy Me a Coffee](https://buymeacoffee.com/hackatoa)**

---

Part of the **[Hackatoa](https://hackatoa.com)** ecosystem — self-hosted apps, browser games, and bots. · [All repositories »](https://github.com/Hackatoan)
