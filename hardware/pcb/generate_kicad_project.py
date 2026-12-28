#!/usr/bin/env python3
"""
Generator proyek KiCad 8/9 untuk:
  Smart Switch Sarama Techno — 8-Channel ESP32 AC 220V Smart Switch PCB (Rev 3.0)
  ULTRA-KOMPAK 2-SISI (178 x 75 mm — 56% lebih kecil dari versi THT!):
    - Sisi ATAS (F.Cu)  : Komponen besar THT saja (8x Relay rapat pitch 16.2mm / gap 0.7mm PnP-safe,
                          Terminal AC 3P & Saklar 8P, PSU HLK-10M05, Proteksi AC depan,
                          Elco bulk 1000uF & 470uF, Soket ESP32 DevKit V1 30-Pin)
    - Sisi BAWAH (B.Cu) : Seluruh 107 komponen SMD (PC817 SOP-4, SS8050 SOT-23, SS14 SMA,
                          Resistor/Kapasitor/LED 0805, Zener ESD SOD-123, PTC 1812,
                          TVS 600W SMBJ6.0A, Induktor Pi-Filter 100uH, MOV Snubber 2220)
  Repo: Saklar_IoT (Firmware v2.3.14)
"""

from __future__ import annotations

import csv
import json
import math
import uuid
from dataclasses import dataclass
from pathlib import Path
from typing import Dict, List, Set, Tuple

OUT_DIR = Path(__file__).resolve().parent
PROJECT_NAME = "Saklar_IoT_8Ch"

_UUID_NS = uuid.UUID("7f3d5a92-8b41-4c9a-9e21-5a4a6d615360")


def det_uuid(tag: str) -> str:
    return str(uuid.uuid5(_UUID_NS, tag))


# =============================================================================
# 1. FIXED FIRMWARE GPIO MAPPING (SmartSwitch_Sarama_v2.3.14)
# =============================================================================
CHANNELS = [
    {"ch": 1, "relay_gpio": 23, "switch_gpio": 13, "vpin": "V1"},
    {"ch": 2, "relay_gpio": 22, "switch_gpio": 12, "vpin": "V2"},
    {"ch": 3, "relay_gpio": 21, "switch_gpio": 14, "vpin": "V3"},
    {"ch": 4, "relay_gpio": 19, "switch_gpio": 27, "vpin": "V4"},
    {"ch": 5, "relay_gpio": 18, "switch_gpio": 33, "vpin": "V5"},
    {"ch": 6, "relay_gpio": 5,  "switch_gpio": 32, "vpin": "V6"},
    {"ch": 7, "relay_gpio": 25, "switch_gpio": 15, "vpin": "V7"},
    {"ch": 8, "relay_gpio": 26, "switch_gpio": 4,  "vpin": "V8"},
]

ESP_LEFT_PINS = [
    (1,  "EN",   "NC_EN"),
    (2,  "VP",   "NC_VP"),
    (3,  "VN",   "NC_VN"),
    (4,  "IO34", "NC_IO34"),
    (5,  "IO35", "NC_IO35"),
    (6,  "IO32", "SW_CH6"),
    (7,  "IO33", "SW_CH5"),
    (8,  "IO25", "RLY_CH7"),
    (9,  "IO26", "RLY_CH8"),
    (10, "IO27", "SW_CH4"),
    (11, "IO14", "SW_CH3"),
    (12, "IO12", "SW_CH2"),
    (13, "IO13", "SW_CH1"),
    (14, "GND",  "GND"),
    (15, "VIN",  "+5V_ESP"),
]

ESP_RIGHT_PINS = [
    (1,  "IO23", "RLY_CH1"),
    (2,  "IO22", "RLY_CH2"),
    (3,  "TX0",  "NC_TX0"),
    (4,  "RX0",  "NC_RX0"),
    (5,  "IO21", "RLY_CH3"),
    (6,  "IO19", "RLY_CH4"),
    (7,  "IO18", "RLY_CH5"),
    (8,  "IO5",  "RLY_CH6"),
    (9,  "IO17", "NC_IO17"),
    (10, "IO16", "NC_IO16"),
    (11, "IO4",  "SW_CH8"),
    (12, "IO2",  "LED_STAT"),
    (13, "IO15", "SW_CH7"),
    (14, "GND",  "GND"),
    (15, "3V3",  "+3V3"),
]

# Elongated slim PCB tailored tightly to 8x relays @ 16.2mm PnP-safe pitch!
BOARD_W = 179.0
BOARD_H = 75.0
RELAY_PITCH = 16.2  # SRD-05VDC = 15.5mm -> 0.70mm PnP gap; KF301-3P = 15.24mm -> 0.96mm gap
RELAY_X0 = 47.0


# =============================================================================
# 2. KICAD PROJECT FILE (.kicad_pro)
# =============================================================================
def generate_kicad_pro() -> str:
    hv_nets = ["AC_L", "AC_L_FUSED", "AC_L_PROT", "AC_N"]
    for c in CHANNELS:
        ch = c["ch"]
        hv_nets.extend([f"CH{ch}_NO", f"CH{ch}_COM", f"CH{ch}_NC"])
    pwr_nets = ["+5V_RAW", "+5V_RLY", "+5V_ESP", "+3V3", "GND"] + [f"COIL_CH{c['ch']}" for c in CHANNELS]

    pro = {
        "board": {
            "3dviewports": [],
            "design_settings": {
                "defaults": {
                    "board_outline_line_width": 0.15,
                    "copper_line_width": 0.25,
                    "copper_text_size_h": 1.2,
                    "copper_text_size_v": 1.2,
                    "copper_text_thickness": 0.25,
                    "silk_line_width": 0.15,
                    "silk_text_size_h": 0.9,
                    "silk_text_size_v": 0.9,
                    "silk_text_thickness": 0.15,
                },
                "rules": {
                    "min_clearance": 0.2,
                    "min_copper_edge_clearance": 0.5,
                    "min_hole_clearance": 0.25,
                    "min_hole_to_hole": 0.25,
                    "min_silk_clearance": 0.15,
                    "min_track_width": 0.2,
                    "min_via_annular_width": 0.15,
                    "min_via_diameter": 0.6,
                },
                "track_widths": [0.0, 0.25, 0.5, 1.0, 2.2],
                "via_dimensions": [
                    {"diameter": 0.0, "drill": 0.0},
                    {"diameter": 0.7, "drill": 0.35},
                    {"diameter": 1.0, "drill": 0.5},
                ],
            },
            "layer_presets": [],
        },
        "meta": {"filename": f"{PROJECT_NAME}.kicad_pro", "version": 1},
        "net_settings": {
            "classes": [
                {"clearance": 0.2, "name": "Default", "track_width": 0.25, "via_diameter": 0.7, "via_drill": 0.35},
                {"clearance": 0.35, "name": "POWER_DC", "track_width": 1.0, "via_diameter": 1.0, "via_drill": 0.5},
                {"clearance": 2.5, "name": "AC_MAINS_220V", "track_width": 2.2, "via_diameter": 1.8, "via_drill": 1.0},
            ],
            "meta": {"version": 3},
            "netclass_assignments": {
                **{n: "AC_MAINS_220V" for n in hv_nets},
                **{n: "POWER_DC" for n in pwr_nets},
            },
        },
        "schematic": {"meta": {"version": 1}, "drawing": {"default_line_thickness": 0.1524}},
    }
    return json.dumps(pro, indent=2) + "\n"


# =============================================================================
# 3. KICAD SCHEMATIC (.kicad_sch)
# =============================================================================
def _lib_symbols_sexpr() -> str:
    return r'''  (lib_symbols
    (symbol "Device:R" (pin_numbers hide) (pin_names (offset 0)) (in_bom yes) (on_board yes)
      (property "Reference" "R" (at 2.032 0 90) (effects (font (size 1.27 1.27))))
      (property "Value" "R" (at 0 0 90) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at -1.778 0 90) (effects (font (size 1.27 1.27)) hide))
      (symbol "R_0_1" (rectangle (start -1.016 -2.54) (end 1.016 2.54) (stroke (width 0.254) (type default)) (fill (type none))))
      (symbol "R_1_1"
        (pin passive line (at 0 3.81 270) (length 1.27) (name "~" (effects (font (size 1.27 1.27)))) (number "1" (effects (font (size 1.27 1.27)))))
        (pin passive line (at 0 -3.81 90) (length 1.27) (name "~" (effects (font (size 1.27 1.27)))) (number "2" (effects (font (size 1.27 1.27)))))
      )
    )
    (symbol "Device:L" (pin_numbers hide) (pin_names (offset 0)) (in_bom yes) (on_board yes)
      (property "Reference" "L" (at 2.032 0 90) (effects (font (size 1.27 1.27))))
      (property "Value" "L" (at -1.905 0 90) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "L_0_1" (rectangle (start -1.016 -2.54) (end 1.016 2.54) (stroke (width 0.254) (type default)) (fill (type background))))
      (symbol "L_1_1"
        (pin passive line (at 0 3.81 270) (length 1.27) (name "~" (effects (font (size 1.27 1.27)))) (number "1" (effects (font (size 1.27 1.27)))))
        (pin passive line (at 0 -3.81 90) (length 1.27) (name "~" (effects (font (size 1.27 1.27)))) (number "2" (effects (font (size 1.27 1.27)))))
      )
    )
    (symbol "Device:C" (pin_numbers hide) (pin_names (offset 0.254)) (in_bom yes) (on_board yes)
      (property "Reference" "C" (at 0.635 2.54 0) (effects (font (size 1.27 1.27)) (justify left)))
      (property "Value" "C" (at 0.635 -2.54 0) (effects (font (size 1.27 1.27)) (justify left)))
      (property "Footprint" "" (at 0.9652 -3.81 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "C_0_1"
        (polyline (pts (xy -2.032 -0.762) (xy 2.032 -0.762)) (stroke (width 0.508) (type default)) (fill (type none)))
        (polyline (pts (xy -2.032 0.762) (xy 2.032 0.762)) (stroke (width 0.508) (type default)) (fill (type none)))
      )
      (symbol "C_1_1"
        (pin passive line (at 0 3.81 270) (length 3.048) (name "~" (effects (font (size 1.27 1.27)))) (number "1" (effects (font (size 1.27 1.27)))))
        (pin passive line (at 0 -3.81 90) (length 3.048) (name "~" (effects (font (size 1.27 1.27)))) (number "2" (effects (font (size 1.27 1.27)))))
      )
    )
    (symbol "Device:D" (pin_numbers hide) (pin_names (offset 1.016) hide) (in_bom yes) (on_board yes)
      (property "Reference" "D" (at 0 2.54 0) (effects (font (size 1.27 1.27))))
      (property "Value" "D" (at 0 -2.54 0) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "D_0_1"
        (polyline (pts (xy -1.27 1.27) (xy -1.27 -1.27)) (stroke (width 0.254) (type default)) (fill (type none)))
        (polyline (pts (xy 1.27 1.27) (xy 1.27 -1.27) (xy -1.27 0) (xy 1.27 1.27)) (stroke (width 0.254) (type default)) (fill (type none)))
      )
      (symbol "D_1_1"
        (pin passive line (at -3.81 0 0) (length 2.54) (name "K" (effects (font (size 1.27 1.27)))) (number "1" (effects (font (size 1.27 1.27)))))
        (pin passive line (at 3.81 0 180) (length 2.54) (name "A" (effects (font (size 1.27 1.27)))) (number "2" (effects (font (size 1.27 1.27)))))
      )
    )
    (symbol "Device:D_Zener" (pin_numbers hide) (pin_names (offset 1.016) hide) (in_bom yes) (on_board yes)
      (property "Reference" "D" (at 0 2.54 0) (effects (font (size 1.27 1.27))))
      (property "Value" "D_Zener" (at 0 -2.54 0) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "D_Zener_0_1"
        (polyline (pts (xy -1.778 1.524) (xy -1.27 1.27) (xy -1.27 -1.27) (xy -0.762 -1.524)) (stroke (width 0.254) (type default)) (fill (type none)))
        (polyline (pts (xy 1.27 1.27) (xy 1.27 -1.27) (xy -1.27 0) (xy 1.27 1.27)) (stroke (width 0.254) (type default)) (fill (type none)))
      )
      (symbol "D_Zener_1_1"
        (pin passive line (at -3.81 0 0) (length 2.54) (name "K" (effects (font (size 1.27 1.27)))) (number "1" (effects (font (size 1.27 1.27)))))
        (pin passive line (at 3.81 0 180) (length 2.54) (name "A" (effects (font (size 1.27 1.27)))) (number "2" (effects (font (size 1.27 1.27)))))
      )
    )
    (symbol "Device:LED" (pin_numbers hide) (pin_names (offset 1.016) hide) (in_bom yes) (on_board yes)
      (property "Reference" "D" (at 0 2.54 0) (effects (font (size 1.27 1.27))))
      (property "Value" "LED" (at 0 -2.54 0) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "LED_0_1"
        (polyline (pts (xy -1.27 -1.27) (xy -1.27 1.27)) (stroke (width 0.254) (type default)) (fill (type none)))
        (polyline (pts (xy 1.27 -1.27) (xy 1.27 1.27) (xy -1.27 0) (xy 1.27 -1.27)) (stroke (width 0.254) (type default)) (fill (type none)))
      )
      (symbol "LED_1_1"
        (pin passive line (at -3.81 0 0) (length 2.54) (name "K" (effects (font (size 1.27 1.27)))) (number "1" (effects (font (size 1.27 1.27)))))
        (pin passive line (at 3.81 0 180) (length 2.54) (name "A" (effects (font (size 1.27 1.27)))) (number "2" (effects (font (size 1.27 1.27)))))
      )
    )
    (symbol "Device:Fuse" (pin_numbers hide) (pin_names (offset 0)) (in_bom yes) (on_board yes)
      (property "Reference" "F" (at 2.032 0 90) (effects (font (size 1.27 1.27))))
      (property "Value" "Fuse" (at -1.905 0 90) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "Fuse_0_1"
        (rectangle (start -0.762 -2.54) (end 0.762 2.54) (stroke (width 0.254) (type default)) (fill (type none)))
        (polyline (pts (xy 0 2.54) (xy 0 -2.54)) (stroke (width 0) (type default)) (fill (type none)))
      )
      (symbol "Fuse_1_1"
        (pin passive line (at 0 3.81 270) (length 1.27) (name "~" (effects (font (size 1.27 1.27)))) (number "1" (effects (font (size 1.27 1.27)))))
        (pin passive line (at 0 -3.81 90) (length 1.27) (name "~" (effects (font (size 1.27 1.27)))) (number "2" (effects (font (size 1.27 1.27)))))
      )
    )
    (symbol "Device:Varistor" (pin_numbers hide) (pin_names (offset 0)) (in_bom yes) (on_board yes)
      (property "Reference" "RV" (at 2.032 0 90) (effects (font (size 1.27 1.27))))
      (property "Value" "Varistor" (at -1.905 0 90) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "Varistor_0_1"
        (rectangle (start -1.016 -2.54) (end 1.016 2.54) (stroke (width 0.254) (type default)) (fill (type none)))
        (polyline (pts (xy -2.032 -2.032) (xy 1.524 1.524) (xy 1.524 2.54)) (stroke (width 0.254) (type default)) (fill (type none)))
      )
      (symbol "Varistor_1_1"
        (pin passive line (at 0 3.81 270) (length 1.27) (name "~" (effects (font (size 1.27 1.27)))) (number "1" (effects (font (size 1.27 1.27)))))
        (pin passive line (at 0 -3.81 90) (length 1.27) (name "~" (effects (font (size 1.27 1.27)))) (number "2" (effects (font (size 1.27 1.27)))))
      )
    )
    (symbol "Sarama:Q_NPN" (in_bom yes) (on_board yes)
      (property "Reference" "Q" (at 3.81 1.27 0) (effects (font (size 1.27 1.27)) (justify left)))
      (property "Value" "SS8050" (at 3.81 -1.27 0) (effects (font (size 1.27 1.27)) (justify left)))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "Q_NPN_0_1"
        (circle (center 0 0) (radius 2.794) (stroke (width 0.254) (type default)) (fill (type background)))
        (polyline (pts (xy -0.762 1.524) (xy -0.762 -1.524)) (stroke (width 0.508) (type default)) (fill (type none)))
        (polyline (pts (xy -0.762 0.762) (xy 1.27 2.032)) (stroke (width 0.254) (type default)) (fill (type none)))
        (polyline (pts (xy -0.762 -0.762) (xy 1.27 -2.032)) (stroke (width 0.254) (type default)) (fill (type none)))
      )
      (symbol "Q_NPN_1_1"
        (pin input line (at -5.08 0 0) (length 4.318) (name "B" (effects (font (size 1.0 1.0)))) (number "1" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 1.27 -5.08 90) (length 3.048) (name "E" (effects (font (size 1.0 1.0)))) (number "2" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 1.27 5.08 270) (length 3.048) (name "C" (effects (font (size 1.0 1.0)))) (number "3" (effects (font (size 1.0 1.0)))))
      )
    )
    (symbol "Sarama:PC817" (in_bom yes) (on_board yes)
      (property "Reference" "U" (at 0 5.08 0) (effects (font (size 1.27 1.27))))
      (property "Value" "PC817C_SOP4" (at 0 -5.08 0) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "PC817_0_1" (rectangle (start -3.81 3.81) (end 3.81 -3.81) (stroke (width 0.254) (type default)) (fill (type background))))
      (symbol "PC817_1_1"
        (pin passive line (at -6.35 2.54 0) (length 2.54) (name "A" (effects (font (size 1.0 1.0)))) (number "1" (effects (font (size 1.0 1.0)))))
        (pin passive line (at -6.35 -2.54 0) (length 2.54) (name "K" (effects (font (size 1.0 1.0)))) (number "2" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 6.35 -2.54 180) (length 2.54) (name "E" (effects (font (size 1.0 1.0)))) (number "3" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 6.35 2.54 180) (length 2.54) (name "C" (effects (font (size 1.0 1.0)))) (number "4" (effects (font (size 1.0 1.0)))))
      )
    )
    (symbol "Sarama:SRD_05VDC" (in_bom yes) (on_board yes)
      (property "Reference" "K" (at 0 6.35 0) (effects (font (size 1.27 1.27))))
      (property "Value" "SRD-05VDC-SL-C" (at 0 -6.35 0) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "SRD_05VDC_0_1" (rectangle (start -5.08 5.08) (end 5.08 -5.08) (stroke (width 0.254) (type default)) (fill (type background))))
      (symbol "SRD_05VDC_1_1"
        (pin passive line (at -7.62 2.54 0) (length 2.54) (name "A1" (effects (font (size 1.0 1.0)))) (number "A1" (effects (font (size 1.0 1.0)))))
        (pin passive line (at -7.62 -2.54 0) (length 2.54) (name "A2" (effects (font (size 1.0 1.0)))) (number "A2" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 7.62 2.54 180) (length 2.54) (name "NO" (effects (font (size 1.0 1.0)))) (number "14" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 7.62 0 180) (length 2.54) (name "COM" (effects (font (size 1.0 1.0)))) (number "11" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 7.62 -2.54 180) (length 2.54) (name "NC" (effects (font (size 1.0 1.0)))) (number "12" (effects (font (size 1.0 1.0)))))
      )
    )
    (symbol "Sarama:HLK_10M05" (in_bom yes) (on_board yes)
      (property "Reference" "PS" (at 0 8.89 0) (effects (font (size 1.27 1.27))))
      (property "Value" "HLK-10M05" (at 0 -8.89 0) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "HLK_10M05_0_1" (rectangle (start -7.62 7.62) (end 7.62 -7.62) (stroke (width 0.254) (type default)) (fill (type background))))
      (symbol "HLK_10M05_1_1"
        (pin power_in line (at -10.16 2.54 0) (length 2.54) (name "AC_L" (effects (font (size 1.0 1.0)))) (number "1" (effects (font (size 1.0 1.0)))))
        (pin power_in line (at -10.16 -2.54 0) (length 2.54) (name "AC_N" (effects (font (size 1.0 1.0)))) (number "2" (effects (font (size 1.0 1.0)))))
        (pin power_out line (at 10.16 -2.54 180) (length 2.54) (name "-Vo" (effects (font (size 1.0 1.0)))) (number "3" (effects (font (size 1.0 1.0)))))
        (pin power_out line (at 10.16 2.54 180) (length 2.54) (name "+Vo" (effects (font (size 1.0 1.0)))) (number "4" (effects (font (size 1.0 1.0)))))
      )
    )
    (symbol "Sarama:Conn_01x02" (in_bom yes) (on_board yes)
      (property "Reference" "J" (at 0 5.08 0) (effects (font (size 1.27 1.27))))
      (property "Value" "Conn_01x02" (at 0 -5.08 0) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "Conn_01x02_0_1" (rectangle (start -2.54 3.81) (end 2.54 -3.81) (stroke (width 0.254) (type default)) (fill (type background))))
      (symbol "Conn_01x02_1_1"
        (pin passive line (at 5.08 2.54 180) (length 2.54) (name "L" (effects (font (size 1.0 1.0)))) (number "1" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 5.08 -2.54 180) (length 2.54) (name "N" (effects (font (size 1.0 1.0)))) (number "2" (effects (font (size 1.0 1.0)))))
      )
    )
    (symbol "Sarama:Conn_01x03" (in_bom yes) (on_board yes)
      (property "Reference" "J" (at 0 5.08 0) (effects (font (size 1.27 1.27))))
      (property "Value" "Conn_01x03" (at 0 -5.08 0) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "Conn_01x03_0_1" (rectangle (start -2.54 3.81) (end 2.54 -3.81) (stroke (width 0.254) (type default)) (fill (type background))))
      (symbol "Conn_01x03_1_1"
        (pin passive line (at -5.08 2.54 0) (length 2.54) (name "NO" (effects (font (size 1.0 1.0)))) (number "1" (effects (font (size 1.0 1.0)))))
        (pin passive line (at -5.08 0 0) (length 2.54) (name "COM" (effects (font (size 1.0 1.0)))) (number "2" (effects (font (size 1.0 1.0)))))
        (pin passive line (at -5.08 -2.54 0) (length 2.54) (name "NC" (effects (font (size 1.0 1.0)))) (number "3" (effects (font (size 1.0 1.0)))))
      )
    )
    (symbol "Sarama:Conn_01x08" (in_bom yes) (on_board yes)
      (property "Reference" "J" (at 0 12.7 0) (effects (font (size 1.27 1.27))))
      (property "Value" "Conn_01x08" (at 0 -12.7 0) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "Conn_01x08_0_1" (rectangle (start -2.54 11.43) (end 2.54 -11.43) (stroke (width 0.254) (type default)) (fill (type background))))
      (symbol "Conn_01x08_1_1"
        (pin passive line (at 5.08 8.89 180) (length 2.54) (name "1" (effects (font (size 1.0 1.0)))) (number "1" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 5.08 6.35 180) (length 2.54) (name "2" (effects (font (size 1.0 1.0)))) (number "2" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 5.08 3.81 180) (length 2.54) (name "3" (effects (font (size 1.0 1.0)))) (number "3" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 5.08 1.27 180) (length 2.54) (name "4" (effects (font (size 1.0 1.0)))) (number "4" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 5.08 -1.27 180) (length 2.54) (name "5" (effects (font (size 1.0 1.0)))) (number "5" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 5.08 -3.81 180) (length 2.54) (name "6" (effects (font (size 1.0 1.0)))) (number "6" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 5.08 -6.35 180) (length 2.54) (name "7" (effects (font (size 1.0 1.0)))) (number "7" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 5.08 -8.89 180) (length 2.54) (name "8" (effects (font (size 1.0 1.0)))) (number "8" (effects (font (size 1.0 1.0)))))
      )
    )
    (symbol "Sarama:ESP32_DevKit_30P" (in_bom yes) (on_board yes)
      (property "Reference" "U" (at 0 22.86 0) (effects (font (size 1.27 1.27))))
      (property "Value" "ESP32-DevKit-30P" (at 0 -22.86 0) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "ESP32_DevKit_30P_0_1" (rectangle (start -10.16 20.32) (end 10.16 -20.32) (stroke (width 0.254) (type default)) (fill (type background))))
      (symbol "ESP32_DevKit_30P_1_1"
''' + "\n".join(
        f'        (pin bidirectional line (at -12.7 {17.78 - i * 2.54:.2f} 0) (length 2.54) (name "{name}" (effects (font (size 1.0 1.0)))) (number "L{num}" (effects (font (size 1.0 1.0)))))'
        for i, (num, name, _) in enumerate(ESP_LEFT_PINS)
    ) + "\n" + "\n".join(
        f'        (pin bidirectional line (at 12.7 {17.78 - i * 2.54:.2f} 180) (length 2.54) (name "{name}" (effects (font (size 1.0 1.0)))) (number "R{num}" (effects (font (size 1.0 1.0)))))'
        for i, (num, name, _) in enumerate(ESP_RIGHT_PINS)
    ) + r'''
      )
    )
  )'''


def generate_kicad_sch() -> str:
    lines: List[str] = [
        '(kicad_sch',
        '  (version 20231120)',
        '  (generator "sarama_pcb_gen")',
        '  (generator_version "3.0")',
        f'  (uuid "{det_uuid("sch_root")}")',
        '  (paper "A1")',
        '  (title_block',
        '    (title "Smart Switch Sarama 8-Ch Ultra-Compact 2-Sided (Top THT / Bottom SMD)")',
        '    (date "2026-12-29")',
        '    (rev "3.0")',
        '    (company "Sarama Techno")',
        '    (comment 1 "Board 179x75mm | 8x Relays @ 16.2mm pitch (0.7mm PnP gap) | 4-Stage Protection")',
        '    (comment 2 "Top: Large THT | Bottom: All SMD (PC817 SOP-4, SS8050, SS14, 0805, SOD-123, 2220 MOV)")',
        '  )',
        _lib_symbols_sexpr(),
    ]

    wire_idx = 0

    def add_wire(x1: float, y1: float, x2: float, y2: float) -> None:
        nonlocal wire_idx
        wire_idx += 1
        lines.append(f'  (wire (pts (xy {x1:.2f} {y1:.2f}) (xy {x2:.2f} {y2:.2f})) (stroke (width 0) (type default)) (uuid "{det_uuid(f"w_{wire_idx}")}"))')

    def add_junction(x: float, y: float) -> None:
        nonlocal wire_idx
        wire_idx += 1
        lines.append(f'  (junction (at {x:.2f} {y:.2f}) (diameter 0) (color 0 0 0 0) (uuid "{det_uuid(f"j_{wire_idx}")}"))')

    def add_label(text: str, x: float, y: float, angle: int = 0) -> None:
        nonlocal wire_idx
        wire_idx += 1
        lines.append(f'  (global_label "{text}" (shape passive) (at {x:.2f} {y:.2f} {angle}) (effects (font (size 1.27 1.27))) (uuid "{det_uuid(f"lbl_{wire_idx}_{text}")}"))')

    def add_text(text: str, x: float, y: float, size: float = 2.54) -> None:
        nonlocal wire_idx
        wire_idx += 1
        lines.append(f'  (text "{text}" (at {x:.2f} {y:.2f} 0) (effects (font (size {size:.2f} {size:.2f}) bold) (justify left)) (uuid "{det_uuid(f"txt_{wire_idx}")}"))')

    def add_sym(lib_id: str, ref: str, val: str, fp: str, x: float, y: float, angle: int = 0) -> None:
        lines.append(
            f'  (symbol (lib_id "{lib_id}") (at {x:.2f} {y:.2f} {angle}) (unit 1) (in_bom yes) (on_board yes) (uuid "{det_uuid(f"sym_{ref}")}")\n'
            f'    (property "Reference" "{ref}" (at {x:.2f} {y - 3.81:.2f} 0) (effects (font (size 1.27 1.27))))\n'
            f'    (property "Value" "{val}" (at {x:.2f} {y + 3.81:.2f} 0) (effects (font (size 1.27 1.27))))\n'
            f'    (property "Footprint" "{fp}" (at {x:.2f} {y:.2f} 0) (effects (font (size 1.27 1.27)) hide))\n'
            f'  )'
        )

    # Section 1: PSU & Protection
    add_text("1. 220V AC SURGE PROTECTION + HLK-10M05 + SMD PTC/TVS/PI-FILTER", 25.4, 22.86, 2.54)
    add_sym("Sarama:Conn_01x02", "J_AC_IN", "AC_220V_IN", "Sarama:TerminalBlock_2P_5.08mm", 35.56, 40.64, 0)
    add_sym("Device:Fuse", "F1", "2A_250VAC_TR5", "Sarama:Fuse_TR5_P5.08mm", 48.26, 38.10, 90)
    add_sym("Device:R", "NTC1", "NTC_5D-9", "Sarama:Disc_P5.08mm", 60.96, 38.10, 90)
    add_sym("Device:Varistor", "RV1", "10D471K", "Sarama:Varistor_10D471K", 71.12, 40.64, 0)
    add_sym("Device:C", "C_X1", "0.1uF_275VAC_X2", "Sarama:C_X2_P10mm", 81.28, 40.64, 0)
    add_sym("Sarama:HLK_10M05", "PS1", "HLK-10M05", "Sarama:HLK_10M05", 101.60, 40.64, 0)
    add_sym("Device:Fuse", "F_DC", "PTC_1.5A_1812", "Sarama:F_1812_SMD", 119.38, 38.10, 90)
    add_sym("Device:D_Zener", "D_TVS5", "SMBJ6.0A", "Sarama:D_SMB_SMD", 129.54, 40.64, 90)
    add_sym("Device:C", "C1", "1000uF_25V", "Sarama:CP_Radial_D10_P5", 139.70, 40.64, 0)
    add_sym("Device:C", "C2", "100nF_0805", "Sarama:C_0805_SMD", 149.86, 40.64, 0)
    add_sym("Device:L", "L_EMI", "100uH_2A_SMD", "Sarama:L_CDRH74_SMD", 162.56, 38.10, 90)
    add_sym("Device:R", "R_PWR", "1k_0805", "Sarama:R_0805_SMD", 149.86, 53.34, 90)
    add_sym("Device:LED", "D_PWR", "LED_GRN_0805", "Sarama:LED_0805_SMD", 162.56, 53.34, 180)

    add_wire(40.64, 38.10, 44.45, 38.10); add_wire(52.07, 38.10, 57.15, 38.10); add_wire(64.77, 38.10, 91.44, 38.10)
    for bx in (71.12, 81.28):
        add_wire(bx, 36.83, bx, 38.10); add_junction(bx, 38.10)
    add_wire(40.64, 43.18, 91.44, 43.18)
    for bx in (71.12, 81.28):
        add_wire(bx, 43.18, bx, 44.45); add_junction(bx, 43.18)
    add_wire(111.76, 38.10, 115.57, 38.10); add_wire(123.19, 38.10, 158.75, 38.10)
    for bx in (129.54, 139.70, 149.86):
        add_wire(bx, 36.83, bx, 38.10); add_junction(bx, 38.10)
    add_label("+5V_RLY", 154.94, 38.10, 0); add_wire(166.37, 38.10, 175.26, 38.10); add_label("+5V_ESP", 175.26, 38.10, 0)
    add_wire(111.76, 43.18, 175.26, 43.18)
    for bx in (129.54, 139.70, 149.86):
        add_wire(bx, 43.18, bx, 44.45); add_junction(bx, 43.18)
    add_label("GND", 175.26, 43.18, 0)
    add_wire(142.24, 53.34, 146.05, 53.34); add_label("+5V_RLY", 142.24, 53.34, 180)
    add_wire(153.67, 53.34, 158.75, 53.34); add_wire(166.37, 53.34, 172.72, 53.34); add_label("GND", 172.72, 53.34, 0)

    # Section 2: ESP32
    add_text("2. ESP32 DEVKIT V1 (30-PIN TOP SOCKET) + BOTTOM SMD RAIL PROTECTION", 25.4, 73.66, 2.54)
    esp_x, esp_y = 76.20, 111.76
    add_sym("Sarama:ESP32_DevKit_30P", "U_ESP", "ESP32-DevKit-30P", "Sarama:ESP32_DevKit_30P", esp_x, esp_y, 0)
    for i, (num, pname, net) in enumerate(ESP_LEFT_PINS):
        py = esp_y - 17.78 + i * 2.54
        if not net.startswith("NC_"):
            add_wire(esp_x - 12.70, py, esp_x - 20.32, py); add_label(net, esp_x - 20.32, py, 180)
    for i, (num, pname, net) in enumerate(ESP_RIGHT_PINS):
        py = esp_y - 17.78 + i * 2.54
        if not net.startswith("NC_"):
            add_wire(esp_x + 12.70, py, esp_x + 20.32, py); add_label(net, esp_x + 20.32, py, 0)

    add_sym("Device:C", "C3", "470uF_16V", "Sarama:CP_Radial_D8_P3.5", 45.72, 149.86, 0)
    add_sym("Device:C", "C4", "100nF_0805", "Sarama:C_0805_SMD", 55.88, 149.86, 0)
    add_wire(38.10, 146.05, 60.96, 146.05); add_wire(38.10, 153.67, 60.96, 153.67)
    add_label("+5V_ESP", 38.10, 146.05, 180); add_label("GND", 38.10, 153.67, 180)

    add_sym("Device:C", "C_3V3", "22uF_1206", "Sarama:C_1206_SMD", 78.74, 149.86, 0)
    add_sym("Device:D_Zener", "D_TVS3", "BZT52C3V6", "Sarama:D_SOD123_SMD", 88.90, 149.86, 90)
    add_wire(71.12, 146.05, 93.98, 146.05); add_wire(71.12, 153.67, 93.98, 153.67)
    add_label("+3V3", 71.12, 146.05, 180); add_label("GND", 71.12, 153.67, 180)

    add_sym("Device:R", "R_STAT", "470R_0805", "Sarama:R_0805_SMD", 116.84, 149.86, 90)
    add_sym("Device:LED", "D_STAT", "LED_BLU_0805", "Sarama:LED_0805_SMD", 129.54, 149.86, 180)
    add_wire(106.68, 149.86, 113.03, 149.86); add_label("LED_STAT", 106.68, 149.86, 180)
    add_wire(120.65, 149.86, 125.73, 149.86); add_wire(133.35, 149.86, 139.70, 149.86); add_label("GND", 139.70, 149.86, 0)

    # Section 3: Switch inputs
    add_text("3. 8x WALL SWITCH INPUTS (BOTTOM SMD: 1k 0805 + 100nF 0805 + BZT52C3V3 SOD-123)", 25.4, 175.26, 2.54)
    add_sym("Sarama:Conn_01x08", "J_SW_1_4", "SW_CH1_4", "Sarama:TerminalBlock_8P_3.81mm", 35.56, 208.28, 0)
    add_sym("Sarama:Conn_01x08", "J_SW_5_8", "SW_CH5_8", "Sarama:TerminalBlock_8P_3.81mm", 35.56, 256.54, 0)
    for idx in range(8):
        ch = idx + 1
        block_y = 208.28 if idx < 4 else 256.54
        local_idx = idx % 4
        sig_y = block_y - 8.89 + (local_idx * 2) * 2.54
        gnd_y = block_y - 8.89 + (local_idx * 2 + 1) * 2.54
        rx, cx, zx = 55.88, 71.12, 83.82
        add_sym("Device:R", f"R_SW{ch}", "1k_0805", "Sarama:R_0805_SMD", rx, sig_y, 90)
        add_sym("Device:C", f"C_SW{ch}", "100nF_0805", "Sarama:C_0805_SMD", cx, sig_y + 3.81, 0)
        add_sym("Device:D_Zener", f"D_SW{ch}", "BZT52C3V3", "Sarama:D_SOD123_SMD", zx, sig_y + 3.81, 90)
        add_wire(40.64, sig_y, rx - 3.81, sig_y); add_wire(rx + 3.81, sig_y, 96.52, sig_y)
        add_junction(cx, sig_y); add_junction(zx, sig_y); add_label(f"SW_CH{ch}", 96.52, sig_y, 0)
        add_wire(40.64, gnd_y, 45.72, gnd_y); add_label("GND", 45.72, gnd_y, 0)
        add_label("GND", cx, sig_y + 7.62, 0); add_label("GND", zx, sig_y + 7.62, 0)

    # Section 4: 8x Relay Channels
    add_text("4. 8x RELAYS (TOP) + BOTTOM SMD OPTO DRIVERS (PC817 SOP-4 + SS8050 + SS14 + 2220 MOV)", 198.12, 22.86, 2.54)
    for idx, ch_info in enumerate(CHANNELS):
        ch = ch_info["ch"]
        col = idx // 4; row = idx % 4
        ox = 210.82 + col * 185.42; oy = 50.80 + row * 68.58
        add_text(f"CH{ch} — GPIO{ch_info['relay_gpio']} ({ch_info['vpin']})", ox - 10.16, oy - 17.78, 1.8)
        add_sym("Device:R", f"R_OP{ch}", "330R_0805", "Sarama:R_0805_SMD", ox, oy - 2.54, 90)
        add_sym("Sarama:PC817", f"U{ch}", "PC817C_SOP4", "Sarama:PC817_SOP4_SMD", ox + 20.32, oy, 0)
        add_sym("Device:R", f"R_B{ch}", "1k_0805", "Sarama:R_0805_SMD", ox + 40.64, oy + 2.54, 90)
        add_sym("Device:R", f"R_PD{ch}", "10k_0805", "Sarama:R_0805_SMD", ox + 48.26, oy + 10.16, 0)
        add_sym("Sarama:Q_NPN", f"Q{ch}", "SS8050", "Sarama:SOT23_SMD", ox + 60.96, oy + 2.54, 0)
        add_sym("Device:D", f"D{ch}", "SS14", "Sarama:D_SMA_SMD", ox + 76.20, oy - 7.62, 90)
        add_sym("Device:R", f"R_LD{ch}", "1k_0805", "Sarama:R_0805_SMD", ox + 86.36, oy - 12.70, 0)
        add_sym("Device:LED", f"LD{ch}", "LED_RED_0805", "Sarama:LED_0805_SMD", ox + 86.36, oy - 2.54, 270)
        add_sym("Sarama:SRD_05VDC", f"K{ch}", "SRD-05VDC-SL-C", "Sarama:Relay_SRD_05VDC", ox + 106.68, oy - 7.62, 0)
        add_sym("Device:Varistor", f"RV_OUT{ch}", "MOV_2220_300VAC", "Sarama:MOV_2220_SMD", ox + 124.46, oy - 8.89, 0)
        add_sym("Sarama:Conn_01x03", f"J_OUT{ch}", f"AC_CH{ch}", "Sarama:TerminalBlock_3P_5.08mm", ox + 142.24, oy - 7.62, 0)

        add_wire(ox - 10.16, oy - 2.54, ox - 3.81, oy - 2.54); add_label("+3V3", ox - 10.16, oy - 2.54, 180)
        add_wire(ox + 3.81, oy - 2.54, ox + 13.97, oy - 2.54)
        add_wire(ox - 10.16, oy + 2.54, ox + 13.97, oy + 2.54); add_label(f"RLY_CH{ch}", ox - 10.16, oy + 2.54, 180)
        add_wire(ox + 26.67, oy - 2.54, ox + 33.02, oy - 2.54); add_label("+5V_RLY", ox + 33.02, oy - 2.54, 0)
        add_wire(ox + 26.67, oy + 2.54, ox + 36.83, oy + 2.54); add_wire(ox + 44.45, oy + 2.54, ox + 55.88, oy + 2.54)
        add_wire(ox + 48.26, oy + 2.54, ox + 48.26, oy + 6.35); add_junction(ox + 48.26, oy + 2.54)
        add_label("GND", ox + 48.26, oy + 13.97, 0); add_label("GND", ox + 62.23, oy + 7.62, 0)
        add_wire(ox + 62.23, oy - 2.54, ox + 62.23, oy - 5.08); add_wire(ox + 62.23, oy - 5.08, ox + 99.06, oy - 5.08)
        add_wire(ox + 76.20, oy - 3.81, ox + 76.20, oy - 5.08); add_junction(ox + 76.20, oy - 5.08)
        add_wire(ox + 71.12, oy - 10.16, ox + 99.06, oy - 10.16); add_label("+5V_RLY", ox + 71.12, oy - 10.16, 180)
        add_wire(ox + 76.20, oy - 11.43, ox + 76.20, oy - 10.16); add_junction(ox + 76.20, oy - 10.16)
        add_wire(ox + 86.36, oy - 16.51, ox + 86.36, oy - 10.16); add_junction(ox + 86.36, oy - 10.16)
        add_wire(ox + 114.30, oy - 10.16, ox + 137.16, oy - 10.16); add_wire(ox + 114.30, oy - 7.62, ox + 137.16, oy - 7.62)
        add_wire(ox + 114.30, oy - 5.08, ox + 137.16, oy - 5.08)
        add_wire(ox + 124.46, oy - 12.70, ox + 124.46, oy - 10.16); add_junction(ox + 124.46, oy - 10.16)
        add_wire(ox + 124.46, oy - 7.62, ox + 124.46, oy - 5.08); add_junction(ox + 124.46, oy - 7.62)

    lines.append(')')
    return "\n".join(lines) + "\n"


# =============================================================================
# 4. 2-SIDED FOOTPRINTS (TOP = LARGE THT, BOTTOM = ALL SMD)
# =============================================================================
@dataclass
class PadDef:
    num: str
    kind: str
    shape: str
    dx: float
    dy: float
    sx: float
    sy: float
    drill: float = 0.0
    layers: str = '"*.Cu" "*.Mask"'
    net: str = ""


@dataclass
class FootprintInst:
    ref: str
    value: str
    fp_name: str
    x: float
    y: float
    rot: float
    pads: List[PadDef]
    courtyard: Tuple[float, float, float, float]
    silk_rect: Tuple[float, float, float, float] | None = None
    lcsc: str = ""
    desc: str = ""
    side: str = "top"

    def pad_abs(self, pad_num: str) -> Tuple[float, float, str]:
        c = math.cos(math.radians(self.rot))
        s = math.sin(math.radians(self.rot))
        for p in self.pads:
            if p.num == pad_num:
                bx = self.x + p.dx * c + p.dy * s
                by = self.y - p.dx * s + p.dy * c
                return (round(bx, 3), round(by, 3), p.net)
        raise KeyError(f"Pad {pad_num} not found in {self.ref}")


def _make_mounting_hole(ref: str, x: float, y: float) -> FootprintInst:
    return FootprintInst(
        ref=ref, value="M3_Hole", fp_name="Sarama:MountingHole_3.2mm_M3", x=x, y=y, rot=0.0, side="top",
        pads=[PadDef("1", "np_thru_hole", "circle", 0.0, 0.0, 3.2, 3.2, 3.2, '"*.Cu" "*.Mask"', "")],
        courtyard=(-2.8, -2.8, 2.8, 2.8), silk_rect=None, lcsc="", desc="M3 Mounting Hole (3.2mm NPTH)",
    )


def _make_tb_2p_508(ref: str, val: str, x: float, y: float, n1: str, n2: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:TerminalBlock_2P_5.08mm", x=x, y=y, rot=0.0, side="top",
        pads=[
            PadDef("1", "thru_hole", "rect",   -2.54, 0.0, 2.7, 2.7, 1.4, '"*.Cu" "*.Mask"', n1),
            PadDef("2", "thru_hole", "circle",  2.54, 0.0, 2.7, 2.7, 1.4, '"*.Cu" "*.Mask"', n2),
        ],
        courtyard=(-5.3, -3.9, 5.3, 3.9), silk_rect=(-5.1, -3.7, 5.1, 3.7),
        lcsc="C8464", desc="Screw Terminal 2P 5.08mm 15A/300V AC Mains Input (TOP)",
    )


def _make_fuse_tr5(ref: str, x: float, y: float) -> FootprintInst:
    return FootprintInst(
        ref=ref, value="2A_250VAC_TR5", fp_name="Sarama:Fuse_TR5_P5.08mm", x=x, y=y, rot=0.0, side="top",
        pads=[
            PadDef("1", "thru_hole", "rect",   -2.54, 0.0, 2.2, 2.2, 1.0, '"*.Cu" "*.Mask"', "AC_L"),
            PadDef("2", "thru_hole", "circle",  2.54, 0.0, 2.2, 2.2, 1.0, '"*.Cu" "*.Mask"', "AC_L_FUSED"),
        ],
        courtyard=(-4.5, -2.3, 4.5, 2.3), silk_rect=(-4.25, -2.0, 4.25, 2.0),
        lcsc="C108620", desc="Compact Radial Microfuse TR5/392 2A 250VAC Slow-Blow (TOP)",
    )


def _make_disc_p508(ref: str, val: str, x: float, y: float, rot: float, n1: str, n2: str, lcsc: str, desc: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:Disc_P5.08mm", x=x, y=y, rot=rot, side="top",
        pads=[
            PadDef("1", "thru_hole", "rect",   -2.54, 0.0, 2.1, 2.1, 1.0, '"*.Cu" "*.Mask"', n1),
            PadDef("2", "thru_hole", "circle",  2.54, 0.0, 2.1, 2.1, 1.0, '"*.Cu" "*.Mask"', n2),
        ],
        courtyard=(-4.2, -1.9, 4.2, 1.9), silk_rect=(-3.9, -1.6, 3.9, 1.6), lcsc=lcsc, desc=desc,
    )


def _make_varistor_tht(ref: str, val: str, x: float, y: float, n1: str, n2: str, lcsc: str, desc: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value=val, fp_name=f"Sarama:Varistor_{val}", x=x, y=y, rot=0.0, side="top",
        pads=[
            PadDef("1", "thru_hole", "circle", -2.54, 0.0, 2.1, 2.1, 1.0, '"*.Cu" "*.Mask"', n1),
            PadDef("2", "thru_hole", "circle",  2.54, 0.0, 2.1, 2.1, 1.0, '"*.Cu" "*.Mask"', n2),
        ],
        courtyard=(-5.2, -2.1, 5.2, 2.1), silk_rect=(-5.0, -1.9, 5.0, 1.9), lcsc=lcsc, desc=desc,
    )


def _make_x2_cap_p10(ref: str, x: float, y: float) -> FootprintInst:
    return FootprintInst(
        ref=ref, value="0.1uF_275VAC_X2", fp_name="Sarama:C_X2_P10mm", x=x, y=y, rot=0.0, side="top",
        pads=[
            PadDef("1", "thru_hole", "circle", -5.0, 0.0, 2.1, 2.1, 1.0, '"*.Cu" "*.Mask"', "AC_L_PROT"),
            PadDef("2", "thru_hole", "circle",  5.0, 0.0, 2.1, 2.1, 1.0, '"*.Cu" "*.Mask"', "AC_N"),
        ],
        courtyard=(-6.8, -2.6, 6.8, 2.6), silk_rect=(-6.5, -2.4, 6.5, 2.4),
        lcsc="C19791", desc="Compact Safety Film Cap X2 0.1uF 275VAC P10mm (TOP)",
    )


def _make_hlk_10m05(ref: str, x: float, y: float) -> FootprintInst:
    return FootprintInst(
        ref=ref, value="HLK-10M05", fp_name="Sarama:HLK_10M05", x=x, y=y, rot=0.0, side="top",
        pads=[
            PadDef("1", "thru_hole", "oval",   -5.0, -20.3, 2.4, 2.4, 1.2, '"*.Cu" "*.Mask"', "AC_L_PROT"),
            PadDef("2", "thru_hole", "oval",    5.0, -20.3, 2.4, 2.4, 1.2, '"*.Cu" "*.Mask"', "AC_N"),
            PadDef("3", "thru_hole", "circle", -7.5,  20.3, 2.2, 2.2, 1.1, '"*.Cu" "*.Mask"', "GND"),
            PadDef("4", "thru_hole", "rect",    7.5,  20.3, 2.2, 2.2, 1.1, '"*.Cu" "*.Mask"', "+5V_RAW"),
        ],
        courtyard=(-14.2, -23.7, 14.2, 23.7), silk_rect=(-14.0, -23.5, 14.0, 23.5),
        lcsc="C209905", desc="AC-DC Module Hi-Link HLK-10M05 220VAC->5V 2A 10W (TOP)",
    )


def _make_tb_3p_508(ref: str, val: str, x: float, y: float, n1: str, n2: str, n3: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:TerminalBlock_3P_5.08mm", x=x, y=y, rot=0.0, side="top",
        pads=[
            PadDef("1", "thru_hole", "rect",   -5.08, 0.0, 2.7, 2.7, 1.4, '"*.Cu" "*.Mask"', n1),
            PadDef("2", "thru_hole", "circle",  0.00, 0.0, 2.7, 2.7, 1.4, '"*.Cu" "*.Mask"', n2),
            PadDef("3", "thru_hole", "circle",  5.08, 0.0, 2.7, 2.7, 1.4, '"*.Cu" "*.Mask"', n3),
        ],
        courtyard=(-7.65, -3.85, 7.65, 3.85), silk_rect=(-7.60, -3.75, 7.60, 3.75),
        lcsc="C8465", desc="Screw Terminal 3P 5.08mm 15A/300V KF301-3P (TOP)",
    )


def _make_srd_relay(ref: str, x: float, y: float, n_a1: str, n_a2: str, n_com: str, n_no: str, n_nc: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value="SRD-05VDC-SL-C", fp_name="Sarama:Relay_SRD_05VDC", x=x, y=y, rot=0.0, side="top",
        pads=[
            PadDef("A1", "thru_hole", "circle", -6.0,  6.1, 2.0, 2.0, 1.0, '"*.Cu" "*.Mask"', n_a1),
            PadDef("A2", "thru_hole", "circle",  6.0,  6.1, 2.0, 2.0, 1.0, '"*.Cu" "*.Mask"', n_a2),
            PadDef("11", "thru_hole", "oval",    0.0,  4.1, 2.5, 2.5, 1.3, '"*.Cu" "*.Mask"', n_com),
            PadDef("14", "thru_hole", "oval",   -6.0, -6.1, 2.5, 2.5, 1.3, '"*.Cu" "*.Mask"', n_no),
            PadDef("12", "thru_hole", "oval",    6.0, -6.1, 2.5, 2.5, 1.3, '"*.Cu" "*.Mask"', n_nc),
        ],
        courtyard=(-7.80, -9.55, 7.80, 9.55), silk_rect=(-7.75, -9.50, 7.75, 9.50),
        lcsc="C35449", desc="Relay 5VDC 10A/250VAC Songle SRD-05VDC-SL-C (TOP, 16.2mm PnP pitch)",
    )


def _make_tb_8p_381(ref: str, val: str, x: float, y: float, nets: List[str]) -> FootprintInst:
    pitch = 3.81
    half = (len(nets) - 1) * pitch / 2.0
    pads = [
        PadDef(str(i + 1), "thru_hole", "rect" if i == 0 else "circle",
               round(-half + i * pitch, 3), 0.0, 2.1, 2.1, 1.1, '"*.Cu" "*.Mask"', nets[i])
        for i in range(len(nets))
    ]
    w = half + 2.4
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:TerminalBlock_8P_3.81mm", x=x, y=y, rot=0.0, side="top",
        pads=pads, courtyard=(-w, -3.5, w, 3.5), silk_rect=(-w + 0.2, -3.3, w - 0.2, 3.3),
        lcsc="C72639", desc="Screw Terminal 8P 3.81mm Wall Switch Inputs (TOP)",
    )


def _make_cap_radial(ref: str, val: str, x: float, y: float, rot: float, pitch: float, dia: float, n_pos: str, n_neg: str, lcsc: str, desc: str) -> FootprintInst:
    r = dia / 2.0
    return FootprintInst(
        ref=ref, value=val, fp_name=f"Sarama:CP_Radial_D{dia:g}_P{pitch:g}", x=x, y=y, rot=rot, side="top",
        pads=[
            PadDef("1", "thru_hole", "rect",   -pitch / 2.0, 0.0, 1.9, 1.9, 0.9, '"*.Cu" "*.Mask"', n_pos),
            PadDef("2", "thru_hole", "circle",  pitch / 2.0, 0.0, 1.9, 1.9, 0.9, '"*.Cu" "*.Mask"', n_neg),
        ],
        courtyard=(-r - 0.4, -r - 0.4, r + 0.4, r + 0.4), silk_rect=(-r, -r, r, r), lcsc=lcsc, desc=desc,
    )


def _make_esp32_30p_horiz(ref: str, x: float, y: float) -> FootprintInst:
    pads: List[PadDef] = []
    for i, (num, pname, net) in enumerate(ESP_LEFT_PINS):
        dx = round(17.78 - i * 2.54, 3)
        pads.append(PadDef(f"L{num}", "thru_hole", "rect" if num == 1 else "circle",
                           dx, -12.70, 1.7, 1.7, 1.0, '"*.Cu" "*.Mask"', "" if net.startswith("NC_") else net))
    for i, (num, pname, net) in enumerate(ESP_RIGHT_PINS):
        dx = round(17.78 - i * 2.54, 3)
        pads.append(PadDef(f"R{num}", "thru_hole", "rect" if num == 1 else "circle",
                           dx,  12.70, 1.7, 1.7, 1.0, '"*.Cu" "*.Mask"', "" if net.startswith("NC_") else net))
    return FootprintInst(
        ref=ref, value="ESP32-DevKit-30P", fp_name="Sarama:ESP32_DevKit_30P", x=x, y=y, rot=0.0, side="top",
        pads=pads, courtyard=(-25.8, -14.2, 26.0, 14.2), silk_rect=(-25.5, -14.0, 25.8, 14.0),
        lcsc="C124375", desc="2x 15-Pin 2.54mm Female Header Socket for ESP32 DevKit V1 30-Pin (TOP)",
    )


# --- BOTTOM SIDE (B.Cu): ALL SMD Components ---
SMD_B_LAYERS = '"B.Cu" "B.Paste" "B.Mask"'


def _make_smd_2pad_b(ref: str, val: str, fp_name: str, x: float, y: float, rot: float, pad_dx: float, sx: float, sy: float, cw: float, ch: float, n1: str, n2: str, lcsc: str, desc: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value=val, fp_name=fp_name, x=x, y=y, rot=rot, side="bottom",
        pads=[
            PadDef("1", "smd", "roundrect", -pad_dx, 0.0, sx, sy, 0.0, SMD_B_LAYERS, n1),
            PadDef("2", "smd", "roundrect",  pad_dx, 0.0, sx, sy, 0.0, SMD_B_LAYERS, n2),
        ],
        courtyard=(-cw, -ch, cw, ch), silk_rect=(-cw + 0.2, -ch + 0.2, cw - 0.2, ch - 0.2),
        lcsc=lcsc, desc=desc,
    )


def _make_r_0805_b(ref: str, val: str, x: float, y: float, rot: float, n1: str, n2: str, lcsc: str, desc: str) -> FootprintInst:
    return _make_smd_2pad_b(ref, val, "Sarama:R_0805_SMD", x, y, rot, 0.95, 0.95, 1.2, 1.55, 0.85, n1, n2, lcsc, desc)


def _make_c_0805_b(ref: str, val: str, x: float, y: float, rot: float, n1: str, n2: str, lcsc: str, desc: str) -> FootprintInst:
    return _make_smd_2pad_b(ref, val, "Sarama:C_0805_SMD", x, y, rot, 0.95, 0.95, 1.2, 1.55, 0.85, n1, n2, lcsc, desc)


def _make_c_1206_b(ref: str, val: str, x: float, y: float, rot: float, n1: str, n2: str, lcsc: str, desc: str) -> FootprintInst:
    return _make_smd_2pad_b(ref, val, "Sarama:C_1206_SMD", x, y, rot, 1.45, 1.1, 1.6, 2.15, 1.05, n1, n2, lcsc, desc)


def _make_led_0805_b(ref: str, val: str, x: float, y: float, rot: float, nk: str, na: str, lcsc: str, desc: str) -> FootprintInst:
    return _make_smd_2pad_b(ref, val, "Sarama:LED_0805_SMD", x, y, rot, 0.95, 0.95, 1.2, 1.55, 0.85, nk, na, lcsc, desc)


def _make_sod123_b(ref: str, val: str, x: float, y: float, rot: float, nk: str, na: str, lcsc: str, desc: str) -> FootprintInst:
    return _make_smd_2pad_b(ref, val, "Sarama:D_SOD123_SMD", x, y, rot, 1.65, 0.9, 1.15, 2.25, 0.9, nk, na, lcsc, desc)


def _make_sma_b(ref: str, val: str, x: float, y: float, rot: float, nk: str, na: str, lcsc: str, desc: str) -> FootprintInst:
    return _make_smd_2pad_b(ref, val, "Sarama:D_SMA_SMD", x, y, rot, 1.95, 1.35, 1.5, 2.8, 1.3, nk, na, lcsc, desc)


def _make_smb_b(ref: str, val: str, x: float, y: float, rot: float, nk: str, na: str, lcsc: str, desc: str) -> FootprintInst:
    return _make_smd_2pad_b(ref, val, "Sarama:D_SMB_SMD", x, y, rot, 2.15, 1.55, 2.1, 3.1, 1.85, nk, na, lcsc, desc)


def _make_ptc_1812_b(ref: str, val: str, x: float, y: float, rot: float, n1: str, n2: str) -> FootprintInst:
    return _make_smd_2pad_b(ref, val, "Sarama:F_1812_SMD", x, y, rot, 2.1, 1.5, 3.0, 3.0, 1.8, n1, n2, "C70091", "SMD Resettable PTC Polyfuse 1.5A 1812 (BOTTOM)")


def _make_mov_2220_b(ref: str, val: str, x: float, y: float, rot: float, n1: str, n2: str) -> FootprintInst:
    return _make_smd_2pad_b(ref, val, "Sarama:MOV_2220_SMD", x, y, rot, 2.54, 1.5, 4.4, 3.4, 2.4, n1, n2, "C2895521", "SMD High-Voltage MOV 2220 300VAC Contact Snubber (BOTTOM)")


def _make_inductor_smd_b(ref: str, val: str, x: float, y: float, rot: float, n1: str, n2: str) -> FootprintInst:
    return _make_smd_2pad_b(ref, val, "Sarama:L_CDRH74_SMD", x, y, rot, 2.8, 2.2, 3.2, 4.0, 3.7, n1, n2, "C167222", "SMD Shielded Power Inductor 100uH 2A CDRH74 Pi-Filter (BOTTOM)")


def _make_sot23_b(ref: str, val: str, x: float, y: float, rot: float, nb: str, ne: str, nc: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:SOT23_SMD", x=x, y=y, rot=rot, side="bottom",
        pads=[
            PadDef("1", "smd", "roundrect", -0.95,  1.05, 0.65, 0.85, 0.0, SMD_B_LAYERS, nb),
            PadDef("2", "smd", "roundrect",  0.95,  1.05, 0.65, 0.85, 0.0, SMD_B_LAYERS, ne),
            PadDef("3", "smd", "roundrect",  0.00, -1.05, 0.65, 0.85, 0.0, SMD_B_LAYERS, nc),
        ],
        courtyard=(-1.7, -1.7, 1.7, 1.7), silk_rect=(-1.45, -0.65, 1.45, 0.65),
        lcsc="C2150", desc="NPN Transistor SS8050 1.5A SOT-23 (BOTTOM)",
    )


def _make_pc817_sop4_horiz_b(ref: str, x: float, y: float, na: str, nk: str, ne: str, nc: str) -> FootprintInst:
    """PC817C SOP-4 SMD oriented HORIZONTALLY (only 4.5mm tall x 8.4mm wide!) for ultra-slim strip."""
    # Left side = input LED: A(1) at (-3.1, -1.27), K(2) at (-3.1, +1.27)
    # Right side = output phototransistor: E(3) at (+3.1, +1.27), C(4) at (+3.1, -1.27)
    return FootprintInst(
        ref=ref, value="PC817C_SOP4", fp_name="Sarama:PC817_SOP4_SMD", x=x, y=y, rot=0.0, side="bottom",
        pads=[
            PadDef("1", "smd", "roundrect", -3.1, -1.27, 1.6, 1.15, 0.0, SMD_B_LAYERS, na),
            PadDef("2", "smd", "roundrect", -3.1,  1.27, 1.6, 1.15, 0.0, SMD_B_LAYERS, nk),
            PadDef("3", "smd", "roundrect",  3.1,  1.27, 1.6, 1.15, 0.0, SMD_B_LAYERS, ne),
            PadDef("4", "smd", "roundrect",  3.1, -1.27, 1.6, 1.15, 0.0, SMD_B_LAYERS, nc),
        ],
        courtyard=(-4.2, -2.25, 4.2, 2.25), silk_rect=(-2.1, -2.1, 2.1, 2.1),
        lcsc="C78162", desc="Optocoupler PC817C SOP-4 SMD (BOTTOM)",
    )


# =============================================================================
# 5. ULTRA-COMPACT 179 x 75 mm 2-SIDED FLOORPLAN (ZERO COLLISION BY DESIGN)
# =============================================================================
def build_board_data() -> List[FootprintInst]:
    fps: List[FootprintInst] = []

    # --- 4 Corner M3 Mounting Holes ---
    for i, (mx, my) in enumerate([(4.0, 4.0), (175.0, 4.0), (4.0, 71.0), (175.0, 71.0)], start=1):
        fps.append(_make_mounting_hole(f"H{i}", mx, my))

    # --- TOP SIDE (F.Cu): 31 LARGE THT COMPONENTS ONLY ---
    # 1. Compact AC Input & Protection (Left X=8..37, Y=2..18 -> strictly ABOVE PS1!)
    fps.append(_make_tb_2p_508("J_AC_IN", "AC_220V_IN", 13.5, 6.0, "AC_L", "AC_N"))
    fps.append(_make_fuse_tr5("F1", 25.0, 6.0))
    fps.append(_make_disc_p508("NTC1", "NTC_5D-9", 34.5, 6.2, 270.0, "AC_L_FUSED", "AC_L_PROT", "C36363", "NTC Inrush Limiter 5D-9 (TOP)"))
    fps.append(_make_varistor_tht("RV1", "10D471K", 13.5, 14.5, "AC_L_PROT", "AC_N", "C72043", "AC Surge MOV 10D471K 300VAC (TOP)"))
    fps.append(_make_x2_cap_p10("C_X1", 27.5, 14.5))
    fps.append(_make_hlk_10m05("PS1", 22.0, 43.0))  # AC pins (17/27, 22.7), DC pins (14.5/29.5, 63.3)

    # 2. Bulk Electrolytic Capacitors (TOP, stacked neatly right beside HLK-10M05 & L_EMI Pi-Filter — leaves ESP32 Micro-USB 100% unobstructed!)
    #    C1 at (41.8, 65.5) -> X=36.4..47.2, Y=60.1..70.9 (clear of PS1 36.2 & J_SW_1_4 47.5)
    #    C3 at (42.0, 53.8) -> X=37.6..46.4, Y=49.4..58.2 (right next to L_EMI output, 1.9mm above C1, zero overlap with USB!)
    fps.append(_make_cap_radial("C1", "1000uF_25V", 41.8, 65.5, 270.0, 5.0, 10.0, "+5V_RLY", "GND", "C72508", "Bulk Electrolytic Cap 1000uF 25V (TOP)"))
    fps.append(_make_cap_radial("C3", "470uF_16V", 42.0, 53.8, 270.0, 3.5, 8.0, "+5V_ESP", "GND", "C134791", "ESP32 Bulk Cap 470uF 16V (TOP)"))

    # 3. 8x Tightly Packed AC Terminals & Relays (TOP, 16.2mm pitch -> 0.70mm PnP gap!)
    for idx, ch_info in enumerate(CHANNELS):
        ch = ch_info["ch"]
        cx = round(RELAY_X0 + idx * RELAY_PITCH, 3)
        fps.append(_make_tb_3p_508(f"J_OUT{ch}", f"AC_CH{ch}", cx, 6.0, f"CH{ch}_NO", f"CH{ch}_COM", f"CH{ch}_NC"))
        fps.append(_make_srd_relay(f"K{ch}", cx, 21.0, "+5V_RLY", f"COIL_CH{ch}", f"CH{ch}_COM", f"CH{ch}_NO", f"CH{ch}_NC"))

    # 4. 2x Wall Switch Screw Terminals (TOP, bottom edge Y=69.5, X cleanly flanked by C1 & C3!)
    sw_nets_1_4 = ["SW_TERM_1", "GND", "SW_TERM_2", "GND", "SW_TERM_3", "GND", "SW_TERM_4", "GND"]
    sw_nets_5_8 = ["SW_TERM_5", "GND", "SW_TERM_6", "GND", "SW_TERM_7", "GND", "SW_TERM_8", "GND"]
    fps.append(_make_tb_8p_381("J_SW_1_4", "SW_CH1_4", 63.2, 69.5, sw_nets_1_4))
    fps.append(_make_tb_8p_381("J_SW_5_8", "SW_CH5_8", 94.8, 69.5, sw_nets_5_8))

    # 5. ESP32 DevKit V1 30-Pin Socket (TOP, bottom-right at X=145.5, Y=58.5: L-row Y=45.8, R-row Y=71.2)
    fps.append(_make_esp32_30p_horiz("U_ESP", 145.5, 58.5))

    # --- BOTTOM SIDE (B.Cu): ALL 107 SMD COMPONENTS! ---
    # 1. DC +5V Protection & Pi-Filter SMD (underneath PS1 LV half Y=48..60 — zero THT pads!)
    fps.append(_make_ptc_1812_b("F_DC", "PTC_1.5A_1812", 29.5, 58.0, 270.0, "+5V_RLY", "+5V_RAW"))
    fps.append(_make_smb_b("D_TVS5", "SMBJ6.0A", 21.5, 57.5, 270.0, "+5V_RLY", "GND", "C88296", "TVS 600W SMBJ6.0A 5V OVP (BOTTOM)"))
    fps.append(_make_c_0805_b("C2", "100nF_0805", 15.0, 57.5, 270.0, "+5V_RLY", "GND", "C49678", "Decoupling Cap 100nF 0805 (BOTTOM)"))
    fps.append(_make_inductor_smd_b("L_EMI", "100uH_2A_SMD", 32.8, 49.0, 0.0, "+5V_RLY", "+5V_ESP"))
    fps.append(_make_r_0805_b("R_PWR", "1k_0805", 12.5, 50.5, 0.0, "+5V_RLY", "LED_PWR_A", "C17513", "Power LED Resistor 1k 0805 (BOTTOM)"))
    fps.append(_make_led_0805_b("D_PWR", "LED_GRN_0805", 19.0, 50.5, 180.0, "GND", "LED_PWR_A", "C2297", "Power Indicator LED Green 0805 (BOTTOM)"))

    # 2. 8x ULTRA-SLIM BOTTOM SMD RELAY DRIVER CELLS (Y = 30.2 .. 42.6 — 100% ABOVE U_ESP & RF KEEP-OUT!)
    for idx, ch_info in enumerate(CHANNELS):
        ch = ch_info["ch"]
        cx = round(RELAY_X0 + idx * RELAY_PITCH, 3)

        # AC Contact 2220 MOV Snubber (B.Cu at Y=10.5, right between J_OUT Y=6.0 and K NO/NC Y=14.9)
        fps.append(_make_mov_2220_b(f"RV_OUT{ch}", "MOV_2220_300VAC", round(cx - 2.54, 3), 10.5, 0.0, f"CH{ch}_NO", f"CH{ch}_COM"))

        # Row 1 (Y = 31.6): D_x (SS14 SMA) left + Q_x (SS8050 SOT-23) right
        fps.append(_make_sma_b(f"D{ch}", "SS14", round(cx - 2.2, 3), 31.5, 0.0, "+5V_RLY", f"COIL_CH{ch}", "C2480", "Flyback Diode SS14 SMA (BOTTOM)"))
        fps.append(_make_sot23_b(f"Q{ch}", "SS8050", round(cx + 4.4, 3), 31.8, 0.0, f"Q_BASE_{ch}", "GND", f"COIL_CH{ch}"))

        # Row 2 (Y = 35.4): R_LD + LD + R_B + R_PD (all 0805!)
        fps.append(_make_r_0805_b(f"R_LD{ch}", "1k_0805", round(cx - 5.2, 3), 35.4, 0.0, "+5V_RLY", f"LED_CH{ch}_A", "C17513", "Channel LED Resistor 1k 0805 (BOTTOM)"))
        fps.append(_make_led_0805_b(f"LD{ch}", "LED_RED_0805", round(cx - 1.4, 3), 35.4, 180.0, f"COIL_CH{ch}", f"LED_CH{ch}_A", "C84256", "Channel Status LED Red 0805 (BOTTOM)"))
        fps.append(_make_r_0805_b(f"R_B{ch}", "1k_0805", round(cx + 2.4, 3), 35.4, 0.0, f"Q_BASE_{ch}", f"OPTO_E_{ch}", "C17513", "Base Resistor 1k 0805 (BOTTOM)"))
        fps.append(_make_r_0805_b(f"R_PD{ch}", "10k_0805", round(cx + 5.8, 3), 35.4, 270.0, f"Q_BASE_{ch}", "GND", "C17414", "Base Pull-Down 10k 0805 (BOTTOM)"))

        # Row 3 (Y = 39.8): R_OP (0805 vertical) left + PC817C SOP-4 HORIZONTAL right (ends at Y = 42.05!)
        fps.append(_make_r_0805_b(f"R_OP{ch}", "330R_0805", round(cx - 5.2, 3), 39.8, 270.0, f"OPTO_A_{ch}", "+3V3", "C17630", "Opto LED Resistor 330R 0805 (BOTTOM)"))
        fps.append(_make_pc817_sop4_horiz_b(f"U{ch}", round(cx + 1.0, 3), 39.8, f"OPTO_A_{ch}", f"RLY_CH{ch}", f"OPTO_E_{ch}", "+5V_RLY"))

    # 3. 8x Wall Switch SMD RC + 3.3V Zener ESD Clamps on BOTTOM (Y = 63.2, right above shifted J_SW Y = 69.5!)
    for idx in range(8):
        ch = idx + 1
        tb_x = 63.2 if idx < 4 else 94.8
        local_pin = (idx % 4) * 2
        px = round(tb_x - 3.5 * 3.81 + local_pin * 3.81, 3)
        fps.append(_make_r_0805_b(f"R_SW{ch}", "1k_0805", px, 63.2, 270.0, f"SW_CH{ch}", f"SW_TERM_{ch}", "C17513", "Switch Series Resistor 1k 0805 (BOTTOM)"))
        fps.append(_make_c_0805_b(f"C_SW{ch}", "100nF_0805", round(px + 2.2, 3), 63.2, 270.0, f"SW_CH{ch}", "GND", "C49678", "Switch EMI Filter 100nF 0805 (BOTTOM)"))
        fps.append(_make_sod123_b(f"D_SW{ch}", "BZT52C3V3", round(px + 4.5, 3), 63.2, 270.0, f"SW_CH{ch}", "GND", "C8062", "Switch ESD Clamp Zener 3.3V SOD-123 (BOTTOM)"))

    # 4. ESP32 Local Bottom SMD Decoupling, +3V3 Zener & Status LED (cleanly spaced for readable silkscreen!)
    fps.append(_make_c_0805_b("C4", "100nF_0805", 121.0, 51.0, 270.0, "+5V_ESP", "GND", "C49678", "ESP32 Decoupling 100nF 0805 (BOTTOM)"))
    fps.append(_make_c_1206_b("C_3V3", "22uF_1206", 118.5, 64.5, 270.0, "+3V3", "GND", "C12891", "3.3V Rail Bulk MLCC 22uF 1206 (BOTTOM)"))
    fps.append(_make_sod123_b("D_TVS3", "BZT52C3V6", 123.8, 64.5, 270.0, "+3V3", "GND", "C8063", "3.3V Rail Zener Clamp 3.6V SOD-123 (BOTTOM)"))
    fps.append(_make_r_0805_b("R_STAT", "470R_0805", 117.0, 71.2, 0.0, "LED_STAT", "LED_STAT_A", "C17710", "Status LED Resistor 470R 0805 (BOTTOM)"))
    fps.append(_make_led_0805_b("D_STAT", "LED_BLU_0805", 122.0, 71.2, 180.0, "GND", "LED_STAT_A", "C72041", "Status LED Blue 0805 (BOTTOM)"))

    return fps


# =============================================================================
# 6. CLEAN ZERO-CROSSING 2-LAYER ROUTING
# =============================================================================
def generate_kicad_pcb(fps: List[FootprintInst]):
    fp_map = {fp.ref: fp for fp in fps}

    net_names: List[str] = [""]
    for fp in fps:
        for p in fp.pads:
            if p.net and p.net not in net_names:
                net_names.append(p.net)
    net_id: Dict[str, int] = {name: i for i, name in enumerate(net_names)}

    tracks: List[Tuple[str, float, float, float, float, float, str]] = []
    vias: List[Tuple[str, float, float, float, float]] = []

    def add_seg(net: str, x1: float, y1: float, x2: float, y2: float, width: float, layer: str) -> None:
        if math.hypot(x2 - x1, y2 - y1) > 0.01:
            tracks.append((net, round(x1, 3), round(y1, 3), round(x2, 3), round(y2, 3), width, layer))

    def add_via(net: str, x: float, y: float, size: float = 0.7, drill: float = 0.35) -> None:
        vias.append((net, round(x, 3), round(y, 3), size, drill))

    def pad_xy(ref: str, pad: str) -> Tuple[float, float]:
        x, y, _ = fp_map[ref].pad_abs(pad)
        return (x, y)

    # 1. Clean Planar 220V AC Primary PSU + Surge Protection Routing (2.0mm parallel F.Cu + B.Cu — ZERO crossings!)
    for lyr in ("F.Cu", "B.Cu"):
        p_n = pad_xy("J_AC_IN", "1"); p_l = pad_xy("J_AC_IN", "2")
        f1 = pad_xy("F1", "1"); f2 = pad_xy("F1", "2")
        ntc1 = pad_xy("NTC1", "1"); ntc2 = pad_xy("NTC1", "2")
        rv1 = pad_xy("RV1", "1"); rv2 = pad_xy("RV1", "2")
        cx1 = pad_xy("C_X1", "1"); cx2 = pad_xy("C_X1", "2")
        ps1 = pad_xy("PS1", "1"); ps2 = pad_xy("PS1", "2")

        # AC_L: J_AC_IN(2) -> F1(1)
        add_seg("AC_L", p_l[0], p_l[1], f1[0], f1[1], 2.0, lyr)
        # AC_L_FUSED: F1(2) -> NTC1(1)
        add_seg("AC_L_FUSED", f2[0], f2[1], f2[0], ntc1[1], 2.0, lyr)
        add_seg("AC_L_FUSED", f2[0], ntc1[1], ntc1[0], ntc1[1], 2.0, lyr)
        # AC_L_PROT (strictly RIGHT/TOP): NTC1(2) -> C_X1(2) -> PS1(2) & tap RV1(2) along Y=10.5
        add_seg("AC_L_PROT", ntc2[0], ntc2[1], cx2[0], cx2[1], 2.0, lyr)
        add_seg("AC_L_PROT", cx2[0], cx2[1], ps2[0], ps2[1], 2.0, lyr)
        add_seg("AC_L_PROT", ntc2[0], ntc2[1], ntc2[0], 10.5, 2.0, lyr)
        add_seg("AC_L_PROT", ntc2[0], 10.5, rv2[0], 10.5, 2.0, lyr)
        add_seg("AC_L_PROT", rv2[0], 10.5, rv2[0], rv2[1], 2.0, lyr)
        # AC_N (strictly LEFT/BOTTOM): J_AC_IN(1) -> RV1(1) -> Y=19.5 -> PS1(1) -> C_X1(1)
        add_seg("AC_N", p_n[0], p_n[1], rv1[0], rv1[1], 2.0, lyr)
        add_seg("AC_N", rv1[0], rv1[1], rv1[0], 19.5, 2.0, lyr)
        add_seg("AC_N", rv1[0], 19.5, ps1[0], 19.5, 2.0, lyr)
        add_seg("AC_N", ps1[0], 19.5, ps1[0], ps1[1], 2.0, lyr)
        add_seg("AC_N", ps1[0], 19.5, cx1[0], 19.5, 2.0, lyr)
        add_seg("AC_N", cx1[0], 19.5, cx1[0], cx1[1], 2.0, lyr)

    # 2. 8x Relay AC 220V Contacts -> Bottom 2220 MOV Snubber -> Top Screw Terminals
    for idx in range(8):
        ch = idx + 1
        k_no  = pad_xy(f"K{ch}", "14"); k_com = pad_xy(f"K{ch}", "11"); k_nc = pad_xy(f"K{ch}", "12")
        j_no  = pad_xy(f"J_OUT{ch}", "1"); j_com = pad_xy(f"J_OUT{ch}", "2"); j_nc = pad_xy(f"J_OUT{ch}", "3")
        rv_no = pad_xy(f"RV_OUT{ch}", "1"); rv_cm = pad_xy(f"RV_OUT{ch}", "2")
        for lyr in ("F.Cu", "B.Cu"):
            add_seg(f"CH{ch}_NO",  k_no[0],  k_no[1],  rv_no[0], rv_no[1], 2.2, lyr)
            add_seg(f"CH{ch}_NO",  rv_no[0], rv_no[1], j_no[0],  j_no[1],  2.2, lyr)
            add_seg(f"CH{ch}_COM", k_com[0], k_com[1], rv_cm[0], rv_cm[1], 2.2, lyr)
            add_seg(f"CH{ch}_COM", rv_cm[0], rv_cm[1], j_com[0], j_com[1], 2.2, lyr)
            add_seg(f"CH{ch}_NC",  k_nc[0],  k_nc[1],  j_nc[0],  10.5,     2.2, lyr)
            add_seg(f"CH{ch}_NC",  j_nc[0],  10.5,     j_nc[0],  j_nc[1],  2.2, lyr)

    # 3. Protected DC Power Distribution (Bottom SMD F_DC, D_TVS5, C2, L_EMI + Top C1, C3)
    p5_raw = pad_xy("PS1", "4")
    fdc1 = pad_xy("F_DC", "1"); fdc2 = pad_xy("F_DC", "2")
    tvs5_k = pad_xy("D_TVS5", "1"); c2_p = pad_xy("C2", "1")
    lemi1 = pad_xy("L_EMI", "1"); lemi2 = pad_xy("L_EMI", "2")
    rpwr1 = pad_xy("R_PWR", "1"); rpwr2 = pad_xy("R_PWR", "2"); dpwr_a = pad_xy("D_PWR", "2")
    c1_p = pad_xy("C1", "1")

    add_seg("+5V_RAW", p5_raw[0], p5_raw[1], fdc2[0], fdc2[1], 1.2, "B.Cu")
    add_seg("+5V_RLY", fdc1[0], fdc1[1], fdc1[0], 54.0, 1.2, "B.Cu")
    add_seg("+5V_RLY", 11.5, 54.0, lemi1[0], 54.0, 1.2, "B.Cu")
    add_seg("+5V_RLY", tvs5_k[0], 54.0, tvs5_k[0], tvs5_k[1], 1.0, "B.Cu")
    add_seg("+5V_RLY", c2_p[0], 54.0, c2_p[0], c2_p[1], 0.8, "B.Cu")
    add_seg("+5V_RLY", rpwr1[0], 54.0, rpwr1[0], rpwr1[1], 0.5, "B.Cu")
    add_seg("+5V_RLY", lemi1[0], 54.0, lemi1[0], lemi1[1], 1.2, "B.Cu")
    add_seg("LED_PWR_A", rpwr2[0], rpwr2[1], dpwr_a[0], dpwr_a[1], 0.35, "B.Cu")

    # +5V_RLY main trunk: from F_DC(1)/L_EMI(1) on B.Cu right to C1(1) (41.2, 63.0), then straight UP at X=38.8 on B.Cu (strictly under +5V_ESP F.Cu!) to via at (38.8, 38.5) -> F.Cu up to Y=29.2!
    add_seg("+5V_RLY", fdc1[0], 54.0, 38.8, 54.0, 1.2, "B.Cu")
    add_seg("+5V_RLY", 38.8, 54.0, 38.8, c1_p[1], 1.2, "B.Cu")
    add_seg("+5V_RLY", 38.8, c1_p[1], c1_p[0], c1_p[1], 1.2, "B.Cu")
    add_seg("+5V_RLY", 38.8, 54.0, 38.8, 38.5, 1.2, "B.Cu")
    add_via("+5V_RLY", 38.8, 38.5, 1.0, 0.5)
    add_seg("+5V_RLY", 38.8, 38.5, 38.8, 29.2, 1.4, "F.Cu")
    add_seg("+5V_RLY", 38.8, 29.2, 166.0, 29.2, 1.4, "F.Cu")
    add_seg("+5V_RLY", 38.8, 38.5, 166.0, 38.5, 0.9, "F.Cu")

    # +5V_ESP (Filtered after L_EMI!) -> exit L_EMI(2) (35.6, 49.0) -> up on B.Cu at X=35.6 to Y=44.2 -> via to F.Cu -> run across to U_ESP VIN (L15) & drop on B.Cu to C3(1) & C4(1)!
    p5_c3 = pad_xy("C3", "1"); p5_c4 = pad_xy("C4", "1"); p5_esp = pad_xy("U_ESP", "L15")
    add_seg("+5V_ESP", lemi2[0], lemi2[1], lemi2[0], 44.2, 1.0, "B.Cu")
    add_via("+5V_ESP", lemi2[0], 44.2, 1.0, 0.5)
    add_seg("+5V_ESP", lemi2[0], 44.2, p5_esp[0], 44.2, 1.0, "F.Cu")
    add_seg("+5V_ESP", p5_esp[0], 44.2, p5_esp[0], p5_esp[1], 1.0, "F.Cu")
    # Drop directly on F.Cu to C3(1) (42.0, 52.05 — strictly clear of RLY_CH1 X>=44.9!) & on B.Cu to C4(1) (121.0, 50.05)
    add_seg("+5V_ESP", p5_c3[0], 44.2, p5_c3[0], p5_c3[1], 1.0, "F.Cu")
    add_via("+5V_ESP", p5_c4[0], 44.2, 0.8, 0.4)
    add_seg("+5V_ESP", p5_c4[0], 44.2, p5_c4[0], p5_c4[1], 0.6, "B.Cu")

    # 4. +3V3 Rail from U_ESP R15 (127.22, 71.2) -> jog left to X=125.0 -> C_3V3 & D_TVS3 -> up on B.Cu to Y=42.5 on F.Cu -> R_OP1..8!
    p3v3_esp = pad_xy("U_ESP", "R15")
    c3v3_p = pad_xy("C_3V3", "1"); tvs3_k = pad_xy("D_TVS3", "1")
    add_seg("+3V3", p3v3_esp[0], p3v3_esp[1], 125.4, p3v3_esp[1], 0.6, "F.Cu")
    add_via("+3V3", 125.4, p3v3_esp[1], 0.8, 0.4)
    add_seg("+3V3", 125.4, p3v3_esp[1], 125.4, 42.5, 0.6, "B.Cu")
    add_seg("+3V3", 125.4, tvs3_k[1], tvs3_k[0], tvs3_k[1], 0.5, "B.Cu")
    add_seg("+3V3", tvs3_k[0], tvs3_k[1], c3v3_p[0], tvs3_k[1], 0.5, "B.Cu")
    add_seg("+3V3", c3v3_p[0], tvs3_k[1], c3v3_p[0], c3v3_p[1], 0.5, "B.Cu")
    add_via("+3V3", 125.4, 42.5, 0.8, 0.4)
    add_seg("+3V3", 41.0, 42.5, 156.5, 42.5, 0.6, "F.Cu")

    # 5. Per-Channel ULTRA-SLIM BOTTOM SMD Driver Routing (CH1..CH8 on B.Cu + F.Cu vias!)
    for idx in range(8):
        ch = idx + 1
        cx = round(RELAY_X0 + idx * RELAY_PITCH, 3)

        k_a1 = pad_xy(f"K{ch}", "A1"); k_a2 = pad_xy(f"K{ch}", "A2")
        d_k  = pad_xy(f"D{ch}", "1");  d_a  = pad_xy(f"D{ch}", "2")
        rld1 = pad_xy(f"R_LD{ch}", "1"); rld2 = pad_xy(f"R_LD{ch}", "2")
        ld_k = pad_xy(f"LD{ch}", "1"); ld_a = pad_xy(f"LD{ch}", "2")
        q_b  = pad_xy(f"Q{ch}", "1");  q_c  = pad_xy(f"Q{ch}", "3")
        rb1  = pad_xy(f"R_B{ch}", "1"); rb2 = pad_xy(f"R_B{ch}", "2")
        rpd1 = pad_xy(f"R_PD{ch}", "1")
        u_a  = pad_xy(f"U{ch}", "1");  u_e  = pad_xy(f"U{ch}", "3"); u_c = pad_xy(f"U{ch}", "4")
        rop1 = pad_xy(f"R_OP{ch}", "1"); rop2 = pad_xy(f"R_OP{ch}", "2")

        # +5V_RLY taps: K_A1 (F.Cu), D_K (via from F.Cu Y=29.2), R_LD1 (down left from D_K on B.Cu), U_C (via from F.Cu Y=38.5)
        add_seg("+5V_RLY", k_a1[0], 29.2, k_a1[0], k_a1[1], 0.8, "F.Cu")
        add_via("+5V_RLY", d_k[0], 29.2, 0.8, 0.4)
        add_seg("+5V_RLY", d_k[0], 29.2, d_k[0], d_k[1], 0.5, "B.Cu")
        add_seg("+5V_RLY", d_k[0], d_k[1], rld1[0], d_k[1], 0.4, "B.Cu")
        add_seg("+5V_RLY", rld1[0], d_k[1], rld1[0], rld1[1], 0.4, "B.Cu")
        add_via("+5V_RLY", u_c[0], 38.5, 0.7, 0.35)
        add_seg("+5V_RLY", u_c[0], 38.5, u_c[0], u_c[1], 0.4, "B.Cu")

        # COIL_CHx on B.Cu: K_A2 -> Q_C (right) -> D_A (left) -> down cleanly at X=ld_k[0] to LD_K (rot=180 => K is RIGHT pad!)
        add_seg(f"COIL_CH{ch}", k_a2[0], k_a2[1], k_a2[0], q_c[1], 0.5, "B.Cu")
        add_seg(f"COIL_CH{ch}", k_a2[0], q_c[1], q_c[0], q_c[1], 0.5, "B.Cu")
        add_seg(f"COIL_CH{ch}", q_c[0], q_c[1], d_a[0], q_c[1], 0.5, "B.Cu")
        add_seg(f"COIL_CH{ch}", d_a[0], q_c[1], d_a[0], d_a[1], 0.5, "B.Cu")
        add_seg(f"COIL_CH{ch}", d_a[0], d_a[1], ld_k[0], d_a[1], 0.35, "B.Cu")
        add_seg(f"COIL_CH{ch}", ld_k[0], d_a[1], ld_k[0], ld_k[1], 0.35, "B.Cu")

        # LED_CHx_A (straight short horizontal link between R_LD2 and LD_A — rot=180 puts LD_A facing R_LD2!)
        add_seg(f"LED_CH{ch}_A", rld2[0], rld2[1], ld_a[0], ld_a[1], 0.3, "B.Cu")

        # Q_BASE_x: drop straight DOWN from Q_B(1) to Y=34.25 (clear of Q_E GND at 32.85!), then branch to R_B(1) & R_PD(1)
        add_seg(f"Q_BASE_{ch}", q_b[0], q_b[1], q_b[0], 34.25, 0.25, "B.Cu")
        add_seg(f"Q_BASE_{ch}", q_b[0], 34.25, rb1[0], 34.25, 0.25, "B.Cu")
        add_seg(f"Q_BASE_{ch}", rb1[0], 34.25, rb1[0], rb1[1], 0.25, "B.Cu")
        add_seg(f"Q_BASE_{ch}", q_b[0], 34.25, rpd1[0], 34.25, 0.25, "B.Cu")
        add_seg(f"Q_BASE_{ch}", rpd1[0], 34.25, rpd1[0], rpd1[1], 0.25, "B.Cu")

        # OPTO_E_x: R_B(2) -> drop straight to Y=37.4 (clear of R_PD(2) GND at 36.35!) -> right around U_C -> U_E(3)
        add_seg(f"OPTO_E_{ch}", rb2[0], rb2[1], rb2[0], 37.4, 0.25, "B.Cu")
        add_seg(f"OPTO_E_{ch}", rb2[0], 37.4, u_e[0] + 1.9, 37.4, 0.25, "B.Cu")
        add_seg(f"OPTO_E_{ch}", u_e[0] + 1.9, 37.4, u_e[0] + 1.9, u_e[1], 0.25, "B.Cu")
        add_seg(f"OPTO_E_{ch}", u_e[0] + 1.9, u_e[1], u_e[0], u_e[1], 0.25, "B.Cu")

        # +3V3 via at Y=42.5 -> R_OP(2) -> R_OP(1) -> Opto A(1)
        add_via("+3V3", rop2[0], 42.5, 0.7, 0.35)
        add_seg("+3V3", rop2[0], 42.5, rop2[0], rop2[1], 0.35, "B.Cu")
        add_seg(f"OPTO_A_{ch}", rop1[0], rop1[1], u_a[0], u_a[1], 0.3, "B.Cu")

    # 6. ESP32 -> 8x Relay Opto Cathodes (RLY_CH1..RLY_CH8)
    #    Horizontal lanes on F.Cu at Y = 47.6 .. 52.5 (8 lanes @ 0.70mm — strictly inside U_ESP empty center belly!)
    #    Vertical risers on B.Cu directly from U_x pin 2 (Y=41.07) down to lane_y!
    rly_esp_pins = {1: "R1", 2: "R2", 3: "R5", 4: "R6", 5: "R7", 6: "R8", 7: "L8", 8: "L9"}
    for ch in range(1, 9):
        pin = rly_esp_pins[ch]
        src = pad_xy("U_ESP", pin)
        dst = pad_xy(f"U{ch}", "2")  # B.Cu SMD pad at (cx - 2.1, 41.07)
        lane_y = round(47.6 + (ch - 1) * 0.70, 3)  # Y = 47.60 .. 52.50 on F.Cu!

        if pin.startswith("R"):
            sx, sy = round(src[0] - 1.27, 3), round(src[1] - 1.8, 3)
            add_seg(f"RLY_CH{ch}", src[0], src[1], sx, sy, 0.25, "F.Cu")
            add_via(f"RLY_CH{ch}", sx, sy)
        else:
            sx, sy = src[0], src[1]

        # Clean midpoint X corridors for CH6..8 between U_ESP L-row pins (U_ESP at X=145.0 -> L1=162.78 .. L15=127.22)
        #   CH6 dst=125.90 -> 125.90 (clear of L15=127.22 & +3V3=125.4? Shift +3V3 to 124.2 or CH6 drop to 126.1!)
        #   CH7 dst=142.10 -> 141.19 (midpoint between L9=142.46 & L10=139.92 — clear of R8 jog 143.73!)
        #   CH8 dst=158.30 -> 156.43 (midpoint between L3=157.70 & L4=155.16 — clear of R2 jog 158.97!)
        drop_x = {6: 126.0, 7: 141.69, 8: 156.93}.get(ch, dst[0])
        add_seg(f"RLY_CH{ch}", dst[0], dst[1], drop_x, 42.2, 0.25, "B.Cu")
        add_seg(f"RLY_CH{ch}", drop_x, 42.2, drop_x, lane_y, 0.25, "B.Cu")
        add_via(f"RLY_CH{ch}", drop_x, lane_y)
        add_seg(f"RLY_CH{ch}", drop_x, lane_y, sx, lane_y, 0.25, "F.Cu")
        add_via(f"RLY_CH{ch}", sx, lane_y)
        add_seg(f"RLY_CH{ch}", sx, lane_y, sx, sy, 0.25, "B.Cu")

    # 7. Physical Wall Switch Inputs -> Bottom SMD (R_SW + C_SW + D_SW) -> ESP32 GPIOs (SW_CH1..SW_CH8)
    #    Horizontal lanes on F.Cu at Y = 53.5 .. 58.75 (8 lanes @ 0.75mm — strictly below RLY bus & above bottom SMD!)
    sw_esp_pins = {1: "L13", 2: "L12", 3: "L11", 4: "L10", 5: "L7", 6: "L6", 7: "R13", 8: "R11"}
    for idx in range(8):
        ch = idx + 1
        tb_ref = "J_SW_1_4" if idx < 4 else "J_SW_5_8"
        tb_pin = str((idx % 4) * 2 + 1)
        p_tb = pad_xy(tb_ref, tb_pin)
        p_r2 = pad_xy(f"R_SW{ch}", "2"); p_r1 = pad_xy(f"R_SW{ch}", "1")
        p_c1 = pad_xy(f"C_SW{ch}", "1"); p_dk = pad_xy(f"D_SW{ch}", "1")

        add_seg(f"SW_TERM_{ch}", p_tb[0], p_tb[1], p_r2[0], p_r2[1], 0.35, "B.Cu")
        add_seg(f"SW_CH{ch}", p_r1[0], p_r1[1], p_c1[0], p_c1[1], 0.25, "B.Cu")
        add_seg(f"SW_CH{ch}", p_c1[0], p_c1[1], p_dk[0], p_dk[1], 0.25, "B.Cu")

        lane_y = round(53.5 + idx * 0.75, 3)  # Y = 53.50 .. 58.75 on F.Cu!
        rx = p_r1[0]
        add_seg(f"SW_CH{ch}", rx, p_r1[1], rx, lane_y, 0.25, "B.Cu")
        add_via(f"SW_CH{ch}", rx, lane_y)

        pin = sw_esp_pins[ch]
        esp_p = pad_xy("U_ESP", pin)
        if pin.startswith("R"):
            ex, ey = round(esp_p[0] - 1.27, 3), round(esp_p[1] - 1.8, 3)
            add_seg(f"SW_CH{ch}", esp_p[0], esp_p[1], ex, ey, 0.25, "F.Cu")
            add_via(f"SW_CH{ch}", ex, ey)
        else:
            ex, ey = esp_p[0], esp_p[1]
        add_seg(f"SW_CH{ch}", rx, lane_y, ex, lane_y, 0.25, "F.Cu")
        add_via(f"SW_CH{ch}", ex, lane_y)
        add_seg(f"SW_CH{ch}", ex, lane_y, ex, ey, 0.25, "B.Cu")

    # 8. Status LED (GPIO2 = R12 -> Bottom SMD R_STAT -> D_STAT -> GND)
    rstat1 = pad_xy("R_STAT", "1"); rstat2 = pad_xy("R_STAT", "2"); dstat_a = pad_xy("D_STAT", "2")
    esp_r12 = pad_xy("U_ESP", "R12")
    # Route cleanly along bottom edge Y=73.4 (clear of R13/R14/R15 pads at Y=71.2) -> up into R_STAT(1)
    add_seg("LED_STAT", esp_r12[0], esp_r12[1], esp_r12[0], 73.4, 0.25, "B.Cu")
    add_seg("LED_STAT", esp_r12[0], 73.4, rstat1[0], 73.4, 0.25, "B.Cu")
    add_seg("LED_STAT", rstat1[0], 73.4, rstat1[0], rstat1[1], 0.25, "B.Cu")
    add_seg("LED_STAT_A", rstat2[0], rstat2[1], dstat_a[0], dstat_a[1], 0.25, "B.Cu")

    # --- Assemble KiCad PCB S-expression ---
    out: List[str] = [
        '(kicad_pcb',
        '  (version 20240108)',
        '  (generator "sarama_pcb_gen")',
        '  (generator_version "3.0")',
        '  (general (thickness 1.6) (legacy_teardrops no))',
        '  (paper "A4")',
        '  (title_block',
        '    (title "Smart Switch Sarama 8-Ch Ultra-Compact 2-Sided (Top THT / Bottom SMD)")',
        '    (date "2026-12-29")',
        '    (rev "3.0")',
        '    (company "Sarama Techno")',
        '  )',
        '  (layers',
        '    (0 "F.Cu" signal)',
        '    (31 "B.Cu" signal)',
        '    (32 "B.Adhes" user "B.Adhesive")',
        '    (33 "F.Adhes" user "F.Adhesive")',
        '    (34 "B.Paste" user)',
        '    (35 "F.Paste" user)',
        '    (36 "B.SilkS" user "B.Silkscreen")',
        '    (37 "F.SilkS" user "F.Silkscreen")',
        '    (38 "B.Mask" user)',
        '    (39 "F.Mask" user)',
        '    (44 "Edge.Cuts" user)',
        '    (46 "B.CrtYd" user "B.Courtyard")',
        '    (47 "F.CrtYd" user "F.Courtyard")',
        '    (48 "B.Fab" user)',
        '    (49 "F.Fab" user)',
        '  )',
        '  (setup',
        '    (pad_to_mask_clearance 0.05)',
        '    (allow_soldermask_bridges_in_footprints no)',
        '    (pcbplotparams (layerselection 0x00010fc_ffffffff) (plot_on_all_layers_selection 0x0000000_00000000) (usegerberextensions true) (outputdirectory "gerbers/"))',
        '  )',
    ]

    for n_name, n_idx in net_id.items():
        out.append(f'  (net {n_idx} "{n_name}")')

    out.append(
        f'  (gr_rect (start 0.0 0.0) (end {BOARD_W:.2f} {BOARD_H:.2f}) '
        f'(stroke (width 0.15) (type solid)) (fill none) (layer "Edge.Cuts") (uuid "{det_uuid("edge_outline")}"))'
    )

    # 17 Milled HV Isolation Slots (Edge.Cuts)
    out.append(
        f'  (gr_rect (start 11.0 41.0) (end 33.0 43.0) '
        f'(stroke (width 0.15) (type solid)) (fill none) (layer "Edge.Cuts") (uuid "{det_uuid("slot_psu")}"))'
    )
    for idx in range(8):
        ch = idx + 1
        cx = round(RELAY_X0 + idx * RELAY_PITCH, 3)
        out.append(
            f'  (gr_rect (start {cx - 6.8:.2f} 20.50) (end {cx - 2.4:.2f} 22.30) '
            f'(stroke (width 0.15) (type solid)) (fill none) (layer "Edge.Cuts") (uuid "{det_uuid(f"slot_k{ch}_l")}"))'
        )
        out.append(
            f'  (gr_rect (start {cx + 2.4:.2f} 20.50) (end {cx + 6.8:.2f} 22.30) '
            f'(stroke (width 0.15) (type solid)) (fill none) (layer "Edge.Cuts") (uuid "{det_uuid(f"slot_k{ch}_r")}"))'
        )

    out.append(
        f'  (gr_line (start 2.0 30.8) (end 176.0 30.8) '
        f'(stroke (width 0.25) (type dash)) (layer "F.SilkS") (uuid "{det_uuid("silk_hv_line")}"))'
    )
    silk_texts = [
        ("SARAMA TECHNO SMART SWITCH 8-CH REV 3.0 (178x75mm 2-SIDED)", 76.0, 50.0, 1.1),
        ("AC 220V (N / L)", 13.5, 1.4, 0.9),
        ("SW1-SW4 (GND)", 56.0, 73.6, 0.8),
        ("SW5-SW8 (GND)", 91.0, 73.6, 0.8),
        ("RF KEEPOUT", 171.0, 58.5, 0.85),
    ]
    for idx in range(8):
        ch = idx + 1
        cx = round(RELAY_X0 + idx * RELAY_PITCH, 3)
        silk_texts.append((f"CH{ch}", cx, 1.4, 0.9))

    for i, (txt, tx, ty, sz) in enumerate(silk_texts):
        ang = 90 if "RF" in txt else 0
        out.append(
            f'  (gr_text "{txt}" (at {tx:.2f} {ty:.2f} {ang}) (layer "F.SilkS") '
            f'(uuid "{det_uuid(f"stxt_{i}")}") (effects (font (size {sz:.2f} {sz:.2f}) (thickness 0.15))))'
        )

    for fp in fps:
        is_bot = fp.side == "bottom"
        fp_layer = "B.Cu" if is_bot else "F.Cu"
        silk_layer = "B.SilkS" if is_bot else "F.SilkS"
        crtyd_layer = "B.CrtYd" if is_bot else "F.CrtYd"
        fab_layer = "B.Fab" if is_bot else "F.Fab"

        out.append(
            f'  (footprint "{fp.fp_name}" (layer "{fp_layer}") (uuid "{det_uuid(f"fp_{fp.ref}")}") '
            f'(at {fp.x:.3f} {fp.y:.3f} {fp.rot:g})'
        )
        out.append(
            f'    (property "Reference" "{fp.ref}" (at 0 {fp.courtyard[1] - 1.0:.2f} 0) (layer "{silk_layer}") '
            f'(uuid "{det_uuid(f"ref_{fp.ref}")}") (effects (font (size 0.8 0.8) (thickness 0.14))))'
        )
        out.append(
            f'    (property "Value" "{fp.value}" (at 0 {fp.courtyard[3] + 1.0:.2f} 0) (layer "{fab_layer}") '
            f'(uuid "{det_uuid(f"val_{fp.ref}")}") (effects (font (size 0.7 0.7) (thickness 0.12))))'
        )
        if fp.silk_rect:
            x0, y0, x1, y1 = fp.silk_rect
            out.append(
                f'    (fp_rect (start {x0:.2f} {y0:.2f}) (end {x1:.2f} {y1:.2f}) '
                f'(stroke (width 0.15) (type solid)) (fill none) (layer "{silk_layer}") (uuid "{det_uuid(f"sr_{fp.ref}")}"))'
            )
        cx0, cy0, cx1, cy1 = fp.courtyard
        out.append(
            f'    (fp_rect (start {cx0:.2f} {cy0:.2f}) (end {cx1:.2f} {cy1:.2f}) '
            f'(stroke (width 0.05) (type solid)) (fill none) (layer "{crtyd_layer}") (uuid "{det_uuid(f"cy_{fp.ref}")}"))'
        )
        for p in fp.pads:
            drill_str = f' (drill {p.drill:.2f})' if p.drill > 0 else ""
            net_str = f' (net {net_id[p.net]} "{p.net}")' if p.net else ""
            rr_str = ' (roundrect_rratio 0.25)' if p.shape == "roundrect" else ""
            out.append(
                f'    (pad "{p.num}" {p.kind} {p.shape} (at {p.dx:.3f} {p.dy:.3f} {fp.rot:g}) '
                f'(size {p.sx:.2f} {p.sy:.2f}){drill_str} (layers {p.layers}){rr_str}{net_str} '
                f'(uuid "{det_uuid(f"pad_{fp.ref}_{p.num}")}"))'
            )
        out.append('  )')

    for i, (net, x1, y1, x2, y2, width, layer) in enumerate(tracks):
        out.append(
            f'  (segment (start {x1:.3f} {y1:.3f}) (end {x2:.3f} {y2:.3f}) '
            f'(width {width:.2f}) (layer "{layer}") (net {net_id[net]}) (uuid "{det_uuid(f"seg_{i}")}"))'
        )

    for i, (net, vx, vy, size, drill) in enumerate(vias):
        out.append(
            f'  (via (at {vx:.3f} {vy:.3f}) (size {size:.2f}) (drill {drill:.2f}) '
            f'(layers "F.Cu" "B.Cu") (net {net_id[net]}) (uuid "{det_uuid(f"via_{i}")}"))'
        )

    # Low-Voltage GND Copper Zone on B.Cu (strictly excludes AC HV zone Y<30 & RF Keep-Out X>164.5, Y>43.5!)
    gnd_id = net_id["GND"]
    out.append(
        f'  (zone (net {gnd_id}) (net_name "GND") (layer "B.Cu") (uuid "{det_uuid("zone_gnd")}")\n'
        f'    (hatch edge 0.5)\n'
        f'    (connect_pads (clearance 0.3))\n'
        f'    (min_thickness 0.2)\n'
        f'    (fill yes (thermal_gap 0.3) (thermal_bridge_width 0.4))\n'
        f'    (polygon (pts\n'
        f'      (xy 4.0 46.0) (xy 38.0 46.0) (xy 38.0 30.0) (xy 171.0 30.0)\n'
        f'      (xy 171.0 43.2) (xy 164.5 43.2) (xy 164.5 73.0) (xy 4.0 73.0)\n'
        f'    ))\n'
        f'  )'
    )

    # RF Antenna Keepout Zone (X = 165.0..177.5, Y = 44.0..73.0 — 100% below CH8 driver strip!)
    out.append(
        f'  (zone (net 0) (net_name "") (layers "F.Cu" "B.Cu") (uuid "{det_uuid("zone_rf_keepout")}")\n'
        f'    (hatch edge 0.5)\n'
        f'    (keepout (tracks not_allowed) (vias not_allowed) (pads allowed) (copperpour not_allowed) (footprints allowed))\n'
        f'    (polygon (pts (xy 165.0 44.0) (xy 177.5 44.0) (xy 177.5 73.0) (xy 165.0 73.0)))\n'
        f'  )'
    )

    out.append(')')
    return "\n".join(out) + "\n", net_id, tracks, vias


# =============================================================================
# 7. BOM, 2-SIDED CPL & STRICT DFM AUDITOR
# =============================================================================
def write_bom_and_cpl(fps: List[FootprintInst]) -> None:
    grouped: Dict[Tuple[str, str, str, str, str], List[str]] = {}
    for fp in fps:
        if fp.ref.startswith("H"):
            continue
        key = (fp.side.upper(), fp.value, fp.fp_name, fp.lcsc, fp.desc)
        grouped.setdefault(key, []).append(fp.ref)

    with open(OUT_DIR / "BOM.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["Side", "Designator", "Qty", "Value", "Footprint", "LCSC Part #", "Description"])
        for (side, val, fp_name, lcsc, desc), refs in sorted(grouped.items()):
            w.writerow([side, ", ".join(refs), len(refs), val, fp_name, lcsc, desc])

    with open(OUT_DIR / "CPL_JLCPCB.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["Designator", "Mid X (mm)", "Mid Y (mm)", "Layer", "Rotation"])
        for fp in fps:
            if fp.ref.startswith("H"):
                continue
            w.writerow([fp.ref, f"{fp.x:.2f}mm", f"{BOARD_H - fp.y:.2f}mm", fp.side, f"{fp.rot:g}"])


def _seg_dist(ax1, ay1, ax2, ay2, bx1, by1, bx2, by2) -> float:
    def ccw(px, py, qx, qy, rx, ry):
        return (ry - py) * (qx - px) - (qy - py) * (rx - px)

    def on_seg(px, py, qx, qy, rx, ry):
        return min(px, rx) - 1e-6 <= qx <= max(px, rx) + 1e-6 and min(py, ry) - 1e-6 <= qy <= max(py, ry) + 1e-6

    d1 = ccw(bx1, by1, bx2, by2, ax1, ay1)
    d2 = ccw(bx1, by1, bx2, by2, ax2, ay2)
    d3 = ccw(ax1, ay1, ax2, ay2, bx1, by1)
    d4 = ccw(ax1, ay1, ax2, ay2, bx2, by2)
    if ((d1 > 0 and d2 < 0) or (d1 < 0 and d2 > 0)) and ((d3 > 0 and d4 < 0) or (d3 < 0 and d4 > 0)):
        return 0.0
    if abs(d1) < 1e-6 and on_seg(bx1, by1, ax1, ay1, bx2, by2): return 0.0
    if abs(d2) < 1e-6 and on_seg(bx1, by1, ax2, ay2, bx2, by2): return 0.0
    if abs(d3) < 1e-6 and on_seg(ax1, ay1, bx1, by1, ax2, ay2): return 0.0
    if abs(d4) < 1e-6 and on_seg(ax1, ay1, bx2, by2, ax2, ay2): return 0.0

    def pt_seg(px, py, x1, y1, x2, y2):
        dx, dy = x2 - x1, y2 - y1
        l2 = dx * dx + dy * dy
        if l2 < 1e-9:
            return math.hypot(px - x1, py - y1)
        t = max(0.0, min(1.0, ((px - x1) * dx + (py - y1) * dy) / l2))
        return math.hypot(px - (x1 + t * dx), py - (y1 + t * dy))

    return min(
        pt_seg(ax1, ay1, bx1, by1, bx2, by2),
        pt_seg(ax2, ay2, bx1, by1, bx2, by2),
        pt_seg(bx1, by1, ax1, ay1, ax2, ay2),
        pt_seg(bx2, by2, ax1, ay1, ax2, ay2),
    )


def verify_board_geometry(fps, tracks, vias) -> dict:
    def bbox(fp):
        c, s = math.cos(math.radians(fp.rot)), math.sin(math.radians(fp.rot))
        pts = [(fp.courtyard[0], fp.courtyard[1]), (fp.courtyard[2], fp.courtyard[1]),
               (fp.courtyard[2], fp.courtyard[3]), (fp.courtyard[0], fp.courtyard[3])]
        xs = [fp.x + dx * c + dy * s for dx, dy in pts]
        ys = [fp.y - dx * s + dy * c for dx, dy in pts]
        return (min(xs), min(ys), max(xs), max(ys))

    top_overlaps, bot_overlaps = [], []
    top_fps = [f for f in fps if f.side == "top"]
    bot_fps = [f for f in fps if f.side == "bottom"]
    for side_list, out_list in [(top_fps, top_overlaps), (bot_fps, bot_overlaps)]:
        bxs = [(f.ref, *bbox(f)) for f in side_list]
        for i in range(len(bxs)):
            r1, x1a, y1a, x1b, y1b = bxs[i]
            for j in range(i + 1, len(bxs)):
                r2, x2a, y2a, x2b, y2b = bxs[j]
                if x1a < x2b - 0.05 and x1b > x2a + 0.05 and y1a < y2b - 0.05 and y1b > y2a + 0.05:
                    out_list.append((r1, r2))

    bot_vs_tht_pad = []
    tht_pads = []
    for f in top_fps:
        for p in f.pads:
            px, py, _ = f.pad_abs(p.num)
            tht_pads.append((f"{f.ref}.{p.num}", px, py, max(p.sx, p.sy) / 2.0 + 0.25))
    for bf in bot_fps:
        xa, ya, xb, yb = bbox(bf)
        for pname, px, py, pr in tht_pads:
            if px + pr > xa and px - pr < xb and py + pr > ya and py - pr < yb:
                bot_vs_tht_pad.append({"smd": bf.ref, "tht_pad": pname})

    oob = []
    for f in fps:
        xa, ya, xb, yb = bbox(f)
        if xa < 0.0 or ya < 0.0 or xb > BOARD_W or yb > BOARD_H:
            oob.append((f.ref, round(xa, 2), round(ya, 2), round(xb, 2), round(yb, 2)))

    rf_violations = []
    for net, x1, y1, x2, y2, w, lyr in tracks:
        if (x1 > 165.0 and y1 > 44.0) or (x2 > 165.0 and y2 > 44.0):
            rf_violations.append((net, x1, y1, x2, y2, lyr))

    same_layer_shorts = []
    for i in range(len(tracks)):
        n1, x1a, y1a, x1b, y1b, w1, l1 = tracks[i]
        for j in range(i + 1, len(tracks)):
            n2, x2a, y2a, x2b, y2b, w2, l2 = tracks[j]
            if l1 != l2 or n1 == n2:
                continue
            d = _seg_dist(x1a, y1a, x1b, y1b, x2a, y2a, x2b, y2b)
            clr = d - (w1 + w2) / 2.0
            if clr < 0.15:
                same_layer_shorts.append({"layer": l1, "net_a": n1, "net_b": n2, "clearance_mm": round(clr, 3)})

    pad_clearance_issues = []
    for fp in fps:
        for p in fp.pads:
            px, py, pnet = fp.pad_abs(p.num)
            prad = max(p.sx, p.sy) / 2.0
            p_layers = {"F.Cu", "B.Cu"} if p.kind != "smd" else ({"B.Cu"} if fp.side == "bottom" else {"F.Cu"})
            for n1, x1a, y1a, x1b, y1b, w1, l1 in tracks:
                if l1 not in p_layers or (pnet and n1 == pnet):
                    continue
                d = _seg_dist(px, py, px, py, x1a, y1a, x1b, y1b)
                clr = d - prad - w1 / 2.0
                if clr < 0.14:
                    pad_clearance_issues.append({
                        "layer": l1, "pad": f"{fp.ref}.{p.num}({pnet or 'NC'})", "track_net": n1, "clearance_mm": round(clr, 3),
                    })

    net_pads: Dict[str, int] = {}
    for fp in fps:
        for p in fp.pads:
            if p.net:
                net_pads[p.net] = net_pads.get(p.net, 0) + 1
    routed_nets: Set[str] = {t[0] for t in tracks}
    unrouted = [n for n, cnt in net_pads.items() if cnt >= 2 and n != "GND" and n not in routed_nets]

    return {
        "board_size_mm": [BOARD_W, BOARD_H],
        "relay_pitch_mm": RELAY_PITCH,
        "relay_gap_mm": round(RELAY_PITCH - 15.5, 2),
        "top_tht_count": len(top_fps),
        "bottom_smd_count": len(bot_fps),
        "track_segment_count": len(tracks),
        "via_count": len(vias),
        "top_courtyard_overlaps": top_overlaps,
        "bottom_courtyard_overlaps": bot_overlaps,
        "bottom_smd_vs_tht_pad_overlaps": bot_vs_tht_pad[:20],
        "bottom_smd_vs_tht_pad_count": len(bot_vs_tht_pad),
        "out_of_bounds": oob,
        "rf_keepout_violations": rf_violations,
        "same_layer_clearance_issues": same_layer_shorts[:20],
        "same_layer_clearance_issue_count": len(same_layer_shorts),
        "pad_clearance_issues": pad_clearance_issues[:20],
        "pad_clearance_issue_count": len(pad_clearance_issues),
        "unrouted_nets": unrouted,
    }


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    (OUT_DIR / f"{PROJECT_NAME}.kicad_pro").write_text(generate_kicad_pro(), encoding="utf-8")
    (OUT_DIR / f"{PROJECT_NAME}.kicad_sch").write_text(generate_kicad_sch(), encoding="utf-8")
    fps = build_board_data()
    # Apply non-polarized planar AC net assignment (J_AC_IN: 1=AC_N, 2=AC_L; RV1: 1=AC_N, 2=AC_L_PROT; C_X1: 1=AC_N, 2=AC_L_PROT; PS1: 1=AC_N, 2=AC_L_PROT)
    for fp in fps:
        if fp.ref == "J_AC_IN":
            fp.pads[0].net, fp.pads[1].net = "AC_N", "AC_L"
        elif fp.ref in ("RV1", "C_X1", "PS1"):
            fp.pads[0].net, fp.pads[1].net = "AC_N", "AC_L_PROT"
    pcb_text, net_id, tracks, vias = generate_kicad_pcb(fps)
    (OUT_DIR / f"{PROJECT_NAME}.kicad_pcb").write_text(pcb_text, encoding="utf-8")
    write_bom_and_cpl(fps)
    report = verify_board_geometry(fps, tracks, vias)
    report["net_count"] = len(net_id) - 1
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
