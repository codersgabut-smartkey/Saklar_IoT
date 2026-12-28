# PCB Hardware — Smart Switch Sarama 8-Channel (Rev 3.0: Ultra-Kompak 2-Sisi `179 × 75 mm`)

Desain skematik dan layout PCB 2-layer KiCad 8/9 **ultra-kompak memanjang (`179 × 75 mm` — 56% lebih kecil dari Rev 2.0 THT)** dengan perakitan **2-sisi** untuk proyek **Saklar_IoT** (`firmware/SmartSwitch_Sarama_v2.3.0`, versi `v2.3.14`):
- **Sisi ATAS (`F.Cu`) — 31 Komponen Besar THT:** 8× Relay `SRD-05VDC-SL-C` disusun rapat memanjang dengan **pitch `16.2 mm`** (`0.70 mm` celah antar bodi relay `15.5 mm`, pas untuk pemasangan PnP maupun manual tanpa saling bergesekan), 8× terminal AC 3-pin (`0.96 mm` celah antar blok), PSU `HLK-10M05`, proteksi AC depan, elco bulk `1000µF` & `470µF`, 2× terminal saklar 8-pin, dan soket **ESP32 DevKit V1 30-Pin**.
- **Sisi BAWAH (`B.Cu`) — 107 Komponen SMD:** Seluruh driver relay (`PC817C` SOP-4, `SS8050` SOT-23, `SS14` SMA, resistor/kapasitor/LED 0805), proteksi DC (`PTC 1.5A` 1812, `SMBJ6.0A` 600W TVS SMB, induktor Pi-Filter `100µH 2A` CDRH74), clamp Zener ESD (`BZT52C3V3` / `BZT52C3V6` SOD-123), dan 8× MOV snubber kontak AC (`2220 300VAC`).

## Daftar File

- [`Saklar_IoT_8Ch.kicad_pro`](Saklar_IoT_8Ch.kicad_pro) — Project KiCad & aturan netclass (`Default`, `POWER_DC`, `AC_MAINS_220V`)
- [`Saklar_IoT_8Ch.kicad_sch`](Saklar_IoT_8Ch.kicad_sch) — Skematik lengkap dengan wire ortogonal & proteksi tegangan 4-tahap
- [`Saklar_IoT_8Ch.kicad_pcb`](Saklar_IoT_8Ch.kicad_pcb) — Layout PCB 2-layer **179 × 75 mm** (`31` THT Atas + `107` SMD Bawah, `100` net, `17` slot HV)
- [`BOM.csv`](BOM.csv) — Bill of Materials lengkap terpisah per sisi (`TOP` / `BOTTOM`) beserta kode LCSC
- [`CPL_JLCPCB.csv`](CPL_JLCPCB.csv) — Component Placement List 2-sisi (`top` / `bottom`) format JLCPCB
- [`Saklar_IoT_8Ch_PCB_Visual.jpg`](Saklar_IoT_8Ch_PCB_Visual.jpg) — Visual PCB 2D resolusi tinggi (Panel Atas & Panel Bawah)
- [`Saklar_IoT_8Ch_PCB_3D.jpg`](Saklar_IoT_8Ch_PCB_3D.jpg) — Visual 3D 3 sudut (Atas Depan, Atas Belakang, & Bawah SMD)
- [`Saklar_IoT_8Ch_3D.glb`](Saklar_IoT_8Ch_3D.glb) — Model 3D interaktif glTF 2.0 (2-sisi)

---

## Ringkasan Proteksi Tegangan 4-Tahap (Ultra-Kompak)

1. **Masukan AC 220V (Atas):** Microfuse radial `TR5/392 2A/250VAC` (`F1`) + NTC Inrush `5D-9` (`NTC1`) + MOV `10D471K` (`RV1`) + X2 Safety Cap `0.1µF/275VAC` (`C_X1`) → `HLK-10M05 (5V 2A)`.
2. **Rel DC `+5V` (Bawah SMD + Bulk Atas):** SMD PTC Polyfuse `1.5A 1812` (`F_DC`) + TVS 600W `SMBJ6.0A` (`D_TVS5`) + Pi-Filter (`C1 1000µF/25V` → `L_EMI 100µH 2A CDRH74` → `C3 470µF/16V`) memisahkan rel koil relay (`+5V_RLY`) dari rel bersih ESP32 (`+5V_ESP`).
3. **Rel `+3.3V` & 8 Saklar Fisik (Bawah SMD):** Zener `BZT52C3V6` (`3.6V`) + `22µF 1206` di `+3V3`; per-channel `1k 0805` + `100nF 0805` + Zener ESD `BZT52C3V3` (`3.3V` SOD-123) pada seluruh 8 saklar (aman untuk strapping pin `GPIO12`).
4. **Relay & Beban AC Induktif:** Optocoupler `PC817C SOP-4` + `SS14` flyback + **8× SMD MOV `2220 300VAC` (`RV_OUT1..8`)** paralel kontak `NO–COM` di sisi bawah + **17 slot milling isolasi udara `Edge.Cuts`** + **zona RF Keep-Out bebas tembaga** di bawah antena ESP32.
