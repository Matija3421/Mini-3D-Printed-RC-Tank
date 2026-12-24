# ESP32 Firmware

Firmware for the tank's ESP32 controller.

## Building

Option A - PlatformIO (recommended):

```bash
cd firmware
pio run -t upload
```

Option B - Arduino IDE: open `src/main.cpp`, select your ESP32 board, upload.

## Configuration

Copy `src/config.example.h` to `src/config.h` and adjust Wi-Fi credentials and pin assignments.
