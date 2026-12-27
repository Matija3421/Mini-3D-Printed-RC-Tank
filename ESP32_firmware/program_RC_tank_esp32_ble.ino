/*
 * program_RC_tank_esp32_ble.ino
 *
 * BLE companion firmware for the "Tank RC" Android app
 * (com.matij.rctank), for boards with a BLE-only radio
 * such as the ESP32-C3 SuperMini. The app's MainActivity is a BLE GATT client
 * that writes 5-byte packets to the characteristic below - use them together.
 *
 * WHY BLE: the ESP32-C3 SuperMini has a Bluetooth LE radio only (no Classic
 * SPP/RFCOMM). BLE works on every ESP32 variant (C3/S3/WROOM/C6...).
 *
 * TRANSPORT
 * ---------
 * BLE GATT server, advertised as "ESP32_Tank_Controller":
 *   service        4fafc201-1fb5-459e-8fcc-c5c9c331914b
 *   characteristic beb5483e-36e1-4688-b7f5-ea07361b26a8  (READ | WRITE)
 * The app connects with BluetoothGatt and writes one 5-byte packet per slider
 * event (plus a heartbeat every 100 ms while connected).
 *
 * PROTOCOL (must match MainActivity.sendCommand())
 * ------------------------------------------------
 *   packet = [0xAA][left][right][turret][0x55]
 *   byte 1 = LEFT track, byte 2 = RIGHT track, byte 3 = TURRET
 *   each a SIGNED byte, -127..+127:  + = forward/right, - = backward/left, 0 = stop
 *   (app slider 0..100 -> (progress-50)*2 = -100..100 -> byte (v*127)/100)
 *
 * MOTOR WIRING (H-bridge inputs, corrected after field test)
 * ----------------------------------------------------------
 *   LEFT track  : GPIO 1 / 2
 *   RIGHT track : GPIO 9 / 8   (INVERT_RIGHT = true because it ran reversed)
 *   TURRET      : GPIO 6 / 7
 * Note: on the C3, GPIO 20/21 are UART0 - do NOT enable Serial debug while
 * GPIO 20 is used as a motor output.
 *
 * Board: ESP32-C3 SuperMini ("ESP32C3 Dev Module"), Arduino-ESP32 core 2.x.
 */
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>

#define BT_DEVICE_NAME      "ESP32_Tank_Controller"
#define SERVICE_UUID        "4fafc201-1fb5-459e-8fcc-c5c9c331914b"
#define CHARACTERISTIC_UUID "beb5483e-36e1-4688-b7f5-ea07361b26a8"

// ------------------------------ protocol ------------------------------
#define HEADER_BYTE  0xAA
#define FOOTER_BYTE  0x55
#define PACKET_LEN   5
#define FAILSAFE_MS  250   // stop all motors if no packet arrives for this long
                           // (the app heartbeats every 100 ms while connected,
                           //  so this only triggers on a real disconnect)

// ------------------------------ motor pins ------------------------------
// Channel order matches the packet: index 0 = left, 1 = right, 2 = turret.
#define LEFT_A    8
#define LEFT_B    9
#define RIGHT_A   1
#define RIGHT_B   2
#define TURRET_A  6 
#define TURRET_B  7

// Flip a channel if its motor spins the wrong way (alternative: swap A/B wires).
#define INVERT_LEFT    false
#define INVERT_RIGHT   false    
#define INVERT_TURRET  false

// ------------------- software PWM (same scheme as the old sketch) --------
#define PULSE_WIDTH 20     // PWM steps per cycle
#define TIMER_US    1000   // timer tick in us -> PWM frequency = 1000 / 20 = 50 Hz

BLECharacteristic *pCharacteristic = nullptr;
volatile bool deviceConnected = false;
volatile unsigned long lastPacketMs = 0;

hw_timer_t *pwmTimer = NULL;
volatile int pulseCount = 0;

// channel -> motor state (0 = left, 1 = right, 2 = turret)
const int motorPins[3][2] = { {LEFT_A, LEFT_B}, {RIGHT_A, RIGHT_B}, {TURRET_A, TURRET_B} };
const bool motorInvert[3] = { INVERT_LEFT, INVERT_RIGHT, INVERT_TURRET };
volatile int  pulseHigh[3] = { 0, 0, 0 };   // PWM duty per channel, 0..PULSE_WIDTH
volatile bool dir[3]       = { false, false, false };

void IRAM_ATTR onTimer() {
  pulseCount++;
  if (pulseCount >= PULSE_WIDTH) pulseCount = 0;
  for (int m = 0; m < 3; m++) {
    int a = motorPins[m][0];
    int b = motorPins[m][1];
    if (pulseCount < pulseHigh[m]) {
      if (dir[m]) { digitalWrite(a, LOW);  digitalWrite(b, HIGH); }
      else        { digitalWrite(a, HIGH); digitalWrite(b, LOW);  }
    } else {
      digitalWrite(a, LOW);
      digitalWrite(b, LOW);
    }
  }
}

// Map a signed command value (-127..+127) to direction + PWM duty (0..PULSE_WIDTH)
void setMotor(int channel, int value) {
  if (value > 0)      dir[channel] = !motorInvert[channel];  // positive = forward / rotate right
  else if (value < 0) dir[channel] = motorInvert[channel];   // negative = backward / rotate left
  pulseHigh[channel] = (abs(value) * PULSE_WIDTH) / 127;
}

void applyCommand(int left, int right, int turret) {
  setMotor(0, left);
  setMotor(1, right);
  setMotor(2, turret);
  lastPacketMs = millis();
}

void stopAll() {
  pulseHigh[0] = pulseHigh[1] = pulseHigh[2] = 0;
}

// ------------------- packet parser (resyncs on bad footer) ----------------
uint8_t parseBuf[PACKET_LEN];
uint8_t parseIdx = 0;

void feedBytes(const uint8_t *data, size_t len) {
  for (size_t i = 0; i < len; i++) {
    uint8_t b = data[i];
    if (parseIdx == 0) {
      if (b != HEADER_BYTE) continue;   // scan for header
      parseBuf[parseIdx++] = b;
      continue;
    }
    parseBuf[parseIdx++] = b;
    if (parseIdx == PACKET_LEN) {
      if (parseBuf[PACKET_LEN - 1] == FOOTER_BYTE) {
        parseIdx = 0;
        applyCommand((int8_t)parseBuf[1], (int8_t)parseBuf[2], (int8_t)parseBuf[3]);
      } else {
        // bad footer: stream misaligned (e.g. a write cut in half). Resync by
        // looking for a header byte inside the bytes just consumed.
        int newIdx = 0;
        for (int k = 1; k < PACKET_LEN; k++) {
          if (parseBuf[k] == HEADER_BYTE) {
            for (int m = k; m < PACKET_LEN; m++) parseBuf[newIdx++] = parseBuf[m];
            break;
          }
        }
        parseIdx = newIdx;
      }
    }
  }
}

// ------------------------------ BLE callbacks -----------------------------
class ServerCallbacks : public BLEServerCallbacks {
  void onConnect(BLEServer *pServer) override {
    deviceConnected = true;
  }
  void onDisconnect(BLEServer *pServer) override {
    deviceConnected = false;
    stopAll();                        // motors stop when the phone disconnects
    pServer->startAdvertising();      // allow the next connection
  }
};

class CommandCallbacks : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic *c) override {
    std::string v = c->getValue();
    if (v.length() > 0) {
      feedBytes((const uint8_t *)v.data(), v.length());
    }
  }
};

void setupBLE() {
  BLEDevice::init(BT_DEVICE_NAME);
  BLEServer *pServer = BLEDevice::createServer();
  pServer->setCallbacks(new ServerCallbacks());
  BLEService *pService = pServer->createService(SERVICE_UUID);
  pCharacteristic = pService->createCharacteristic(
    CHARACTERISTIC_UUID,
    BLECharacteristic::PROPERTY_READ | BLECharacteristic::PROPERTY_WRITE);
  pCharacteristic->setCallbacks(new CommandCallbacks());
  pService->start();
  BLEAdvertising *pAdvertising = BLEDevice::getAdvertising();
  pAdvertising->addServiceUUID(SERVICE_UUID);
  pAdvertising->setScanResponse(true);
  pAdvertising->setMinPreferred(0x06);
  pAdvertising->setMinPreferred(0x12);
  BLEDevice::startAdvertising();
}

void setup() {
  // Serial.begin(115200);  // do NOT enable while TURRET_B = GPIO20 (UART0 RX on the C3)

  setupBLE();

  pwmTimer = timerBegin(0, 80, true);
  timerAttachInterrupt(pwmTimer, &onTimer, true);
  timerAlarmWrite(pwmTimer, TIMER_US, true);
  timerAlarmEnable(pwmTimer);

  for (int m = 0; m < 3; m++) {
    pinMode(motorPins[m][0], OUTPUT);
    pinMode(motorPins[m][1], OUTPUT);
  }
  stopAll();
}

void loop() {
  // Failsafe: phone disconnected or no packets -> stop everything.
  if (!deviceConnected || millis() - lastPacketMs > FAILSAFE_MS) {
    stopAll();
  }
  delay(10);
}
