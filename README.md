# 3D Printed RC Tank

A fully 3D printed remote-controlled tank, driven by an ESP32 and controlled from a custom Android app. You can see it in action in this video: https://youtu.be/S7Nv_QAmt3E

![Tank hero photo](tank_rotation_v7_crop_2x_fast.gif)

## Features

- Fully 3D printed chassis and turret, tracks printed from TPU
- Working torsion beam suspension
- ESP32-based control electronics (Bluetooth)
- Custom Android app for driving

## Repository layout

| Folder | Contents |
|---|---|
| `cad/` | 3D print files (STL/STEP) and print settings |
| `ESP32 firmware/` | ESP32 Arduino / PlatformIO source code |
| `android-app/` | Android controller app source |
| `docs/` | Assembly guide, wiring diagrams, BOM |

## Hardware / Bill of Materials

- 1x ESP32 C3 Supermini board
- 3x Motor driver (I used RZ7888)
- 2x N20 DC motors with reductor (I used the 100 rpm reductor, but it is a bit slow, 200 rpm might be better)
- 1x 6 mm coreless DC motor with planetary gearbox (100 rpm is plenty fast)
- Battery (1S LiPo or LiIon 3.7V, 200 mAh will suffice)
- Power switch
- M2 and M3 bolts
- 4x M3 heat set inserts
- See [docs/bom.md](docs/bom.md) for the full list

## Build it

1. 3D Print the parts listed in [cad/README.md](cad/README.md)
2. Gather electronics listed in BOM, use the schematic in [electronics/README.md](electronics/README.md)
3. Assemble the 3D printed parts following the YouTube video: https://youtu.be/h3S6LDU-4Rg
4. Flash the firmware: see [ESP32_firmware/README.md](ESP32_firmware/README.md)
5. Install the Android app from the releases: see [android-app/README.md](android-app/README.md)

## Media

- Photos: [`media/photos/`](media/photos/)
- Videos: [`media/videos/`](media/videos/)

## License

TBD (MIT, CERN-OHL for hardware, or CC BY 4.0 are common choices for projects like this.)
