#!/usr/bin/env python3
"""
Generator Model 3D (.glb glTF 2.0) & Render 3D Perspektif (.jpg/.png)
untuk Smart Switch Sarama 8-Channel PCB (Rev 2.0 — 100% THT).

Membaca posisi & rotasi aktual semua 138 footprint langsung dari
Saklar_IoT_8Ch.kicad_pcb dan membangun geometri 3D presisi (mm):
  - FR-4 PCB 210 x 144 x 1.6 mm + jalur tembaga F.Cu + pad emas THT + 17 slot HV
  - ESP32 DevKit V1 30-pin lengkap (header betina 2x15, PCB hitam, kaleng RF ESP-WROOM-32, USB, tombol EN/BOOT)
  - HLK-10M05, Fuse 5x20mm, NTC, MOV 14D471K, X2 Cap, PTC, P6KE6.8A, Induktor 100uH
  - 8x Relay SRD-05VDC-SL-C (biru Songle), 8x MOV 10D471K, 8x Terminal 3P 5.08mm
  - 8x PC817C DIP-4, 8x S8050 TO-92, 8x 1N4007, 8x LED 3mm, resistor axial, elco, Zener 3.3V/3.6V

Output:
  - Saklar_IoT_8Ch_3D.glb   (Interaktif di CAD Viewport / Blender / Three.js / Windows 3D Viewer)
  - Saklar_IoT_8Ch_3D.obj   (Format 3D universal)
  - Saklar_IoT_8Ch_3D_mesh.json (Data render internal untuk eksport JPG HD)
"""

from __future__ import annotations

import json
import math
import re
import struct
from pathlib import Path
from typing import Dict, List, Tuple

PCB_DIR = Path(__file__).resolve().parent
PCB_PATH = PCB_DIR / "Saklar_IoT_8Ch.kicad_pcb"
OUT_GLB = PCB_DIR / "Saklar_IoT_8Ch_3D.glb"
OUT_SCENE = PCB_DIR / "_scene_3d_tmp.json"

BOARD_W = 210.0
BOARD_H = 144.0
BOARD_T = 1.6

# Material palette: name -> (r, g, b, metallic, roughness)
MATERIALS: Dict[str, Tuple[float, float, float, float, float]] = {
    "pcb_green":    (0.05, 0.27, 0.14, 0.05, 0.55),
    "copper_red":   (0.78, 0.36, 0.22, 0.85, 0.30),
    "gold_pad":     (0.90, 0.74, 0.28, 0.92, 0.25),
    "slot_dark":    (0.03, 0.04, 0.05, 0.00, 0.95),
    "relay_blue":   (0.08, 0.34, 0.72, 0.05, 0.35),
    "term_green":   (0.09, 0.52, 0.24, 0.05, 0.45),
    "term_blue":    (0.10, 0.38, 0.68, 0.05, 0.45),
    "black_ic":     (0.11, 0.12, 0.14, 0.05, 0.55),
    "hlk_black":    (0.09, 0.10, 0.12, 0.05, 0.42),
    "esp_pcb":      (0.08, 0.09, 0.11, 0.08, 0.45),
    "rf_shield":    (0.76, 0.79, 0.82, 0.92, 0.22),
    "silver_metal": (0.80, 0.82, 0.85, 0.90, 0.25),
    "mov_blue":     (0.12, 0.44, 0.82, 0.05, 0.38),
    "x2_yellow":    (0.92, 0.76, 0.12, 0.05, 0.40),
    "ntc_green":    (0.12, 0.32, 0.20, 0.05, 0.45),
    "ptc_yellow":   (0.88, 0.68, 0.16, 0.05, 0.42),
    "res_beige":    (0.82, 0.70, 0.48, 0.02, 0.55),
    "res_blue":     (0.24, 0.54, 0.78, 0.02, 0.50),
    "cap_orange":   (0.86, 0.52, 0.16, 0.05, 0.40),
    "elco_navy":    (0.08, 0.12, 0.22, 0.15, 0.35),
    "zener_orange": (0.90, 0.38, 0.10, 0.10, 0.30),
    "led_red":      (0.92, 0.12, 0.10, 0.05, 0.20),
    "led_green":    (0.10, 0.85, 0.25, 0.05, 0.20),
    "led_blue":     (0.12, 0.48, 0.96, 0.05, 0.20),
    "glass_fuse":   (0.75, 0.86, 0.92, 0.15, 0.15),
    "inductor_grn": (0.14, 0.38, 0.26, 0.05, 0.50),
    "rf_keepout":   (0.32, 0.10, 0.10, 0.02, 0.70),
}


class MeshBuilder:
    """Builds indexed triangle meshes grouped by material in right-handed Y-up (glTF) coordinates.
    Board coordinates: X in [0..BOARD_W], Y_pcb in [0..BOARD_H], Z_up in [0..H].
    We convert centered board coords -> glTF right-handed Y-up (meters? mm is fine, viewer auto-scales):
      glTF_X =  (x - BOARD_W/2)
      glTF_Y =  z_up
      glTF_Z =  (y_pcb - BOARD_H/2)
    """

    def __init__(self) -> None:
        self.buckets: Dict[str, Tuple[List[float], List[float], List[int]]] = {}

    def _bucket(self, mat: str):
        if mat not in self.buckets:
            self.buckets[mat] = ([], [], [])
        return self.buckets[mat]

    @staticmethod
    def _to_gltf(x: float, y_pcb: float, z_up: float) -> Tuple[float, float, float]:
        return (x - BOARD_W / 2.0, z_up, y_pcb - BOARD_H / 2.0)

    def add_quad(self, mat: str, p0, p1, p2, p3) -> None:
        pos, nrm, idx = self._bucket(mat)
        v = [self._to_gltf(*p) for p in (p0, p1, p2, p3)]
        ux, uy, uz = v[1][0] - v[0][0], v[1][1] - v[0][1], v[1][2] - v[0][2]
        vx, vy, vz = v[2][0] - v[0][0], v[2][1] - v[0][1], v[2][2] - v[0][2]
        nx, ny, nz = uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx
        ln = math.sqrt(nx * nx + ny * ny + nz * nz) or 1.0
        nx, ny, nz = nx / ln, ny / ln, nz / ln
        base = len(pos) // 3
        for vx_, vy_, vz_ in v:
            pos.extend([vx_, vy_, vz_])
            nrm.extend([nx, ny, nz])
        idx.extend([base, base + 1, base + 2, base, base + 2, base + 3])

    def add_tri(self, mat: str, p0, p1, p2) -> None:
        pos, nrm, idx = self._bucket(mat)
        v = [self._to_gltf(*p) for p in (p0, p1, p2)]
        ux, uy, uz = v[1][0] - v[0][0], v[1][1] - v[0][1], v[1][2] - v[0][2]
        vx, vy, vz = v[2][0] - v[0][0], v[2][1] - v[0][1], v[2][2] - v[0][2]
        nx, ny, nz = uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx
        ln = math.sqrt(nx * nx + ny * ny + nz * nz) or 1.0
        nx, ny, nz = nx / ln, ny / ln, nz / ln
        base = len(pos) // 3
        for vx_, vy_, vz_ in v:
            pos.extend([vx_, vy_, vz_])
            nrm.extend([nx, ny, nz])
        idx.extend([base, base + 1, base + 2])

    def add_box(self, mat: str, cx: float, cy: float, z0: float, sx: float, sy: float, sz: float, rot_deg: float = 0.0) -> None:
        hx, hy = sx / 2.0, sy / 2.0
        rad = math.radians(rot_deg)
        c, s = math.cos(rad), math.sin(rad)

        def pt(lx: float, ly: float, z: float):
            return (cx + lx * c + ly * s, cy - lx * s + ly * c, z)

        b0 = pt(-hx, -hy, z0); b1 = pt(hx, -hy, z0); b2 = pt(hx, hy, z0); b3 = pt(-hx, hy, z0)
        t0 = pt(-hx, -hy, z0 + sz); t1 = pt(hx, -hy, z0 + sz); t2 = pt(hx, hy, z0 + sz); t3 = pt(-hx, hy, z0 + sz)
        # Outward CCW faces in glTF (note y_pcb -> +Z flips handedness slightly, so verify normals!)
        # With glTF_X = x, glTF_Y = z, glTF_Z = y:
        # Top (+Y): t0(-x,-y)->t3(-x,+y)->t2(+x,+y)->t1(+x,-y) => cross((0,0,+),(+,0,0)) = (0,+Y,0) ✓
        self.add_quad(mat, t0, t3, t2, t1)  # top (+Y)
        self.add_quad(mat, b0, b1, b2, b3)  # bottom (-Y)
        self.add_quad(mat, b2, t2, t3, b3)  # front (+Z)
        self.add_quad(mat, b0, t0, t1, b1)  # back (-Z)
        self.add_quad(mat, b1, t1, t2, b2)  # right (+X)
        self.add_quad(mat, b3, t3, t0, b0)  # left (-X)

    def add_cyl_z(self, mat: str, cx: float, cy: float, z0: float, r: float, h: float, segs: int = 16) -> None:
        pts_b = [(cx + r * math.cos(2 * math.pi * i / segs), cy + r * math.sin(2 * math.pi * i / segs), z0) for i in range(segs)]
        pts_t = [(p[0], p[1], z0 + h) for p in pts_b]
        top_c = (cx, cy, z0 + h)
        bot_c = (cx, cy, z0)
        for i in range(segs):
            j = (i + 1) % segs
            self.add_quad(mat, pts_b[i], pts_t[i], pts_t[j], pts_b[j])
            self.add_tri(mat, top_c, pts_t[j], pts_t[i])
            self.add_tri(mat, bot_c, pts_b[i], pts_b[j])

    def add_cyl_axis(self, mat: str, cx: float, cy: float, cz: float, r: float, length: float, rot_deg: float = 0.0, segs: int = 12) -> None:
        """Horizontal cylinder (for axial resistors, diodes, fuse) aligned along local X rotated by rot_deg."""
        rad = math.radians(rot_deg)
        c, s = math.cos(rad), math.sin(rad)
        hl = length / 2.0

        def pt(lx: float, ly: float, lz: float):
            return (cx + lx * c + ly * s, cy - lx * s + ly * c, cz + lz)

        ring0 = [pt(-hl, r * math.cos(2 * math.pi * i / segs), r * math.sin(2 * math.pi * i / segs)) for i in range(segs)]
        ring1 = [pt( hl, r * math.cos(2 * math.pi * i / segs), r * math.sin(2 * math.pi * i / segs)) for i in range(segs)]
        c0 = pt(-hl, 0, 0)
        c1 = pt( hl, 0, 0)
        for i in range(segs):
            j = (i + 1) % segs
            self.add_quad(mat, ring0[i], ring1[i], ring1[j], ring0[j])
            self.add_tri(mat, c0, ring0[j], ring0[i])
            self.add_tri(mat, c1, ring1[i], ring1[j])

    def add_dome_z(self, mat: str, cx: float, cy: float, z0: float, r: float, segs: int = 14, rings: int = 4) -> None:
        for ri in range(rings):
            a0 = (math.pi / 2.0) * ri / rings
            a1 = (math.pi / 2.0) * (ri + 1) / rings
            r0, z_0 = r * math.cos(a0), z0 + r * math.sin(a0)
            r1, z_1 = r * math.cos(a1), z0 + r * math.sin(a1)
            for si in range(segs):
                sj = (si + 1) % segs
                t0, t1 = 2 * math.pi * si / segs, 2 * math.pi * sj / segs
                p00 = (cx + r0 * math.cos(t0), cy + r0 * math.sin(t0), z_0)
                p01 = (cx + r0 * math.cos(t1), cy + r0 * math.sin(t1), z_0)
                p11 = (cx + r1 * math.cos(t1), cy + r1 * math.sin(t1), z_1)
                p10 = (cx + r1 * math.cos(t0), cy + r1 * math.sin(t0), z_1)
                if ri == rings - 1:
                    self.add_tri(mat, p00, p10, p01)
                else:
                    self.add_quad(mat, p00, p10, p11, p01)


def build_3d_assembly() -> MeshBuilder:
    pcb = PCB_PATH.read_text(encoding="utf-8")
    mb = MeshBuilder()

    # 1. FR-4 PCB Substrate (210 x 144 x 1.6 mm)
    mb.add_box("pcb_green", BOARD_W / 2.0, BOARD_H / 2.0, 0.0, BOARD_W, BOARD_H, BOARD_T)

    # RF Antenna keepout subtle surface marker on top of PCB
    mb.add_box("rf_keepout", (191.8 + 209.5) / 2.0, (102.0 + 136.0) / 2.0, BOARD_T, 209.5 - 191.8, 136.0 - 102.0, 0.06)

    # 2. HV Milled Isolation Slots (visual through-cut markers)
    for em in re.finditer(r'\(gr_rect \(start ([\d.-]+) ([\d.-]+)\) \(end ([\d.-]+) ([\d.-]+)\) .*?\(layer "Edge\.Cuts"\)', pcb):
        x0, y0, x1, y1 = float(em[1]), float(em[2]), float(em[3]), float(em[4])
        if x1 - x0 < 100:
            mb.add_box("slot_dark", (x0 + x1) / 2.0, (y0 + y1) / 2.0, -0.05, x1 - x0, y1 - y0, BOARD_T + 0.12)

    # 3. Top Copper F.Cu Tracks (subtle 3D copper relief on PCB surface!)
    for sm in re.finditer(r'\(segment \(start ([\d.-]+) ([\d.-]+)\) \(end ([\d.-]+) ([\d.-]+)\) \(width ([\d.-]+)\) \(layer "F\.Cu"\)', pcb):
        x1, y1, x2, y2, w = float(sm[1]), float(sm[2]), float(sm[3]), float(sm[4]), float(sm[5])
        ln = math.hypot(x2 - x1, y2 - y1)
        if ln > 0.1:
            ang = math.degrees(math.atan2(-(y2 - y1), x2 - x1))
            mb.add_box("copper_red", (x1 + x2) / 2.0, (y1 + y2) / 2.0, BOARD_T, ln + w * 0.4, w, 0.08, rot_deg=ang)

    # 4. Parse ALL 138 Footprints from Saklar_IoT_8Ch.kicad_pcb and generate exact 3D bodies
    fp_rx = re.compile(r'\(footprint "([^"]+)" \(layer "F\.Cu"\) \(uuid "[^"]+"\) \(at ([\d.-]+) ([\d.-]+) ([\d.-]+)\)(.*?)\n  \)', re.S)
    ref_rx = re.compile(r'\(property "Reference" "([^"]+)"')
    val_rx = re.compile(r'\(property "Value" "([^"]+)"')
    pad_rx = re.compile(r'\(pad "([^"]+)" (\w+) \w+ \(at ([\d.-]+) ([\d.-]+)(?: [\d.-]+)?\) \(size ([\d.-]+) ([\d.-]+)\)(?: \(drill ([\d.-]+)\))?')

    Z0 = BOARD_T

    for fm in fp_rx.finditer(pcb):
        fp_name, fx, fy, rot, body = fm[1], float(fm[2]), float(fm[3]), float(fm[4]), fm[5]
        ref = ref_rx.search(body)[1]
        val = val_rx.search(body)[1]
        c, s = math.cos(math.radians(rot)), math.sin(math.radians(rot))

        # Gold THT pads & mounting holes
        for pm in pad_rx.finditer(body):
            kind, dx, dy, sx, sy, dr = pm[2], float(pm[3]), float(pm[4]), float(pm[5]), float(pm[6]), float(pm[7] or 0)
            px = fx + dx * c + dy * s
            py = fy - dx * s + dy * c
            if kind == "np_thru_hole":
                mb.add_cyl_z("slot_dark", px, py, -0.08, dr / 2.0, BOARD_T + 0.16, segs=14)
            else:
                mb.add_cyl_z("gold_pad", px, py, BOARD_T, max(sx, sy) / 2.0, 0.10, segs=10)

        # Component 3D solid models matching exact datasheet dimensions
        if ref.startswith("H"):
            continue

        elif ref == "PS1":  # Hi-Link HLK-10M05 (28 x 47 x 21.8 mm)
            mb.add_box("hlk_black", fx, fy, Z0 + 0.4, 28.0, 47.0, 21.4, rot)
            mb.add_box("silver_metal", fx, fy - 14.0, Z0 + 21.85, 22.0, 4.0, 0.15, rot)

        elif ref == "F1":  # 5x20mm Fuse Holder + Glass Fuse
            mb.add_box("black_ic", fx, fy, Z0, 24.5, 8.0, 2.0, rot)
            mb.add_box("silver_metal", fx - 10.2, fy, Z0 + 2.0, 2.6, 6.0, 6.2, rot)
            mb.add_box("silver_metal", fx + 10.2, fy, Z0 + 2.0, 2.6, 6.0, 6.2, rot)
            mb.add_cyl_axis("glass_fuse", fx, fy, Z0 + 5.5, 2.5, 13.0, rot, segs=12)
            mb.add_cyl_axis("silver_metal", fx - 8.2, fy, Z0 + 5.5, 2.6, 3.8, rot, segs=12)
            mb.add_cyl_axis("silver_metal", fx + 8.2, fy, Z0 + 5.5, 2.6, 3.8, rot, segs=12)

        elif ref == "NTC1":  # NTC 5D-9 Disc
            mb.add_box("ntc_green", fx, fy, Z0 + 2.5, 9.0, 3.6, 9.0, rot)
            mb.add_cyl_z("silver_metal", fx - 2.54, fy, Z0, 0.4, 3.0, 6)
            mb.add_cyl_z("silver_metal", fx + 2.54, fy, Z0, 0.4, 3.0, 6)

        elif ref == "RV1":  # Heavy-Duty 14D471K Blue MOV
            mb.add_box("mov_blue", fx, fy, Z0 + 2.5, 14.0, 4.2, 14.0, rot)
            mb.add_cyl_z("silver_metal", fx - 3.75, fy, Z0, 0.45, 3.0, 6)
            mb.add_cyl_z("silver_metal", fx + 3.75, fy, Z0, 0.45, 3.0, 6)

        elif ref == "C_X1":  # Yellow X2 Safety Film Cap
            mb.add_box("x2_yellow", fx, fy, Z0 + 0.5, 18.0, 6.2, 12.0, rot)

        elif ref == "F_DC":  # Yellow PTC Polyfuse 1.5A
            mb.add_box("ptc_yellow", fx, fy, Z0 + 2.2, 8.5, 3.0, 9.0, rot)
            mb.add_cyl_z("silver_metal", fx - 2.54, fy, Z0, 0.4, 2.6, 6)
            mb.add_cyl_z("silver_metal", fx + 2.54, fy, Z0, 0.4, 2.6, 6)

        elif ref == "L_EMI":  # 100uH 2A Inductor Choke
            mb.add_cyl_axis("inductor_grn", fx, fy, Z0 + 3.2, 2.6, 8.0, rot, segs=12)
            for sx_ in (-5.08, 5.08):
                lx = fx + sx_ * c; ly = fy - sx_ * s
                mb.add_cyl_z("silver_metal", lx, ly, Z0, 0.45, 3.2, 6)

        elif ref.startswith("K"):  # Songle SRD-05VDC-SL-C Blue Relay (15.5 x 19.0 x 15.8 mm)
            mb.add_box("relay_blue", fx, fy, Z0 + 0.3, 15.4, 18.8, 15.5, rot)
            mb.add_box("silver_metal", fx, fy - 4.0, Z0 + 15.85, 11.0, 2.2, 0.12, rot)

        elif ref.startswith("RV_OUT"):  # 10D471K Blue MOV Snubber
            mb.add_box("mov_blue", fx, fy, Z0 + 2.0, 10.0, 3.8, 10.5, rot)
            mb.add_cyl_z("silver_metal", fx - 2.54, fy, Z0, 0.4, 2.4, 6)
            mb.add_cyl_z("silver_metal", fx + 2.54, fy, Z0, 0.4, 2.4, 6)

        elif ref == "J_AC_IN":  # 2P 7.62mm Screw Terminal
            mb.add_box("term_green", fx, fy, Z0, 15.2, 8.2, 10.5, rot)
            for dx_ in (-3.81, 3.81):
                mb.add_cyl_z("silver_metal", fx + dx_, fy, Z0 + 10.2, 1.8, 0.7, 10)
                mb.add_box("slot_dark", fx + dx_, fy - 3.6, Z0 + 2.5, 4.0, 1.4, 4.5, rot)

        elif ref.startswith("J_OUT"):  # 3P 5.08mm Screw Terminal
            mb.add_box("term_green", fx, fy, Z0, 15.2, 7.6, 10.0, rot)
            for dx_ in (-5.08, 0.0, 5.08):
                mb.add_cyl_z("silver_metal", fx + dx_, fy, Z0 + 9.7, 1.5, 0.6, 10)
                mb.add_box("slot_dark", fx + dx_, fy - 3.3, Z0 + 2.2, 3.2, 1.2, 4.2, rot)

        elif ref.startswith("J_SW"):  # 8P 3.81mm Screw Terminal
            mb.add_box("term_blue", fx, fy, Z0, 31.4, 7.0, 9.2, rot)
            for i in range(8):
                dx_ = -3.5 * 3.81 + i * 3.81
                mb.add_cyl_z("silver_metal", fx + dx_, fy, Z0 + 8.9, 1.15, 0.5, 8)
                mb.add_box("slot_dark", fx + dx_, fy + 3.0, Z0 + 2.0, 2.3, 1.1, 3.8, rot)

        elif ref == "U_ESP":  # ESP32 DevKit V1 30-Pin Assembly on Dual 15-Pin Female Headers
            # 2x 15-pin female header sockets (8.5mm tall)
            mb.add_box("black_ic", fx, fy - 12.70, Z0, 38.2, 2.54, 8.5, rot)
            mb.add_box("black_ic", fx, fy + 12.70, Z0, 38.2, 2.54, 8.5, rot)
            # Male pin legs under DevKit
            for i in range(15):
                dx_ = 17.78 - i * 2.54
                mb.add_box("silver_metal", fx + dx_, fy - 12.70, Z0 + 8.5, 0.65, 0.65, 2.2, rot)
                mb.add_box("silver_metal", fx + dx_, fy + 12.70, Z0 + 8.5, 0.65, 0.65, 2.2, rot)
            # ESP32 DevKit V1 PCB (51.5 x 28.0 x 1.6 mm) seated at Z = Z0 + 10.5
            z_esp = Z0 + 10.5
            mb.add_box("esp_pcb", fx + 0.5, fy, z_esp, 51.5, 28.0, 1.6, rot)
            # ESP-WROOM-32 Metal RF Shield Can (toward right antenna end)
            mb.add_box("rf_shield", fx + 10.5, fy, z_esp + 1.6, 15.8, 18.0, 3.2, rot)
            # Meander PCB Antenna gold traces at right end (+X)
            for dy_ in (-6.0, -2.0, 2.0, 6.0):
                mb.add_box("gold_pad", fx + 22.0, fy + dy_, z_esp + 1.6, 5.5, 1.1, 0.12, rot)
            # Micro-USB / USB-C connector at left end (-X)
            mb.add_box("silver_metal", fx - 23.5, fy, z_esp + 1.6, 6.5, 8.0, 3.0, rot)
            # EN & BOOT tactile pushbuttons
            mb.add_box("silver_metal", fx - 18.0, fy - 7.5, z_esp + 1.6, 3.5, 3.0, 1.6, rot)
            mb.add_box("black_ic", fx - 18.0, fy - 7.5, z_esp + 3.2, 1.6, 1.6, 0.9, rot)
            mb.add_box("silver_metal", fx - 18.0, fy + 7.5, z_esp + 1.6, 3.5, 3.0, 1.6, rot)
            mb.add_box("black_ic", fx - 18.0, fy + 7.5, z_esp + 3.2, 1.6, 1.6, 0.9, rot)

        elif ref.startswith("U"):  # PC817C DIP-4 Optocoupler
            mb.add_box("black_ic", fx, fy, Z0 + 0.6, 4.6, 6.5, 3.5, rot)
            for dx_, dy_ in [(-1.27, -3.81), (1.27, -3.81), (-1.27, 3.81), (1.27, 3.81)]:
                mb.add_box("silver_metal", fx + dx_, fy + dy_, Z0, 0.5, 0.5, 2.2, rot)

        elif ref.startswith("Q"):  # S8050 TO-92 Transistor
            mb.add_cyl_z("black_ic", fx, fy, Z0 + 2.8, 2.3, 4.6, segs=12)
            for dx_ in (-2.54, 0.0, 2.54):
                mb.add_cyl_z("silver_metal", fx + dx_, fy, Z0, 0.35, 3.0, 6)

        elif ref in ("C1", "C3", "C_3V3"):  # Radial Electrolytic Capacitors
            dia, h_cap = (10.0, 16.0) if ref == "C1" else ((8.0, 12.0) if ref == "C3" else (6.3, 11.0))
            mb.add_cyl_z("elco_navy", fx, fy, Z0 + 0.3, dia / 2.0, h_cap, segs=16)
            mb.add_cyl_z("silver_metal", fx, fy, Z0 + 0.3 + h_cap, dia / 2.0 - 0.5, 0.15, segs=16)

        elif ref.startswith("C"):  # Ceramic Disc 100nF
            mb.add_box("cap_orange", fx, fy, Z0 + 1.5, 4.6, 2.4, 4.8, rot)
            for dx_ in (-1.27, 1.27):
                lx = fx + dx_ * c; ly = fy - dx_ * s
                mb.add_cyl_z("silver_metal", lx, ly, Z0, 0.3, 2.0, 6)

        elif ref.startswith("LD") or ref in ("D_PWR", "D_STAT"):  # 3mm THT LED
            lmat = "led_green" if ref == "D_PWR" else ("led_blue" if ref == "D_STAT" else "led_red")
            mb.add_cyl_z(lmat, fx, fy, Z0 + 1.8, 1.5, 3.2, segs=12)
            mb.add_dome_z(lmat, fx, fy, Z0 + 5.0, 1.5, segs=12, rings=4)
            for dx_ in (-1.27, 1.27):
                lx = fx + dx_ * c; ly = fy - dx_ * s
                mb.add_cyl_z("silver_metal", lx, ly, Z0, 0.3, 2.2, 6)

        elif ref == "D_TVS5":  # P6KE6.8A DO-15 Axial TVS
            mb.add_cyl_axis("black_ic", fx, fy, Z0 + 2.2, 1.8, 6.4, rot, segs=12)
            mb.add_cyl_axis("silver_metal", fx - 2.2 * c, fy + 2.2 * s, Z0 + 2.2, 1.85, 0.9, rot, segs=12)
            for dx_ in (-5.08, 5.08):
                lx = fx + dx_ * c; ly = fy - dx_ * s
                mb.add_cyl_z("silver_metal", lx, ly, Z0, 0.45, 2.2, 6)

        elif ref.startswith("D_SW") or ref == "D_TVS3":  # Vertical Standing Orange Glass Zener 1N4728A / 1N4729A
            lx1 = fx - 1.27 * c; ly1 = fy + 1.27 * s
            lx2 = fx + 1.27 * c; ly2 = fy - 1.27 * s
            mb.add_cyl_z("zener_orange", lx1, ly1, Z0 + 0.6, 1.15, 4.4, segs=10)
            mb.add_cyl_z("black_ic", lx1, ly1, Z0 + 4.0, 1.18, 0.7, segs=10)
            mb.add_cyl_z("silver_metal", lx2, ly2, Z0, 0.35, 5.5, 6)
            mb.add_cyl_axis("silver_metal", fx, fy, Z0 + 5.5, 0.35, 2.54, rot, segs=6)

        elif ref.startswith("D"):  # 1N4007 DO-41 Axial Flyback Diode
            mb.add_cyl_axis("black_ic", fx, fy, Z0 + 1.8, 1.35, 5.2, rot, segs=10)
            mb.add_cyl_axis("silver_metal", fx - 1.7 * c, fy + 1.7 * s, Z0 + 1.8, 1.38, 0.8, rot, segs=10)
            for dx_ in (-3.81, 3.81):
                lx = fx + dx_ * c; ly = fy - dx_ * s
                mb.add_cyl_z("silver_metal", lx, ly, Z0, 0.4, 1.8, 6)

        elif ref.startswith("R"):  # 1/4W Axial Resistor
            pitch = 5.08 if ("P5.08" in fp_name) else 7.62
            hp = pitch / 2.0
            body_l = 3.6 if pitch < 6.0 else 5.8
            rmat = "res_blue" if ("10k" in val or "330" in val) else "res_beige"
            mb.add_cyl_axis(rmat, fx, fy, Z0 + 1.6, 1.15, body_l, rot, segs=10)
            for dx_ in (-hp, hp):
                lx = fx + dx_ * c; ly = fy - dx_ * s
                mb.add_cyl_z("silver_metal", lx, ly, Z0, 0.3, 1.6, 6)

    return mb


def export_glb(mb: MeshBuilder, path: Path) -> dict:
    """Packs MeshBuilder into a valid standalone binary glTF 2.0 (.glb) file."""
    bin_chunks = bytearray()
    buffer_views = []
    accessors = []
    materials = []
    primitives = []

    mat_names = list(mb.buckets.keys())
    for m_idx, m_name in enumerate(mat_names):
        r, g, b, met, rough = MATERIALS[m_name]
        materials.append({
            "name": m_name,
            "pbrMetallicRoughness": {
                "baseColorFactor": [r, g, b, 1.0],
                "metallicFactor": met,
                "roughnessFactor": rough,
            },
        })

        pos, nrm, idx = mb.buckets[m_name]
        if not idx:
            continue

        # Align helper (4-byte alignment)
        def append_buf(data: bytes, target: int) -> int:
            while len(bin_chunks) % 4 != 0:
                bin_chunks.append(0)
            offset = len(bin_chunks)
            bin_chunks.extend(data)
            bv_idx = len(buffer_views)
            buffer_views.append({
                "buffer": 0,
                "byteOffset": offset,
                "byteLength": len(data),
                "target": target,
            })
            return bv_idx

        # Positions
        pos_bytes = struct.pack(f"<{len(pos)}f", *pos)
        bv_pos = append_buf(pos_bytes, 34962)
        xs, ys, zs = pos[0::3], pos[1::3], pos[2::3]
        acc_pos = len(accessors)
        accessors.append({
            "bufferView": bv_pos,
            "componentType": 5126,
            "count": len(pos) // 3,
            "type": "VEC3",
            "min": [min(xs), min(ys), min(zs)],
            "max": [max(xs), max(ys), max(zs)],
        })

        # Normals
        nrm_bytes = struct.pack(f"<{len(nrm)}f", *nrm)
        bv_nrm = append_buf(nrm_bytes, 34962)
        acc_nrm = len(accessors)
        accessors.append({
            "bufferView": bv_nrm,
            "componentType": 5126,
            "count": len(nrm) // 3,
            "type": "VEC3",
        })

        # Indices (uint32)
        idx_bytes = struct.pack(f"<{len(idx)}I", *idx)
        bv_idx = append_buf(idx_bytes, 34963)
        acc_idx = len(accessors)
        accessors.append({
            "bufferView": bv_idx,
            "componentType": 5125,
            "count": len(idx),
            "type": "SCALAR",
        })

        primitives.append({
            "attributes": {"POSITION": acc_pos, "NORMAL": acc_nrm},
            "indices": acc_idx,
            "material": m_idx,
        })

    while len(bin_chunks) % 4 != 0:
        bin_chunks.append(0)

    gltf = {
        "asset": {"version": "2.0", "generator": "Sarama_PCB_3D_Generator"},
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": [{"mesh": 0, "name": "Saklar_IoT_8Ch_Rev2_THT"}],
        "meshes": [{"name": "PCB_Assembly", "primitives": primitives}],
        "materials": materials,
        "bufferViews": buffer_views,
        "accessors": accessors,
        "buffers": [{"byteLength": len(bin_chunks)}],
    }

    json_bytes = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
    while len(json_bytes) % 4 != 0:
        json_bytes += b" "

    total_len = 12 + 8 + len(json_bytes) + 8 + len(bin_chunks)
    header = struct.pack("<III", 0x46546C67, 2, total_len)
    chunk0 = struct.pack("<II", len(json_bytes), 0x4E4F534A) + json_bytes
    chunk1 = struct.pack("<II", len(bin_chunks), 0x004E4942) + bytes(bin_chunks)
    path.write_bytes(header + chunk0 + chunk1)

    total_tris = sum(len(b[2]) // 3 for b in mb.buckets.values())
    return {
        "glb_path": str(path),
        "glb_bytes": total_len,
        "material_groups": len(primitives),
        "total_triangles": total_tris,
    }


def export_render_triangles(mb: MeshBuilder, path: Path) -> None:
    """Exports flat shaded triangles for fast anti-aliased isometric 3D JPG rendering in .NET GDI+."""
    tris = []
    for m_name, (pos, nrm, idx) in mb.buckets.items():
        r, g, b, met, rough = MATERIALS[m_name]
        for k in range(0, len(idx), 3):
            i0, i1, i2 = idx[k] * 3, idx[k + 1] * 3, idx[k + 2] * 3
            p0 = (pos[i0], pos[i0 + 1], pos[i0 + 2])
            p1 = (pos[i1], pos[i1 + 1], pos[i1 + 2])
            p2 = (pos[i2], pos[i2 + 1], pos[i2 + 2])
            nx, ny, nz = nrm[i0], nrm[i0 + 1], nrm[i0 + 2]
            tris.append([
                round(p0[0], 2), round(p0[1], 2), round(p0[2], 2),
                round(p1[0], 2), round(p1[1], 2), round(p1[2], 2),
                round(p2[0], 2), round(p2[1], 2), round(p2[2], 2),
                round(nx, 3), round(ny, 3), round(nz, 3),
                int(r * 255), int(g * 255), int(b * 255),
            ])
    path.write_text(json.dumps(tris), encoding="utf-8")


def main() -> None:
    mb = build_3d_assembly()
    stats = export_glb(mb, OUT_GLB)
    export_render_triangles(mb, OUT_SCENE)
    print(json.dumps(stats, indent=2))


if __name__ == "__main__":
    main()
