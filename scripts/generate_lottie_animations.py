#!/usr/bin/env python3
"""Generate bespoke, 60fps Lottie vector animations for Spendly ("Neon Counter").

Pure Python 3 standard library — zero external dependencies.
Outputs crisp, theme-aware Lottie JSON files to app/src/main/res/raw/:
  - anim_app_launch.json    (360x360, 60fps, 96 frames / 1.6s, one-shot)
  - anim_auth_hero.json     (360x260, 60fps, 180 frames / 3.0s, seamless loop)
  - anim_email_verify.json  (240x240, 60fps, 150 frames / 2.5s, seamless loop)
  - anim_verify_success.json(240x240, 60fps, 78 frames / 1.3s, one-shot)
  - anim_spend_saved.json   (320x320, 60fps, 84 frames / 1.4s, one-shot)
  - anim_loading.json       (200x200, 60fps, 90 frames / 1.5s, seamless loop)
  - sound_spend_saved.wav   (44.1kHz mono PCM, ~0.82s soft payment confirmation chime)

Run anytime to regenerate:
  python3 scripts/generate_lottie_animations.py
"""

from __future__ import annotations

import json
import math
import os
import struct
import wave
from pathlib import Path
from typing import Any, List, Sequence, Tuple

# ============================================================================
# Brand palette — mirrors app/src/main/java/.../ui/theme/Color.kt
# ============================================================================

def hex_to_rgba(h: str, alpha: float = 1.0) -> List[float]:
    h = h.lstrip("#")
    return [
        round(int(h[0:2], 16) / 255.0, 4),
        round(int(h[2:4], 16) / 255.0, 4),
        round(int(h[4:6], 16) / 255.0, 4),
        round(alpha, 4),
    ]


# Clean minimal monochrome-violet palette matching Color.kt (DarkPrimary/LightPrimary + neutrals)
INDIGO = hex_to_rgba("#5D45E8")      # LightPrimary (deep indigo-violet)
VIOLET = hex_to_rgba("#7C6CF0")      # Calm mid violet (no magenta)
PERIWINKLE = hex_to_rgba("#9D8BFF")  # DarkPrimary (soft periwinkle)
ROSE = hex_to_rgba("#B8ACFF")        # Soft lavender highlight (replaces pink/rose)
MINT = hex_to_rgba("#CFC9F7")        # Pale lilac neutral (replaces neon mint/cyan)
AMBER = hex_to_rgba("#E4E0FA")       # Whisper violet-white (replaces amber confetti)
WHITE = hex_to_rgba("#FFFFFF")
DEEP_CARD = hex_to_rgba("#161A28")   # Default dark card (dynamically tinted in Compose)
DEEP_CARD_2 = hex_to_rgba("#1F2336") # Secondary elevated glass card
BORDER_SOFT = hex_to_rgba("#2E3350") # Soft hairline border (dynamically tinted)
TRACK_SOFT = hex_to_rgba("#3A3F5C")  # Neutral orbital track (dynamically tinted)
LIGHT_INK = hex_to_rgba("#EDEAF5")   # Light crisp vector ink

# Easing presets (cubic-bezier x1, y1, x2, y2)
EASE_OUT_EXPO = (0.16, 1.0, 0.30, 1.0)
EASE_OUT_CUBIC = (0.22, 1.0, 0.36, 1.0)
EASE_IN_OUT = (0.45, 0.0, 0.55, 1.0)
EASE_IN_CUBIC = (0.55, 0.0, 0.85, 0.45)
EASE_SPRING = (0.18, 0.89, 0.32, 1.24)
EASE_SPRING_SOFT = (0.22, 1.0, 0.36, 1.12)
EASE_LINEAR = (0.0, 0.0, 1.0, 1.0)


# ============================================================================
# Low-level Lottie JSON helpers
# ============================================================================

def prop_static(val: Any) -> dict:
    return {"a": 0, "k": val}


def anim_scalar(keys: Sequence[Tuple[float, float, Tuple[float, float, float, float] | None]]) -> dict:
    """keys: [(frame, value, ease_to_next_or_None), ...]"""
    out = []
    for idx, (t, v, ease) in enumerate(keys):
        kf: dict[str, Any] = {"t": round(t, 2), "s": [round(v, 3)]}
        if idx < len(keys) - 1:
            x1, y1, x2, y2 = ease or EASE_IN_OUT
            kf["o"] = {"x": [round(x1, 3)], "y": [round(y1, 3)]}
            kf["i"] = {"x": [round(x2, 3)], "y": [round(y2, 3)]}
        out.append(kf)
    return {"a": 1, "k": out}


def anim_vec(keys: Sequence[Tuple[float, Sequence[float], Tuple[float, float, float, float] | None]]) -> dict:
    """keys: [(frame, [x, y, ...], ease_to_next_or_None), ...]"""
    out = []
    for idx, (t, v, ease) in enumerate(keys):
        vec = [round(c, 3) for c in v]
        kf: dict[str, Any] = {"t": round(t, 2), "s": vec}
        if idx < len(keys) - 1:
            x1, y1, x2, y2 = ease or EASE_IN_OUT
            n = len(vec)
            kf["o"] = {"x": [round(x1, 3)] * n, "y": [round(y1, 3)] * n}
            kf["i"] = {"x": [round(x2, 3)] * n, "y": [round(y2, 3)] * n}
        out.append(kf)
    return {"a": 1, "k": out}


def sine_keyframes(
    frames: int,
    steps: int,
    center: float,
    amp: float,
    phase: float = 0.0,
    cycles: float = 1.0,
) -> List[Tuple[float, float, Tuple[float, float, float, float] | None]]:
    out = []
    for k in range(steps + 1):
        t = frames * (k / steps)
        v = center + amp * math.sin(2.0 * math.pi * cycles * (k / steps) + phase)
        out.append((t, v, EASE_LINEAR if k < steps else None))
    return out


def orbit_position_keyframes(
    frames: int,
    steps: int,
    cx: float,
    cy: float,
    rx: float,
    ry: float,
    phase: float = 0.0,
    tilt_deg: float = 0.0,
) -> List[Tuple[float, List[float], Tuple[float, float, float, float] | None]]:
    rad_tilt = math.radians(tilt_deg)
    ct, st = math.cos(rad_tilt), math.sin(rad_tilt)
    out = []
    for k in range(steps + 1):
        t = frames * (k / steps)
        theta = 2.0 * math.pi * (k / steps) + phase
        lx = rx * math.cos(theta)
        ly = ry * math.sin(theta)
        x = cx + lx * ct - ly * st
        y = cy + lx * st + ly * ct
        out.append((t, [x, y, 0], EASE_LINEAR if k < steps else None))
    return out


def transform(
    p: dict | Sequence[float] = (0, 0, 0),
    a: dict | Sequence[float] = (0, 0, 0),
    s: dict | Sequence[float] = (100, 100, 100),
    r: dict | float = 0,
    o: dict | float = 100,
) -> dict:
    return {
        "ty": "tr",
        "nm": "Transform",
        "p": p if isinstance(p, dict) else prop_static(list(p)),
        "a": a if isinstance(a, dict) else prop_static(list(a)),
        "s": s if isinstance(s, dict) else prop_static(list(s)),
        "r": r if isinstance(r, dict) else prop_static(r),
        "o": o if isinstance(o, dict) else prop_static(o),
        "sk": prop_static(0),
        "sa": prop_static(0),
    }


def shape_rect(
    w: float,
    h: float,
    r: float = 0.0,
    p: dict | Sequence[float] = (0, 0),
    nm: str = "Rect",
    s_prop: dict | None = None,
) -> dict:
    return {
        "ty": "rc",
        "d": 1,
        "s": s_prop if s_prop is not None else prop_static([w, h]),
        "p": p if isinstance(p, dict) else prop_static(list(p)),
        "r": prop_static(r),
        "nm": nm,
    }


def shape_ellipse(
    w: float,
    h: float,
    p: dict | Sequence[float] = (0, 0),
    nm: str = "Ellipse",
) -> dict:
    return {
        "ty": "el",
        "d": 1,
        "s": prop_static([w, h]),
        "p": p if isinstance(p, dict) else prop_static(list(p)),
        "nm": nm,
    }


def shape_path(
    vertices: Sequence[Sequence[float]],
    closed: bool = False,
    in_tangents: Sequence[Sequence[float]] | None = None,
    out_tangents: Sequence[Sequence[float]] | None = None,
    nm: str = "Path",
) -> dict:
    n = len(vertices)
    ins = [list(pt) for pt in (in_tangents if in_tangents is not None else [(0, 0)] * n)]
    outs = [list(pt) for pt in (out_tangents if out_tangents is not None else [(0, 0)] * n)]
    return {
        "ty": "sh",
        "d": 1,
        "ks": prop_static({
            "c": closed,
            "v": [[round(x, 3), round(y, 3)] for x, y in vertices],
            "i": [[round(x, 3), round(y, 3)] for x, y in ins],
            "o": [[round(x, 3), round(y, 3)] for x, y in outs],
        }),
        "nm": nm,
    }


def shape_fill(color: Sequence[float], opacity: float | dict = 100, nm: str = "Fill") -> dict:
    return {
        "ty": "fl",
        "c": prop_static(list(color)),
        "o": opacity if isinstance(opacity, dict) else prop_static(opacity),
        "r": 1,
        "bm": 0,
        "nm": nm,
    }


def shape_grad_fill(
    stops: Sequence[Tuple[float, Sequence[float]]],
    start: Sequence[float],
    end: Sequence[float],
    grad_type: int = 1,
    opacity: float | dict = 100,
    nm: str = "GradFill",
) -> dict:
    flat: List[float] = []
    for off, col in stops:
        flat.extend([round(off, 4), col[0], col[1], col[2]])
    return {
        "ty": "gf",
        "o": opacity if isinstance(opacity, dict) else prop_static(opacity),
        "r": 1,
        "bm": 0,
        "g": {"p": len(stops), "k": prop_static(flat)},
        "s": prop_static(list(start)),
        "e": prop_static(list(end)),
        "t": grad_type,
        "nm": nm,
    }


def shape_stroke(
    color: Sequence[float],
    width: float | dict = 4.0,
    opacity: float | dict = 100,
    cap: int = 2,
    join: int = 2,
    dash: Sequence[float] | None = None,
    dash_offset: float | dict = 0.0,
    nm: str = "Stroke",
) -> dict:
    st: dict[str, Any] = {
        "ty": "st",
        "c": prop_static(list(color)),
        "o": opacity if isinstance(opacity, dict) else prop_static(opacity),
        "w": width if isinstance(width, dict) else prop_static(width),
        "lc": cap,
        "lj": join,
        "ml": 4,
        "bm": 0,
        "nm": nm,
    }
    if dash is not None:
        st["d"] = [
            {"n": "d", "nm": "dash", "v": prop_static(dash[0])},
            {"n": "g", "nm": "gap", "v": prop_static(dash[1])},
            {"n": "o", "nm": "offset", "v": dash_offset if isinstance(dash_offset, dict) else prop_static(dash_offset)},
        ]
    return st


def shape_grad_stroke(
    stops: Sequence[Tuple[float, Sequence[float]]],
    start: Sequence[float],
    end: Sequence[float],
    width: float | dict = 4.0,
    opacity: float | dict = 100,
    cap: int = 2,
    join: int = 2,
    nm: str = "GradStroke",
) -> dict:
    flat: List[float] = []
    for off, col in stops:
        flat.extend([round(off, 4), col[0], col[1], col[2]])
    return {
        "ty": "gs",
        "o": opacity if isinstance(opacity, dict) else prop_static(opacity),
        "w": width if isinstance(width, dict) else prop_static(width),
        "lc": cap,
        "lj": join,
        "ml": 4,
        "bm": 0,
        "g": {"p": len(stops), "k": prop_static(flat)},
        "s": prop_static(list(start)),
        "e": prop_static(list(end)),
        "t": 1,
        "nm": nm,
    }


def shape_trim(
    start: float | dict = 0,
    end: float | dict = 100,
    offset: float | dict = 0,
    m: int = 1,
    nm: str = "Trim",
) -> dict:
    return {
        "ty": "tm",
        "s": start if isinstance(start, dict) else prop_static(start),
        "e": end if isinstance(end, dict) else prop_static(end),
        "o": offset if isinstance(offset, dict) else prop_static(offset),
        "m": m,
        "nm": nm,
    }


def group(nm: str, items: Sequence[dict], tr: dict | None = None) -> dict:
    return {
        "ty": "gr",
        "nm": nm,
        "it": list(items) + [tr if tr is not None else transform()],
    }


def shape_layer(
    ind: int,
    nm: str,
    shapes: Sequence[dict],
    op: int,
    ks: dict | None = None,
    ip: int = 0,
    parent: int | None = None,
) -> dict:
    layer: dict[str, Any] = {
        "ddd": 0,
        "ind": ind,
        "ty": 4,
        "nm": nm,
        "sr": 1,
        "ks": ks if ks is not None else transform(),
        "ao": 0,
        "shapes": list(shapes),
        "ip": ip,
        "op": op,
        "st": 0,
        "bm": 0,
    }
    if parent is not None:
        layer["parent"] = parent
    return layer


def make_comp(nm: str, w: int, h: int, fr: int, op: int, layers: Sequence[dict]) -> dict:
    return {
        "v": "5.12.1",
        "fr": fr,
        "ip": 0,
        "op": op,
        "w": w,
        "h": h,
        "nm": nm,
        "ddd": 0,
        "assets": [],
        "layers": list(layers),
    }


def diamond_path(radius: float) -> dict:
    """Crisp 4-point concave sparkle star."""
    k = radius * 0.28
    verts = [(0, -radius), (k, -k), (radius, 0), (k, k), (0, radius), (-k, k), (-radius, 0), (-k, -k)]
    return shape_path(verts, closed=True, nm="Sparkle")


# ============================================================================
# 1. anim_app_launch.json — Spendly kinetic brand launch (360x360, 60fps, 96f)
# ============================================================================

def build_app_launch() -> dict:
    W, H, FR, OP = 360, 360, 60, 96
    cx, cy = W / 2, H / 2
    layers: List[dict] = []
    ind = 1

    # Top layer: 6 micro sparkles bursting outward around the settled mark
    spark_specs = [
        (-102, -88, 9.5, MINT, 30, 66),
        (108, -76, 11.0, PERIWINKLE, 32, 70),
        (118, 52, 8.0, ROSE, 34, 72),
        (-112, 66, 8.5, AMBER, 36, 74),
        (-36, -124, 7.0, PERIWINKLE, 33, 68),
        (46, 116, 7.5, MINT, 35, 72),
    ]
    for i, (dx, dy, rad, col, t0, t1) in enumerate(spark_specs):
        p = anim_vec([
            (t0, [cx + dx * 0.35, cy + dy * 0.35, 0], EASE_OUT_EXPO),
            (t1, [cx + dx, cy + dy, 0], None),
        ])
        s = anim_vec([
            (0, [0, 0, 100], EASE_LINEAR),
            (t0, [0, 0, 100], EASE_SPRING),
            (t0 + 14, [115, 115, 100], EASE_IN_OUT),
            (t1, [0, 0, 100], None),
        ])
        r = anim_scalar([(t0, -35, EASE_OUT_CUBIC), (t1, 55, None)])
        o = anim_scalar([
            (0, 0, EASE_LINEAR),
            (t0, 0, EASE_OUT_CUBIC),
            (t0 + 10, 100, EASE_LINEAR),
            (t1 - 12, 90, EASE_IN_CUBIC),
            (t1, 0, None),
        ])
        layers.append(shape_layer(
            ind, f"Spark_{i}",
            [group(f"SparkGrp_{i}", [diamond_path(rad), shape_fill(col, nm="AccentSpark")])],
            OP, ks=transform(p=p, s=s, r=r, o=o),
        ))
        ind += 1

    # Tapered radial burst rays shooting outward right as the curve hits peak
    ray_items = []
    for i in range(8):
        ang = math.radians(i * 45 + 22.5)
        x0, y0 = math.cos(ang) * 96, math.sin(ang) * 96
        x1, y1 = math.cos(ang) * 136, math.sin(ang) * 136
        ray_col = MINT if i % 2 == 0 else PERIWINKLE
        ray_items.append(group(f"Ray_{i}", [
            shape_path([(x0, y0), (x1, y1)], closed=False, nm="RayPath"),
            shape_trim(
                start=anim_scalar([(26, 0, EASE_LINEAR), (38, 0, EASE_OUT_EXPO), (62, 100, None)]),
                end=anim_scalar([(26, 0, EASE_OUT_EXPO), (46, 100, None)]),
            ),
            shape_stroke(ray_col, width=4.0, opacity=anim_scalar([
                (26, 0, EASE_LINEAR), (32, 95, EASE_LINEAR), (54, 70, EASE_IN_CUBIC), (64, 0, None),
            ])),
        ]))
    layers.append(shape_layer(ind, "BurstRays", ray_items, OP, ks=transform(p=[cx, cy, 0])))
    ind += 1

    # Luminous mint orbiting bead riding the perimeter
    bead_p = anim_vec(orbit_position_keyframes(OP, 24, cx, cy, 118, 118, phase=-math.pi / 2))
    bead_s = anim_vec([
        (0, [0, 0, 100], EASE_LINEAR),
        (12, [0, 0, 100], EASE_SPRING),
        (28, [115, 115, 100], EASE_IN_OUT),
        (64, [100, 100, 100], EASE_IN_OUT),
        (96, [88, 88, 100], None),
    ])
    layers.append(shape_layer(
        ind, "OrbitBead",
        [group("Bead", [
            shape_ellipse(24, 24),
            shape_fill(MINT, opacity=28, nm="MintGlow"),
        ]),
        group("BeadCore", [
            shape_ellipse(11, 11),
            shape_fill(MINT, nm="AccentMint"),
        ])],
        OP, ks=transform(p=bead_p, s=bead_s),
    ))
    ind += 1

    # Hero card transform (shared parent for trend node, trend line, bars, and chrome)
    trend_parent = ind
    card_s = anim_vec([
        (0, [35, 35, 100], EASE_SPRING),
        (26, [104, 104, 100], EASE_IN_OUT),
        (44, [100, 100, 100], None),
    ])
    card_p = anim_vec([
        (0, [cx, cy + 44, 0], EASE_OUT_EXPO),
        (28, [cx, cy - 2, 0], EASE_IN_OUT),
        (50, [cx, cy, 0], None),
    ])
    card_r = anim_scalar([
        (0, -14, EASE_OUT_EXPO),
        (28, 2.5, EASE_IN_OUT),
        (50, 0, None),
    ])
    card_o = anim_scalar([
        (0, 0, EASE_OUT_CUBIC),
        (12, 100, None),
    ])

    # Rising luminous trend node at end of chart line (parented to HeroCard so it moves in lockstep)
    node_p = [48, -22, 0]
    node_s = anim_vec([
        (0, [0, 0, 100], EASE_LINEAR),
        (36, [0, 0, 100], EASE_SPRING),
        (52, [130, 130, 100], EASE_IN_OUT),
        (68, [100, 100, 100], None),
    ])
    layers.append(shape_layer(
        ind + 1, "TrendNode",
        [
            group("NodeRing", [
                shape_ellipse(20, 20),
                shape_fill(MINT, opacity=anim_scalar([(36, 0, EASE_OUT_CUBIC), (46, 40, EASE_IN_OUT), (70, 22, None)])),
            ]),
            group("NodeCore", [
                shape_ellipse(10, 10),
                shape_fill(MINT, nm="AccentMint"),
            ]),
            group("NodeCenter", [
                shape_ellipse(4, 4),
                shape_fill(WHITE),
            ]),
        ],
        OP, ks=transform(p=node_p, s=node_s), parent=trend_parent,
    ))

    # Sleek rising Bezier trend line floating cleanly ABOVE the bars inside the card
    layers.append(shape_layer(
        ind + 2, "TrendLine",
        [group("TrendPathGrp", [
            shape_path(
                vertices=[(-48, 12), (-16, -2), (16, -10), (48, -22)],
                in_tangents=[(0, 0), (-12, 4), (-12, 2), (-12, 5)],
                out_tangents=[(12, -4), (12, -4), (12, -2), (0, 0)],
                closed=False,
                nm="Curve",
            ),
            shape_trim(
                start=0,
                end=anim_scalar([(0, 0, EASE_LINEAR), (20, 0, EASE_OUT_EXPO), (48, 100, None)]),
            ),
            shape_grad_stroke(
                [(0.0, INDIGO), (0.5, PERIWINKLE), (1.0, MINT)],
                [-48, 12], [48, -22],
                width=4.5,
                nm="TrendStroke",
            ),
        ])],
        OP, parent=trend_parent,
    ))

    # Three staggered rising analytics bars seated below the trend line with generous clearance
    bar_specs = [
        (-32, 41, 18, 20, INDIGO, 14, 34),
        (0, 41, 18, 32, VIOLET, 18, 38),
        (32, 41, 18, 44, MINT, 22, 42),
    ]
    for idx_b, (bx, by, bw, bh, bcol, t0, t1) in enumerate(bar_specs):
        # Animate height by scaling from bottom anchor (0, bh/2)
        bar_tr = transform(
            p=[bx, by, 0],
            a=[0, bh / 2, 0],
            s=anim_vec([
                (0, [100, 0, 100], EASE_LINEAR),
                (t0, [100, 0, 100], EASE_SPRING),
                (t1, [100, 100, 100], None),
            ]),
        )
        layers.append(shape_layer(
            ind + 3 + idx_b, f"Bar_{idx_b}",
            [group(f"BarGrp_{idx_b}", [
                shape_rect(bw, bh, r=6, p=[0, 0]),
                shape_fill(bcol, nm="AccentMint" if idx_b == 2 else f"BarColor_{idx_b}"),
            ], tr=bar_tr)],
            OP, parent=trend_parent,
        ))

    # Card header pill accent line, status dot & chart baseline
    layers.append(shape_layer(
        ind + 6, "CardChrome",
        [
            group("HeaderBar", [
                shape_rect(44, 6, r=3, p=[-28, -44]),
                shape_fill(PERIWINKLE, opacity=55, nm="PrimaryTint"),
            ]),
            group("HeaderDot", [
                shape_ellipse(7, 7, p=[48, -44]),
                shape_fill(ROSE, opacity=95, nm="AccentRose"),
            ]),
            group("Baseline", [
                shape_rect(108, 3, r=1.5, p=[0, 44]),
                shape_fill(TRACK_SOFT, opacity=50, nm="Track"),
            ]),
        ],
        OP, parent=trend_parent,
    ))

    # Primary card slab (acts as parent for node, trend line, bars, and chrome)
    layers.append(shape_layer(
        trend_parent, "HeroCard",
        [
            group("CardEdge", [
                shape_rect(156, 124, r=24),
                shape_grad_stroke(
                    [(0.0, INDIGO), (0.5, VIOLET), (1.0, ROSE)],
                    [-78, -62], [78, 62],
                    width=3.5,
                    nm="PrimaryStroke",
                ),
            ]),
            group("CardFill", [
                shape_rect(156, 124, r=24),
                shape_fill(DEEP_CARD, opacity=96, nm="CardBody"),
            ]),
            group("CardShadow", [
                shape_rect(148, 118, r=24, p=[0, 12]),
                shape_fill(INDIGO, opacity=22, nm="GlowFill"),
            ]),
        ],
        OP, ks=transform(p=card_p, s=card_s, r=card_r, o=card_o),
    ))
    ind += 7

    # Comet arc racing smoothly along the circular orbital track
    layers.append(shape_layer(
        ind, "OrbitComet",
        [group("CometGrp", [
            shape_ellipse(236, 236),
            shape_trim(
                start=anim_scalar([(0, 0, EASE_LINEAR), (18, 0, EASE_IN_OUT), (96, 72, None)]),
                end=anim_scalar([(0, 0, EASE_OUT_EXPO), (26, 38, EASE_IN_OUT), (96, 100, None)]),
                offset=anim_scalar([(0, -90, EASE_IN_OUT), (96, 270, None)]),
            ),
            shape_grad_stroke(
                [(0.0, INDIGO), (0.5, VIOLET), (1.0, MINT)],
                [-118, -118], [118, 118],
                width=4.5,
                nm="PrimaryStroke",
            ),
        ])],
        OP, ks=transform(p=[cx, cy, 0], o=anim_scalar([(0, 0, EASE_OUT_CUBIC), (14, 100, None)])),
    ))
    ind += 1

    # Hairline circular orbital track drawing cleanly on open
    layers.append(shape_layer(
        ind, "OrbitTrack",
        [group("TrackGrp", [
            shape_ellipse(236, 236),
            shape_trim(
                start=0,
                end=anim_scalar([(0, 0, EASE_OUT_EXPO), (36, 100, None)]),
                offset=-90,
            ),
            shape_stroke(TRACK_SOFT, width=2.0, opacity=45, nm="Track"),
        ])],
        OP, ks=transform(p=[cx, cy, 0]),
    ))
    ind += 1

    # Expanding luminous brand glow halo behind the card
    halo_s = anim_vec([
        (0, [25, 25, 100], EASE_OUT_EXPO),
        (36, [108, 108, 100], EASE_IN_OUT),
        (96, [98, 98, 100], None),
    ])
    halo_o = anim_scalar([
        (0, 0, EASE_OUT_CUBIC),
        (24, 34, EASE_IN_OUT),
        (96, 20, None),
    ])
    layers.append(shape_layer(
        ind, "AmbientGlow",
        [
            group("GlowOuter", [
                shape_ellipse(280, 280),
                shape_grad_fill(
                    [(0.0, INDIGO), (0.55, VIOLET), (1.0, ROSE)],
                    [-120, -120], [120, 120],
                    opacity=50,
                ),
            ]),
            group("GlowInner", [
                shape_ellipse(185, 185),
                shape_fill(PERIWINKLE, opacity=55, nm="PrimaryGlow"),
            ]),
        ],
        OP, ks=transform(p=[cx, cy, 0], s=halo_s, o=halo_o),
    ))

    return make_comp("SpendlyAppLaunch", W, H, FR, OP, layers)


# ============================================================================
# 2. anim_auth_hero.json — Living fintech hero (360x260, 60fps, 180f loop)
# ============================================================================

def build_auth_hero() -> dict:
    W, H, FR, OP = 360, 260, 60, 180
    cx, cy = W / 2, H / 2 + 4
    layers: List[dict] = []
    ind = 1

    # Three crisp orbital nodes gliding around the card in tilted ellipse
    orbit_specs = [
        (0.0, MINT, 9.0, -12.0),
        (2.0 * math.pi / 3.0, PERIWINKLE, 7.5, -12.0),
        (4.0 * math.pi / 3.0, ROSE, 6.5, -12.0),
    ]
    for idx_o, (phase, col, sz, tilt) in enumerate(orbit_specs):
        p = anim_vec(orbit_position_keyframes(OP, 24, cx, cy, 138, 62, phase=phase, tilt_deg=tilt))
        # Subtle depth scale & opacity pulse synchronized with orbit sin(theta)
        s_keys = []
        o_keys = []
        for k in range(13):
            t = OP * (k / 12)
            depth = math.sin(2.0 * math.pi * (k / 12) + phase)  # -1 back, +1 front
            sc = 88 + 26 * depth
            op_v = 65 + 35 * depth
            s_keys.append((t, [sc, sc, 100], EASE_LINEAR if k < 12 else None))
            o_keys.append((t, op_v, EASE_LINEAR if k < 12 else None))
        layers.append(shape_layer(
            ind, f"OrbitNode_{idx_o}",
            [group(f"NodeGrp_{idx_o}", [shape_ellipse(sz, sz), shape_fill(col)])],
            OP, ks=transform(p=p, s=anim_vec(s_keys), o=anim_scalar(o_keys)),
        ))
        ind += 1

    # Floating security shield / check pill bottom-left
    pill_p = anim_vec([
        (0, [cx - 98, cy + 54, 0], EASE_IN_OUT),
        (90, [cx - 98, cy + 44, 0], EASE_IN_OUT),
        (180, [cx - 98, cy + 54, 0], None),
    ])
    pill_r = anim_scalar(sine_keyframes(OP, 8, -4.0, 2.5, phase=0.8))
    layers.append(shape_layer(
        ind, "TrustBadge",
        [
            group("CheckMark", [
                shape_path([(-9, 0), (-3, 6), (9, -6)], closed=False, nm="Check"),
                shape_stroke(MINT, width=3.5, nm="AccentMint"),
            ]),
            group("BadgeEdge", [
                shape_rect(42, 42, r=14),
                shape_stroke(MINT, width=2.2, opacity=80, nm="AccentMint"),
            ]),
            group("BadgeFill", [
                shape_rect(42, 42, r=14),
                shape_fill(DEEP_CARD, opacity=96, nm="CardBody"),
            ]),
        ],
        OP, ks=transform(p=pill_p, r=pill_r),
    ))
    ind += 1

    # Floating minimalist geometric coin emblem upper-right
    coin_p = anim_vec([
        (0, [cx + 96, cy - 58, 0], EASE_IN_OUT),
        (90, [cx + 96, cy - 70, 0], EASE_IN_OUT),
        (180, [cx + 96, cy - 58, 0], None),
    ])
    coin_r = anim_scalar(sine_keyframes(OP, 8, 5.0, 5.0, phase=0.2))
    layers.append(shape_layer(
        ind, "FloatingCoin",
        [
            group("CoinGlyph", [
                diamond_path(11),
                shape_fill(WHITE),
            ]),
            group("CoinRing", [
                shape_ellipse(36, 36),
                shape_stroke(WHITE, width=1.8, opacity=45),
            ]),
            group("CoinBody", [
                shape_ellipse(48, 48),
                shape_grad_fill(
                    [(0.0, INDIGO), (0.55, VIOLET), (1.0, ROSE)],
                    [-24, -24], [24, 24],
                ),
            ]),
        ],
        OP, ks=transform(p=coin_p, r=coin_r),
    ))
    ind += 1

    # Tiny floating sparkles for subtle editorial magic
    for i, (sx, sy, rad, col, ph) in enumerate([
        (cx - 122, cy - 42, 7.0, PERIWINKLE, 0.0),
        (cx + 126, cy + 36, 6.5, MINT, 1.8),
        (cx + 38, cy - 88, 5.5, ROSE, 3.2),
    ]):
        sp_s = anim_vec([
            (0, [50, 50, 100], EASE_IN_OUT),
            (45, [115, 115, 100], EASE_IN_OUT),
            (90, [55, 55, 100], EASE_IN_OUT),
            (135, [110, 110, 100], EASE_IN_OUT),
            (180, [50, 50, 100], None),
        ])
        sp_r = anim_scalar([(0, 0, EASE_LINEAR), (180, 90, None)])
        sp_o = anim_scalar(sine_keyframes(OP, 8, 65.0, 35.0, phase=ph))
        layers.append(shape_layer(
            ind, f"Sparkle_{i}",
            [group(f"Sp_{i}", [diamond_path(rad), shape_fill(col)])],
            OP, ks=transform(p=[sx, sy, 0], s=sp_s, r=sp_r, o=sp_o),
        ))
        ind += 1

    # Main floating card slab (parent for live telemetry bars & shimmering curve)
    main_ind = ind
    main_p = anim_vec([
        (0, [cx, cy + 4, 0], EASE_IN_OUT),
        (90, [cx, cy - 6, 0], EASE_IN_OUT),
        (180, [cx, cy + 4, 0], None),
    ])
    main_r = anim_scalar(sine_keyframes(OP, 8, 0.0, 1.8, phase=0.0))

    # Shimmering comet traveling cleanly along the card's trend curve (strictly above bars & below header)
    curve_verts = [(-56, 10), (-22, -2), (12, 2), (40, -14), (60, -20)]
    curve_in = [(0, 0), (-12, 5), (-12, -2), (-10, 6), (-8, 2)]
    curve_out = [(12, -4), (12, -4), (10, 0), (8, -4), (0, 0)]

    layers.append(shape_layer(
        ind + 1, "LiveCurveShimmer",
        [
            group("ShimmerArc", [
                shape_path(curve_verts, closed=False, in_tangents=curve_in, out_tangents=curve_out),
                shape_trim(
                    start=anim_scalar([(0, 0, EASE_LINEAR), (30, 0, EASE_IN_OUT), (150, 100, EASE_LINEAR), (180, 100, None)]),
                    end=anim_scalar([(0, 0, EASE_IN_OUT), (120, 100, EASE_LINEAR), (180, 100, None)]),
                ),
                shape_stroke(MINT, width=3.6, opacity=95, nm="AccentMint"),
            ]),
            group("BaseCurve", [
                shape_path(curve_verts, closed=False, in_tangents=curve_in, out_tangents=curve_out),
                shape_grad_stroke(
                    [(0.0, INDIGO), (0.55, PERIWINKLE), (1.0, MINT)],
                    [-56, 10], [60, -20],
                    width=2.8,
                    opacity=55,
                    nm="PrimaryStroke",
                ),
            ]),
        ],
        OP, parent=main_ind,
    ))

    # 4 living vertical telemetry bars breathing cleanly below the trend curve
    bar_items = []
    bar_defs = [
        (-48, 21.5, 16, 18, INDIGO, 0.0),
        (-20, 21.5, 16, 28, VIOLET, 1.3),
        (8, 21.5, 16, 22, ROSE, 2.6),
        (36, 21.5, 16, 36, MINT, 3.9),
    ]
    for i, (bx, by, bw, bh, bcol, ph) in enumerate(bar_defs):
        sy_vals = sine_keyframes(OP, 8, 86.0, 14.0, phase=ph)
        s_vec = anim_vec([(t, [100, v, 100], e) for t, v, e in sy_vals])
        bar_items.append(group(f"MiniBar_{i}", [
            shape_rect(bw, bh, r=5),
            shape_fill(bcol, opacity=92, nm="AccentMint" if i == 3 else f"Bar_{i}"),
        ], tr=transform(p=[bx + 6, by + 20, 0], a=[0, bh / 2, 0], s=s_vec)))
    layers.append(shape_layer(ind + 2, "TelemetryBars", bar_items, OP, parent=main_ind))

    # Minimal card header details (status pill + two hairline chips + baseline track)
    layers.append(shape_layer(
        ind + 3, "MainCardDetails",
        [
            group("TopBar", [
                shape_rect(54, 7, r=3.5, p=[-38, -40]),
                shape_fill(PERIWINKLE, opacity=75, nm="PrimaryTint"),
            ]),
            group("TopSub", [
                shape_rect(34, 5, r=2.5, p=[-48, -29]),
                shape_fill(TRACK_SOFT, opacity=55, nm="Track"),
            ]),
            group("LivePill", [
                shape_rect(26, 12, r=6, p=[48, -39]),
                shape_fill(MINT, opacity=anim_scalar(sine_keyframes(OP, 8, 26.0, 14.0))),
            ]),
            group("LiveDot", [
                shape_ellipse(5, 5, p=[48, -39]),
                shape_fill(MINT, nm="AccentMint"),
            ]),
            group("BottomTrack", [
                shape_rect(128, 2.5, r=1.25, p=[0, 44.5]),
                shape_fill(TRACK_SOFT, opacity=45, nm="Track"),
            ]),
        ],
        OP, parent=main_ind,
    ))

    # Main card slab
    layers.append(shape_layer(
        main_ind, "MainCard",
        [
            group("MainEdge", [
                shape_rect(168, 118, r=22),
                shape_grad_stroke(
                    [(0.0, INDIGO), (0.5, VIOLET), (1.0, ROSE)],
                    [-84, -59], [84, 59],
                    width=2.8,
                    nm="PrimaryStroke",
                ),
            ]),
            group("MainBody", [
                shape_rect(168, 118, r=22),
                shape_fill(DEEP_CARD, opacity=97, nm="CardBody"),
            ]),
        ],
        OP, ks=transform(p=main_p, r=main_r),
    ))
    ind += 4

    # Secondary translucent parallax card tilted behind main card
    back_p = anim_vec([
        (0, [cx - 18, cy - 18, 0], EASE_IN_OUT),
        (90, [cx - 12, cy - 10, 0], EASE_IN_OUT),
        (180, [cx - 18, cy - 18, 0], None),
    ])
    back_r = anim_scalar(sine_keyframes(OP, 8, -8.5, 1.8, phase=1.5))
    layers.append(shape_layer(
        ind, "BackCard",
        [
            group("BackStripe", [
                shape_rect(134, 14, r=4, p=[0, -28]),
                shape_grad_fill([(0.0, VIOLET), (1.0, ROSE)], [-67, -28], [67, -28], opacity=70),
            ]),
            group("BackEdge", [
                shape_rect(158, 106, r=20),
                shape_stroke(BORDER_SOFT, width=1.8, opacity=75, nm="CardBorder"),
            ]),
            group("BackBody", [
                shape_rect(158, 106, r=20),
                shape_fill(DEEP_CARD_2, opacity=82, nm="SecondaryCard"),
            ]),
        ],
        OP, ks=transform(p=back_p, r=back_r),
    ))
    ind += 1

    # Faint tilted orbital ellipse track behind cards
    layers.append(shape_layer(
        ind, "HeroOrbitTrack",
        [group("OrbitTrack", [
            shape_ellipse(276, 124),
            shape_stroke(TRACK_SOFT, width=1.6, opacity=40, dash=[8, 10], dash_offset=anim_scalar([(0, 0, EASE_LINEAR), (180, -36, None)]), nm="Track"),
        ])],
        OP, ks=transform(p=[cx, cy, 0], r=-12),
    ))
    ind += 1

    # Ambient breathing aura glow behind composition
    glow_s = anim_vec([(t, [v, v, 100], e) for t, v, e in sine_keyframes(OP, 8, 96.0, 7.0)])
    glow_o = anim_scalar(sine_keyframes(OP, 8, 22.0, 6.0))
    layers.append(shape_layer(
        ind, "AmbientAura",
        [
            group("AuraLeft", [
                shape_ellipse(220, 170, p=[-32, -8]),
                shape_fill(INDIGO, opacity=60, nm="PrimaryGlow"),
            ]),
            group("AuraRight", [
                shape_ellipse(190, 150, p=[42, 16]),
                shape_fill(ROSE, opacity=42, nm="AccentRose"),
            ]),
        ],
        OP, ks=transform(p=[cx, cy, 0], s=glow_s, o=glow_o),
    ))

    return make_comp("SpendlyAuthHero", W, H, FR, OP, layers)


# ============================================================================
# 3. anim_email_verify.json — Kinetic mail verification (240x240, 60fps, 150f)
# ============================================================================

def build_email_verify() -> dict:
    W, H, FR, OP = 240, 240, 60, 150
    cx, cy = W / 2, H / 2
    layers: List[dict] = []
    ind = 1

    # Tiny luminous mint verified indicator dot pulsing on envelope corner
    dot_s = anim_vec([(t, [v, v, 100], e) for t, v, e in sine_keyframes(OP, 8, 100.0, 14.0)])
    dot_p = anim_vec([
        (0, [cx + 42, cy - 26, 0], EASE_IN_OUT),
        (75, [cx + 42, cy - 31, 0], EASE_IN_OUT),
        (150, [cx + 42, cy - 26, 0], None),
    ])
    layers.append(shape_layer(
        ind, "StatusDot",
        [
            group("DotHalo", [
                shape_ellipse(24, 24),
                shape_fill(MINT, opacity=anim_scalar(sine_keyframes(OP, 8, 30.0, 18.0))),
            ]),
            group("DotCore", [
                shape_ellipse(12, 12),
                shape_fill(MINT, nm="AccentMint"),
            ]),
        ],
        OP, ks=transform(p=dot_p, s=dot_s),
    ))
    ind += 1

    # Minimal paper plane gliding gracefully in a subtle diagonal loop near upper-right
    plane_p = anim_vec([
        (0, [cx + 56, cy - 58, 0], EASE_IN_OUT),
        (40, [cx + 68, cy - 68, 0], EASE_IN_OUT),
        (80, [cx + 58, cy - 76, 0], EASE_IN_OUT),
        (115, [cx + 48, cy - 66, 0], EASE_IN_OUT),
        (150, [cx + 56, cy - 58, 0], None),
    ])
    plane_r = anim_scalar([
        (0, -10, EASE_IN_OUT),
        (40, -18, EASE_IN_OUT),
        (80, -4, EASE_IN_OUT),
        (115, -14, EASE_IN_OUT),
        (150, -10, None),
    ])
    layers.append(shape_layer(
        ind, "PaperPlane",
        [group("PlaneGrp", [
            shape_path([(-10, -2), (10, -8), (2, 10), (-1, 2)], closed=True, nm="Wing"),
            shape_grad_fill([(0.0, PERIWINKLE), (1.0, MINT)], [-10, -8], [10, 10]),
        ])],
        OP, ks=transform(p=plane_p, r=plane_r, o=92),
    ))
    ind += 1

    # Floating envelope parent
    env_ind = ind
    env_p = anim_vec([
        (0, [cx, cy + 4, 0], EASE_IN_OUT),
        (75, [cx, cy - 3, 0], EASE_IN_OUT),
        (150, [cx, cy + 4, 0], None),
    ])

    # Crisp envelope front V-flap lines
    layers.append(shape_layer(
        ind + 1, "EnvelopeFlap",
        [group("FlapLine", [
            shape_path([(-40, -20), (0, 8), (40, -20)], closed=False, nm="FlapV"),
            shape_stroke(PERIWINKLE, width=3.5, nm="PrimaryStroke"),
        ])],
        OP, parent=env_ind,
    ))

    # Inner letter card gently rising out of envelope and tucking back
    letter_p = anim_vec([
        (0, [0, -12, 0], EASE_IN_OUT),
        (75, [0, -22, 0], EASE_IN_OUT),
        (150, [0, -12, 0], None),
    ])
    layers.append(shape_layer(
        ind + 2, "InnerLetter",
        [
            group("Line2", [
                shape_rect(26, 4, r=2, p=[-4, -8]),
                shape_fill(TRACK_SOFT, opacity=60, nm="Track"),
            ]),
            group("Line1", [
                shape_rect(34, 4, r=2, p=[0, -16]),
                shape_fill(MINT, opacity=85, nm="AccentMint"),
            ]),
            group("LetterEdge", [
                shape_rect(54, 40, r=8, p=[0, -8]),
                shape_stroke(PERIWINKLE, width=2.0, opacity=65, nm="PrimaryStroke"),
            ]),
            group("LetterBg", [
                shape_rect(54, 40, r=8, p=[0, -8]),
                shape_fill(DEEP_CARD_2, opacity=98, nm="SecondaryCard"),
            ]),
        ],
        OP, ks=transform(p=letter_p), parent=env_ind,
    ))

    # Sleek rounded envelope body
    layers.append(shape_layer(
        env_ind, "EnvelopeBody",
        [
            group("EnvEdge", [
                shape_rect(86, 60, r=14),
                shape_grad_stroke([(0.0, INDIGO), (0.55, VIOLET), (1.0, PERIWINKLE)], [-43, -30], [43, 30], width=3.5, nm="PrimaryStroke"),
            ]),
            group("EnvBg", [
                shape_rect(86, 60, r=14),
                shape_fill(DEEP_CARD, opacity=96, nm="CardBody"),
            ]),
        ],
        OP, ks=transform(p=env_p),
    ))
    ind += 3

    # Active listening comet arc sweeping continuously around envelope
    layers.append(shape_layer(
        ind, "ListenComet",
        [group("Comet", [
            shape_ellipse(164, 164),
            shape_trim(
                start=0,
                end=28,
                offset=anim_scalar([(0, -90, EASE_LINEAR), (150, 270, None)]),
            ),
            shape_grad_stroke([(0.0, INDIGO), (0.5, VIOLET), (1.0, MINT)], [-82, -82], [82, 82], width=4.0, nm="PrimaryStroke"),
        ])],
        OP, ks=transform(p=[cx, cy, 0]),
    ))
    ind += 1

    # Dashed faint circular radar track
    layers.append(shape_layer(
        ind, "RadarTrack",
        [group("Track", [
            shape_ellipse(164, 164),
            shape_stroke(TRACK_SOFT, width=1.8, opacity=45, dash=[6, 8], nm="Track"),
        ])],
        OP, ks=transform(p=[cx, cy, 0]),
    ))
    ind += 1

    # Two concentric expanding signal pulse rings
    for r_idx in range(2):
        offset_f = r_idx * (OP // 2)
        t_mid = offset_f
        # Produce seamless looping expansion by splitting cleanly across wrap if needed
        if offset_f == 0:
            sc_k = [(0, [52, 52, 100], EASE_OUT_CUBIC), (150, [118, 118, 100], None)]
            op_k = [(0, 42, EASE_LINEAR), (150, 0, None)]
        else:
            sc_k = [
                (0, [85, 85, 100], EASE_OUT_CUBIC),
                (74, [118, 118, 100], EASE_LINEAR),
                (75, [52, 52, 100], EASE_OUT_CUBIC),
                (150, [85, 85, 100], None),
            ]
            op_k = [
                (0, 21, EASE_LINEAR),
                (74, 0, EASE_LINEAR),
                (75, 42, EASE_LINEAR),
                (150, 21, None),
            ]
        layers.append(shape_layer(
            ind, f"PulseRing_{r_idx}",
            [group(f"Ring_{r_idx}", [
                shape_ellipse(190, 190),
                shape_stroke(PERIWINKLE if r_idx == 0 else MINT, width=2.2, nm="PrimaryStroke" if r_idx == 0 else "AccentMint"),
            ])],
            OP, ks=transform(p=[cx, cy, 0], s=anim_vec(sc_k), o=anim_scalar(op_k)),
        ))
        ind += 1

    return make_comp("SpendlyEmailVerify", W, H, FR, OP, layers)


# ============================================================================
# 4. anim_verify_success.json — Checkmark burst (240x240, 60fps, 78f one-shot)
# ============================================================================

def build_verify_success() -> dict:
    W, H, FR, OP = 240, 240, 60, 78
    cx, cy = W / 2, H / 2
    layers: List[dict] = []
    ind = 1

    # 10 celebratory micro-particles arcing outward
    palette_cycle = [MINT, PERIWINKLE, ROSE, AMBER, MINT, PERIWINKLE, ROSE, AMBER, MINT, PERIWINKLE]
    for i in range(10):
        ang = math.radians(i * 36 + 14)
        dist = 78 + (i % 3) * 16
        dx, dy = math.cos(ang) * dist, math.sin(ang) * dist
        t0 = 20 + (i % 3) * 2
        t1 = t0 + 36
        p = anim_vec([
            (t0, [cx + dx * 0.25, cy + dy * 0.25, 0], EASE_OUT_EXPO),
            (t1, [cx + dx, cy + dy, 0], None),
        ])
        s = anim_vec([
            (0, [0, 0, 100], EASE_LINEAR),
            (t0, [0, 0, 100], EASE_SPRING),
            (t0 + 10, [115, 115, 100], EASE_IN_OUT),
            (t1, [0, 0, 100], None),
        ])
        o = anim_scalar([
            (0, 0, EASE_LINEAR),
            (t0, 100, EASE_LINEAR),
            (t1 - 12, 90, EASE_IN_CUBIC),
            (t1, 0, None),
        ])
        item = diamond_path(7.5) if i % 2 == 0 else shape_ellipse(8.0, 8.0)
        layers.append(shape_layer(
            ind, f"Confetti_{i}",
            [group(f"Conf_{i}", [item, shape_fill(palette_cycle[i])])],
            OP, ks=transform(p=p, s=s, r=anim_scalar([(t0, 0, EASE_OUT_CUBIC), (t1, 90 if i % 2 == 0 else 0, None)]), o=o),
        ))
        ind += 1

    # 8 tapered radial burst lines
    ray_items = []
    for i in range(8):
        ang = math.radians(i * 45)
        x0, y0 = math.cos(ang) * 56, math.sin(ang) * 56
        x1, y1 = math.cos(ang) * 86, math.sin(ang) * 86
        ray_items.append(group(f"Ray_{i}", [
            shape_path([(x0, y0), (x1, y1)], closed=False),
            shape_trim(
                start=anim_scalar([(18, 0, EASE_LINEAR), (28, 0, EASE_OUT_EXPO), (48, 100, None)]),
                end=anim_scalar([(18, 0, EASE_OUT_EXPO), (36, 100, None)]),
            ),
            shape_stroke(MINT if i % 2 == 0 else PERIWINKLE, width=3.8, opacity=anim_scalar([
                (18, 0, EASE_LINEAR), (24, 95, EASE_LINEAR), (42, 75, EASE_IN_CUBIC), (50, 0, None),
            ])),
        ]))
    layers.append(shape_layer(ind, "BurstRays", ray_items, OP, ks=transform(p=[cx, cy, 0])))
    ind += 1

    # Bold crisp checkmark drawn rapidly via Trim Paths
    layers.append(shape_layer(
        ind, "Checkmark",
        [group("CheckGrp", [
            shape_path([(-24, 2), (-7, 20), (26, -18)], closed=False, nm="Check"),
            shape_trim(
                start=0,
                end=anim_scalar([(0, 0, EASE_LINEAR), (16, 0, EASE_OUT_EXPO), (38, 100, None)]),
            ),
            shape_stroke(WHITE, width=9.0, cap=2, join=2),
        ])],
        OP, ks=transform(
            p=[cx, cy, 0],
            s=anim_vec([
                (0, [75, 75, 100], EASE_LINEAR),
                (16, [75, 75, 100], EASE_SPRING),
                (40, [100, 100, 100], None),
            ]),
        ),
    ))
    ind += 1

    # Luminous center badge springing into place
    layers.append(shape_layer(
        ind, "SuccessBadge",
        [group("Badge", [
            shape_ellipse(106, 106),
            shape_grad_fill(
                [(0.0, INDIGO), (0.5, VIOLET), (1.0, MINT)],
                [-53, -53], [53, 53],
            ),
        ])],
        OP, ks=transform(
            p=[cx, cy, 0],
            s=anim_vec([
                (0, [0, 0, 100], EASE_SPRING),
                (26, [110, 110, 100], EASE_IN_OUT),
                (42, [100, 100, 100], None),
            ]),
        ),
    ))
    ind += 1

    # Outer crisp progress ring drawing rapidly to 100%
    layers.append(shape_layer(
        ind, "ProgressRing",
        [group("RingGrp", [
            shape_ellipse(134, 134),
            shape_trim(
                start=0,
                end=anim_scalar([(0, 0, EASE_OUT_EXPO), (28, 100, None)]),
                offset=-90,
            ),
            shape_grad_stroke([(0.0, PERIWINKLE), (1.0, MINT)], [-67, -67], [67, 67], width=4.0),
        ])],
        OP, ks=transform(p=[cx, cy, 0]),
    ))
    ind += 1

    # Fast expanding shockwave ripples
    for r_idx, (t0, t1, col) in enumerate([(14, 52, MINT), (22, 62, PERIWINKLE)]):
        layers.append(shape_layer(
            ind, f"Ripple_{r_idx}",
            [group(f"Rip_{r_idx}", [
                shape_ellipse(178, 178),
                shape_stroke(col, width=2.8),
            ])],
            OP, ks=transform(
                p=[cx, cy, 0],
                s=anim_vec([(t0, [52, 52, 100], EASE_OUT_EXPO), (t1, [122, 122, 100], None)]),
                o=anim_scalar([(0, 0, EASE_LINEAR), (t0, 62, EASE_OUT_CUBIC), (t1, 0, None)]),
            ),
        ))
        ind += 1

    return make_comp("SpendlyVerifySuccess", W, H, FR, OP, layers)


# ============================================================================
# 5. anim_spend_saved.json — GPay/Paytm-style spend logged burst (320x320, 84f)
# ============================================================================

def build_spend_saved() -> dict:
    W, H, FR, OP = 320, 320, 60, 84
    cx, cy = W / 2, H / 2
    layers: List[dict] = []
    ind = 1

    # 8 delicate minimal radial ticks shooting softly outward right as the check lands
    ray_items = []
    for i in range(8):
        ang = math.radians(i * 45)
        x0, y0 = math.cos(ang) * 78, math.sin(ang) * 78
        x1, y1 = math.cos(ang) * (104 if i % 2 == 0 else 95), math.sin(ang) * (104 if i % 2 == 0 else 95)
        ray_col = PERIWINKLE if i % 2 == 0 else MINT
        ray_items.append(group(f"Ray_{i}", [
            shape_path([(x0, y0), (x1, y1)], closed=False),
            shape_trim(
                start=anim_scalar([(18, 0, EASE_LINEAR), (30, 0, EASE_OUT_EXPO), (52, 100, None)]),
                end=anim_scalar([(18, 0, EASE_OUT_EXPO), (38, 100, None)]),
            ),
            shape_stroke(ray_col, width=2.8 if i % 2 == 0 else 2.2, opacity=anim_scalar([
                (18, 0, EASE_LINEAR), (24, 72, EASE_LINEAR), (42, 48, EASE_IN_CUBIC), (52, 0, None),
            ])),
        ]))
    layers.append(shape_layer(ind, "BurstRays", ray_items, OP, ks=transform(p=[cx, cy, 0])))
    ind += 1

    # Crisp white checkmark drawn smoothly via Trim Paths inside the medallion
    layers.append(shape_layer(
        ind, "Checkmark",
        [group("CheckGrp", [
            shape_path([(-26, 2), (-7, 21), (28, -19)], closed=False, nm="Check"),
            shape_trim(
                start=0,
                end=anim_scalar([(0, 0, EASE_LINEAR), (14, 0, EASE_OUT_EXPO), (36, 100, None)]),
            ),
            shape_stroke(WHITE, width=9.5, cap=2, join=2),
        ])],
        OP, ks=transform(
            p=[cx, cy, 0],
            s=anim_vec([
                (0, [74, 74, 100], EASE_LINEAR),
                (14, [74, 74, 100], EASE_SPRING_SOFT),
                (38, [104, 104, 100], EASE_IN_OUT),
                (52, [100, 100, 100], None),
            ]),
        ),
    ))
    ind += 1

    # Subtle inner hairline rim for polish
    layers.append(shape_layer(
        ind, "MedallionRim",
        [group("RimGrp", [
            shape_ellipse(116, 116),
            shape_stroke(WHITE, width=1.6, opacity=24),
        ])],
        OP, ks=transform(
            p=[cx, cy, 0],
            s=anim_vec([
                (0, [0, 0, 100], EASE_SPRING_SOFT),
                (26, [106, 106, 100], EASE_IN_OUT),
                (40, [100, 100, 100], None),
            ]),
        ),
    ))
    ind += 1

    # Clean monochrome-violet medallion springing smoothly into center
    layers.append(shape_layer(
        ind, "SuccessMedallion",
        [group("Medallion", [
            shape_ellipse(128, 128),
            shape_grad_fill(
                [(0.0, INDIGO), (1.0, VIOLET)],
                [-64, -64], [64, 64],
            ),
        ])],
        OP, ks=transform(
            p=[cx, cy, 0],
            s=anim_vec([
                (0, [0, 0, 100], EASE_SPRING_SOFT),
                (24, [107, 107, 100], EASE_IN_OUT),
                (40, [100, 100, 100], None),
            ]),
        ),
    ))
    ind += 1

    # Thin outer ring sweeping calmly to a full circle
    layers.append(shape_layer(
        ind, "ProgressRing",
        [group("RingGrp", [
            shape_ellipse(162, 162),
            shape_trim(
                start=0,
                end=anim_scalar([(0, 0, EASE_OUT_EXPO), (32, 100, None)]),
                offset=-90,
            ),
            shape_grad_stroke([(0.0, INDIGO), (1.0, PERIWINKLE)], [-81, -81], [81, 81], width=3.2, opacity=76),
        ])],
        OP, ks=transform(p=[cx, cy, 0]),
    ))
    ind += 1

    # Delicate expanding hairline ripples
    for r_idx, (t0, t1, w) in enumerate([(12, 54, 2.0), (22, 68, 1.4)]):
        layers.append(shape_layer(
            ind, f"Shockwave_{r_idx}",
            [group(f"Sw_{r_idx}", [
                shape_ellipse(208, 208),
                shape_stroke(PERIWINKLE, width=w),
            ])],
            OP, ks=transform(
                p=[cx, cy, 0],
                s=anim_vec([(t0, [56, 56, 100], EASE_OUT_EXPO), (t1, [128, 128, 100], None)]),
                o=anim_scalar([(0, 0, EASE_LINEAR), (t0, 42, EASE_OUT_CUBIC), (t1, 0, None)]),
            ),
        ))
        ind += 1

    # Whisper-soft ambient halo behind the medallion
    layers.append(shape_layer(
        ind, "AmbientBloom",
        [group("Bloom", [
            shape_ellipse(224, 224),
            shape_fill(PERIWINKLE, opacity=18),
        ])],
        OP, ks=transform(
            p=[cx, cy, 0],
            s=anim_vec([(0, [36, 36, 100], EASE_OUT_EXPO), (28, [104, 104, 100], EASE_IN_OUT), (84, [96, 96, 100], None)]),
            o=anim_scalar([(0, 0, EASE_OUT_CUBIC), (20, 26, EASE_IN_OUT), (84, 10, None)]),
        ),
    ))

    return make_comp("SpendlySpendSaved", W, H, FR, OP, layers)


# ============================================================================
# 6. anim_loading.json — Minimal orbital loading loop (200x200, 60fps, 90f)
# ============================================================================

def build_loading() -> dict:
    W, H, FR, OP = 200, 200, 60, 90
    cx, cy = W / 2, H / 2
    layers: List[dict] = []
    ind = 1

    # Three calm monochrome breathing dots in the center
    dot_specs = [(-22, PERIWINKLE, 0.0), (0, PERIWINKLE, 2.094), (22, PERIWINKLE, 4.189)]
    for i, (dx, col, phase) in enumerate(dot_specs):
        dy_keys = sine_keyframes(OP, 8, 0.0, 5.0, phase=phase)
        sc_keys = sine_keyframes(OP, 8, 92.0, 14.0, phase=phase)
        layers.append(shape_layer(
            ind, f"PulseDot_{i}",
            [group(f"Dot_{i}", [shape_ellipse(11, 11), shape_fill(col)])],
            OP, ks=transform(
                p=anim_vec([(t, [cx + dx, cy + v, 0], e) for t, v, e in dy_keys]),
                s=anim_vec([(t, [v, v, 100], e) for t, v, e in sc_keys]),
                o=anim_scalar(sine_keyframes(OP, 8, 66.0, 28.0, phase=phase)),
            ),
        ))
        ind += 1

    # Single clean sweeping arc around the minimal orbital track
    layers.append(shape_layer(
        ind, "OuterComet",
        [group("CometGrp", [
            shape_ellipse(140, 140),
            shape_trim(
                start=0,
                end=34,
                offset=anim_scalar([(0, -90, EASE_LINEAR), (90, 270, None)]),
            ),
            shape_grad_stroke([(0.0, INDIGO), (1.0, PERIWINKLE)], [-70, -70], [70, 70], width=5.5),
        ])],
        OP, ks=transform(p=[cx, cy, 0]),
    ))
    ind += 1

    # Clean hairline orbital track (retinted dynamically by AuthMotion/SpendMotionOverlays)
    layers.append(shape_layer(
        ind, "OrbitTrack",
        [group("TrackGrp", [
            shape_ellipse(140, 140),
            shape_stroke(TRACK_SOFT, width=3.0, opacity=34, nm="Track"),
        ])],
        OP, ks=transform(p=[cx, cy, 0]),
    ))
    ind += 1

    # Whisper-soft breathing halo
    layers.append(shape_layer(
        ind, "CoreHalo",
        [group("Halo", [
            shape_ellipse(126, 126),
            shape_fill(PERIWINKLE, opacity=12, nm="PrimaryGlow"),
        ])],
        OP, ks=transform(
            p=[cx, cy, 0],
            s=anim_vec([(t, [v, v, 100], e) for t, v, e in sine_keyframes(OP, 8, 95.0, 6.0)]),
            o=anim_scalar(sine_keyframes(OP, 8, 20.0, 10.0)),
        ),
    ))

    return make_comp("SpendlyLoading", W, H, FR, OP, layers)


# ============================================================================
# 7. sound_spend_saved.wav — Warm GPay/Paytm-inspired ascending chime
# ============================================================================

def build_spend_saved_chime(target: Path) -> int:
    """Synthesize a warm, plush stereo ascending-fifth payment chime (pure stdlib).

    Designed for small phone speakers: velvety cosine attacks, low-mid warmth (no shrill
    upper harmonics), subtle stereo chorus width, multi-tap room shimmer, and a gentle
    low-pass rolloff normalized to -6 dBFS.
    """
    sample_rate = 44100
    duration_s = 1.45
    total_samples = int(sample_rate * duration_s)

    # Warm C-major / ascending-fifth bell bloom (calm, rounded, Apple Pay / GPay character)
    # (start_s, freq_hz, gain, decay_s, pan[-1..1], body_sub_gain)
    notes = [
        (0.00, 523.25, 0.56, 0.62, -0.18, 0.14),  # C5 with soft C4 body warmth
        (0.11, 783.99, 0.64, 0.78,  0.18, 0.08),  # G5 resonant ascending fifth
        (0.16, 659.25, 0.24, 0.70,  0.00, 0.05),  # E5 gentle major-triad cushion
    ]

    left = [0.0] * total_samples
    right = [0.0] * total_samples

    for start_s, freq, gain, decay_s, pan, sub_gain in notes:
        start_i = int(start_s * sample_rate)
        attack_i = int(0.022 * sample_rate)  # 22ms velvety cosine onset (zero click)
        pan_l = math.cos((pan + 1.0) * math.pi * 0.25)
        pan_r = math.sin((pan + 1.0) * math.pi * 0.25)
        # Tiny stereo chorus detune for natural acoustic width
        freq_l = freq - 0.9
        freq_r = freq + 0.9
        for i in range(start_i, total_samples):
            dt = (i - start_i) / sample_rate
            if dt > decay_s * 3.0:
                break
            rel = i - start_i
            if rel < attack_i:
                attack = 0.5 * (1.0 - math.cos(math.pi * rel / attack_i))
            else:
                attack = 1.0
            # Two-stage warm acoustic decay (soft bloom + lingering glass tail)
            env = attack * (0.72 * math.exp(-dt / (decay_s * 0.34)) + 0.28 * math.exp(-dt / (decay_s * 0.85)))
            h2_env = math.exp(-dt / 0.11)  # Gentle warmth fades fast so tail stays pure
            vl = (
                math.sin(2.0 * math.pi * freq_l * dt)
                + 0.11 * h2_env * math.sin(2.0 * math.pi * freq_l * 2.0 * dt)
                + sub_gain * math.sin(2.0 * math.pi * (freq * 0.5) * dt)
            )
            vr = (
                math.sin(2.0 * math.pi * freq_r * dt)
                + 0.11 * h2_env * math.sin(2.0 * math.pi * freq_r * 2.0 * dt)
                + sub_gain * math.sin(2.0 * math.pi * (freq * 0.5) * dt)
            )
            left[i] += vl * gain * env * pan_l
            right[i] += vr * gain * env * pan_r

    # Subtle stereo room-reverb tap network for airy warmth without muddiness
    taps = [
        (0.067, 0.20, 0.10),
        (0.113, 0.10, 0.18),
        (0.179, 0.13, 0.08),
        (0.251, 0.07, 0.11),
        (0.367, 0.06, 0.06),
    ]
    rev_l = list(left)
    rev_r = list(right)
    for delay_s, gl, gr in taps:
        d = int(delay_s * sample_rate)
        for i in range(d, total_samples):
            rev_l[i] += right[i - d] * gl
            rev_r[i] += left[i - d] * gr
    left, right = rev_l, rev_r

    # Gentle 1-pole low-pass filter (~2100 Hz) to eliminate phone-speaker harshness
    fc = 2100.0
    alpha = 1.0 - math.exp(-2.0 * math.pi * fc / sample_rate)
    lp_l = lp_r = 0.0
    for i in range(total_samples):
        lp_l += alpha * (left[i] - lp_l)
        lp_r += alpha * (right[i] - lp_r)
        left[i] = lp_l
        right[i] = lp_r

    # Smooth cosine fade-out on last 140ms so tail ends in pure silence
    fade_len = int(0.14 * sample_rate)
    for k in range(fade_len):
        idx = total_samples - fade_len + k
        g = 0.5 * (1.0 + math.cos(math.pi * k / fade_len))
        left[idx] *= g
        right[idx] *= g

    peak = max(max(abs(x) for x in left), max(abs(x) for x in right)) or 1.0
    scale = (0.50 / peak) * 32767.0  # -6 dBFS clean headroom
    interleaved = bytearray(total_samples * 4)
    for i in range(total_samples):
        sl = max(-32767, min(32767, int(left[i] * scale)))
        sr = max(-32767, min(32767, int(right[i] * scale)))
        struct.pack_into("<hh", interleaved, i * 4, sl, sr)

    with wave.open(str(target), "wb") as wf:
        wf.setnchannels(2)
        wf.setsampwidth(2)
        wf.setframerate(sample_rate)
        wf.writeframes(interleaved)

    return target.stat().st_size


# ============================================================================
# Validation & export
# ============================================================================

def validate_lottie(data: dict, name: str) -> None:
    required = {"v", "fr", "ip", "op", "w", "h", "layers"}
    missing = required - data.keys()
    if missing:
        raise ValueError(f"{name}: missing keys {missing}")
    if not data["layers"]:
        raise ValueError(f"{name}: no layers")

    def walk(node: Any) -> None:
        if isinstance(node, dict):
            if "o" in node and isinstance(node["o"], dict) and "x" in node["o"]:
                xs = node["o"]["x"] if isinstance(node["o"]["x"], list) else [node["o"]["x"]]
                for x in xs:
                    if not (0.0 <= x <= 1.0):
                        raise ValueError(f"{name}: invalid tangent o.x={x}")
            if "i" in node and isinstance(node["i"], dict) and "x" in node["i"]:
                xs = node["i"]["x"] if isinstance(node["i"]["x"], list) else [node["i"]["x"]]
                for x in xs:
                    if not (0.0 <= x <= 1.0):
                        raise ValueError(f"{name}: invalid tangent i.x={x}")
            for val in node.values():
                walk(val)
        elif isinstance(node, list):
            for item in node:
                walk(item)

    walk(data)


def main() -> None:
    root = Path(__file__).resolve().parent.parent
    out_dir = root / "app" / "src" / "main" / "res" / "raw"
    out_dir.mkdir(parents=True, exist_ok=True)

    outputs = {
        "anim_app_launch.json": build_app_launch(),
        "anim_auth_hero.json": build_auth_hero(),
        "anim_email_verify.json": build_email_verify(),
        "anim_verify_success.json": build_verify_success(),
        "anim_spend_saved.json": build_spend_saved(),
        "anim_loading.json": build_loading(),
    }

    for filename, comp in outputs.items():
        validate_lottie(comp, filename)
        target = out_dir / filename
        raw = json.dumps(comp, separators=(",", ":"))
        target.write_text(raw, encoding="utf-8")
        print(f"Generated {target.relative_to(root)} ({len(raw):,} bytes, {len(comp['layers'])} layers, {comp['op']} frames @ {comp['fr']}fps)")

    chime_target = out_dir / "sound_spend_saved.wav"
    chime_bytes = build_spend_saved_chime(chime_target)
    print(f"Generated {chime_target.relative_to(root)} ({chime_bytes:,} bytes, 44.1kHz stereo PCM chime)")


if __name__ == "__main__":
    main()
