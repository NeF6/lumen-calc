#!/usr/bin/env python3
"""Render the Lumen Calc 2.0 promotional short (1080x1920, 30 fps, 30 s).

Usage:
  python3 render_promo.py            # full render -> MP4
  python3 render_promo.py --test 30  # quick test render of N frames
"""
import math
import os
import subprocess
import sys
import time
import wave

import numpy as np
from PIL import Image, ImageDraw, ImageFont

W, H = 1080, 1920
S = 1.5
FPS = 30
DUR = 30.0
SW, SH = int(W * S), int(H * S)

FONT_DIR = "/root/workspace/lumen-calc/app/src/main/res/font/"
OUT = "/sdcard/Download/DSH-Go/LumenCalc-宣传短片.mp4"
POSTER = "/sdcard/Download/DSH-Go/LumenCalc-宣传短片封面.png"
AUDIO = "/tmp/lumen_promo_audio.wav"

# palette
CREAM = (244, 242, 236)
SURFACE = (251, 250, 247)
INK = (27, 28, 26)
MUTED = (85, 83, 77)
LINE = (211, 207, 198)
SOFT = (233, 230, 222)
GREEN = (30, 91, 70)
MINT = (210, 232, 219)
AMBER = (138, 106, 59)
AMBER_BG = (241, 227, 205)
ERROR = (179, 38, 30)
ERR_BG = (246, 218, 215)
OCEAN = (31, 92, 139)
ROSE = (139, 58, 98)
DARK = (16, 18, 17)
DARK_SURF = (23, 26, 24)
DARK_LINE = (59, 66, 62)
DARK_TEXT = (228, 230, 226)
DARK_MUTED = (179, 184, 179)
MINT_BRIGHT = (143, 214, 188)
WHITE = (255, 255, 255)


def clamp(x, a=0.0, b=1.0):
    return a if x < a else b if x > b else x


def lerp(a, b, t):
    return a + (b - a) * t


def ease_out(t):
    t = clamp(t)
    return 1 - (1 - t) ** 3


def ease_in_out(t):
    t = clamp(t)
    return 4 * t * t * t if t < 0.5 else 1 - ((-2 * t + 2) ** 3) / 2


def ease_in(t):
    t = clamp(t)
    return t * t * t


_fonts = {}


def F(kind, size, weight=None):
    key = (kind, size, weight)
    if key in _fonts:
        return _fonts[key]
    px = int(round(size * S))
    if kind == "cjk":
        f = ImageFont.truetype("/system/fonts/NotoSansCJK-Regular.ttc", px)
    elif kind == "serif":
        f = ImageFont.truetype("/system/fonts/NotoSerifCJK-Regular.ttc", px)
    elif kind == "en":
        f = ImageFont.truetype(FONT_DIR + "josefin_sans.ttf", px)
        if weight:
            try:
                f.set_variation_by_axes([weight])
            except Exception:
                pass
    elif kind == "sans":
        f = ImageFont.truetype(FONT_DIR + "league_spartan.ttf", px)
        if weight:
            try:
                f.set_variation_by_axes([weight])
            except Exception:
                pass
    elif kind == "pixel":
        f = ImageFont.truetype(FONT_DIR + "zlabs_pixel_12.ttf", px)
    elif kind == "serif_en":
        f = ImageFont.truetype(FONT_DIR + "italiana.ttf", px)
    else:
        f = ImageFont.truetype(FONT_DIR + "josefin_sans.ttf", px)
    _fonts[key] = f
    return f


class Layer:
    def __init__(self, k=1.0):
        self.im = Image.new("RGBA", (SW, SH), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im, "RGBA")
        self.k = k

    def col(self, color, a=1.0):
        return (color[0], color[1], color[2], int(255 * clamp(a * self.k)))

    def rr(self, x, y, w, h, r, fill=None, outline=None, width=1, a=1.0):
        if a <= 0.003 or self.k <= 0.003:
            return
        self.d.rounded_rectangle(
            [x * S, y * S, (x + w) * S, (y + h) * S],
            radius=max(0.0, r * S),
            fill=self.col(fill, a) if fill else None,
            outline=self.col(outline, a) if outline else None,
            width=max(1, int(round(width * S))),
        )

    def circle(self, cx, cy, rad, fill=None, outline=None, width=1, a=1.0):
        if a <= 0.003 or rad <= 0 or self.k <= 0.003:
            return
        self.d.ellipse(
            [(cx - rad) * S, (cy - rad) * S, (cx + rad) * S, (cy + rad) * S],
            fill=self.col(fill, a) if fill else None,
            outline=self.col(outline, a) if outline else None,
            width=max(1, int(round(width * S))),
        )

    def line(self, x1, y1, x2, y2, fill, width=2, a=1.0):
        if a <= 0.003 or self.k <= 0.003:
            return
        self.d.line(
            [(x1 * S, y1 * S), (x2 * S, y2 * S)],
            fill=self.col(fill, a),
            width=max(1, int(round(width * S))),
        )

    def polyline(self, pts, fill, width=10, a=1.0, joint="curve"):
        if a <= 0.003 or len(pts) < 2 or self.k <= 0.003:
            return
        self.d.line(
            [(px * S, py * S) for px, py in pts],
            fill=self.col(fill, a),
            width=max(1, int(round(width * S))),
            joint=joint,
        )

    def text(self, x, y, s, size, color, font="cjk", weight=None, anchor="lt", a=1.0, stroke=0):
        if a <= 0.003 or not s or self.k <= 0.003:
            return
        f = F(font, size, weight)
        self.d.text(
            (x * S, y * S),
            s,
            font=f,
            fill=self.col(color, a),
            anchor=anchor,
            stroke_width=int(round(stroke * S)) if stroke else 0,
            stroke_fill=self.col(color, a) if stroke else None,
        )

    def tw(self, s, size, font="cjk", weight=None):
        return self.d.textlength(s, font=F(font, size, weight)) / S


def anim(t, start, dur, dist=0.0):
    p = ease_out(clamp((t - start) / dur))
    return p, lerp(dist, 0, p)


def header(c, label, title, sub, t, dark=False, title_size=72, sub_size=31):
    fg = DARK_TEXT if dark else INK
    muted = DARK_MUTED if dark else MUTED
    green = MINT_BRIGHT if dark else GREEN
    p, _ = anim(t, 0.05, 0.45)
    c.text(90, 150, label, 24, green, "en", 600, "lt", a=p)
    p, dy = anim(t, 0.13, 0.55, 32)
    c.text(88, 196 + dy, title, title_size, fg, "cjk", None, "lt", a=p, stroke=1)
    p, dy = anim(t, 0.25, 0.55, 22)
    c.text(90, 196 + title_size + 52 + dy, sub, sub_size, muted, "cjk", None, "lt", a=p)


def chip_row(c, items, x, y, max_w, t, start, dark=False, font_size=26):
    fg = DARK_TEXT if dark else INK
    bg = (37, 43, 39) if dark else SOFT
    cx, cy = x, y
    for i, item in enumerate(items):
        p, dy = anim(t, start + i * 0.08, 0.42, 16)
        ww = c.tw(item, font_size, "cjk") + 44
        if cx + ww > x + max_w:
            cx = x
            cy += 74
        c.rr(cx, cy + dy, ww, 58, 18, fill=bg, a=p)
        c.text(cx + ww / 2, cy + dy + 29, item, font_size, fg, "cjk", None, "mm", a=p)
        cx += ww + 12
    return cy


# ---------------------------------------------------------------- scenes


def scene_intro(c, t):
    c.circle(900, 300, 320, fill=(234, 241, 235), a=0.9)
    c.circle(900, 300, 205, fill=MINT, a=0.7)

    pm = ease_out(clamp(t / 0.55))
    s = 0.9 + 0.1 * pm
    cx, cy = 150, 300
    c.rr(cx - 62 * s, cy - 62 * s, 124 * s, 124 * s, 36 * s, fill=GREEN, a=pm)
    c.rr(cx - 32 * s, cy - 5 * s, 64 * s, 10 * s, 5 * s, fill=WHITE, a=pm)
    c.circle(cx, cy - 25 * s, 9 * s, fill=WHITE, a=pm)
    c.circle(cx, cy + 25 * s, 9 * s, fill=WHITE, a=pm)

    p, _ = anim(t, 0.12, 0.45)
    c.text(90, 440, "LUMEN CALC · 2.0", 26, GREEN, "en", 600, "lt", a=p)

    p1, dy1 = anim(t, 0.24, 0.65, 42)
    c.text(80, 486 + dy1, "计算，", 138, INK, "cjk", None, "lt", a=p1, stroke=2)
    p2, dy2 = anim(t, 0.42, 0.65, 42)
    c.text(80, 668 + dy2, "也可以很安静。", 108, INK, "cjk", None, "lt", a=p2, stroke=2)

    p3 = ease_out(clamp((t - 0.82) / 0.5))
    if p3 > 0.01:
        c.rr(90, 850, 130 * p3, 10, 5, fill=GREEN, a=0.9)

    p4, dy4 = anim(t, 0.80, 0.55, 22)
    c.text(90, 904 + dy4, "计算器 · 公式预设 · 草稿白板 · 背单词", 38, MUTED, "cjk", None, "lt", a=p4)

    chip_row(c, ["完全离线", "无广告", "20 款字体"], 90, 1560, 900, t, 1.08, font_size=28)


def scene_calc(c, t):
    header(c, "CALCULATOR", "算得快，也看得清", "标准 / 科学 · 实时预览 · 历史与内存", t, title_size=72, sub_size=31)

    p, dy = anim(t, 0.05, 0.55, 60)
    x, y, w, h = 130, 470, 820, 1060
    c.rr(x + 8, y + 16 + dy, w, h, 58, fill=(224, 220, 211), a=0.6 * p)
    c.rr(x, y + dy, w, h, 58, fill=SURFACE, outline=LINE, width=2, a=p)

    rx = x + w - 44
    c.text(rx, y + dy + 44, "3.14159265 × 2", 28, MUTED, "en", 400, "rt", a=p)
    c.text(rx, y + dy + 92, "6.2831853", 96, INK, "en", 500, "rt", a=p)

    c.rr(x + 44, y + dy + 238, 108, 50, 16, fill=MINT, a=p)
    c.text(x + 98, y + dy + 263, "2π", 26, GREEN, "en", 600, "mm", a=p)
    c.rr(x + 164, y + dy + 238, 168, 50, 16, fill=SOFT, a=p)
    c.text(x + 248, y + dy + 263, "HISTORY", 20, MUTED, "en", 600, "mm", a=p)

    keys = [
        ["C", "%", "(", ")"],
        ["7", "8", "9", "÷"],
        ["4", "5", "6", "×"],
        ["1", "2", "3", "−"],
        ["0", ".", "←", "+"],
        ["="],
    ]
    ky = y + dy + 350
    kw, kh, gap = 172, 100, 12
    kx = x + 32
    for r, row in enumerate(keys):
        for col, k in enumerate(row):
            delay = 0.38 + (r * 4 + col) * 0.018
            p2 = ease_out(clamp((t - delay) / 0.30))
            if p2 <= 0.001:
                continue
            if k == "=":
                bx = kx
                bw = kw * 4 + gap * 3
            else:
                bx = kx + col * (kw + gap)
                bw = kw
            by = ky + r * (kh + gap)
            sc = 0.92 + 0.08 * p2
            cx = bx + bw / 2
            cy = by + kh / 2
            ww, hh = bw * sc, kh * sc
            if k == "=":
                fill, fg = GREEN, WHITE
            elif k == "C":
                fill, fg = ERR_BG, ERROR
            elif k in "÷×−+":
                fill, fg = AMBER_BG, AMBER
            else:
                fill, fg = SOFT, INK
            c.rr(cx - ww / 2, cy - hh / 2, ww, hh, 26 * sc, fill=fill, a=p2)
            c.text(cx, cy - 2, k, 46, fg, "cjk", None, "mm", a=p2)

    if t > 2.1:
        rt = (t - 2.1) / 0.6
        ccx = kx + (kw * 4 + gap * 3) / 2
        ccy = ky + 5 * (kh + gap) + kh / 2
        for j in range(2):
            rr_t = clamp((rt - j * 0.18) / 0.75)
            if 0 < rr_t < 1:
                c.circle(ccx, ccy, 30 + 80 * rr_t, outline=GREEN, width=4, a=(1 - rr_t) * 0.6 * p)


def scene_presets(c, t):
    header(c, "PRESETS & TOOLS", "公式预设，输入就出结果", "25 个公式 · π 精度可选 · 单位换算 · 文本计算 · 函数图像", t, title_size=68, sub_size=29)

    p, dy = anim(t, 0.05, 0.55, 55)
    x, y, w, h = 100, 480, 880, 1060
    c.rr(x + 8, y + 16 + dy, w, h, 54, fill=(224, 220, 211), a=0.6 * p)
    c.rr(x, y + dy, w, h, 54, fill=SURFACE, outline=LINE, width=2, a=p)

    ccx, ccy = x + 240, y + dy + 360
    cp = ease_out(clamp((t - 0.25) / 0.5))
    rad = 130 * (0.88 + 0.12 * cp)
    c.circle(ccx, ccy, rad, outline=GREEN, width=8, a=p * cp)
    lp = ease_in_out(clamp((t - 0.65) / 0.5))
    if lp > 0:
        c.line(ccx, ccy, ccx + rad * lp, ccy, fill=GREEN, width=5, a=p)
        c.circle(ccx + rad * lp, ccy, 8, fill=GREEN, a=p)
    c.text(ccx, ccy + rad + 32, "r = 3", 30, MUTED, "en", 500, "mt", a=cp * p)

    tx = x + 450
    p1, dy1 = anim(t, 0.45, 0.5, 20)
    c.text(tx, y + dy + 140 + dy1, "圆 · 面积", 46, INK, "cjk", None, "lt", a=p1, stroke=1)
    p2, dy2 = anim(t, 0.55, 0.5, 20)
    c.text(tx, y + dy + 216 + dy2, "A = π r²", 58, GREEN, "en", 600, "lt", a=p2)

    pr = ease_out(clamp((t - 0.75) / 0.9))
    val = 28.274 * pr
    p3, dy3 = anim(t, 0.68, 0.45, 16)
    vs = f"{val:.3f}"
    c.text(tx, y + dy + 318 + dy3, vs, 84, INK, "en", 600, "lt", a=p3)
    c.text(tx + c.tw(vs, 84, "en", 600) + 18, y + dy + 374 + dy3, "u²", 30, MUTED, "en", 500, "lt", a=p3)

    chips = [("3.14", False), ("3.1416", True), ("3.14159", False), ("π 全精度", False)]
    cx = x + 432
    for i, (lab, act) in enumerate(chips):
        p4, dy4 = anim(t, 0.95 + i * 0.07, 0.4, 12)
        ww = c.tw(lab, 21, "en" if lab[0] != "π" else "cjk", 600) + 40
        c.rr(cx, y + dy + 468 + dy4, ww, 46, 14, fill=MINT if act else SOFT, a=p4)
        c.text(cx + ww / 2, y + dy + 491 + dy4, lab, 21, GREEN if act else MUTED, "en" if lab[0] != "π" else "cjk", 600, "mm", a=p4)
        cx += ww + 8

    y0 = y + dy + 690
    c.line(x + 50, y0 - 30, x + w - 50, y0 - 30, fill=LINE, width=2, a=p * 0.8)
    tools = ["单位换算", "文本计算", "函数图像", "程序员"]
    for i, lab in enumerate(tools):
        p5, dy5 = anim(t, 1.2 + i * 0.09, 0.45, 16)
        bx = x + 52 + i * 202
        c.rr(bx, y0 + dy5, 180, 66, 18, fill=SOFT, a=p5)
        c.text(bx + 90, y0 + dy5 + 33, lab, 26, INK, "cjk", None, "mm", a=p5)

    p6, _ = anim(t, 1.65, 0.5)
    c.text(x + 52, y0 + 106, "输入半径或高，结果随输入即时更新", 27, MUTED, "cjk", None, "lt", a=p6)


def scene_notes(c, t):
    header(c, "SCRATCHPAD", "随手写，随手算", "多页 / 无限画布 · 双指缩放 · 图形自动摆正 · 导出 PNG / PDF", t, dark=True, title_size=70, sub_size=29)

    p, dy = anim(t, 0.05, 0.55, 55)
    x, y, w, h = 100, 480, 880, 1120
    c.rr(x, y + dy, w, h, 48, fill=DARK_SURF, outline=DARK_LINE, width=2, a=p)

    for gy in range(int(y + dy + 120), int(y + dy + h - 30), 36):
        for gx in range(x + 40, x + w - 24, 36):
            c.circle(gx, gy, 2.2, fill=(48, 54, 50), a=p * 0.9)

    bx, by = x + 46, y + dy + 42
    cols = [DARK_TEXT, GREEN, MINT_BRIGHT, AMBER, (217, 185, 138)]
    for i, col in enumerate(cols):
        c.circle(bx + i * 46 + 15, by + 20, 14, fill=col, a=p)
        if i == 2:
            c.circle(bx + i * 46 + 15, by + 20, 18, outline=WHITE, width=2, a=p)

    cxx = x + w - 44
    for i, (lab, act) in enumerate([("PDF", False), ("Sticky", False), ("Neat", True)]):
        ww = c.tw(lab, 20, "en", 600) + 34
        cxx -= ww
        c.rr(cxx, by - 2, ww, 44, 12, fill=MINT if act else (37, 43, 39), a=p)
        c.text(cxx + ww / 2, by + 20, lab, 20, GREEN if act else DARK_MUTED, "en", 600, "mm", a=p)
        cxx -= 10

    # wobbly circle -> neat circle
    ctr = (x + w / 2, y + dy + 520)
    R = 150
    draw_t = ease_in_out(clamp((t - 0.45) / 1.1))
    snap_t = ease_out(clamp((t - 1.65) / 0.3))
    if draw_t > 0.01:
        pts = []
        n = 72
        upto = int(n * draw_t) + 1
        for k in range(upto):
            a = 2 * math.pi * (k / n)
            wob = 1 + 0.05 * math.sin(3 * a + 0.7) + 0.03 * math.sin(5 * a)
            rr = R * wob
            x1 = ctr[0] + rr * math.cos(a)
            y1 = ctr[1] + rr * math.sin(a)
            if snap_t > 0:
                x2 = ctr[0] + R * math.cos(a)
                y2 = ctr[1] + R * math.sin(a)
                x1 = lerp(x1, x2, snap_t)
                y1 = lerp(y1, y2, snap_t)
            pts.append((x1, y1))
        if len(pts) > 1:
            c.polyline(pts, MINT_BRIGHT, width=12, a=p)
            c.circle(pts[0][0], pts[0][1], 6, fill=MINT_BRIGHT, a=p)
            c.circle(pts[-1][0], pts[-1][1], 6, fill=MINT_BRIGHT, a=p)

    if 1.6 < t < 2.25:
        rt = clamp((t - 1.6) / 0.65)
        c.circle(ctr[0], ctr[1], R + 34 * rt, outline=MINT_BRIGHT, width=3, a=(1 - rt) * 0.55 * p)

    # wobble line -> straight
    line_t = ease_in_out(clamp((t - 2.0) / 0.8))
    snap2 = ease_out(clamp((t - 2.75) / 0.25))
    if line_t > 0.01:
        p0 = (x + 180, y + dy + 850)
        p1 = (x + w - 180, y + dy + 890)
        npts = 28
        pts = []
        for k in range(int(npts * line_t) + 1):
            f = k / npts
            base = (p0[0] + (p1[0] - p0[0]) * f, p0[1] + (p1[1] - p0[1]) * f)
            wob = math.sin(f * math.pi) * 26 * math.sin(f * 5 + 0.5) * (1 - snap2)
            pts.append((base[0], base[1] + wob))
        if len(pts) > 1:
            c.polyline(pts, (217, 185, 138), width=10, a=p)

    # sticky note
    pn, dyn = anim(t, 2.55, 0.5, 30)
    if pn > 0.01:
        nx, ny = x + w - 372, y + dy + h - 210 + dyn
        c.rr(nx, ny, 312, 146, 18, fill=MINT, a=pn * 0.96)
        c.text(nx + 24, ny + 22, "记住这个公式", 26, GREEN, "cjk", None, "lt", a=pn)
        c.text(nx + 24, ny + 68, "A = π r²", 38, INK, "en", 600, "lt", a=pn)

    pz, _ = anim(t, 0.9, 0.4)
    zoom_val = 100 + 56 * ease_out(clamp((t - 1.3) / 0.7))
    c.rr(x + w - 168, y + dy + h - 62, 124, 42, 12, fill=(37, 43, 39), a=0.9 * pz)
    c.text(x + w - 106, y + dy + h - 41, f"{int(zoom_val)}%", 20, DARK_TEXT, "en", 600, "mm", a=pz)


def scene_words(c, t):
    header(c, "VOCABULARY", "背单词，交给间隔重复", "Again / Hard / Good / Easy · 选择 / 拼写 / 听音 · 发音跟读", t, title_size=68, sub_size=29)

    x, y, w, h = 100, 470, 880, 700
    p, dy = anim(t, 0.05, 0.55, 55)
    c.rr(x + 8, y + 16 + dy, w, h, 52, fill=(224, 220, 211), a=0.6 * p)
    c.rr(x, y + dy, w, h, 52, fill=SURFACE, outline=LINE, width=2, a=p)

    c.text(x + w / 2, y + dy + 48, "Tap card to reveal", 24, MUTED, "en", 400, "mt", a=p * 0.85)
    p1, dy1 = anim(t, 0.25, 0.6, 24)
    c.text(x + w / 2, y + dy + 160 + dy1, "serendipity", 108, INK, "en", 600, "mt", a=p1)
    c.text(x + w / 2, y + dy + 300 + dy1, "/ˌserənˈdɪpəti/", 34, MUTED, "en", 400, "mt", a=p1)

    pr, dyr = anim(t, 0.95, 0.55, 20)
    if pr > 0.01:
        c.line(x + 180, y + dy + 386, x + w - 180, y + dy + 386, fill=LINE, width=2, a=pr * 0.9)
        c.text(x + w / 2, y + dy + 428 + dyr, "意外发现珍奇事物的运气", 50, GREEN, "cjk", None, "mt", a=pr)
        c.text(x + w / 2, y + dy + 514, "serendipity · 名词", 28, MUTED, "cjk", None, "mt", a=pr)

    btns = [("Again", ERR_BG, ERROR), ("Hard", AMBER_BG, AMBER), ("Good", MINT, GREEN), ("Easy", GREEN, WHITE)]
    bw, gap = 196, 14
    bx, by = x + 22, y + 790
    for i, (lab, bg, fg) in enumerate(btns):
        pb, dyb = anim(t, 1.55 + i * 0.07, 0.35, 22)
        if pb <= 0.001:
            continue
        cx = bx + i * (bw + gap) + bw / 2
        cy = by + dyb + 42
        sc = 0.9 + 0.1 * pb
        c.rr(cx - bw * sc / 2, cy - 42 * sc, bw * sc, 84 * sc, 24 * sc, fill=bg, a=pb)
        c.text(cx, cy - 2, lab, 30, fg, "en", 600, "mm", a=pb)

    pc, dyc = anim(t, 1.95, 0.5, 18)
    c.rr(x, by + 122 + dyc, 330, 64, 20, fill=MINT, a=pc)
    c.text(x + 22, by + 154 + dyc, "Lv.3 · 连续 7 天", 28, GREEN, "cjk", None, "lm", a=pc)
    c.rr(x + 350, by + 122 + dyc, 280, 64, 20, fill=SOFT, a=pc)
    c.text(x + 370, by + 154 + dyc, "今日 8 / 10 词", 28, INK, "cjk", None, "lm", a=pc)


def scene_personal(c, t):
    header(c, "MAKE IT YOURS", "长成你喜欢的样子", "圆润 / 方正 · 5 套配色 · 3 档字号 · 20 款字体 · 桌面小组件 · 完全离线", t, title_size=68, sub_size=29)

    # rounded card
    pl, dy = anim(t, 0.10, 0.5, 40)
    x, y, w, h = 80, 470, 440, 380
    c.rr(x, y + dy, w, h, 34, fill=SURFACE, outline=LINE, width=2, a=pl)
    c.text(x + 36, y + dy + 32, "圆润", 40, INK, "cjk", None, "lt", a=pl, stroke=1)
    c.text(x + 36, y + dy + 92, "Rounded", 22, MUTED, "en", 500, "lt", a=pl)
    colors = [MINT, AMBER_BG, ERR_BG]
    for i in range(3):
        c.rr(x + 40 + i * 122, y + dy + 160, 100, 150, 40, fill=colors[i], a=pl)
    c.rr(x + 40, y + dy + 322, 360, 12, 6, fill=GREEN, a=pl)

    # sharp card
    pr, dy2 = anim(t, 0.17, 0.5, 40)
    x2 = 560
    c.rr(x2, y + dy2, w, h, 6, fill=SURFACE, outline=LINE, width=2, a=pr)
    c.text(x2 + 36, y + dy2 + 32, "方正", 40, INK, "cjk", None, "lt", a=pr, stroke=1)
    c.text(x2 + 36, y + dy2 + 92, "Sharp", 22, MUTED, "en", 500, "lt", a=pr)
    for i in range(3):
        c.rr(x2 + 40 + i * 122, y + dy2 + 160, 100, 150, 4, fill=colors[i], outline=LINE, width=1.5, a=pr)
    c.rr(x2 + 40, y + dy2 + 322, 360, 8, 2, fill=GREEN, a=pr)

    # fonts card
    pf, dy3 = anim(t, 0.35, 0.5, 30)
    fy = 900
    c.rr(80, fy + dy3, 920, 300, 34, fill=SURFACE, outline=LINE, width=2, a=pf)
    c.text(116, fy + dy3 + 28, "20 款字体", 30, MUTED, "cjk", None, "lt", a=pf)
    c.text(116, fy + dy3 + 110, "Aa", 120, INK, "en", 500, "lt", a=pf)
    c.text(360, fy + dy3 + 110, "字体", 96, INK, "cjk", None, "lt", a=pf)
    c.text(140 + 460, fy + dy3 + 110, "Aa", 120, GREEN, "en", 600, "lt", a=pf)
    c.text(436 + 400, fy + dy3 + 132, "像素", 68, GREEN, "pixel", None, "lt", a=pf)

    # colour swatches
    pc, dy4 = anim(t, 0.55, 0.45, 20)
    c.text(90, 1260 + dy4, "5 套配色", 30, MUTED, "cjk", None, "lt", a=pc)
    swatches = [GREEN, OCEAN, ROSE, AMBER, (143, 214, 188)]
    for i, col in enumerate(swatches):
        c.circle(130 + i * 90, 1350 + dy4, 32, fill=col, a=pc)
        if i == 0:
            c.circle(130 + i * 90, 1350 + dy4, 40, outline=GREEN, width=3, a=pc)

    chip_row(c, ["桌面小组件", "快捷磁贴", "离线 OCR", "JSON 备份", "无网络权限"], 80, 1480, 920, t, 0.9, font_size=26)


def scene_outro(c, t):
    pm = ease_out(clamp((t - 0.05) / 0.6))
    cx, cy = 540, 620
    sc = 0.85 + 0.15 * pm
    c.rr(cx - 96 * sc, cy - 96 * sc, 192 * sc, 192 * sc, 56 * sc, fill=GREEN, a=pm)
    c.rr(cx - 50 * sc, cy - 8 * sc, 100 * sc, 16 * sc, 8 * sc, fill=WHITE, a=pm)
    c.circle(cx, cy - 38 * sc, 14 * sc, fill=WHITE, a=pm)
    c.circle(cx, cy + 38 * sc, 14 * sc, fill=WHITE, a=pm)

    p1, dy1 = anim(t, 0.25, 0.6, 28)
    c.text(cx, 790 + dy1, "Lumen Calc", 120, INK, "en", 600, "mt", a=p1)
    p2, dy2 = anim(t, 0.40, 0.55, 22)
    c.text(cx, 940 + dy2, "计算，也可以很安静。", 48, GREEN, "cjk", None, "mt", a=p2, stroke=1)
    p3, dy3 = anim(t, 0.55, 0.55, 18)
    c.text(cx, 1030 + dy3, "计算器 · 公式预设 · 草稿白板 · 背单词", 32, MUTED, "cjk", None, "mt", a=p3)

    p4, dy4 = anim(t, 0.75, 0.5, 20)
    ww = 560
    c.rr(cx - ww / 2, 1220 + dy4, ww, 88, 26, fill=GREEN, a=p4)
    c.text(cx, 1264 + dy4, "github.com/NeF6/lumen-calc", 30, WHITE, "en", 600, "mm", a=p4)
    p5, dy5 = anim(t, 0.95, 0.5, 16)
    c.text(cx, 1360 + dy5, "完全离线 · 无广告 · MIT 开源", 28, MUTED, "cjk", None, "mt", a=p5)


SCENES = [
    (0.0, 3.8, CREAM, scene_intro),
    (3.8, 4.5, CREAM, scene_calc),
    (8.3, 4.5, CREAM, scene_presets),
    (12.8, 4.5, DARK, scene_notes),
    (17.3, 4.5, CREAM, scene_words),
    (21.8, 4.0, CREAM, scene_personal),
    (25.8, 4.2, CREAM, scene_outro),
]


def bg_at(t):
    bg = CREAM
    for i, (st, du, col, _) in enumerate(SCENES):
        if i == 0:
            bg = col
            continue
        prev = SCENES[i - 1][2]
        if t >= st - 0.2 and t < st + 0.3:
            tt = ease_in_out((t - (st - 0.2)) / 0.5)
            return tuple(int(lerp(prev[k], col[k], tt)) for k in range(3))
        if t >= st + 0.3:
            bg = col
    return bg


def render_frame(t):
    bg = bg_at(t)
    base = Image.new("RGBA", (SW, SH), bg + (255,))
    for st, du, col, fn in SCENES:
        if st <= t < st + du:
            local = t - st
            env_in = ease_out(clamp(local / 0.45))
            env_out = 1 - ease_in_out(clamp((local - (du - 0.32)) / 0.32))
            k = min(env_in, env_out)
            if k > 0.003:
                c = Layer(k)
                fn(c, local)
                base.alpha_composite(c.im)
            break
    return base.convert("RGB").resize((W, H), Image.LANCZOS)


def make_audio(path=AUDIO, dur=DUR, sr=44100):
    n = int(dur * sr)
    t = np.arange(n) / sr
    out = np.zeros((n, 2), dtype=np.float64)
    midi_to_hz = lambda m: 440.0 * (2.0 ** ((m - 69) / 12.0))

    prog = [
        [48, 55, 59, 64, 67, 74],
        [45, 52, 57, 60, 64, 71],
        [41, 48, 53, 57, 60, 69],
        [43, 50, 55, 59, 62, 67],
    ]
    block = 4.0
    for b in range(int(math.ceil(dur / block))):
        start = b * block
        chord = prog[b % 4]
        local = t - start
        # pad envelope with soft attack/release
        env = np.clip(local / 0.8, 0, 1) * np.clip((block - local) / 0.8, 0, 1)
        env = np.sin(np.clip(env, 0, 1) * math.pi / 2) ** 2
        seg_mask = (t >= start) & (t < start + block)
        for idx, m in enumerate(chord[:5]):
            f = midi_to_hz(m - 12)
            det = 1.0 + 0.0008 * math.sin(idx * 1.7)
            sig = (np.sin(2 * math.pi * f * det * t) + 0.35 * np.sin(2 * math.pi * f * 2 * t)) * 0.032
            out[seg_mask, 0] += (sig * env)[seg_mask]
            out[seg_mask, 1] += (sig * env)[seg_mask]
        # sub root
        fsub = midi_to_hz(chord[0] - 24)
        sub = np.sin(2 * math.pi * fsub * t) * 0.06 * env
        out[seg_mask, 0] += sub[seg_mask]
        out[seg_mask, 1] += sub[seg_mask]
        # arpeggio plucks (eighth notes at 96 BPM)
        step = 0.3125
        k = 0
        while start + k * step < start + block and k < 12:
            nt = start + k * step
            if nt >= 3.2:
                m = chord[(k * 2 + 1) % len(chord)] + 12
                f = midi_to_hz(m)
                dt = t - nt
                mask = (dt >= 0) & (dt < 0.9)
                env2 = np.exp(-dt / 0.18) * np.clip(dt / 0.008, 0, 1)
                sig = (np.sin(2 * math.pi * f * dt) + 0.4 * np.sin(2 * math.pi * f * 2 * dt)) * 0.075 * env2
                pan = 0.5 + 0.28 * math.sin(k * 1.3 + b * 0.7)
                out[mask, 0] += (sig * (1 - pan))[mask] * 2
                out[mask, 1] += (sig * pan)[mask] * 2
            k += 1

    fade = np.clip(t / 0.6, 0, 1) * np.clip((dur - t) / 1.4, 0, 1)
    out *= fade[:, None]
    peak = np.max(np.abs(out)) or 1.0
    out = out / peak * 0.82
    data = np.int16(np.clip(out, -1, 1) * 32767)
    with wave.open(path, "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(sr)
        w.writeframes(data.tobytes())


def main():
    test = 0
    if "--test" in sys.argv:
        test = int(sys.argv[sys.argv.index("--test") + 1])
    print("Generating audio...")
    make_audio()
    total = test if test else int(DUR * FPS)
    out = "/tmp/lumen_promo_test.mp4" if test else OUT
    os.makedirs(os.path.dirname(out), exist_ok=True)
    cmd = [
        "ffmpeg", "-y", "-loglevel", "error",
        "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{W}x{H}", "-r", str(FPS), "-i", "-",
        "-i", AUDIO,
        "-c:v", "libx264", "-preset", "medium", "-crf", "20", "-pix_fmt", "yuv420p",
        "-c:a", "aac", "-b:a", "128k",
        "-shortest", "-movflags", "+faststart", out,
    ]
    proc = subprocess.Popen(cmd, stdin=subprocess.PIPE)
    t0 = time.time()
    for i in range(total):
        t = i / FPS
        img = render_frame(t)
        proc.stdin.write(img.tobytes())
        if i % 30 == 0:
            el = time.time() - t0
            print(f"frame {i}/{total}  {el:.1f}s  ({el / max(1, i + 1):.2f}s/frame)", flush=True)
        if test and i == 27:
            img.save("/tmp/lumen_promo_frame.png")
    proc.stdin.close()
    proc.wait()
    print("done", out, "time", round(time.time() - t0, 1))
    if not test:
        img = render_frame(27.6)
        img.save(POSTER)
        print("poster", POSTER)


if __name__ == "__main__":
    main()
