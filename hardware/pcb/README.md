# PCB Hardware — Smart Switch Sarama 8-Channel (Rev 2.0: 100% THT + Proteksi Tegangan 4-Tahap)

Desain skematik dan layout PCB 2-layer KiCad 8/9 **100% komponen non-SMD (Through-Hole / THT)** yang mudah disolder manual dan dilengkapi **proteksi tegangan, lonjakan petir, *inrush*, *over-current*, serta EMI 4-tahap** untuk proyek **Saklar_IoT** (`firmware/SmartSwitch_Sarama_v2.3.0`, versi `v2.3.14`).

## Daftar File

- [`Saklar_IoT_8Ch.kicad_pro`](Saklar_IoT_8Ch.kicad_pro) — Project KiCad & aturan netclass (`Default`, `POWER_DC`, `AC_MAINS_220V`)
- [`Saklar_IoT_8Ch.kicad_sch`](Saklar_IoT_8Ch.kicad_sch) — Skematik lengkap 100% THT dengan wire ortogonal & proteksi 4-tahap
- [`Saklar_IoT_8Ch.kicad_pcb`](Saklar_IoT_8Ch.kicad_pcb) — Layout PCB 2-layer **210 × 144 mm** (`138` footprint, `0` SMD, `100` net, `17` slot milling HV)
- [`BOM.csv`](BOM.csv) — Bill of Materials lengkap 100% THT beserta kode LCSC
- [`CPL_JLCPCB.csv`](CPL_JLCPCB.csv) — Component Placement List
- [`generate_kicad_project.py`](generate_kicad_project.py) — Skrip generator parametrik & auditor clearance/overlap/THT

---

## Sistem Proteksi Tegangan 4-Tahap (Agar Modul Awet di Listrik PLN 220V)

### Tahap 1 — Proteksi Masukan AC 220V (Sebelum PSU `HLK-10M05`)
| Komponen | Nilai / Tipe (THT) | Fungsi Proteksi |
|---|---|---|
| `F1` | Fuse `2A / 250VAC` Slow-Blow (`5×20mm`) | Memutus daya total bila terjadi korsleting atau over-voltage fatal |
| `NTC1` | Termistor NTC `5D-9` (`5Ω`) | Meredam lonjakan arus *inrush* saat listrik PLN baru menyala kembali (anti-putus fuse & anti-stress PSU) |
| `RV1` | Varistor MOV `14D471K` (`300VAC / 470V`) | Menyerap spike/petir induksi PLN >300VAC; jika tegangan melonjak lama, otomatis memutus `F1` |
| `C_X1` | Kapasitor Safety X2 `0.1µF / 275VAC` | Menyaring derau frekuensi tinggi (EMI/RFI) dari jala-jala AC |

### Tahap 2 — Proteksi Rel DC `+5V` & Isolasi Noise Relay (`+5V_RLY` vs `+5V_ESP`)
| Komponen | Nilai / Tipe (THT) | Fungsi Proteksi |
|---|---|---|
| `PS1` | Hi-Link `HLK-10M05` (`5V / 2A / 10W`) | Margin >2× untuk 8 relay (`568 mA`) + opto/LED (`~88 mA`) + puncak Wi-Fi/BLE ESP32 (`~300 mA`), mencegah *brown-out* |
| `F_DC` | **PTC Polyfuse `1.5A` (`RXEF135`)** | Sekring DC *auto-reset* jika ada korsleting atau over-voltage berkepanjangan di sisi 5V |
| `D_TVS5` | **TVS Diode 600W `P6KE6.8A` (DO-15)** | Memotong paksa lonjakan tegangan >`6.8V` di rel 5V; bekerja bersama `F_DC` melindungi regulator ESP32 |
| `C1`, `L_EMI`, `C3` | **Pi-Filter (`1000µF/25V` – `100µH 2A` – `470µF/16V`)** + `C2`/`C4` (`100nF`) | Memisahkan rel koil relay (`+5V_RLY`) dari rel bersih ESP32 (`+5V_ESP`) agar switching 8 relay tidak pernah membuat ESP32 hang/restart |

### Tahap 3 — Proteksi Rel `+3.3V` & 8 Input Saklar Fisik
| Komponen | Nilai / Tipe (THT) | Fungsi Proteksi |
|---|---|---|
| `D_TVS3`, `C_3V3` | **Zener `1N4729A` (`3.6V 1W`)** + `100µF/16V` | Mengunci rel `+3.3V` dari lonjakan balik |
| `R_SW1..8`, `C_SW1..8`, `D_SW1..8` | `1kΩ` 1/4W + `100nF/50V` + **Zener `1N4728A` (`3.3V`)** | Filter RC anti-*false trigger* + clamp ESD/induksi kabel saklar dinding panjang (aman untuk strapping pin `GPIO12`, tanpa pull-up eksternal) |

### Tahap 4 — Isolasi Relay & Peredam Percikan Beban AC Induktif
| Komponen | Nilai / Tipe (THT) | Fungsi Proteksi |
|---|---|---|
| `U1..U8` + `Q1..Q8` + `D1..D8` | `PC817C` DIP-4 + `S8050` TO-92 + `1N4007` DO-41 | Isolasi galvanik optocoupler & peredam lonjakan induktif koil pada semua 8 channel |
| `RV_OUT1..8` | **8× MOV `10D471K` (`300VAC`)** paralel `NO–COM` | Meredam percikan api (*contact arcing*) saat memutus beban induktif (pompa air, kipas, trafo lampu) sehingga kontak relay awet dan EMI tidak mengganggu ESP32 |
| Slot `Edge.Cuts` | **17 slot milling isolasi udara `2.0 mm`** | Memperpanjang jarak rambat (*creepage*) tegangan tinggi di bawah `PS1` dan `K1..K8`; jalur AC `2.5 mm` paralel `F.Cu + B.Cu` |

---

## Pemetaan Pin (100% Sinkron dengan Firmware `v2.3.14`)

| Channel | Relay GPIO (Active-LOW) | Saklar Fisik GPIO (`INPUT_PULLUP`) | Blynk Pin |
| :---: | :---: | :---: | :---: |
| CH1 | `GPIO23` | `GPIO13` | `V1` |
| CH2 | `GPIO22` | `GPIO12` *(strapping: aman, tanpa pull-up eksternal)* | `V2` |
| CH3 | `GPIO21` | `GPIO14` | `V3` |
| CH4 | `GPIO19` | `GPIO27` | `V4` |
| CH5 | `GPIO18` | `GPIO33` | `V5` |
| CH6 | `GPIO5` | `GPIO32` | `V6` |
| CH7 | `GPIO25` | `GPIO15` | `V7` |
| CH8 | `GPIO26` | `GPIO4` | `V8` |
| Status LED | `GPIO2` → `470Ω` → LED 3mm Biru → `GND` | — | — |
| Tombol BOOT | `GPIO0` (tombol **BOOT** bawaan ESP32 DevKit V1) | — | — |
