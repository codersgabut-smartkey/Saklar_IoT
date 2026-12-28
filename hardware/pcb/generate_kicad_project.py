#!/usr/bin/env python3
"""
Generator proyek KiCad 8/9 untuk:
  Smart Switch Sarama Techno — 8-Channel ESP32 AC 220V Smart Switch PCB (Rev 2.0)
  100% THROUGH-HOLE (NON-SMD) + PROTEKSI TEGANGAN 4-TAHAP
  Repo: Saklar_IoT (Firmware v2.3.14)

Fitur Proteksi Tegangan:
  1. AC Mains Input : Fuse 2A/250VAC (F1) + NTC Inrush 5D-9 (NTC1)
                      + MOV Surge 14D471K (RV1) + X2 EMI Cap 0.1uF/275VAC (C_X1)
  2. DC +5V Rail    : PTC Polyfuse 1.5A Resettable (F_DC) + TVS 600W P6KE6.8A (D_TVS5)
                      + Pi-Filter (1000uF/25V + Induktor 100uH L_EMI + 470uF/16V)
                        memisahkan rel koil (+5V_RLY) dari rel bersih ESP32 (+5V_ESP)
  3. +3V3 & Switch  : Clamp Zener 3.6V 1N4729A (D_TVS3) + 100uF (C_3V3) di +3V3
                      + Filter RC (1k + 100nF) + Zener 3.3V 1N4728A (D_SW1..8) di semua 8 saklar fisik
  4. Relay & Beban  : Optocoupler PC817C + Flyback 1N4007 (D1..D8)
                      + MOV Snubber 10D471K (RV_OUT1..8) paralel kontak NO-COM per channel
                      + 17 slot milling isolasi udara Edge.Cuts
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

_UUID_NS = uuid.UUID("7f3d5a92-8b41-4c9a-9e21-5a4a6d615358")


def det_uuid(tag: str) -> str:
    return str(uuid.uuid5(_UUID_NS, tag))


# =============================================================================
# 1. HARDWARE SPECIFICATION (100% MATCH WITH firmware/SmartSwitch_Sarama_v2.3.0)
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
                    "copper_line_width": 0.35,
                    "copper_text_size_h": 1.5,
                    "copper_text_size_v": 1.5,
                    "copper_text_thickness": 0.3,
                    "silk_line_width": 0.15,
                    "silk_text_size_h": 1.0,
                    "silk_text_size_v": 1.0,
                    "silk_text_thickness": 0.15,
                },
                "rules": {
                    "min_clearance": 0.25,
                    "min_copper_edge_clearance": 0.5,
                    "min_hole_clearance": 0.25,
                    "min_hole_to_hole": 0.25,
                    "min_silk_clearance": 0.15,
                    "min_track_width": 0.25,
                    "min_via_annular_width": 0.15,
                    "min_via_diameter": 0.6,
                },
                "track_widths": [0.0, 0.35, 0.6, 1.2, 2.5],
                "via_dimensions": [
                    {"diameter": 0.0, "drill": 0.0},
                    {"diameter": 0.9, "drill": 0.45},
                    {"diameter": 1.2, "drill": 0.6},
                ],
            },
            "layer_presets": [],
        },
        "meta": {"filename": f"{PROJECT_NAME}.kicad_pro", "version": 1},
        "net_settings": {
            "classes": [
                {
                    "clearance": 0.25,
                    "name": "Default",
                    "track_width": 0.35,
                    "via_diameter": 0.9,
                    "via_drill": 0.45,
                },
                {
                    "clearance": 0.4,
                    "name": "POWER_DC",
                    "track_width": 1.2,
                    "via_diameter": 1.2,
                    "via_drill": 0.6,
                },
                {
                    "clearance": 2.5,
                    "name": "AC_MAINS_220V",
                    "track_width": 2.5,
                    "via_diameter": 1.8,
                    "via_drill": 1.0,
                },
            ],
            "meta": {"version": 3},
            "netclass_assignments": {
                **{n: "AC_MAINS_220V" for n in hv_nets},
                **{n: "POWER_DC" for n in pwr_nets},
            },
        },
        "schematic": {
            "meta": {"version": 1},
            "drawing": {"default_line_thickness": 0.1524},
        },
    }
    return json.dumps(pro, indent=2) + "\n"


# =============================================================================
# 3. KICAD SCHEMATIC (.kicad_sch) — 100% THT + 4-STAGE VOLTAGE PROTECTION
# =============================================================================
def _lib_symbols_sexpr() -> str:
    return r'''  (lib_symbols
    (symbol "Device:R" (pin_numbers hide) (pin_names (offset 0)) (in_bom yes) (on_board yes)
      (property "Reference" "R" (at 2.032 0 90) (effects (font (size 1.27 1.27))))
      (property "Value" "R" (at 0 0 90) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at -1.778 0 90) (effects (font (size 1.27 1.27)) hide))
      (symbol "R_0_1"
        (rectangle (start -1.016 -2.54) (end 1.016 2.54) (stroke (width 0.254) (type default)) (fill (type none)))
      )
      (symbol "R_1_1"
        (pin passive line (at 0 3.81 270) (length 1.27) (name "~" (effects (font (size 1.27 1.27)))) (number "1" (effects (font (size 1.27 1.27)))))
        (pin passive line (at 0 -3.81 90) (length 1.27) (name "~" (effects (font (size 1.27 1.27)))) (number "2" (effects (font (size 1.27 1.27)))))
      )
    )
    (symbol "Device:L" (pin_numbers hide) (pin_names (offset 0)) (in_bom yes) (on_board yes)
      (property "Reference" "L" (at 2.032 0 90) (effects (font (size 1.27 1.27))))
      (property "Value" "L" (at -1.905 0 90) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "L_0_1"
        (rectangle (start -1.016 -2.54) (end 1.016 2.54) (stroke (width 0.254) (type default)) (fill (type background)))
      )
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
      (property "Value" "S8050_TO92" (at 3.81 -1.27 0) (effects (font (size 1.27 1.27)) (justify left)))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "Q_NPN_0_1"
        (circle (center 0 0) (radius 2.794) (stroke (width 0.254) (type default)) (fill (type background)))
        (polyline (pts (xy -0.762 1.524) (xy -0.762 -1.524)) (stroke (width 0.508) (type default)) (fill (type none)))
        (polyline (pts (xy -0.762 0.762) (xy 1.27 2.032)) (stroke (width 0.254) (type default)) (fill (type none)))
        (polyline (pts (xy -0.762 -0.762) (xy 1.27 -2.032)) (stroke (width 0.254) (type default)) (fill (type none)))
      )
      (symbol "Q_NPN_1_1"
        (pin input line (at -5.08 0 0) (length 4.318) (name "B" (effects (font (size 1.0 1.0)))) (number "2" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 1.27 -5.08 90) (length 3.048) (name "E" (effects (font (size 1.0 1.0)))) (number "1" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 1.27 5.08 270) (length 3.048) (name "C" (effects (font (size 1.0 1.0)))) (number "3" (effects (font (size 1.0 1.0)))))
      )
    )
    (symbol "Sarama:PC817" (in_bom yes) (on_board yes)
      (property "Reference" "U" (at 0 5.08 0) (effects (font (size 1.27 1.27))))
      (property "Value" "PC817C" (at 0 -5.08 0) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "PC817_0_1"
        (rectangle (start -3.81 3.81) (end 3.81 -3.81) (stroke (width 0.254) (type default)) (fill (type background)))
      )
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
      (symbol "SRD_05VDC_0_1"
        (rectangle (start -5.08 5.08) (end 5.08 -5.08) (stroke (width 0.254) (type default)) (fill (type background)))
      )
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
      (symbol "HLK_10M05_0_1"
        (rectangle (start -7.62 7.62) (end 7.62 -7.62) (stroke (width 0.254) (type default)) (fill (type background)))
      )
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
      (symbol "Conn_01x02_0_1"
        (rectangle (start -2.54 3.81) (end 2.54 -3.81) (stroke (width 0.254) (type default)) (fill (type background)))
      )
      (symbol "Conn_01x02_1_1"
        (pin passive line (at 5.08 2.54 180) (length 2.54) (name "L" (effects (font (size 1.0 1.0)))) (number "1" (effects (font (size 1.0 1.0)))))
        (pin passive line (at 5.08 -2.54 180) (length 2.54) (name "N" (effects (font (size 1.0 1.0)))) (number "2" (effects (font (size 1.0 1.0)))))
      )
    )
    (symbol "Sarama:Conn_01x03" (in_bom yes) (on_board yes)
      (property "Reference" "J" (at 0 5.08 0) (effects (font (size 1.27 1.27))))
      (property "Value" "Conn_01x03" (at 0 -5.08 0) (effects (font (size 1.27 1.27))))
      (property "Footprint" "" (at 0 0 0) (effects (font (size 1.27 1.27)) hide))
      (symbol "Conn_01x03_0_1"
        (rectangle (start -2.54 3.81) (end 2.54 -3.81) (stroke (width 0.254) (type default)) (fill (type background)))
      )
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
      (symbol "Conn_01x08_0_1"
        (rectangle (start -2.54 11.43) (end 2.54 -11.43) (stroke (width 0.254) (type default)) (fill (type background)))
      )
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
      (symbol "ESP32_DevKit_30P_0_1"
        (rectangle (start -10.16 20.32) (end 10.16 -20.32) (stroke (width 0.254) (type default)) (fill (type background)))
      )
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
        '  (generator_version "2.0")',
        f'  (uuid "{det_uuid("sch_root")}")',
        '  (paper "A1")',
        '  (title_block',
        '    (title "Smart Switch Sarama 8-Ch (100% THT + 4-Stage Voltage Protection)")',
        '    (date "2026-12-29")',
        '    (rev "2.0")',
        '    (company "Sarama Techno")',
        '    (comment 1 "ALL THROUGH-HOLE | Fuse+NTC+MOV+X2 -> HLK-10M05 -> PTC+P6KE6.8A+Pi-Filter")',
        '    (comment 2 "3.3V Zener ESD on all 8 switches + MOV 10D471K arc snubber on all 8 relays")',
        '  )',
        _lib_symbols_sexpr(),
    ]

    wire_idx = 0

    def add_wire(x1: float, y1: float, x2: float, y2: float) -> None:
        nonlocal wire_idx
        wire_idx += 1
        lines.append(
            f'  (wire (pts (xy {x1:.2f} {y1:.2f}) (xy {x2:.2f} {y2:.2f})) '
            f'(stroke (width 0) (type default)) (uuid "{det_uuid(f"w_{wire_idx}")}"))'
        )

    def add_junction(x: float, y: float) -> None:
        nonlocal wire_idx
        wire_idx += 1
        lines.append(
            f'  (junction (at {x:.2f} {y:.2f}) (diameter 0) (color 0 0 0 0) '
            f'(uuid "{det_uuid(f"j_{wire_idx}")}"))'
        )

    def add_label(text: str, x: float, y: float, angle: int = 0) -> None:
        nonlocal wire_idx
        wire_idx += 1
        lines.append(
            f'  (global_label "{text}" (shape passive) (at {x:.2f} {y:.2f} {angle}) '
            f'(effects (font (size 1.27 1.27))) (uuid "{det_uuid(f"lbl_{wire_idx}_{text}")}"))'
        )

    def add_text(text: str, x: float, y: float, size: float = 2.54) -> None:
        nonlocal wire_idx
        wire_idx += 1
        lines.append(
            f'  (text "{text}" (at {x:.2f} {y:.2f} 0) '
            f'(effects (font (size {size:.2f} {size:.2f}) bold) (justify left)) '
            f'(uuid "{det_uuid(f"txt_{wire_idx}")}"))'
        )

    def add_sym(lib_id: str, ref: str, val: str, fp: str, x: float, y: float, angle: int = 0) -> None:
        lines.append(
            f'  (symbol (lib_id "{lib_id}") (at {x:.2f} {y:.2f} {angle}) (unit 1) '
            f'(in_bom yes) (on_board yes) (uuid "{det_uuid(f"sym_{ref}")}")\n'
            f'    (property "Reference" "{ref}" (at {x:.2f} {y - 3.81:.2f} 0) (effects (font (size 1.27 1.27))))\n'
            f'    (property "Value" "{val}" (at {x:.2f} {y + 3.81:.2f} 0) (effects (font (size 1.27 1.27))))\n'
            f'    (property "Footprint" "{fp}" (at {x:.2f} {y:.2f} 0) (effects (font (size 1.27 1.27)) hide))\n'
            f'  )'
        )

    # --- SECTION 1: AC-DC POWER SUPPLY + SURGE/OVP/PI-FILTER (100% THT) ---
    add_text("1. 220V AC SURGE PROTECTION + HLK-10M05 + PTC/TVS/PI-FILTER (100% THT)", 25.4, 22.86, 2.54)
    add_sym("Sarama:Conn_01x02", "J_AC_IN", "AC_220V_IN", "Sarama:TerminalBlock_2P_7.62mm", 35.56, 40.64, 0)
    add_sym("Device:Fuse", "F1", "2A_250VAC", "Sarama:FuseHolder_5x20mm", 48.26, 38.10, 90)
    add_sym("Device:R", "NTC1", "NTC_5D-9", "Sarama:Disc_P5.08mm_THT", 60.96, 38.10, 90)
    add_sym("Device:Varistor", "RV1", "14D471K", "Sarama:Varistor_14D471K_THT", 71.12, 40.64, 0)
    add_sym("Device:C", "C_X1", "0.1uF_275VAC_X2", "Sarama:C_X2_P15mm_THT", 81.28, 40.64, 0)
    add_sym("Sarama:HLK_10M05", "PS1", "HLK-10M05", "Sarama:HLK_10M05", 101.60, 40.64, 0)
    add_sym("Device:Fuse", "F_DC", "PTC_1.5A", "Sarama:Disc_P5.08mm_THT", 119.38, 38.10, 90)
    add_sym("Device:D_Zener", "D_TVS5", "P6KE6.8A", "Sarama:D_DO15_P10.16mm_THT", 129.54, 40.64, 90)
    add_sym("Device:C", "C1", "1000uF_25V", "Sarama:CP_Radial_D10_P5", 139.70, 40.64, 0)
    add_sym("Device:C", "C2", "100nF_50V", "Sarama:C_Disc_P2.54mm_THT", 149.86, 40.64, 0)
    add_sym("Device:L", "L_EMI", "100uH_2A", "Sarama:L_Axial_P10.16mm_THT", 162.56, 38.10, 90)
    add_sym("Device:R", "R_PWR", "1k_0.25W", "Sarama:R_Axial_P7.62mm_THT", 149.86, 53.34, 90)
    add_sym("Device:LED", "D_PWR", "LED_3mm_GRN", "Sarama:LED_D3.0mm_THT", 162.56, 53.34, 180)

    # Orthogonal wiring for PSU
    add_wire(40.64, 38.10, 44.45, 38.10)  # J_AC_IN L -> F1
    add_wire(52.07, 38.10, 57.15, 38.10)  # F1 -> NTC1
    add_wire(64.77, 38.10, 91.44, 38.10)  # NTC1 -> RV1, C_X1 -> PS1 AC_L
    for bx in (71.12, 81.28):
        add_wire(bx, 36.83, bx, 38.10)
        add_junction(bx, 38.10)
    add_wire(40.64, 43.18, 91.44, 43.18)  # J_AC_IN N -> RV1, C_X1 -> PS1 AC_N
    for bx in (71.12, 81.28):
        add_wire(bx, 43.18, bx, 44.45)
        add_junction(bx, 43.18)
    # DC output +5V_RAW -> F_DC -> +5V_RLY bus -> L_EMI -> +5V_ESP
    add_wire(111.76, 38.10, 115.57, 38.10)
    add_wire(123.19, 38.10, 158.75, 38.10)
    for bx in (129.54, 139.70, 149.86):
        add_wire(bx, 36.83, bx, 38.10)
        add_junction(bx, 38.10)
    add_label("+5V_RLY", 154.94, 38.10, 0)
    add_wire(166.37, 38.10, 175.26, 38.10)
    add_label("+5V_ESP", 175.26, 38.10, 0)
    # DC GND bus
    add_wire(111.76, 43.18, 175.26, 43.18)
    for bx in (129.54, 139.70, 149.86):
        add_wire(bx, 43.18, bx, 44.45)
        add_junction(bx, 43.18)
    add_label("GND", 175.26, 43.18, 0)
    # Power LED branch
    add_wire(142.24, 53.34, 146.05, 53.34)
    add_label("+5V_RLY", 142.24, 53.34, 180)
    add_wire(153.67, 53.34, 158.75, 53.34)
    add_wire(166.37, 53.34, 172.72, 53.34)
    add_label("GND", 172.72, 53.34, 0)

    # --- SECTION 2: ESP32 DEVKIT 30-PIN + +5V_ESP & +3V3 CLAMP PROTECTION ---
    add_text("2. ESP32 DEVKIT V1 (30-PIN SOCKET) + RAIL PROTECTION", 25.4, 73.66, 2.54)
    esp_x, esp_y = 76.20, 111.76
    add_sym("Sarama:ESP32_DevKit_30P", "U_ESP", "ESP32-DevKit-30P", "Sarama:ESP32_DevKit_30P", esp_x, esp_y, 0)
    for i, (num, pname, net) in enumerate(ESP_LEFT_PINS):
        py = esp_y - 17.78 + i * 2.54
        if not net.startswith("NC_"):
            add_wire(esp_x - 12.70, py, esp_x - 20.32, py)
            add_label(net, esp_x - 20.32, py, 180)
    for i, (num, pname, net) in enumerate(ESP_RIGHT_PINS):
        py = esp_y - 17.78 + i * 2.54
        if not net.startswith("NC_"):
            add_wire(esp_x + 12.70, py, esp_x + 20.32, py)
            add_label(net, esp_x + 20.32, py, 0)

    # +5V_ESP local decoupling (C3 470uF/16V + C4 100nF)
    add_sym("Device:C", "C3", "470uF_16V", "Sarama:CP_Radial_D8_P3.5", 45.72, 149.86, 0)
    add_sym("Device:C", "C4", "100nF_50V", "Sarama:C_Disc_P2.54mm_THT", 55.88, 149.86, 0)
    add_wire(38.10, 146.05, 60.96, 146.05)
    add_wire(38.10, 153.67, 60.96, 153.67)
    add_label("+5V_ESP", 38.10, 146.05, 180)
    add_label("GND", 38.10, 153.67, 180)

    # +3V3 protection (C_3V3 100uF/16V + D_TVS3 3.6V Zener 1N4729A)
    add_sym("Device:C", "C_3V3", "100uF_16V", "Sarama:CP_Radial_D6.3_P2.5", 78.74, 149.86, 0)
    add_sym("Device:D_Zener", "D_TVS3", "1N4729A_3V6", "Sarama:D_DO41_P7.62mm_THT", 88.90, 149.86, 90)
    add_wire(71.12, 146.05, 93.98, 146.05)
    add_wire(71.12, 153.67, 93.98, 153.67)
    add_label("+3V3", 71.12, 146.05, 180)
    add_label("GND", 71.12, 153.67, 180)

    # Status LED (GPIO2)
    add_sym("Device:R", "R_STAT", "470R_0.25W", "Sarama:R_Axial_P7.62mm_THT", 116.84, 149.86, 90)
    add_sym("Device:LED", "D_STAT", "LED_3mm_BLU", "Sarama:LED_D3.0mm_THT", 129.54, 149.86, 180)
    add_wire(106.68, 149.86, 113.03, 149.86)
    add_label("LED_STAT", 106.68, 149.86, 180)
    add_wire(120.65, 149.86, 125.73, 149.86)
    add_wire(133.35, 149.86, 139.70, 149.86)
    add_label("GND", 139.70, 149.86, 0)

    # --- SECTION 3: 8x PHYSICAL WALL SWITCH INPUTS (RC FILTER + 3.3V ZENER ESD) ---
    add_text("3. 8x WALL SWITCH INPUTS (1k + 100nF + 3.3V ZENER 1N4728A ESD CLAMP)", 25.4, 175.26, 2.54)
    add_sym("Sarama:Conn_01x08", "J_SW_1_4", "SW_CH1_4", "Sarama:TerminalBlock_8P_3.81mm", 35.56, 208.28, 0)
    add_sym("Sarama:Conn_01x08", "J_SW_5_8", "SW_CH5_8", "Sarama:TerminalBlock_8P_3.81mm", 35.56, 256.54, 0)

    for idx in range(8):
        ch = idx + 1
        block_y = 208.28 if idx < 4 else 256.54
        local_idx = idx % 4
        sig_y = block_y - 8.89 + (local_idx * 2) * 2.54
        gnd_y = block_y - 8.89 + (local_idx * 2 + 1) * 2.54
        rx, cx, zx = 55.88, 71.12, 83.82
        add_sym("Device:R", f"R_SW{ch}", "1k_0.25W", "Sarama:R_Axial_P5.08mm_THT", rx, sig_y, 90)
        add_sym("Device:C", f"C_SW{ch}", "100nF_50V", "Sarama:C_Disc_P2.54mm_THT", cx, sig_y + 3.81, 0)
        add_sym("Device:D_Zener", f"D_SW{ch}", "1N4728A_3V3", "Sarama:D_Vert_P2.54mm_THT", zx, sig_y + 3.81, 90)
        add_wire(40.64, sig_y, rx - 3.81, sig_y)
        add_wire(rx + 3.81, sig_y, 96.52, sig_y)
        add_junction(cx, sig_y)
        add_junction(zx, sig_y)
        add_label(f"SW_CH{ch}", 96.52, sig_y, 0)
        add_wire(40.64, gnd_y, 45.72, gnd_y)
        add_label("GND", 45.72, gnd_y, 0)
        add_label("GND", cx, sig_y + 7.62, 0)
        add_label("GND", zx, sig_y + 7.62, 0)

    # --- SECTION 4: 8x OPTOCOUPLED RELAY CHANNELS + AC MOV SNUBBER ---
    add_text("4. 8x THT OPTOCOUPLED RELAY DRIVERS (PC817+S8050+1N4007) + AC CONTACT MOV SNUBBER", 198.12, 22.86, 2.54)
    for idx, ch_info in enumerate(CHANNELS):
        ch = ch_info["ch"]
        col = idx // 4
        row = idx % 4
        ox = 210.82 + col * 185.42
        oy = 50.80 + row * 68.58

        add_text(f"CH{ch} — GPIO{ch_info['relay_gpio']} ({ch_info['vpin']})", ox - 10.16, oy - 17.78, 1.8)

        add_sym("Device:R", f"R_OP{ch}", "330R_0.25W", "Sarama:R_Axial_P7.62mm_THT", ox, oy - 2.54, 90)
        add_sym("Sarama:PC817", f"U{ch}", "PC817C", "Sarama:PC817_DIP4", ox + 20.32, oy, 0)
        add_sym("Device:R", f"R_B{ch}", "1k_0.25W", "Sarama:R_Axial_P7.62mm_THT", ox + 40.64, oy + 2.54, 90)
        add_sym("Device:R", f"R_PD{ch}", "10k_0.25W", "Sarama:R_Axial_P7.62mm_THT", ox + 48.26, oy + 10.16, 0)
        add_sym("Sarama:Q_NPN", f"Q{ch}", "S8050_TO92", "Sarama:TO92_Wide_2.54mm", ox + 60.96, oy + 2.54, 0)
        add_sym("Device:D", f"D{ch}", "1N4007", "Sarama:D_DO41_P7.62mm_THT", ox + 76.20, oy - 7.62, 90)
        add_sym("Device:R", f"R_LD{ch}", "1k_0.25W", "Sarama:R_Axial_P7.62mm_THT", ox + 86.36, oy - 12.70, 0)
        add_sym("Device:LED", f"LD{ch}", "LED_3mm_RED", "Sarama:LED_D3.0mm_THT", ox + 86.36, oy - 2.54, 270)
        add_sym("Sarama:SRD_05VDC", f"K{ch}", "SRD-05VDC-SL-C", "Sarama:Relay_SRD_05VDC", ox + 106.68, oy - 7.62, 0)
        add_sym("Device:Varistor", f"RV_OUT{ch}", "10D471K", "Sarama:Varistor_10D471K_THT", ox + 124.46, oy - 8.89, 0)
        add_sym("Sarama:Conn_01x03", f"J_OUT{ch}", f"AC_CH{ch}", "Sarama:TerminalBlock_3P_5.08mm", ox + 142.24, oy - 7.62, 0)

        add_wire(ox - 10.16, oy - 2.54, ox - 3.81, oy - 2.54)
        add_label("+3V3", ox - 10.16, oy - 2.54, 180)
        add_wire(ox + 3.81, oy - 2.54, ox + 13.97, oy - 2.54)
        add_wire(ox - 10.16, oy + 2.54, ox + 13.97, oy + 2.54)
        add_label(f"RLY_CH{ch}", ox - 10.16, oy + 2.54, 180)
        add_wire(ox + 26.67, oy - 2.54, ox + 33.02, oy - 2.54)
        add_label("+5V_RLY", ox + 33.02, oy - 2.54, 0)
        add_wire(ox + 26.67, oy + 2.54, ox + 36.83, oy + 2.54)
        add_wire(ox + 44.45, oy + 2.54, ox + 55.88, oy + 2.54)
        add_wire(ox + 48.26, oy + 2.54, ox + 48.26, oy + 6.35)
        add_junction(ox + 48.26, oy + 2.54)
        add_label("GND", ox + 48.26, oy + 13.97, 0)
        add_label("GND", ox + 62.23, oy + 7.62, 0)
        add_wire(ox + 62.23, oy - 2.54, ox + 62.23, oy - 5.08)
        add_wire(ox + 62.23, oy - 5.08, ox + 99.06, oy - 5.08)
        add_wire(ox + 76.20, oy - 3.81, ox + 76.20, oy - 5.08)
        add_junction(ox + 76.20, oy - 5.08)
        add_wire(ox + 71.12, oy - 10.16, ox + 99.06, oy - 10.16)
        add_label("+5V_RLY", ox + 71.12, oy - 10.16, 180)
        add_wire(ox + 76.20, oy - 11.43, ox + 76.20, oy - 10.16)
        add_junction(ox + 76.20, oy - 10.16)
        add_wire(ox + 86.36, oy - 16.51, ox + 86.36, oy - 10.16)
        add_junction(ox + 86.36, oy - 10.16)
        # Relay contacts NO/COM/NC + MOV snubber across NO-COM
        add_wire(ox + 114.30, oy - 10.16, ox + 137.16, oy - 10.16)
        add_wire(ox + 114.30, oy - 7.62,  ox + 137.16, oy - 7.62)
        add_wire(ox + 114.30, oy - 5.08,  ox + 137.16, oy - 5.08)
        add_wire(ox + 124.46, oy - 12.70, ox + 124.46, oy - 10.16)
        add_junction(ox + 124.46, oy - 10.16)
        add_wire(ox + 124.46, oy - 7.62, ox + 124.46, oy - 5.08)
        add_junction(ox + 124.46, oy - 7.62)

    lines.append(')')
    return "\n".join(lines) + "\n"


# =============================================================================
# 4. KICAD 2-LAYER PCB LAYOUT (.kicad_pcb) — 210mm x 140mm (100% THROUGH-HOLE!)
# =============================================================================
BOARD_W = 210.0
BOARD_H = 144.0


@dataclass
class PadDef:
    num: str
    kind: str  # ALWAYS "thru_hole" or "np_thru_hole" (ZERO SMD!)
    shape: str
    dx: float
    dy: float
    sx: float
    sy: float
    drill: float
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


# --- 100% Through-Hole Footprint Builders ---
def _make_r_tht(ref: str, val: str, x: float, y: float, rot: float, n1: str, n2: str, lcsc: str, desc: str, pitch: float = 7.62) -> FootprintInst:
    hp = pitch / 2.0
    bw = min(3.2, hp - 0.6)
    return FootprintInst(
        ref=ref, value=val, fp_name=f"Sarama:R_Axial_P{pitch:.2f}mm_THT", x=x, y=y, rot=rot,
        pads=[
            PadDef("1", "thru_hole", "rect",   -hp, 0.0, 1.6, 1.6, 0.8, '"*.Cu" "*.Mask"', n1),
            PadDef("2", "thru_hole", "circle",  hp, 0.0, 1.6, 1.6, 0.8, '"*.Cu" "*.Mask"', n2),
        ],
        courtyard=(-hp - 1.0, -1.5, hp + 1.0, 1.5),
        silk_rect=(-bw, -1.25, bw, 1.25),
        lcsc=lcsc, desc=desc,
    )


def _make_d_tht(ref: str, val: str, x: float, y: float, rot: float, n_k: str, n_a: str, lcsc: str, desc: str, pitch: float = 7.62, pkg: str = "DO41") -> FootprintInst:
    hp = pitch / 2.0
    bw = min(3.2, hp - 0.6)
    pad_d = 1.9 if pkg == "DO15" else 1.7
    dr = 1.0 if pkg == "DO15" else 0.85
    return FootprintInst(
        ref=ref, value=val, fp_name=f"Sarama:D_{pkg}_P{pitch:.2f}mm_THT", x=x, y=y, rot=rot,
        pads=[
            PadDef("1", "thru_hole", "rect",   -hp, 0.0, pad_d, pad_d, dr, '"*.Cu" "*.Mask"', n_k),
            PadDef("2", "thru_hole", "circle",  hp, 0.0, pad_d, pad_d, dr, '"*.Cu" "*.Mask"', n_a),
        ],
        courtyard=(-hp - 1.1, -1.6, hp + 1.1, 1.6),
        silk_rect=(-bw, -1.35, bw, 1.35),
        lcsc=lcsc, desc=desc,
    )


def _make_d_vert_tht(ref: str, val: str, x: float, y: float, rot: float, n_k: str, n_a: str, lcsc: str, desc: str) -> FootprintInst:
    """Standing/vertical DO-35/DO-41 axial Zener diode (2.54mm pitch)."""
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:D_Vert_P2.54mm_THT", x=x, y=y, rot=rot,
        pads=[
            PadDef("1", "thru_hole", "rect",   -1.27, 0.0, 1.6, 1.6, 0.8, '"*.Cu" "*.Mask"', n_k),
            PadDef("2", "thru_hole", "circle",  1.27, 0.0, 1.6, 1.6, 0.8, '"*.Cu" "*.Mask"', n_a),
        ],
        courtyard=(-2.3, -1.5, 2.3, 1.5),
        silk_rect=(-2.0, -1.3, 2.0, 1.3),
        lcsc=lcsc, desc=desc,
    )


def _make_c_disc_tht(ref: str, val: str, x: float, y: float, rot: float, n1: str, n2: str, lcsc: str, desc: str, pitch: float = 2.54) -> FootprintInst:
    hp = pitch / 2.0
    return FootprintInst(
        ref=ref, value=val, fp_name=f"Sarama:C_Disc_P{pitch:.2f}mm_THT", x=x, y=y, rot=rot,
        pads=[
            PadDef("1", "thru_hole", "rect",   -hp, 0.0, 1.6, 1.6, 0.8, '"*.Cu" "*.Mask"', n1),
            PadDef("2", "thru_hole", "circle",  hp, 0.0, 1.6, 1.6, 0.8, '"*.Cu" "*.Mask"', n2),
        ],
        courtyard=(-hp - 1.2, -1.5, hp + 1.2, 1.5),
        silk_rect=(-hp - 0.8, -1.2, hp + 0.8, 1.2),
        lcsc=lcsc, desc=desc,
    )


def _make_led_3mm_tht(ref: str, val: str, x: float, y: float, rot: float, n_k: str, n_a: str, lcsc: str, desc: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:LED_D3.0mm_THT", x=x, y=y, rot=rot,
        pads=[
            PadDef("1", "thru_hole", "rect",   -1.27, 0.0, 1.6, 1.6, 0.8, '"*.Cu" "*.Mask"', n_k),
            PadDef("2", "thru_hole", "circle",  1.27, 0.0, 1.6, 1.6, 0.8, '"*.Cu" "*.Mask"', n_a),
        ],
        courtyard=(-2.2, -1.9, 2.2, 1.9),
        silk_rect=(-1.9, -1.6, 1.9, 1.6),
        lcsc=lcsc, desc=desc,
    )


def _make_to92_npn(ref: str, val: str, x: float, y: float, rot: float, n_e: str, n_b: str, n_c: str) -> FootprintInst:
    # S8050 TO-92 wide-formed 2.54mm pitch (Pin 1=E left, Pin 2=B center, Pin 3=C right)
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:TO92_Wide_2.54mm", x=x, y=y, rot=rot,
        pads=[
            PadDef("1", "thru_hole", "rect",   -2.54, 0.0, 1.6, 1.6, 0.8, '"*.Cu" "*.Mask"', n_e),
            PadDef("2", "thru_hole", "circle",  0.00, 0.0, 1.6, 1.6, 0.8, '"*.Cu" "*.Mask"', n_b),
            PadDef("3", "thru_hole", "circle",  2.54, 0.0, 1.6, 1.6, 0.8, '"*.Cu" "*.Mask"', n_c),
        ],
        courtyard=(-3.6, -2.0, 3.6, 2.0),
        silk_rect=(-3.2, -1.7, 3.2, 1.7),
        lcsc="C61621", desc="NPN Transistor S8050 TO-92 THT (1.5A)",
    )


def _make_pc817(ref: str, x: float, y: float, rot: float, na: str, nk: str, ne: str, nc: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value="PC817C", fp_name="Sarama:PC817_DIP4", x=x, y=y, rot=rot,
        pads=[
            PadDef("1", "thru_hole", "rect",   -1.27,  3.81, 1.6, 1.6, 0.85, '"*.Cu" "*.Mask"', na),
            PadDef("2", "thru_hole", "circle",  1.27,  3.81, 1.6, 1.6, 0.85, '"*.Cu" "*.Mask"', nk),
            PadDef("3", "thru_hole", "circle",  1.27, -3.81, 1.6, 1.6, 0.85, '"*.Cu" "*.Mask"', ne),
            PadDef("4", "thru_hole", "circle", -1.27, -3.81, 1.6, 1.6, 0.85, '"*.Cu" "*.Mask"', nc),
        ],
        courtyard=(-2.8, -4.9, 2.8, 4.9),
        silk_rect=(-2.3, -3.2, 2.3, 3.2),
        lcsc="C6640", desc="Optocoupler PC817C DIP-4 THT",
    )


def _make_srd_relay(ref: str, x: float, y: float, n_a1: str, n_a2: str, n_com: str, n_no: str, n_nc: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value="SRD-05VDC-SL-C", fp_name="Sarama:Relay_SRD_05VDC", x=x, y=y, rot=0.0,
        pads=[
            PadDef("A1", "thru_hole", "circle", -6.0,  6.1, 2.0, 2.0, 1.0, '"*.Cu" "*.Mask"', n_a1),
            PadDef("A2", "thru_hole", "circle",  6.0,  6.1, 2.0, 2.0, 1.0, '"*.Cu" "*.Mask"', n_a2),
            PadDef("11", "thru_hole", "oval",    0.0,  4.1, 2.6, 2.6, 1.3, '"*.Cu" "*.Mask"', n_com),
            PadDef("14", "thru_hole", "oval",   -6.0, -6.1, 2.6, 2.6, 1.3, '"*.Cu" "*.Mask"', n_no),
            PadDef("12", "thru_hole", "oval",    6.0, -6.1, 2.6, 2.6, 1.3, '"*.Cu" "*.Mask"', n_nc),
        ],
        courtyard=(-7.85, -9.6, 7.85, 9.6),
        silk_rect=(-7.75, -9.5, 7.75, 9.5),
        lcsc="C35449", desc="Relay 5VDC 10A/250VAC SPDT Songle SRD-05VDC-SL-C THT",
    )


def _make_tb_3p_508(ref: str, val: str, x: float, y: float, n1: str, n2: str, n3: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:TerminalBlock_3P_5.08mm", x=x, y=y, rot=0.0,
        pads=[
            PadDef("1", "thru_hole", "rect",   -5.08, 0.0, 2.8, 2.8, 1.4, '"*.Cu" "*.Mask"', n1),
            PadDef("2", "thru_hole", "circle",  0.00, 0.0, 2.8, 2.8, 1.4, '"*.Cu" "*.Mask"', n2),
            PadDef("3", "thru_hole", "circle",  5.08, 0.0, 2.8, 2.8, 1.4, '"*.Cu" "*.Mask"', n3),
        ],
        courtyard=(-7.7, -4.0, 7.7, 4.0),
        silk_rect=(-7.62, -3.8, 7.62, 3.8),
        lcsc="C8465", desc="Screw Terminal 3P 5.08mm 15A/300V KF301-3P THT",
    )


def _make_tb_2p_762(ref: str, val: str, x: float, y: float, n1: str, n2: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:TerminalBlock_2P_7.62mm", x=x, y=y, rot=0.0,
        pads=[
            PadDef("1", "thru_hole", "rect",   -3.81, 0.0, 3.0, 3.0, 1.5, '"*.Cu" "*.Mask"', n1),
            PadDef("2", "thru_hole", "circle",  3.81, 0.0, 3.0, 3.0, 1.5, '"*.Cu" "*.Mask"', n2),
        ],
        courtyard=(-7.7, -4.2, 7.7, 4.2),
        silk_rect=(-7.62, -4.0, 7.62, 4.0),
        lcsc="C395890", desc="Screw Terminal 2P 7.62mm 16A/300V AC Mains Input THT",
    )


def _make_tb_8p_381(ref: str, val: str, x: float, y: float, nets: List[str]) -> FootprintInst:
    pitch = 3.81
    half = (len(nets) - 1) * pitch / 2.0
    pads = [
        PadDef(str(i + 1), "thru_hole", "rect" if i == 0 else "circle",
               round(-half + i * pitch, 3), 0.0, 2.2, 2.2, 1.2, '"*.Cu" "*.Mask"', nets[i])
        for i in range(len(nets))
    ]
    w = half + 2.5
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:TerminalBlock_8P_3.81mm", x=x, y=y, rot=0.0,
        pads=pads,
        courtyard=(-w, -3.6, w, 3.6),
        silk_rect=(-w + 0.2, -3.4, w - 0.2, 3.4),
        lcsc="C72639", desc="Screw Terminal 8P 3.81mm Wall Switch Inputs THT",
    )


def _make_hlk_10m05(ref: str, x: float, y: float) -> FootprintInst:
    return FootprintInst(
        ref=ref, value="HLK-10M05", fp_name="Sarama:HLK_10M05", x=x, y=y, rot=0.0,
        pads=[
            PadDef("1", "thru_hole", "oval",   -5.0, -20.3, 2.6, 2.6, 1.2, '"*.Cu" "*.Mask"', "AC_L_PROT"),
            PadDef("2", "thru_hole", "oval",    5.0, -20.3, 2.6, 2.6, 1.2, '"*.Cu" "*.Mask"', "AC_N"),
            PadDef("3", "thru_hole", "circle", -7.5,  20.3, 2.4, 2.4, 1.1, '"*.Cu" "*.Mask"', "GND"),
            PadDef("4", "thru_hole", "rect",    7.5,  20.3, 2.4, 2.4, 1.1, '"*.Cu" "*.Mask"', "+5V_RAW"),
        ],
        courtyard=(-14.3, -23.8, 14.3, 23.8),
        silk_rect=(-14.0, -23.5, 14.0, 23.5),
        lcsc="C209905", desc="AC-DC Power Module Hi-Link HLK-10M05 220VAC to 5V 2A (10W) THT",
    )


def _make_fuse_5x20(ref: str, x: float, y: float) -> FootprintInst:
    return FootprintInst(
        ref=ref, value="2A_250VAC", fp_name="Sarama:FuseHolder_5x20mm", x=x, y=y, rot=0.0,
        pads=[
            PadDef("1", "thru_hole", "oval", -11.25, 0.0, 3.0, 3.0, 1.5, '"*.Cu" "*.Mask"', "AC_L"),
            PadDef("2", "thru_hole", "oval",  11.25, 0.0, 3.0, 3.0, 1.5, '"*.Cu" "*.Mask"', "AC_L_FUSED"),
        ],
        courtyard=(-13.5, -4.2, 13.5, 4.2),
        silk_rect=(-12.5, -3.8, 12.5, 3.8),
        lcsc="C115482", desc="Fuse Holder 5x20mm + 2A 250VAC Slow-Blow Fuse THT",
    )


def _make_disc_p508(ref: str, val: str, x: float, y: float, rot: float, n1: str, n2: str, lcsc: str, desc: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:Disc_P5.08mm_THT", x=x, y=y, rot=rot,
        pads=[
            PadDef("1", "thru_hole", "rect",   -2.54, 0.0, 2.2, 2.2, 1.0, '"*.Cu" "*.Mask"', n1),
            PadDef("2", "thru_hole", "circle",  2.54, 0.0, 2.2, 2.2, 1.0, '"*.Cu" "*.Mask"', n2),
        ],
        courtyard=(-4.5, -2.2, 4.5, 2.2),
        silk_rect=(-4.2, -1.9, 4.2, 1.9),
        lcsc=lcsc, desc=desc,
    )


def _make_varistor(ref: str, val: str, x: float, y: float, n1: str, n2: str, lcsc: str, desc: str, pitch: float = 5.08, width_mm: float = 10.5) -> FootprintInst:
    hp = pitch / 2.0
    hw = width_mm / 2.0
    return FootprintInst(
        ref=ref, value=val, fp_name=f"Sarama:Varistor_{val}_THT", x=x, y=y, rot=0.0,
        pads=[
            PadDef("1", "thru_hole", "circle", -hp, 0.0, 2.4, 2.4, 1.1, '"*.Cu" "*.Mask"', n1),
            PadDef("2", "thru_hole", "circle",  hp, 0.0, 2.4, 2.4, 1.1, '"*.Cu" "*.Mask"', n2),
        ],
        courtyard=(-hw - 0.5, -2.5, hw + 0.5, 2.5),
        silk_rect=(-hw, -2.2, hw, 2.2),
        lcsc=lcsc, desc=desc,
    )


def _make_x2_cap(ref: str, x: float, y: float) -> FootprintInst:
    return FootprintInst(
        ref=ref, value="0.1uF_275VAC_X2", fp_name="Sarama:C_X2_P15mm_THT", x=x, y=y, rot=0.0,
        pads=[
            PadDef("1", "thru_hole", "circle", -7.5, 0.0, 2.4, 2.4, 1.1, '"*.Cu" "*.Mask"', "AC_L_PROT"),
            PadDef("2", "thru_hole", "circle",  7.5, 0.0, 2.4, 2.4, 1.1, '"*.Cu" "*.Mask"', "AC_N"),
        ],
        courtyard=(-9.5, -3.2, 9.5, 3.2),
        silk_rect=(-9.0, -2.8, 9.0, 2.8),
        lcsc="C19790", desc="Safety Film Capacitor X2 0.1uF 275VAC EMI Filter THT",
    )


def _make_inductor_tht(ref: str, val: str, x: float, y: float, rot: float, n1: str, n2: str) -> FootprintInst:
    return FootprintInst(
        ref=ref, value=val, fp_name="Sarama:L_Axial_P10.16mm_THT", x=x, y=y, rot=rot,
        pads=[
            PadDef("1", "thru_hole", "rect",   -5.08, 0.0, 2.2, 2.2, 1.0, '"*.Cu" "*.Mask"', n1),
            PadDef("2", "thru_hole", "circle",  5.08, 0.0, 2.2, 2.2, 1.0, '"*.Cu" "*.Mask"', n2),
        ],
        courtyard=(-6.5, -2.6, 6.5, 2.6),
        silk_rect=(-4.2, -2.2, 4.2, 2.2),
        lcsc="C351073", desc="Power Inductor 100uH 2A Pi-Filter EMI Choke THT",
    )


def _make_cap_radial(ref: str, val: str, x: float, y: float, pitch: float, dia: float, n_pos: str, n_neg: str, lcsc: str, desc: str) -> FootprintInst:
    r = dia / 2.0
    return FootprintInst(
        ref=ref, value=val, fp_name=f"Sarama:CP_Radial_D{dia:g}_P{pitch:g}", x=x, y=y, rot=0.0,
        pads=[
            PadDef("1", "thru_hole", "rect",   -pitch / 2.0, 0.0, 2.0, 2.0, 0.9, '"*.Cu" "*.Mask"', n_pos),
            PadDef("2", "thru_hole", "circle",  pitch / 2.0, 0.0, 2.0, 2.0, 0.9, '"*.Cu" "*.Mask"', n_neg),
        ],
        courtyard=(-r - 0.5, -r - 0.5, r + 0.5, r + 0.5),
        silk_rect=(-r, -r, r, r),
        lcsc=lcsc, desc=desc,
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
        ref=ref, value="ESP32-DevKit-30P", fp_name="Sarama:ESP32_DevKit_30P", x=x, y=y, rot=0.0,
        pads=pads,
        courtyard=(-25.8, -14.3, 26.2, 14.3),
        silk_rect=(-25.5, -14.0, 26.0, 14.0),
        lcsc="C124375", desc="2x 15-Pin 2.54mm Female Header Socket for ESP32 DevKit V1 30-Pin THT",
    )


def _make_mounting_hole(ref: str, x: float, y: float) -> FootprintInst:
    return FootprintInst(
        ref=ref, value="M3_Hole", fp_name="Sarama:MountingHole_3.2mm_M3", x=x, y=y, rot=0.0,
        pads=[PadDef("1", "np_thru_hole", "circle", 0.0, 0.0, 3.2, 3.2, 3.2, '"*.Cu" "*.Mask"', "")],
        courtyard=(-3.2, -3.2, 3.2, 3.2),
        silk_rect=None,
        lcsc="", desc="M3 Mounting Hole (3.2mm NPTH)",
    )


def build_board_data() -> List[FootprintInst]:
    fps: List[FootprintInst] = []

    # --- 4 Corner M3 Mounting Holes ---
    for i, (mx, my) in enumerate([(5.5, 5.5), (204.5, 5.5), (5.5, 138.5), (204.5, 138.5)], start=1):
        fps.append(_make_mounting_hole(f"H{i}", mx, my))

    # --- STAGE 1 & 2: AC 220V PROTECTION + HLK-10M05 + DC OVP/PTC/PI-FILTER (Left, X=6..48) ---
    fps.append(_make_tb_2p_762("J_AC_IN", "AC_220V_IN", 25.0, 10.0, "AC_L", "AC_N"))
    fps.append(_make_fuse_5x20("F1", 25.0, 20.5))
    fps.append(_make_disc_p508("NTC1", "NTC_5D-9", 14.0, 29.5, 0.0, "AC_L_FUSED", "AC_L_PROT", "C36363", "NTC Inrush Current Limiter 5D-9 (5 Ohm) THT"))
    fps.append(_make_varistor("RV1", "14D471K", 32.0, 29.5, "AC_L_PROT", "AC_N", "C72044", "Heavy-Duty Surge MOV 14D471K 300VAC THT", pitch=7.5, width_mm=14.0))
    fps.append(_make_x2_cap("C_X1", 25.0, 39.5))
    fps.append(_make_hlk_10m05("PS1", 25.0, 71.0))  # AC pins Y=50.7, DC pins Y=91.3, Milled slot Y=70..72

    # Protected DC +5V Stage below PS1 (Y=99..131)
    fps.append(_make_disc_p508("F_DC", "PTC_1.5A", 35.0, 99.5, 0.0, "+5V_RAW", "+5V_RLY", "C88318", "Resettable PTC Polyfuse 1.5A RXEF135 THT"))
    fps.append(_make_cap_radial("C1", "1000uF_25V", 14.0, 107.0, 5.0, 10.0, "+5V_RLY", "GND", "C72508", "Electrolytic Capacitor 1000uF 25V Low-ESR THT"))
    fps.append(_make_d_tht("D_TVS5", "P6KE6.8A", 28.0, 108.5, 270.0, "+5V_RLY", "GND", "C78388", "TVS Surge Suppressor 600W P6KE6.8A DO-15 THT", pitch=10.16, pkg="DO15"))
    fps.append(_make_c_disc_tht("C2", "100nF_50V", 36.0, 108.5, 270.0, "+5V_RLY", "GND", "C106235", "Ceramic Disc Cap 100nF 50V THT"))
    fps.append(_make_inductor_tht("L_EMI", "100uH_2A", 44.5, 110.0, 270.0, "+5V_RLY", "+5V_ESP"))
    fps.append(_make_r_tht("R_PWR", "1k_0.25W", 18.0, 124.0, 0.0, "+5V_RLY", "LED_PWR_A", "C107152", "Resistor 1k 1/4W Axial THT"))
    fps.append(_make_led_3mm_tht("D_PWR", "LED_3mm_GRN", 28.0, 124.0, 180.0, "GND", "LED_PWR_A", "C118345", "LED 3mm Green Power Indicator THT"))

    # --- STAGE 4: 8x RELAY CHANNELS + AC MOV SNUBBER + THT OPTO DRIVERS (X = 62.0 + i * 18.5) ---
    for idx, ch_info in enumerate(CHANNELS):
        ch = ch_info["ch"]
        cx = 62.0 + idx * 18.5

        # Top edge: 3P 5.08mm AC Output Screw Terminal (NO, COM, NC)
        fps.append(_make_tb_3p_508(f"J_OUT{ch}", f"AC_CH{ch}", cx, 9.5, f"CH{ch}_NO", f"CH{ch}_COM", f"CH{ch}_NC"))
        # Contact Arc Surge MOV across NO (-5.08) and COM (0.0) -> centered at cx - 2.54, pitch 5.08mm!
        fps.append(_make_varistor(
            f"RV_OUT{ch}", "10D471K", round(cx - 2.54, 3), 19.5,
            f"CH{ch}_NO", f"CH{ch}_COM", "C72043", "Contact Arc Snubber MOV 10D471K 300VAC THT", pitch=5.08, width_mm=10.5
        ))
        # Relay K1..K8 (NO/NC at Y=29.9, COM at Y=40.1, Coil A1/A2 at Y=42.1)
        fps.append(_make_srd_relay(
            f"K{ch}", cx, 36.0,
            "+5V_RLY", f"COIL_CH{ch}", f"CH{ch}_COM", f"CH{ch}_NO", f"CH{ch}_NC"
        ))

        # 100% THT Driver Chain directly below each relay
        fps.append(_make_d_tht(f"D{ch}", "1N4007", cx, 50.5, 0.0, "+5V_RLY", f"COIL_CH{ch}", "C2062", "Flyback Diode 1N4007 DO-41 THT", pitch=7.62))
        fps.append(_make_r_tht(f"R_LD{ch}", "1k_0.25W", cx - 3.2, 56.0, 0.0, "+5V_RLY", f"LED_CH{ch}_A", "C107152", "Resistor 1k 1/4W Axial THT"))
        fps.append(_make_led_3mm_tht(f"LD{ch}", "LED_3mm_RED", cx + 5.2, 56.0, 0.0, f"COIL_CH{ch}", f"LED_CH{ch}_A", "C118344", "LED 3mm Red Channel Indicator THT"))
        fps.append(_make_to92_npn(f"Q{ch}", "S8050_TO92", cx + 3.2, 62.5, 0.0, "GND", f"Q_BASE_{ch}", f"COIL_CH{ch}"))
        fps.append(_make_r_tht(f"R_PD{ch}", "10k_0.25W", cx - 4.5, 62.5, 0.0, "GND", f"Q_BASE_{ch}", "C107155", "Resistor 10k 1/4W Axial THT", pitch=5.08))
        fps.append(_make_r_tht(f"R_B{ch}", "1k_0.25W", cx + 0.5, 68.5, 0.0, f"OPTO_E_{ch}", f"Q_BASE_{ch}", "C107152", "Resistor 1k 1/4W Axial THT"))
        fps.append(_make_pc817(f"U{ch}", cx, 77.5, 0.0, f"OPTO_A_{ch}", f"RLY_CH{ch}", f"OPTO_E_{ch}", "+5V_RLY"))
        fps.append(_make_r_tht(f"R_OP{ch}", "330R_0.25W", cx - 3.8, 86.0, 0.0, "+3V3", f"OPTO_A_{ch}", "C107148", "Resistor 330R 1/4W Axial THT", pitch=5.08))

    # --- STAGE 3: 8x PROTECTED PHYSICAL WALL SWITCH INPUTS (RC + 3.3V ZENER ESD, 100% THT) ---
    sw_nets_1_4 = ["SW_TERM_1", "GND", "SW_TERM_2", "GND", "SW_TERM_3", "GND", "SW_TERM_4", "GND"]
    sw_nets_5_8 = ["SW_TERM_5", "GND", "SW_TERM_6", "GND", "SW_TERM_7", "GND", "SW_TERM_8", "GND"]
    fps.append(_make_tb_8p_381("J_SW_1_4", "SW_CH1_4", 68.0, 136.0, sw_nets_1_4))
    fps.append(_make_tb_8p_381("J_SW_5_8", "SW_CH5_8", 104.0, 136.0, sw_nets_5_8))

    for idx in range(8):
        ch = idx + 1
        tb_x = 68.0 if idx < 4 else 104.0
        local_pin = (idx % 4) * 2
        px = round(tb_x - 3.5 * 3.81 + local_pin * 3.81, 3)
        fps.append(_make_r_tht(f"R_SW{ch}", "1k_0.25W", px, 126.5, 270.0, f"SW_CH{ch}", f"SW_TERM_{ch}", "C107152", "Switch Series Resistor 1k 1/4W THT", pitch=5.08))
        fps.append(_make_c_disc_tht(f"C_SW{ch}", "100nF_50V", round(px + 3.3, 3), 126.0, 270.0, f"SW_CH{ch}", "GND", "C106235", "Switch EMI Filter Cap 100nF 50V THT"))
        fps.append(_make_d_vert_tht(f"D_SW{ch}", "1N4728A_3V3", round(px + 3.3, 3), 119.5, 270.0, f"SW_CH{ch}", "GND", "C8062", "Switch ESD Clamp Zener 3.3V 1N4728A THT"))

    # --- ESP32 DEVKIT 30-PIN + LOCAL +5V_ESP & +3V3 PROTECTION (Bottom-Right) ---
    # U_ESP at (172.0, 119.5) -> L row Y=106.8, R row Y=132.2; SW_CH bus fits cleanly at Y=109.2..115.5!
    fps.append(_make_esp32_30p_horiz("U_ESP", 172.0, 119.5))
    fps.append(_make_cap_radial("C3", "470uF_16V", 129.5, 122.0, 3.5, 8.0, "+5V_ESP", "GND", "C134791", "Electrolytic Cap 470uF 16V ESP32 Bulk THT"))
    fps.append(_make_c_disc_tht("C4", "100nF_50V", 139.0, 120.5, 270.0, "+5V_ESP", "GND", "C106235", "Ceramic Disc Cap 100nF 50V ESP32 THT"))
    fps.append(_make_cap_radial("C_3V3", "100uF_16V", 129.5, 130.5, 2.5, 6.3, "+3V3", "GND", "C72496", "Electrolytic Cap 100uF 16V 3.3V Rail THT"))
    fps.append(_make_d_vert_tht("D_TVS3", "1N4729A_3V6", 139.0, 128.0, 270.0, "+3V3", "GND", "C8063", "Zener Clamp 3.6V 1N4729A +3V3 Protection THT"))
    fps.append(_make_r_tht("R_STAT", "470R_0.25W", 129.5, 138.0, 0.0, "LED_STAT", "LED_STAT_A", "C107149", "Status LED Resistor 470R 1/4W THT"))
    fps.append(_make_led_3mm_tht("D_STAT", "LED_3mm_BLU", 141.0, 138.0, 180.0, "GND", "LED_STAT_A", "C118346", "LED 3mm Blue WiFi/Blynk Status THT"))

    return fps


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

    def add_via(net: str, x: float, y: float, size: float = 0.9, drill: float = 0.45) -> None:
        vias.append((net, round(x, 3), round(y, 3), size, drill))

    def pad_xy(ref: str, pad: str) -> Tuple[float, float]:
        x, y, _ = fp_map[ref].pad_abs(pad)
        return (x, y)

    def route_manhattan(
        net: str,
        p1: Tuple[float, float],
        p2: Tuple[float, float],
        lane_y: float,
        width: float = 0.35,
        horiz_layer: str = "F.Cu",
        vert_layer: str = "B.Cu",
        p1_is_tht: bool = True,
        p2_is_tht: bool = True,
    ) -> None:
        x1, y1 = p1
        x2, y2 = p2
        if not p1_is_tht and vert_layer != "F.Cu":
            add_via(net, x1, y1)
        if abs(y1 - lane_y) > 0.02:
            add_seg(net, x1, y1, x1, lane_y, width, vert_layer)
        if abs(x2 - x1) > 0.02:
            add_via(net, x1, lane_y)
            add_seg(net, x1, lane_y, x2, lane_y, width, horiz_layer)
            add_via(net, x2, lane_y)
        if abs(y2 - lane_y) > 0.02:
            add_seg(net, x2, lane_y, x2, y2, width, vert_layer)
        if not p2_is_tht and vert_layer != "F.Cu":
            add_via(net, x2, y2)

    # 1. AC 220V Primary PSU + Surge Protection Routing (2.5mm parallel F.Cu + B.Cu)
    for lyr in ("F.Cu", "B.Cu"):
        p_l = pad_xy("J_AC_IN", "1")
        p_n = pad_xy("J_AC_IN", "2")
        f1 = pad_xy("F1", "1")
        f2 = pad_xy("F1", "2")
        ntc1 = pad_xy("NTC1", "1")
        ntc2 = pad_xy("NTC1", "2")
        rv1 = pad_xy("RV1", "1")
        rv2 = pad_xy("RV1", "2")
        cx1 = pad_xy("C_X1", "1")
        cx2 = pad_xy("C_X1", "2")
        ps1 = pad_xy("PS1", "1")
        ps2 = pad_xy("PS1", "2")

        # AC_L: J_AC_IN(1) -> F1(1)
        add_seg("AC_L", p_l[0], p_l[1], f1[0], p_l[1], 2.5, lyr)
        add_seg("AC_L", f1[0], p_l[1], f1[0], f1[1], 2.5, lyr)
        # AC_L_FUSED: F1(2) -> drops down to Y=25.0 -> left to NTC1(1)
        add_seg("AC_L_FUSED", f2[0], f2[1], f2[0], 25.0, 2.5, lyr)
        add_seg("AC_L_FUSED", f2[0], 25.0, ntc1[0], 25.0, 2.5, lyr)
        add_seg("AC_L_FUSED", ntc1[0], 25.0, ntc1[0], ntc1[1], 2.5, lyr)
        # AC_L_PROT: NTC1(2) -> RV1(1) -> C_X1(1) -> PS1(1)
        add_seg("AC_L_PROT", ntc2[0], ntc2[1], rv1[0], rv1[1], 2.5, lyr)
        add_seg("AC_L_PROT", ntc2[0], ntc2[1], cx1[0], 34.5, 2.5, lyr)
        add_seg("AC_L_PROT", cx1[0], 34.5, cx1[0], cx1[1], 2.5, lyr)
        add_seg("AC_L_PROT", cx1[0], cx1[1], ps1[0], ps1[1], 2.5, lyr)
        # AC_N: J_AC_IN(2) -> outer right corridor X=43.5 -> RV1(2) -> C_X1(2) -> PS1(2)
        add_seg("AC_N", p_n[0], p_n[1], 43.5, p_n[1], 2.5, lyr)
        add_seg("AC_N", 43.5, p_n[1], 43.5, rv2[1], 2.5, lyr)
        add_seg("AC_N", 43.5, rv2[1], rv2[0], rv2[1], 2.5, lyr)
        add_seg("AC_N", rv2[0], rv2[1], cx2[0], cx2[1], 2.5, lyr)
        add_seg("AC_N", cx2[0], cx2[1], ps2[0], ps2[1], 2.5, lyr)

    # 2. Relay AC 220V Contacts -> MOV Snubbers -> Screw Terminals (2.5mm parallel F.Cu + B.Cu)
    for idx in range(8):
        ch = idx + 1
        k_no  = pad_xy(f"K{ch}", "14")
        k_com = pad_xy(f"K{ch}", "11")
        k_nc  = pad_xy(f"K{ch}", "12")
        rv_no = pad_xy(f"RV_OUT{ch}", "1")
        rv_cm = pad_xy(f"RV_OUT{ch}", "2")
        j_no  = pad_xy(f"J_OUT{ch}", "1")
        j_com = pad_xy(f"J_OUT{ch}", "2")
        j_nc  = pad_xy(f"J_OUT{ch}", "3")
        for lyr in ("F.Cu", "B.Cu"):
            # NO: K(14) -> RV_OUT(1) -> J_OUT(1)
            add_seg(f"CH{ch}_NO",  k_no[0],  k_no[1],  rv_no[0], rv_no[1], 2.5, lyr)
            add_seg(f"CH{ch}_NO",  rv_no[0], rv_no[1], j_no[0],  j_no[1],  2.5, lyr)
            # COM: K(11) -> RV_OUT(2) -> J_OUT(2) (straight vertical!)
            add_seg(f"CH{ch}_COM", k_com[0], k_com[1], rv_cm[0], rv_cm[1], 2.5, lyr)
            add_seg(f"CH{ch}_COM", rv_cm[0], rv_cm[1], j_com[0], j_com[1], 2.5, lyr)
            # NC: K(12) -> J_OUT(3) (clean right side, bypasses MOV completely!)
            add_seg(f"CH{ch}_NC",  k_nc[0],  k_nc[1],  k_nc[0],  19.5,     2.5, lyr)
            add_seg(f"CH{ch}_NC",  k_nc[0],  19.5,     j_nc[0],  j_nc[1],  2.5, lyr)

    # 3. Protected DC Power Distribution (+5V_RAW -> F_DC -> +5V_RLY -> L_EMI -> +5V_ESP)
    p5_raw = pad_xy("PS1", "4")
    fdc1 = pad_xy("F_DC", "1")
    fdc2 = pad_xy("F_DC", "2")
    c1_p = pad_xy("C1", "1")
    tvs5_k = pad_xy("D_TVS5", "1")
    c2_p = pad_xy("C2", "1")
    lemi1 = pad_xy("L_EMI", "1")
    lemi2 = pad_xy("L_EMI", "2")
    rpwr1 = pad_xy("R_PWR", "1")
    rpwr2 = pad_xy("R_PWR", "2")
    dpwr_a = pad_xy("D_PWR", "2")

    # +5V_RAW: PS1(4) -> F_DC(1)
    add_seg("+5V_RAW", p5_raw[0], p5_raw[1], fdc1[0], fdc1[1], 1.5, "F.Cu")

    # +5V_RLY local bus at Y=103.4 (F.Cu): connects F_DC(2) -> C1, D_TVS5, C2, L_EMI(1), R_PWR, and main vertical trunk X=48.5!
    add_seg("+5V_RLY", fdc2[0], fdc2[1], 48.5, fdc2[1], 1.5, "F.Cu")
    add_seg("+5V_RLY", 48.5, fdc2[1], 48.5, 103.0, 1.5, "F.Cu")
    add_seg("+5V_RLY", c1_p[0], 103.0, 48.5, 103.0, 1.5, "F.Cu")
    add_seg("+5V_RLY", c1_p[0], 103.0, c1_p[0], c1_p[1], 1.5, "F.Cu")
    add_seg("+5V_RLY", tvs5_k[0], 103.0, tvs5_k[0], tvs5_k[1], 1.2, "F.Cu")
    add_seg("+5V_RLY", c2_p[0], 103.0, c2_p[0], c2_p[1], 1.0, "F.Cu")
    add_seg("+5V_RLY", lemi1[0], 103.0, lemi1[0], lemi1[1], 1.2, "F.Cu")
    # Power LED tap left of C1 down to R_PWR(1)
    add_seg("+5V_RLY", 9.0, 103.0, c1_p[0], 103.0, 0.8, "F.Cu")
    add_seg("+5V_RLY", 9.0, 103.0, 9.0, rpwr1[1], 0.8, "F.Cu")
    add_seg("+5V_RLY", 9.0, rpwr1[1], rpwr1[0], rpwr1[1], 0.8, "F.Cu")
    add_seg("LED_PWR_A", rpwr2[0], rpwr2[1], dpwr_a[0], dpwr_a[1], 0.4, "F.Cu")

    # +5V_RLY Vertical Trunk at X=48.5 -> Relay Coil Rail (Y=46.0) & Opto Collector Rail (Y=77.5)
    add_seg("+5V_RLY", 48.5, 99.5, 48.5, 46.0, 1.5, "F.Cu")
    add_seg("+5V_RLY", 48.5, 46.0, 195.0, 46.0, 1.5, "F.Cu")
    add_seg("+5V_RLY", 48.5, 77.5, 195.0, 77.5, 1.0, "F.Cu")

    # +5V_ESP (Filtered after L_EMI!) -> exit RIGHT to X=52.0 on B.Cu (clear of L_EMI.1 & +5V_RLY trunk X=48.5!)
    # -> rise on B.Cu to Y=99.0 -> run across on F.Cu at Y=99.0 (strictly ABOVE U_ESP L row & SW_CH bus!) -> C3/C4 & L15
    p5_c3 = pad_xy("C3", "1")
    p5_c4 = pad_xy("C4", "1")
    p5_esp = pad_xy("U_ESP", "L15")
    add_seg("+5V_ESP", lemi2[0], lemi2[1], 52.0, lemi2[1], 1.2, "B.Cu")
    add_seg("+5V_ESP", 52.0, lemi2[1], 52.0, 99.0, 1.2, "B.Cu")
    add_via("+5V_ESP", 52.0, 99.0, 1.2, 0.6)
    add_seg("+5V_ESP", 52.0, 99.0, p5_esp[0], 99.0, 1.2, "F.Cu")
    add_seg("+5V_ESP", p5_esp[0], 99.0, p5_esp[0], p5_esp[1], 1.2, "F.Cu")
    # Drop to C3 & C4 along X=124.5 on B.Cu (strict Manhattan -> zero crossing with SW_CH F.Cu bus!)
    add_via("+5V_ESP", 124.5, 99.0, 1.1, 0.55)
    add_seg("+5V_ESP", 124.5, 99.0, 124.5, p5_c3[1], 1.2, "B.Cu")
    add_seg("+5V_ESP", 124.5, p5_c3[1], p5_c3[0], p5_c3[1], 1.2, "B.Cu")
    add_seg("+5V_ESP", p5_c3[0], p5_c3[1], p5_c3[0], p5_c4[1], 0.8, "F.Cu")
    add_seg("+5V_ESP", p5_c3[0], p5_c4[1], p5_c4[0], p5_c4[1], 0.8, "F.Cu")

    # 4. +3V3 Rail from ESP32 R15 -> C_3V3 & D_TVS3 -> jog left of L15 -> up on B.Cu to Y=90.0 on F.Cu
    p3v3_esp = pad_xy("U_ESP", "R15")
    c3v3_p = pad_xy("C_3V3", "1")
    tvs3_k = pad_xy("D_TVS3", "1")
    p3v3_jog_x = round(p3v3_esp[0] - 2.6, 3)  # X=152.62 (well clear of L15 at 155.22!)
    add_seg("+3V3", p3v3_esp[0], p3v3_esp[1], p3v3_jog_x, p3v3_esp[1], 0.8, "F.Cu")
    # Tap down to D_TVS3 & C_3V3 on F.Cu (clean open area below Y=119!)
    add_seg("+3V3", p3v3_jog_x, p3v3_esp[1], p3v3_jog_x, tvs3_k[1], 0.6, "F.Cu")
    add_seg("+3V3", p3v3_jog_x, tvs3_k[1], tvs3_k[0], tvs3_k[1], 0.6, "F.Cu")
    add_seg("+3V3", tvs3_k[0], tvs3_k[1], c3v3_p[0], tvs3_k[1], 0.6, "F.Cu")
    add_seg("+3V3", c3v3_p[0], tvs3_k[1], c3v3_p[0], c3v3_p[1], 0.6, "F.Cu")
    # Vertical rise on B.Cu from (p3v3_jog_x, p3v3_esp[1]) to Y=90.0 horizontal bus on F.Cu
    add_via("+3V3", p3v3_jog_x, p3v3_esp[1], 1.0, 0.5)
    add_seg("+3V3", p3v3_jog_x, p3v3_esp[1], p3v3_jog_x, 90.0, 0.7, "B.Cu")
    add_via("+3V3", p3v3_jog_x, 90.0, 1.0, 0.5)
    add_seg("+3V3", 56.0, 90.0, 188.0, 90.0, 0.7, "F.Cu")

    # 5. Per-Channel 100% THT Relay Driver Internal Routing (CH1..CH8)
    for idx in range(8):
        ch = idx + 1
        cx = 62.0 + idx * 18.5

        k_a1 = pad_xy(f"K{ch}", "A1")
        k_a2 = pad_xy(f"K{ch}", "A2")
        d_k  = pad_xy(f"D{ch}", "1")
        d_a  = pad_xy(f"D{ch}", "2")
        rld1 = pad_xy(f"R_LD{ch}", "1")
        rld2 = pad_xy(f"R_LD{ch}", "2")
        ld_k = pad_xy(f"LD{ch}", "1")
        ld_a = pad_xy(f"LD{ch}", "2")
        q_b  = pad_xy(f"Q{ch}", "2")
        q_c  = pad_xy(f"Q{ch}", "3")
        rb1  = pad_xy(f"R_B{ch}", "1")
        rb2  = pad_xy(f"R_B{ch}", "2")
        rpd2 = pad_xy(f"R_PD{ch}", "2")
        u_a  = pad_xy(f"U{ch}", "1")
        u_e  = pad_xy(f"U{ch}", "3")
        u_c  = pad_xy(f"U{ch}", "4")
        rop1 = pad_xy(f"R_OP{ch}", "1")
        rop2 = pad_xy(f"R_OP{ch}", "2")

        # +5V_RLY taps (all clear of other pads!)
        add_seg("+5V_RLY", k_a1[0], 46.0, k_a1[0], k_a1[1], 0.8, "F.Cu")
        add_seg("+5V_RLY", d_k[0],  46.0, d_k[0],  d_k[1],  0.6, "F.Cu")
        add_seg("+5V_RLY", d_k[0],  d_k[1], rld1[0], d_k[1], 0.5, "F.Cu")
        add_seg("+5V_RLY", rld1[0], d_k[1], rld1[0], rld1[1], 0.5, "F.Cu")
        add_seg("+5V_RLY", u_c[0],  77.5, u_c[0], u_c[1],  0.6, "F.Cu")

        # COIL_CHx: K_A2 drops UNDER +5V_RLY (Y=46.0) on B.Cu to D_A (THT!) -> Q_C (THT!) -> LD_K (THT!)
        add_seg(f"COIL_CH{ch}", k_a2[0], k_a2[1], k_a2[0], d_a[1], 0.6, "B.Cu")
        add_seg(f"COIL_CH{ch}", k_a2[0], d_a[1],  d_a[0],  d_a[1], 0.6, "B.Cu")
        add_seg(f"COIL_CH{ch}", d_a[0],  d_a[1],  ld_k[0], ld_k[1], 0.5, "F.Cu")
        add_seg(f"COIL_CH{ch}", ld_k[0], ld_k[1], q_c[0],  59.0,    0.5, "B.Cu")
        add_seg(f"COIL_CH{ch}", q_c[0],  59.0,    q_c[0],  q_c[1],  0.6, "B.Cu")

        # LED_CHx_A: R_LD(2) -> LD_A (go cleanly under LED_K via Y=58.5 on F.Cu)
        add_seg(f"LED_CH{ch}_A", rld2[0], rld2[1], rld2[0], 58.6, 0.35, "F.Cu")
        add_seg(f"LED_CH{ch}_A", rld2[0], 58.6,    ld_a[0], 58.6, 0.35, "F.Cu")
        add_seg(f"LED_CH{ch}_A", ld_a[0], 58.6,    ld_a[0], ld_a[1], 0.35, "F.Cu")

        # Opto E(3) -> R_B(1) -> R_B(2) -> Q_B(2) & R_PD(2) (all cleanly above Y=77.5 +5V_RLY!)
        add_seg(f"OPTO_E_{ch}", u_e[0], u_e[1], u_e[0], 71.2, 0.35, "F.Cu")
        add_seg(f"OPTO_E_{ch}", u_e[0], 71.2,   rb1[0], 71.2, 0.35, "F.Cu")
        add_seg(f"OPTO_E_{ch}", rb1[0], 71.2,   rb1[0], rb1[1], 0.35, "F.Cu")
        add_seg(f"Q_BASE_{ch}", rb2[0], rb2[1], rb2[0], 65.5, 0.35, "F.Cu")
        add_seg(f"Q_BASE_{ch}", rb2[0], 65.5,   q_b[0], 65.5, 0.35, "F.Cu")
        add_seg(f"Q_BASE_{ch}", q_b[0], 65.5,   q_b[0], q_b[1], 0.35, "F.Cu")
        add_seg(f"Q_BASE_{ch}", q_b[0], 65.5,   rpd2[0], 65.5, 0.35, "F.Cu")
        add_seg(f"Q_BASE_{ch}", rpd2[0], 65.5,  rpd2[0], rpd2[1], 0.35, "F.Cu")

        # +3V3 -> R_OP(1) -> R_OP(2) -> Opto A(1)
        add_seg("+3V3", rop1[0], 90.0, rop1[0], rop1[1], 0.5, "F.Cu")
        add_seg(f"OPTO_A_{ch}", rop2[0], rop2[1], u_a[0], rop2[1], 0.35, "F.Cu")
        add_seg(f"OPTO_A_{ch}", u_a[0], rop2[1], u_a[0], u_a[1], 0.35, "F.Cu")

    # 6. ESP32 -> 8x Relay Opto Cathodes (RLY_CH1..RLY_CH8)
    # Strict Manhattan: Horizontal on F.Cu (Y = 91.5 .. 97.1), Vertical on B.Cu!
    rly_esp_pins = {1: "R1", 2: "R2", 3: "R5", 4: "R6", 5: "R7", 6: "R8", 7: "L8", 8: "L9"}
    for ch in range(1, 9):
        pin = rly_esp_pins[ch]
        src = pad_xy("U_ESP", pin)
        dst = pad_xy(f"U{ch}", "2")
        lane_y = round(91.5 + (ch - 1) * 0.80, 3)
        if pin.startswith("R"):
            jog = (round(src[0] - 1.27, 3), round(src[1] - 2.0, 3))
            add_seg(f"RLY_CH{ch}", src[0], src[1], jog[0], jog[1], 0.35, "F.Cu")
            route_manhattan(f"RLY_CH{ch}", jog, dst, lane_y=lane_y, width=0.35, horiz_layer="F.Cu", vert_layer="B.Cu", p1_is_tht=False, p2_is_tht=True)
        else:
            route_manhattan(f"RLY_CH{ch}", src, dst, lane_y=lane_y, width=0.35, horiz_layer="F.Cu", vert_layer="B.Cu", p1_is_tht=True, p2_is_tht=True)

    # 7. Physical Wall Switch Inputs -> RC + 3.3V Zener ESD -> ESP32 GPIOs (SW_CH1..SW_CH8)
    # Strict Manhattan: Horizontal on F.Cu (Y = 101.2 .. 107.85), Vertical on B.Cu!
    sw_esp_pins = {1: "L13", 2: "L12", 3: "L11", 4: "L10", 5: "L7", 6: "L6", 7: "R13", 8: "R11"}
    for idx in range(8):
        ch = idx + 1
        tb_ref = "J_SW_1_4" if idx < 4 else "J_SW_5_8"
        tb_pin = str((idx % 4) * 2 + 1)
        p_tb = pad_xy(tb_ref, tb_pin)
        p_r2 = pad_xy(f"R_SW{ch}", "2")
        p_r1 = pad_xy(f"R_SW{ch}", "1")
        p_c1 = pad_xy(f"C_SW{ch}", "1")
        p_dk = pad_xy(f"D_SW{ch}", "1")

        # Terminal -> R_SW(2)
        add_seg(f"SW_TERM_{ch}", p_tb[0], p_tb[1], p_r2[0], p_r2[1], 0.4, "F.Cu")
        # R_SW(1) -> C_SW(1) -> D_SW(1) (all on F.Cu cleanly!)
        add_seg(f"SW_CH{ch}", p_r1[0], p_r1[1], p_c1[0], p_c1[1], 0.35, "F.Cu")
        add_seg(f"SW_CH{ch}", p_r1[0], p_r1[1], p_r1[0], p_dk[1], 0.35, "F.Cu")
        add_seg(f"SW_CH{ch}", p_r1[0], p_dk[1], p_dk[0], p_dk[1], 0.35, "F.Cu")

        # From D_SW(1) (THT!) up on B.Cu -> horizontal lane on F.Cu -> ESP32 pin
        pin = sw_esp_pins[ch]
        esp_p = pad_xy("U_ESP", pin)
        lane_y = round(109.3 + idx * 0.90, 3)
        if pin.startswith("R"):
            jog = (round(esp_p[0] - 1.27, 3), round(esp_p[1] - 2.0, 3))
            add_seg(f"SW_CH{ch}", esp_p[0], esp_p[1], jog[0], jog[1], 0.35, "F.Cu")
            route_manhattan(f"SW_CH{ch}", p_dk, jog, lane_y=lane_y, width=0.35, horiz_layer="F.Cu", vert_layer="B.Cu", p1_is_tht=True, p2_is_tht=False)
        else:
            route_manhattan(f"SW_CH{ch}", p_dk, esp_p, lane_y=lane_y, width=0.35, horiz_layer="F.Cu", vert_layer="B.Cu", p1_is_tht=True, p2_is_tht=True)

    # 8. Status LED (GPIO2 = R12 -> R_STAT -> D_STAT -> GND)
    rstat1 = pad_xy("R_STAT", "1")
    rstat2 = pad_xy("R_STAT", "2")
    dstat_a = pad_xy("D_STAT", "2")
    esp_r12 = pad_xy("U_ESP", "R12")
    # Route cleanly along bottom edge Y=140.5 (below R15..R12 row at Y=132.2) -> left to R_STAT(1); D_STAT rotated 180 so A faces R_STAT(2)!
    add_seg("LED_STAT", esp_r12[0], esp_r12[1], esp_r12[0], 140.5, 0.35, "F.Cu")
    add_seg("LED_STAT", esp_r12[0], 140.5, rstat1[0], 140.5, 0.35, "F.Cu")
    add_seg("LED_STAT", rstat1[0], 140.5, rstat1[0], rstat1[1], 0.35, "F.Cu")
    add_seg("LED_STAT_A", rstat2[0], rstat2[1], dstat_a[0], dstat_a[1], 0.35, "F.Cu")

    # --- Assemble KiCad PCB S-expression ---
    out: List[str] = [
        '(kicad_pcb',
        '  (version 20240108)',
        '  (generator "sarama_pcb_gen")',
        '  (generator_version "2.0")',
        '  (general (thickness 1.6) (legacy_teardrops no))',
        '  (paper "A3")',
        '  (title_block',
        '    (title "Smart Switch Sarama 8-Ch (100% THT + 4-Stage Voltage Protection)")',
        '    (date "2026-12-29")',
        '    (rev "2.0")',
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

    # Board outline
    out.append(
        f'  (gr_rect (start 0.0 0.0) (end {BOARD_W:.2f} {BOARD_H:.2f}) '
        f'(stroke (width 0.15) (type solid)) (fill none) (layer "Edge.Cuts") (uuid "{det_uuid("edge_outline")}"))'
    )

    # HV Milled Isolation Slots (Edge.Cuts)
    out.append(
        f'  (gr_rect (start 14.0 69.0) (end 36.0 71.0) '
        f'(stroke (width 0.15) (type solid)) (fill none) (layer "Edge.Cuts") (uuid "{det_uuid("slot_psu")}"))'
    )
    for idx in range(8):
        ch = idx + 1
        cx = 62.0 + idx * 18.5
        out.append(
            f'  (gr_rect (start {cx - 7.0:.2f} 35.50) (end {cx - 2.6:.2f} 37.50) '
            f'(stroke (width 0.15) (type solid)) (fill none) (layer "Edge.Cuts") (uuid "{det_uuid(f"slot_k{ch}_l")}"))'
        )
        out.append(
            f'  (gr_rect (start {cx + 2.6:.2f} 35.50) (end {cx + 7.0:.2f} 37.50) '
            f'(stroke (width 0.15) (type solid)) (fill none) (layer "Edge.Cuts") (uuid "{det_uuid(f"slot_k{ch}_r")}"))'
        )

    # Silkscreen
    out.append(
        f'  (gr_line (start 2.0 44.5) (end 208.0 44.5) '
        f'(stroke (width 0.3) (type dash)) (layer "F.SilkS") (uuid "{det_uuid("silk_hv_line")}"))'
    )
    silk_texts = [
        ("SARAMA TECHNO — SMART SWITCH 8-CH REV 2.0 (100% THT + SURGE/OVP PROTECTED)", 105.0, 142.0, 1.3),
        ("DANGER 220V AC HIGH VOLTAGE", 25.0, 4.0, 1.2),
        ("L      N", 25.0, 15.2, 1.1),
        ("SW1 GND SW2 GND SW3 GND SW4 GND", 68.0, 140.8, 0.85),
        ("SW5 GND SW6 GND SW7 GND SW8 GND", 104.0, 140.8, 0.85),
        ("RF ANTENNA KEEPOUT", 201.0, 119.5, 0.9),
        ("ESP32 DEVKIT V1 (30P)", 171.0, 119.5, 1.2),
    ]
    for idx in range(8):
        ch = idx + 1
        cx = 62.0 + idx * 18.5
        silk_texts.append((f"CH{ch} (NO COM NC)", cx, 4.2, 0.95))

    for i, (txt, tx, ty, sz) in enumerate(silk_texts):
        ang = 90 if "ANTENNA" in txt else 0
        out.append(
            f'  (gr_text "{txt}" (at {tx:.2f} {ty:.2f} {ang}) (layer "F.SilkS") '
            f'(uuid "{det_uuid(f"stxt_{i}")}") (effects (font (size {sz:.2f} {sz:.2f}) (thickness 0.18))))'
        )

    for fp in fps:
        out.append(
            f'  (footprint "{fp.fp_name}" (layer "F.Cu") (uuid "{det_uuid(f"fp_{fp.ref}")}") '
            f'(at {fp.x:.3f} {fp.y:.3f} {fp.rot:g})'
        )
        out.append(
            f'    (property "Reference" "{fp.ref}" (at 0 {fp.courtyard[1] - 1.2:.2f} 0) (layer "F.SilkS") '
            f'(uuid "{det_uuid(f"ref_{fp.ref}")}") (effects (font (size 0.9 0.9) (thickness 0.15))))'
        )
        out.append(
            f'    (property "Value" "{fp.value}" (at 0 {fp.courtyard[3] + 1.2:.2f} 0) (layer "F.Fab") '
            f'(uuid "{det_uuid(f"val_{fp.ref}")}") (effects (font (size 0.8 0.8) (thickness 0.12))))'
        )
        if fp.silk_rect:
            x0, y0, x1, y1 = fp.silk_rect
            out.append(
                f'    (fp_rect (start {x0:.2f} {y0:.2f}) (end {x1:.2f} {y1:.2f}) '
                f'(stroke (width 0.15) (type solid)) (fill none) (layer "F.SilkS") (uuid "{det_uuid(f"sr_{fp.ref}")}"))'
            )
        cx0, cy0, cx1, cy1 = fp.courtyard
        out.append(
            f'    (fp_rect (start {cx0:.2f} {cy0:.2f}) (end {cx1:.2f} {cy1:.2f}) '
            f'(stroke (width 0.05) (type solid)) (fill none) (layer "F.CrtYd") (uuid "{det_uuid(f"cy_{fp.ref}")}"))'
        )
        for p in fp.pads:
            drill_str = f' (drill {p.drill:.2f})' if p.drill > 0 else ""
            net_str = f' (net {net_id[p.net]} "{p.net}")' if p.net else ""
            out.append(
                f'    (pad "{p.num}" {p.kind} {p.shape} (at {p.dx:.3f} {p.dy:.3f} {fp.rot:g}) '
                f'(size {p.sx:.2f} {p.sy:.2f}){drill_str} (layers {p.layers}){net_str} '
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

    # Low-Voltage GND Copper Zone on B.Cu (strictly excludes AC 220V HV zone & RF Antenna X>191.2!)
    gnd_id = net_id["GND"]
    out.append(
        f'  (zone (net {gnd_id}) (net_name "GND") (layer "B.Cu") (uuid "{det_uuid("zone_gnd")}")\n'
        f'    (hatch edge 0.5)\n'
        f'    (connect_pads (clearance 0.4))\n'
        f'    (min_thickness 0.25)\n'
        f'    (fill yes (thermal_gap 0.4) (thermal_bridge_width 0.5))\n'
        f'    (polygon (pts\n'
        f'      (xy 4.0 88.0) (xy 46.0 88.0) (xy 46.0 46.0) (xy 203.0 46.0)\n'
        f'      (xy 203.0 101.0) (xy 191.2 101.0) (xy 191.2 141.0) (xy 4.0 141.0)\n'
        f'    ))\n'
        f'  )'
    )

    # RF Antenna Keepout Zone (X = 191.8..209.5, Y = 102.0..136.0)
    out.append(
        f'  (zone (net 0) (net_name "") (layers "F.Cu" "B.Cu") (uuid "{det_uuid("zone_rf_keepout")}")\n'
        f'    (hatch edge 0.5)\n'
        f'    (keepout (tracks not_allowed) (vias not_allowed) (pads allowed) (copperpour not_allowed) (footprints allowed))\n'
        f'    (polygon (pts (xy 191.8 102.0) (xy 209.5 102.0) (xy 209.5 136.0) (xy 191.8 136.0)))\n'
        f'  )'
    )

    out.append(')')
    return "\n".join(out) + "\n", net_id, tracks, vias


# =============================================================================
# 5. BOM, CPL & FULL ELECTRICAL / THT / CLEARANCE AUDITOR
# =============================================================================
def write_bom_and_cpl(fps: List[FootprintInst]) -> None:
    grouped: Dict[Tuple[str, str, str, str], List[str]] = {}
    for fp in fps:
        if fp.ref.startswith("H"):
            continue
        key = (fp.value, fp.fp_name, fp.lcsc, fp.desc)
        grouped.setdefault(key, []).append(fp.ref)

    with open(OUT_DIR / "BOM.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["Designator", "Qty", "Value", "Footprint", "LCSC Part #", "Description"])
        for (val, fp_name, lcsc, desc), refs in grouped.items():
            w.writerow([", ".join(refs), len(refs), val, fp_name, lcsc, desc])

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
    smd_pads = sum(1 for fp in fps for p in fp.pads if p.kind == "smd")

    overlaps = []
    boxes = []
    for fp in fps:
        c = math.cos(math.radians(fp.rot))
        s = math.sin(math.radians(fp.rot))
        corners = [
            (fp.courtyard[0], fp.courtyard[1]),
            (fp.courtyard[2], fp.courtyard[1]),
            (fp.courtyard[2], fp.courtyard[3]),
            (fp.courtyard[0], fp.courtyard[3]),
        ]
        xs = [fp.x + dx * c + dy * s for dx, dy in corners]
        ys = [fp.y - dx * s + dy * c for dx, dy in corners]
        boxes.append((fp.ref, min(xs), min(ys), max(xs), max(ys)))

    for i in range(len(boxes)):
        r1, x1a, y1a, x1b, y1b = boxes[i]
        for j in range(i + 1, len(boxes)):
            r2, x2a, y2a, x2b, y2b = boxes[j]
            if x1a < x2b - 0.05 and x1b > x2a + 0.05 and y1a < y2b - 0.05 and y1b > y2a + 0.05:
                overlaps.append((r1, r2))

    oob = []
    for ref, xa, ya, xb, yb in boxes:
        if xa < 0.0 or ya < 0.0 or xb > BOARD_W or yb > BOARD_H:
            oob.append((ref, round(xa, 2), round(ya, 2), round(xb, 2), round(yb, 2)))

    rf_violations = []
    for net, x1, y1, x2, y2, w, lyr in tracks:
        if (x1 > 192.5 and y1 > 101.0) or (x2 > 192.5 and y2 > 101.0):
            rf_violations.append((net, x1, y1, x2, y2, lyr))

    same_layer_shorts = []
    for i in range(len(tracks)):
        n1, x1a, y1a, x1b, y1b, w1, l1 = tracks[i]
        for j in range(i + 1, len(tracks)):
            n2, x2a, y2a, x2b, y2b, w2, l2 = tracks[j]
            if l1 != l2 or n1 == n2:
                continue
            d = _seg_dist(x1a, y1a, x1b, y1b, x2a, y2a, x2b, y2b)
            clearance = d - (w1 + w2) / 2.0
            if clearance < 0.18:
                same_layer_shorts.append({"layer": l1, "net_a": n1, "net_b": n2, "clearance_mm": round(clearance, 3)})

    pad_clearance_issues = []
    for fp in fps:
        for p in fp.pads:
            px, py, pnet = fp.pad_abs(p.num)
            prad = max(p.sx, p.sy) / 2.0
            p_layers = {"F.Cu", "B.Cu"} if p.kind != "smd" else {"F.Cu"}
            for n1, x1a, y1a, x1b, y1b, w1, l1 in tracks:
                if l1 not in p_layers or (pnet and n1 == pnet):
                    continue
                d = _seg_dist(px, py, px, py, x1a, y1a, x1b, y1b)
                clr = d - prad - w1 / 2.0
                if clr < 0.15:
                    pad_clearance_issues.append({
                        "layer": l1,
                        "pad": f"{fp.ref}.{p.num}({pnet or 'NC'})",
                        "track_net": n1,
                        "clearance_mm": round(clr, 3),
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
        "footprint_count": len(fps),
        "smd_pad_count": smd_pads,
        "track_segment_count": len(tracks),
        "via_count": len(vias),
        "courtyard_overlaps": overlaps,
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
    pcb_text, net_id, tracks, vias = generate_kicad_pcb(fps)
    (OUT_DIR / f"{PROJECT_NAME}.kicad_pcb").write_text(pcb_text, encoding="utf-8")
    write_bom_and_cpl(fps)
    report = verify_board_geometry(fps, tracks, vias)
    report["net_count"] = len(net_id) - 1
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
