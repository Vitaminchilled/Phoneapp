/*
 * ESP32_Command_Node BLE Firmware Reference
 * Supports:
 *   '0' -> STATE_OFF   (LED off)
 *   '1' -> STATE_BLINK (LED blinking for unread fan alerts)
 *   '2' -> STATE_ON    (LED solid-on status indicator)
 *   'H' -> HEARTBEAT   (Updates lastHeartbeatMs to confirm active phone link)
 */

#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>

#define DEVICE_NAME         "ESP32_Command_Node"
#define SERVICE_UUID        "0000ffe0-0000-1000-8000-00805f9b34fb"
#define CHARACTERISTIC_UUID "0000ffe1-0000-1000-8000-00805f9b34fb"

#define LED_PIN             2
#define STATE_OFF           0
#define STATE_BLINK         1
#define STATE_ON            2

#define BLINK_INTERVAL_MS       500UL
#define HEARTBEAT_TIMEOUT_MS  90000UL

volatile int ledState = STATE_OFF;
volatile unsigned long lastHeartbeatMs = 0;
volatile bool deviceConnected = false;

unsigned long lastBlinkToggleMs = 0;
bool blinkLevel = false;

class NodeServerCallbacks : public BLEServerCallbacks {
  void onConnect(BLEServer* pServer) override {
    deviceConnected = true;
    lastHeartbeatMs = millis();
    Serial.println("[BLE] Client connected");
  }

  void onDisconnect(BLEServer* pServer) override {
    deviceConnected = false;
    Serial.println("[BLE] Client disconnected — restarting advertising");
    pServer->getAdvertising()->start();
  }
};

class CommandCharacteristicCallbacks : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic* pCharacteristic) override {
    String value = pCharacteristic->getValue();
    if (value.length() == 0) return;

    char cmd = value[0];
    switch (cmd) {
      case '0':
        ledState = STATE_OFF;
        digitalWrite(LED_PIN, LOW);
        Serial.println("[CMD] STATE_OFF (0)");
        break;

      case '1':
        ledState = STATE_BLINK;
        lastBlinkToggleMs = millis();
        Serial.println("[CMD] STATE_BLINK (1)");
        break;

      case '2':
        ledState = STATE_ON;
        digitalWrite(LED_PIN, HIGH);
        Serial.println("[CMD] STATE_ON (2 - solid)");
        break;

      case 'H':
        lastHeartbeatMs = millis();
        Serial.println("[CMD] HEARTBEAT received");
        break;

      default:
        Serial.print("[CMD] Unknown command: ");
        Serial.println(cmd);
        break;
    }
  }
};

void setup() {
  Serial.begin(115200);
  pinMode(LED_PIN, OUTPUT);
  digitalWrite(LED_PIN, LOW);

  BLEDevice::init(DEVICE_NAME);
  BLEServer* pServer = BLEDevice::createServer();
  pServer->setCallbacks(new NodeServerCallbacks());

  BLEService* pService = pServer->createService(SERVICE_UUID);
  BLECharacteristic* pCharacteristic = pService->createCharacteristic(
    CHARACTERISTIC_UUID,
    BLECharacteristic::PROPERTY_READ |
    BLECharacteristic::PROPERTY_WRITE |
    BLECharacteristic::PROPERTY_WRITE_NR
  );
  pCharacteristic->setCallbacks(new CommandCharacteristicCallbacks());
  pCharacteristic->setValue("0");

  pService->start();
  BLEAdvertising* pAdvertising = BLEDevice::getAdvertising();
  pAdvertising->addServiceUUID(SERVICE_UUID);
  pAdvertising->setScanResponse(true);
  pServer->getAdvertising()->start();

  Serial.println("[BLE] ESP32_Command_Node advertising...");
}

void loop() {
  unsigned long now = millis();

  if (ledState == STATE_BLINK) {
    if (now - lastBlinkToggleMs >= BLINK_INTERVAL_MS) {
      lastBlinkToggleMs = now;
      blinkLevel = !blinkLevel;
      digitalWrite(LED_PIN, blinkLevel ? HIGH : LOW);
    }
  } else if (ledState == STATE_ON) {
    digitalWrite(LED_PIN, HIGH);
  } else {
    digitalWrite(LED_PIN, LOW);
  }

  // Optional heartbeat watchdog log when connected phone stops pinging
  if (deviceConnected && (now - lastHeartbeatMs > HEARTBEAT_TIMEOUT_MS)) {
    Serial.println("[BLE] Heartbeat timeout exceeded");
    lastHeartbeatMs = now;
  }

  delay(20);
}
