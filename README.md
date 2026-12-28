# Saklar IoT — Smart Switch 8-Channel (ESP32 + Android)

Sistem kontrol saklar pintar 8 channel berbasis **ESP32** (firmware modular `v2.3.12` pada folder `SmartSwitch_Sarama_v2.3.0`) dan aplikasi **Android Jetpack Compose** multi-modul dengan dukungan kontrol lokal (**NimBLE BLE GATT NUS / Bluetooth Serial & LAN Wi-Fi HTTP**) maupun jarak jauh (**Blynk Cloud TLS**).

## Struktur Projek

- `app/` — Aplikasi Android (Kotlin, Jetpack Compose, DataStore, OkHttp, AlarmManager, Multi-Modul)
- `firmware/SmartSwitch_Sarama_v2.3.0/` — Firmware ESP32 modular (`FW_VERSION 2.3.12`):
  - `SmartSwitch_Sarama_v2.3.0.ino` — Loop utama, Watchdog (WDT), OTA rollback guard, logging heap
  - `config.h` — Konstanta hardware (pin tetap), timing, virtual pin Blynk, dan opsi keamanan
  - `relay_ctrl.cpp` / `.h` — Single Source of Truth `setRelayState()`, staggered power-on restore (anti-brownout), edge toggle saklar fisik, debounce, sequential ALL ON/OFF, power-on policy, tombol BOOT, NVS `factory`
  - `schedule_ctrl.cpp` / `.h` — Jadwal harian offline (maks. 16 jadwal) di NVS (zero-heap) + NTP dinamis (**WIB / WITA / WIT / UTC**) dengan auto-resync + fallback waktu via BLE
  - `bt_ctrl.cpp` / `.h` — NimBLE BLE GATT Nordic UART Service (`A-H`, `a-h`, `Z/z`, `R`, `M`, `I`, `?`, `X`, `W`, `T:<epoch>:<tzOffsetMin>`) dengan lock-free ring buffer & MTU dinamis
  - `http_ota.cpp` / `.h` — mDNS (`Sarama_IoT-<CHIP>.local`), ArduinoOTA, OTA Auto-Rollback, HTTP `/ota/info`, `/ota/update` (`0xE9` + MD5 + `X-OTA-Token` constant-time), `/relays`, `/relay`, `/all`, `/reboot`, `/power-mode`, dan `/schedules`
  - `net_blynk.cpp` / `.h` — Wi-Fi auto-reconnect & BLE coexistence backoff, **Blynk Cloud TLS** (`BlynkSimpleEsp32_SSL`), indikator LED status
  - `web_ap.cpp` / `.h` — Captive Portal DNS + Web Setup (`SWITCH_SETUP-<CHIP>` di `192.168.4.1`) dengan non-blocking `/scan` & auto-exit 15 menit

## Pemetaan Pin GPIO & Blynk

> Semua pin GPIO di bawah tidak diubah dari desain hardware asli.

| Channel | Nama Default | Relay GPIO (Active-LOW) | Saklar Fisik GPIO (`INPUT_PULLUP`) | Blynk Virtual Pin | BT ON / OFF |
| :---: | :--- | :---: | :---: | :---: | :---: |
| 1 | Saklar 1 | `23` | `13` | `V1` | `A` / `a` |
| 2 | Saklar 2 | `22` | `12` | `V2` | `B` / `b` |
| 3 | Saklar 3 | `21` | `14` | `V3` | `C` / `c` |
| 4 | Saklar 4 | `19` | `27` | `V4` | `D` / `d` |
| 5 | Saklar 5 | `18` | `33` | `V5` | `E` / `e` |
| 6 | Saklar 6 | `5` | `32` | `V6` | `F` / `f` |
| 7 | Saklar 7 | `25` | `15` | `V7` | `G` / `g` |
| 8 | Saklar 8 | `26` | `4` | `V8` | `H` / `h` |

Pin sistem:
- **LED Status**: GPIO `2`
- **Tombol BOOT**: GPIO `0` (tahan **3–8 dtk** → masuk mode AP `SWITCH_SETUP`, tahan **≥ 8 dtk** → Factory Reset)

Virtual Pin kontrol sistem di Blynk:
- `V9` — ALL ON (sequential)
- `V10` — ALL OFF (sequential)
- `V11` — Reboot (konfirmasi 2x dalam 5 detik)
- `V12` — WiFi Setup / masuk mode AP (konfirmasi 2x dalam 5 detik)

> **Catatan hardware ESP32:** GPIO `12` adalah *strapping pin*. Pastikan rangkaian eksternal tidak menarik GPIO `12` ke level `HIGH` saat boot/reset agar pembacaan flash tidak gagal.

## Protokol Bluetooth Serial

Perintah keluar (Android → ESP32):
- `A`..`H` — Relay 1..8 ON
- `a`..`h` — Relay 1..8 OFF
- `Z` / `z` — Semua relay ON / OFF (berurutan `SEQ_DELAY = 200 ms`)
- `R` — Minta snapshot status semua relay
- `M` — Minta versi firmware
- `I` — Minta alamat IP lokal ESP32
- `?` — Minta telemetri diagnostik ringkas (`DIAG:heap=...,rssi=...,up=...,rst=...`)
- `X` — Reboot perangkat (2x dalam 5 detik)
- `W` — Masuk mode WiFi Setup AP (2x dalam 5 detik)
- `T:<epoch>:<tzOffsetMin>\n` — Sinkronisasi waktu & zona waktu perangkat (Unix epoch detik + offset menit) untuk fallback jadwal offline saat tanpa internet

Respon masuk (ESP32 → Android):
- `S,<index>,<0|1>` — Update status relay real-time
- `MENU_FW:<version>` — Versi firmware
- `IP:<addr>` — Alamat IP lokal
- `DIAG:heap=...,min=...,max=...,rssi=...,up=...,rst=...,time=...,blynk=...,otaVer=...` — Telemetri diagnostik perangkat
- `TIME_OK:<epoch>:<tz>` — Konfirmasi sinkronisasi waktu berhasil

## Jadwal Offline ESP32 (Dinamis: WIB / WITA / WIT / UTC)

ESP32 menyimpan hingga **16 jadwal** secara permanen di NVS (`sched_v1`). Jam & zona waktu otomatis disinkronkan via NTP saat Wi-Fi terhubung, via HTTP `/schedules`, atau via Bluetooth (`T:<epoch>:<tzOffsetMin>\n`) dari aplikasi Android ketika tidak ada internet.

- `GET http://<ip>/schedules` — membaca status jam (`timeValid`, `epoch`, `tz`) dan daftar jadwal.
- `POST http://<ip>/schedules` — menyimpan array jadwal JSON (mendukung header `X-OTA-Token` jika token diaktifkan).
  Contoh payload:
  ```json
  [
    { "ch": 0, "on": true, "h": 18, "m": 0, "days": 127, "en": true }
  ]
  ```
  (`days` adalah bitmask: bit 0 = Senin … bit 6 = Minggu, `127` = setiap hari.)

## Konfigurasi Keamanan Opsional (Firmware)

Di `firmware/SmartSwitch_Sarama_v2.3.0/config.h`:
- `AP_SETUP_PASS` — Isi minimal 8 karakter untuk mengaktifkan WPA2 pada AP `SWITCH_SETUP`.
- `DEFAULT_BT_PIN` — Default `"1234"` (dapat ditimpa via NVS key `"bt_pin"`, panjang 4–16 karakter).
- `OTA_AUTH_TOKEN` — Isi untuk mewajibkan autentikasi `X-OTA-Token` pada `/ota/update` dan password pada ArduinoOTA (dapat ditimpa via NVS key `"ota_tok"`).

HTTP Local OTA (`/ota/update`) mendukung verifikasi integritas melalui header `X-OTA-MD5` yang dikirim otomatis oleh aplikasi Android.

## Build & Pengujian

### Android
```bash
./gradlew testDebugUnitTest
```
(Di Windows PowerShell, gunakan `gradlew.bat` jika tersedia atau Android Studio Gradle sync/run test.)

### Firmware ESP32
Buka `firmware/SmartSwitch_Sarama_v2.3.0/SmartSwitch_Sarama_v2.3.0.ino` di **Arduino IDE** dengan board package ESP32 (`2.0.17`, Partition Scheme `Minimal SPIFFS`), library **Blynk**, dan **NimBLE-Arduino (`1.4.2`)**, lalu compile & upload.
