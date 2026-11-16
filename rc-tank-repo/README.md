# 3D Printed RC Tank

A fully 3D printed remote-controlled tank, driven by an ESP32 and controlled from a custom Android app.

![Tank hero photo](media/photos/hero.jpg)

## Features

- Fully 3D printed chassis, tracks and turret
- ESP32-based control electronics (Wi-Fi / Bluetooth)
- Custom Android app for driving
- (add more: battery, sensors, camera, etc.)

## Repository layout

| Folder | Contents |
|---|---|
| `cad/` | 3D print files (STL/STEP) and print settings |
| `firmware/` | ESP32 Arduino / PlatformIO source code |
| `android-app/` | Android controller app source |
| `media/` | Photos and videos of the tank in action |
| `docs/` | Assembly guide, wiring diagrams, BOM |

## Hardware / Bill of Materials

- ESP32 dev board
- Motor driver (e.g. BTS7960 / L298N)
- 2x DC motors (drive)
- Battery (e.g. 2S LiPo)
- Fasteners, bearings, TPU for tracks
- See [docs/bom.md](docs/bom.md) for the full list

## Build it

1. Print the parts listed in [cad/README.md](cad/README.md)
2. Assemble following [docs/assembly.md](docs/assembly.md)
3. Flash the firmware: see [firmware/README.md](firmware/README.md)
4. Install the Android app: see [android-app/README.md](android-app/README.md)

## Media

- Photos: [`media/photos/`](media/photos/)
- Videos: [`media/videos/`](media/videos/)

## License

TBD (MIT, CERN-OHL for hardware, or CC BY 4.0 are common choices for projects like this.)
