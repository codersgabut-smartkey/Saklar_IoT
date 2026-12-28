#!/usr/bin/env python3
"""
Generator Model 3D 2-Sisi (.glb glTF 2.0) untuk:
  Smart Switch Sarama 8-Channel PCB (Rev 3.0 — 179 x 75 mm Ultra-Kompak 2-Sisi)
    - Sisi ATAS (Z >= 1.6 mm) : 31 komponen besar THT
    - Sisi BAWAH (Z <= 0 mm)  : 107 komponen SMD (SOP-4, SOT-23, SMA, SMB, 0805, 1206, 1812, 2220, SOD-123, CDRH74)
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

BOARD_W = 179.0
BOARD_H = 75.0
BOARD_T = 1.6

MATERIALS: Dict[str, Tuple[float, float, float, float, float]] = {
    "pcb_green":    (0.05, 0.27, 0.14, 0.05, 0.55),
    "copper_red":   (0.78, 0.36, 0.22, 0.85, 0.30),
    "copper_blue":  (0.24, 0.52, 0.84, 0.80, 0.30),
    "gold_pad":     (0.90, 0.74, 0.28, 0.92, 0.25),
    "slot_dark":    (0.03, 0.04, 0.05, 0.00, 0.95),
    "relay_blue":   (0.08, 0.34, 0.72, 0.05, 0.35),
    "term_green":   (0.09, 0.52, 0.24, 0.05, 0.45),
    "term_blue":    (0.10, 0.38, 0.68, 0.05, 0.45),
    "black_ic":     (0.11, 0.12, 0.14, 0.05, 0.50),
    "hlk_black":    (0.09, 0.10, 0.12, 0.05, 0.42),
    "esp_pcb":      (0.08, 0.09, 0.11, 0.08, 0.45),
    "rf_shield":    (0.76, 0.79, 0.82, 0.92, 0.22),
    "silver_metal": (0.80, 0.82, 0.85, 0.90, 0.25),
    "mov_blue":     (0.12, 0.44, 0.82, 0.05, 0.38),
    "mov_smd_tan":  (0.68, 0.44, 0.24, 0.08, 0.42),
    "x2_yellow":    (0.92, 0.76, 0.12, 0.05, 0.40),
    "ntc_green":    (0.12, 0.32, 0.20, 0.05, 0.45),
    "ptc_smd_grn":  (0.14, 0.58, 0.32, 0.08, 0.40),
    "fuse_brown":   (0.45, 0.20, 0.14, 0.05, 0.45),
    "smd_res":      (0.14, 0.15, 0.18, 0.05, 0.45),
    "smd_cap":      (0.76, 0.56, 0.30, 0.08, 0.38),
    "elco_navy":    (0.08, 0.12, 0.22, 0.15, 0.35),
    "zener_smd":    (0.16, 0.16, 0.19, 0.06, 0.40),
    "led_red":      (0.94, 0.14, 0.12, 0.05, 0.20),
    "led_green":    (0.12, 0.88, 0.28, 0.05, 0.20),
    "led_blue":     (0.14, 0.52, 0.98, 0.05, 0.20),
    "inductor_smd": (0.20, 0.22, 0.25, 0.12, 0.45),
    "rf_keepout":   (0.32, 0.10, 0.10, 0.02, 0.70),
}


class MeshBuilder:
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
        if sz < 0:
            z0 = z0 + sz
            sz = -sz
        hx, hy = sx / 2.0, sy / 2.0
        rad = math.radians(rot_deg)
        c, s = math.cos(rad), math.sin(rad)

        def pt(lx: float, ly: float, z: float):
            return (cx + lx * c + ly * s, cy - lx * s + ly * c, z)

        b0 = pt(-hx, -hy, z0); b1 = pt(hx, -hy, z0); b2 = pt(hx, hy, z0); b3 = pt(-hx, hy, z0)
        t0 = pt(-hx, -hy, z0 + sz); t1 = pt(hx, -hy, z0 + sz); t2 = pt(hx, hy, z0 + sz); t3 = pt(-hx, hy, z0 + sz)
        self.add_quad(mat, t0, t3, t2, t1)
        self.add_quad(mat, b0, b1, b2, b3)
        self.add_quad(mat, b2, t2, t3, b3)
        self.add_quad(mat, b0, t0, t1, b1)
        self.add_quad(mat, b1, t1, t2, b2)
        self.add_quad(mat, b3, t3, t0, b0)

    def add_cyl_z(self, mat: str, cx: float, cy: float, z0: float, r: float, h: float, segs: int = 16) -> None:
        if h < 0:
            z0 = z0 + h
            h = -h
        pts_b = [(cx + r * math.cos(2 * math.pi * i / segs), cy + r * math.sin(2 * math.pi * i / segs), z0) for i in range(segs)]
        pts_t = [(p[0], p[1], z0 + h) for p in pts_b]
        top_c = (cx, cy, z0 + h)
        bot_c = (cx, cy, z0)
        for i in range(segs):
            j = (i + 1) % segs
            self.add_quad(mat, pts_b[i], pts_t[i], pts_t[j], pts_b[j])
            self.add_tri(mat, top_c, pts_t[j], pts_t[i])
            self.add_tri(mat, bot_c, pts_b[i], pts_b[j])


def build_3d_assembly() -> MeshBuilder:
    pcb = PCB_PATH.read_text(encoding="utf-8")
    mb = MeshBuilder()

    # 1. FR-4 PCB Substrate (179 x 75 x 1.6 mm)
    mb.add_box("pcb_green", BOARD_W / 2.0, BOARD_H / 2.0, 0.0, BOARD_W, BOARD_H, BOARD_T)

    # RF Antenna Keep-Out marker on both sides
    mb.add_box("rf_keepout", (165.0 + 177.5) / 2.0, (44.0 + 73.0) / 2.0, BOARD_T, 12.5, 29.0, 0.05)
    mb.add_box("rf_keepout", (165.0 + 177.5) / 2.0, (44.0 + 73.0) / 2.0, -0.05, 12.5, 29.0, 0.05)

    # 2. 17 HV Milled Isolation Slots
    for em in re.finditer(r'\(gr_rect \(start ([\d.-]+) ([\d.-]+)\) \(end ([\d.-]+) ([\d.-]+)\) .*?\(layer "Edge\.Cuts"\)', pcb):
        x0, y0, x1, y1 = float(em[1]), float(em[2]), float(em[3]), float(em[4])
        if x1 - x0 < 100:
            mb.add_box("slot_dark", (x0 + x1) / 2.0, (y0 + y1) / 2.0, -0.06, x1 - x0, y1 - y0, BOARD_T + 0.12)

    # 3. Copper Traces on BOTH F.Cu (top) and B.Cu (bottom)
    for sm in re.finditer(r'\(segment \(start ([\d.-]+) ([\d.-]+)\) \(end ([\d.-]+) ([\d.-]+)\) \(width ([\d.-]+)\) \(layer "([^"]+)"\)', pcb):
        x1, y1, x2, y2, w, lyr = float(sm[1]), float(sm[2]), float(sm[3]), float(sm[4]), float(sm[5]), sm[6]
        ln = math.hypot(x2 - x1, y2 - y1)
        if ln > 0.1:
            ang = math.degrees(math.atan2(-(y2 - y1), x2 - x1))
            if lyr == "F.Cu":
                mb.add_box("copper_red", (x1 + x2) / 2.0, (y1 + y2) / 2.0, BOARD_T, ln + w * 0.4, w, 0.07, rot_deg=ang)
            else:
                mb.add_box("copper_blue", (x1 + x2) / 2.0, (y1 + y2) / 2.0, -0.07, ln + w * 0.4, w, 0.07, rot_deg=ang)

    # 4. Footprints (TOP THT at Z >= BOARD_T, BOTTOM SMD at Z <= 0!)
    fp_rx = re.compile(r'\(footprint "([^"]+)" \(layer "([^"]+)"\) \(uuid "[^"]+"\) \(at ([\d.-]+) ([\d.-]+) ([\d.-]+)\)(.*?)\n  \)', re.S)
    ref_rx = re.compile(r'\(property "Reference" "([^"]+)"')
    pad_rx = re.compile(r'\(pad "([^"]+)" (\w+) \w+ \(at ([\d.-]+) ([\d.-]+)(?: [\d.-]+)?\) \(size ([\d.-]+) ([\d.-]+)\)(?: \(drill ([\d.-]+)\))?')

    ZT = BOARD_T

    for fm in fp_rx.finditer(pcb):
        fp_name, fp_layer, fx, fy, rot, body = fm[1], fm[2], float(fm[3]), float(fm[4]), float(fm[5]), fm[6]
        ref = ref_rx.search(body)[1]
        is_bot = (fp_layer == "B.Cu")
        c, s = math.cos(math.radians(rot)), math.sin(math.radians(rot))

        # Pads
        for pm in pad_rx.finditer(body):
            kind, dx, dy, sx, sy, dr = pm[2], float(pm[3]), float(pm[4]), float(pm[5]), float(pm[6]), float(pm[7] or 0)
            px = fx + dx * c + dy * s
            py = fy - dx * s + dy * c
            if kind == "np_thru_hole":
                mb.add_cyl_z("slot_dark", px, py, -0.08, dr / 2.0, BOARD_T + 0.16, segs=12)
            elif kind == "thru_hole":
                mb.add_cyl_z("gold_pad", px, py, ZT, max(sx, sy) / 2.0, 0.09, segs=10)
                mb.add_cyl_z("gold_pad", px, py, -0.09, max(sx, sy) / 2.0, 0.09, segs=10)
                # Solder pin tip peeking cleanly 1.2mm under board
                mb.add_cyl_z("silver_metal", px, py, -1.0, dr / 2.6, 1.0, segs=6)
            else:
                z_pad = -0.08 if is_bot else ZT
                mb.add_box("gold_pad", px, py, z_pad, sx, sy, 0.08, rot)

        if ref.startswith("H"):
            continue

        # === TOP SIDE (F.Cu): LARGE THT COMPONENTS ===
        if not is_bot:
            if ref == "PS1":
                mb.add_box("hlk_black", fx, fy, ZT + 0.3, 28.0, 47.0, 21.5, rot)
                mb.add_box("silver_metal", fx, fy - 14.0, ZT + 21.85, 22.0, 3.8, 0.12, rot)
            elif ref == "J_AC_IN":
                mb.add_box("term_green", fx, fy, ZT, 10.2, 7.6, 10.0, rot)
                for dx_ in (-2.54, 2.54):
                    mb.add_cyl_z("silver_metal", fx + dx_, fy, ZT + 9.7, 1.45, 0.6, 10)
                    mb.add_box("slot_dark", fx + dx_, fy - 3.3, ZT + 2.2, 3.0, 1.2, 4.2, rot)
            elif ref == "F1":  # Compact TR5 / 392 Radial Microfuse (8.5 x 4.2 x 8.0 mm)
                mb.add_box("fuse_brown", fx, fy, ZT + 0.5, 8.5, 4.2, 8.0, rot)
            elif ref == "NTC1":
                mb.add_box("ntc_green", fx, fy, ZT + 2.0, 8.0, 3.2, 8.0, rot)
                for dy_ in (-2.54, 2.54):
                    mb.add_cyl_z("silver_metal", fx, fy + dy_, ZT, 0.35, 2.4, 6)
            elif ref == "RV1":
                mb.add_box("mov_blue", fx, fy, ZT + 2.0, 10.0, 3.8, 10.5, rot)
                for dx_ in (-2.54, 2.54):
                    mb.add_cyl_z("silver_metal", fx + dx_, fy, ZT, 0.35, 2.4, 6)
            elif ref == "C_X1":
                mb.add_box("x2_yellow", fx, fy, ZT + 0.4, 13.0, 5.0, 11.0, rot)
            elif ref.startswith("J_OUT"):
                mb.add_box("term_green", fx, fy, ZT, 15.2, 7.5, 10.0, rot)
                for dx_ in (-5.08, 0.0, 5.08):
                    mb.add_cyl_z("silver_metal", fx + dx_, fy, ZT + 9.7, 1.45, 0.6, 10)
                    mb.add_box("slot_dark", fx + dx_, fy - 3.2, ZT + 2.2, 3.0, 1.2, 4.2, rot)
            elif ref.startswith("K"):
                mb.add_box("relay_blue", fx, fy, ZT + 0.25, 15.4, 18.8, 15.5, rot)
                mb.add_box("silver_metal", fx, fy - 4.0, ZT + 15.8, 11.0, 2.0, 0.12, rot)
            elif ref.startswith("J_SW"):
                mb.add_box("term_blue", fx, fy, ZT, 31.2, 6.8, 9.0, rot)
                for i in range(8):
                    dx_ = -3.5 * 3.81 + i * 3.81
                    mb.add_cyl_z("silver_metal", fx + dx_, fy, ZT + 8.7, 1.1, 0.5, 8)
                    mb.add_box("slot_dark", fx + dx_, fy + 2.9, ZT + 2.0, 2.2, 1.1, 3.6, rot)
            elif ref in ("C1", "C3"):
                dia, hc = (10.0, 16.0) if ref == "C1" else (8.0, 12.0)
                mb.add_cyl_z("elco_navy", fx, fy, ZT + 0.3, dia / 2.0, hc, segs=16)
                mb.add_cyl_z("silver_metal", fx, fy, ZT + 0.3 + hc, dia / 2.0 - 0.5, 0.15, segs=16)
            elif ref == "U_ESP":
                mb.add_box("black_ic", fx, fy - 12.70, ZT, 38.2, 2.54, 8.5, rot)
                mb.add_box("black_ic", fx, fy + 12.70, ZT, 38.2, 2.54, 8.5, rot)
                for i in range(15):
                    dx_ = 17.78 - i * 2.54
                    mb.add_box("silver_metal", fx + dx_, fy - 12.70, ZT + 8.5, 0.65, 0.65, 2.2, rot)
                    mb.add_box("silver_metal", fx + dx_, fy + 12.70, ZT + 8.5, 0.65, 0.65, 2.2, rot)
                z_esp = ZT + 10.5
                mb.add_box("esp_pcb", fx + 0.5, fy, z_esp, 51.5, 28.0, 1.6, rot)
                mb.add_box("rf_shield", fx + 10.5, fy, z_esp + 1.6, 15.8, 18.0, 3.2, rot)
                for dy_ in (-6.0, -2.0, 2.0, 6.0):
                    mb.add_box("gold_pad", fx + 22.0, fy + dy_, z_esp + 1.6, 5.5, 1.1, 0.12, rot)
                mb.add_box("silver_metal", fx - 23.5, fy, z_esp + 1.6, 6.5, 8.0, 3.0, rot)
                for dy_ in (-7.5, 7.5):
                    mb.add_box("silver_metal", fx - 18.0, fy + dy_, z_esp + 1.6, 3.5, 3.0, 1.6, rot)
                    mb.add_box("black_ic", fx - 18.0, fy + dy_, z_esp + 3.2, 1.6, 1.6, 0.9, rot)

        # === BOTTOM SIDE (B.Cu): ALL 107 SMD COMPONENTS (Z < 0!) ===
        else:
            if ref.startswith("RV_OUT"):  # 2220 SMD 300VAC MOV Snubber
                mb.add_box("mov_smd_tan", fx, fy, -2.6, 5.7, 5.0, 2.5, rot)
                mb.add_box("silver_metal", fx - 2.6, fy, -2.6, 0.6, 5.0, 2.55, rot)
                mb.add_box("silver_metal", fx + 2.6, fy, -2.6, 0.6, 5.0, 2.55, rot)
            elif ref == "L_EMI":  # CDRH74 7x7x4.5mm Shielded SMD Power Inductor
                mb.add_box("inductor_smd", fx, fy, -4.5, 7.2, 7.2, 4.4, rot)
                mb.add_cyl_z("black_ic", fx, fy, -4.6, 2.8, 0.15, segs=14)
            elif ref == "F_DC":  # 1812 SMD PTC 1.5A
                mb.add_box("ptc_smd_grn", fx, fy, -1.2, 4.5, 3.2, 1.1, rot)
                for dx_ in (-2.0, 2.0):
                    mb.add_box("silver_metal", fx + dx_ * c, fy - dx_ * s, -1.2, 0.6, 3.2, 1.15, rot)
            elif ref == "D_TVS5":  # SMB SMBJ6.0A 600W TVS
                mb.add_box("black_ic", fx, fy, -2.3, 4.5, 3.6, 2.2, rot)
                mb.add_box("silver_metal", fx - 1.5 * c, fy + 1.5 * s, -2.35, 0.7, 3.6, 0.2, rot)
            elif ref.startswith("U"):  # PC817C SOP-4 Horizontal SMD
                mb.add_box("black_ic", fx, fy, -2.8, 4.4, 4.5, 2.6, rot)
                for dx_, dy_ in [(-3.0, -1.27), (-3.0, 1.27), (3.0, -1.27), (3.0, 1.27)]:
                    mb.add_box("silver_metal", fx + dx_, fy + dy_, -1.4, 1.6, 0.6, 1.35, rot)
            elif ref.startswith("Q"):  # SOT-23 SS8050
                mb.add_box("black_ic", fx, fy, -1.1, 2.9, 1.3, 1.0, rot)
            elif ref.startswith("D") and not ref.startswith("D_SW") and ref not in ("D_TVS3", "D_PWR", "D_STAT"):  # SMA SS14
                mb.add_box("black_ic", fx, fy, -2.1, 4.3, 2.6, 2.0, rot)
                mb.add_box("silver_metal", fx - 1.4 * c, fy + 1.4 * s, -2.15, 0.6, 2.6, 0.15, rot)
            elif ref.startswith("D_SW") or ref == "D_TVS3":  # SOD-123 Zener
                mb.add_box("zener_smd", fx, fy, -1.2, 2.7, 1.6, 1.1, rot)
                mb.add_box("silver_metal", fx - 0.9 * c, fy + 0.9 * s, -1.25, 0.45, 1.6, 0.15, rot)
            elif ref.startswith("LD") or ref in ("D_PWR", "D_STAT"):  # 0805 LED
                lmat = "led_green" if ref == "D_PWR" else ("led_blue" if ref == "D_STAT" else "led_red")
                mb.add_box(lmat, fx, fy, -0.9, 2.0, 1.25, 0.85, rot)
            elif ref == "C_3V3":  # 1206 MLCC
                mb.add_box("smd_cap", fx, fy, -1.5, 3.2, 1.6, 1.4, rot)
            elif ref.startswith("C"):  # 0805 MLCC
                mb.add_box("smd_cap", fx, fy, -1.0, 2.0, 1.25, 0.95, rot)
            elif ref.startswith("R"):  # 0805 Resistor
                mb.add_box("smd_res", fx, fy, -0.65, 2.0, 1.25, 0.6, rot)

    return mb


def export_glb(mb: MeshBuilder, path: Path) -> dict:
    bin_chunks = bytearray()
    buffer_views, accessors, materials, primitives = [], [], [], []

    for m_idx, m_name in enumerate(mb.buckets.keys()):
        r, g, b, met, rough = MATERIALS[m_name]
        materials.append({
            "name": m_name,
            "pbrMetallicRoughness": {"baseColorFactor": [r, g, b, 1.0], "metallicFactor": met, "roughnessFactor": rough},
        })
        pos, nrm, idx = mb.buckets[m_name]
        if not idx:
            continue

        def append_buf(data: bytes, target: int) -> int:
            while len(bin_chunks) % 4 != 0:
                bin_chunks.append(0)
            off = len(bin_chunks)
            bin_chunks.extend(data)
            bv = len(buffer_views)
            buffer_views.append({"buffer": 0, "byteOffset": off, "byteLength": len(data), "target": target})
            return bv

        bv_pos = append_buf(struct.pack(f"<{len(pos)}f", *pos), 34962)
        xs, ys, zs = pos[0::3], pos[1::3], pos[2::3]
        acc_pos = len(accessors)
        accessors.append({"bufferView": bv_pos, "componentType": 5126, "count": len(pos) // 3, "type": "VEC3",
                          "min": [min(xs), min(ys), min(zs)], "max": [max(xs), max(ys), max(zs)]})
        bv_nrm = append_buf(struct.pack(f"<{len(nrm)}f", *nrm), 34962)
        acc_nrm = len(accessors)
        accessors.append({"bufferView": bv_nrm, "componentType": 5126, "count": len(nrm) // 3, "type": "VEC3"})
        bv_idx = append_buf(struct.pack(f"<{len(idx)}I", *idx), 34963)
        acc_idx = len(accessors)
        accessors.append({"bufferView": bv_idx, "componentType": 5125, "count": len(idx), "type": "SCALAR"})
        primitives.append({"attributes": {"POSITION": acc_pos, "NORMAL": acc_nrm}, "indices": acc_idx, "material": m_idx})

    while len(bin_chunks) % 4 != 0:
        bin_chunks.append(0)

    gltf = {
        "asset": {"version": "2.0", "generator": "Sarama_PCB_3D_Generator_v3"},
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": [{"mesh": 0, "name": "Saklar_IoT_8Ch_Rev3_Compact_2Sided"}],
        "meshes": [{"name": "PCB_2Sided_Assembly", "primitives": primitives}],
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

    return {
        "glb_path": str(path),
        "glb_bytes": total_len,
        "material_groups": len(primitives),
        "total_triangles": sum(len(b[2]) // 3 for b in mb.buckets.values()),
    }


def export_render_triangles(mb: MeshBuilder, path: Path) -> None:
    tris = []
    for m_name, (pos, nrm, idx) in mb.buckets.items():
        r, g, b, _, _ = MATERIALS[m_name]
        for k in range(0, len(idx), 3):
            i0, i1, i2 = idx[k] * 3, idx[k + 1] * 3, idx[k + 2] * 3
            tris.append([
                round(pos[i0], 2), round(pos[i0 + 1], 2), round(pos[i0 + 2], 2),
                round(pos[i1], 2), round(pos[i1 + 1], 2), round(pos[i1 + 2], 2),
                round(pos[i2], 2), round(pos[i2 + 1], 2), round(pos[i2 + 2], 2),
                round(nrm[i0], 3), round(nrm[i0 + 1], 3), round(nrm[i0 + 2], 3),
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
