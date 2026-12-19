#!/usr/bin/env python3
"""Lumen Calc 2.0 — landscape promo (1920x1080, 30 fps, 40 s) + landscape cover.

Usage:
  python3 render_promo_landscape.py            # render video
  python3 render_promo_landscape.py --cover    # render cover PNG
  python3 render_promo_landscape.py --test 30  # quick test render
"""
import math
import os
import subprocess
import sys
import time

from PIL import Image, ImageDraw, ImageFilter, ImageFont

W, H = 1920, 1080
S = 1.5
FPS = 30
DUR = 40.0
SW, SH = int(W * S), int(H * S)

FONT_DIR = "/root/workspace/lumen-calc/app/src/main/res/font/"
OUT = "/sdcard/Download/DSH-Go/LumenCalc-宣传短片-横版.mp4"
COVER = "/sdcard/Download/DSH-Go/LumenCalc-宣传封面-横版.png"
MUSIC = "/tmp/lumen_promo_music.wav"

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
    def __init__(self, k=1.0, w=None, h=None, scale=None):
        self.w = w or W
        self.h = h or H
        self.sc = scale or S
        self.im = Image.new("RGBA", (int(self.w * self.sc), int(self.h * self.sc)), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im, "RGBA")
        self.k = k

    def col(self, color, a=1.0):
        return (color[0], color[1], color[2], int(255 * clamp(a * self.k)))

    def rr(self, x, y, w, h, r, fill=None, outline=None, width=1, a=1.0):
        if a <= 0.003 or self.k <= 0.003:
            return
        self.d.rounded_rectangle(
            [x * self.sc, y * self.sc, (x + w) * self.sc, (y + h) * self.sc],
            radius=max(0.0, r * self.sc),
            fill=self.col(fill, a) if fill else None,
            outline=self.col(outline, a) if outline else None,
            width=max(1, int(round(width * self.sc))),
        )

    def circle(self, cx, cy, rad, fill=None, outline=None, width=1, a=1.0):
        if a <= 0.003 or rad <= 0 or self.k <= 0.003:
            return
        self.d.ellipse(
            [(cx - rad) * self.sc, (cy - rad) * self.sc, (cx + rad) * self.sc, (cy + rad) * self.sc],
            fill=self.col(fill, a) if fill else None,
            outline=self.col(outline, a) if outline else None,
            width=max(1, int(round(width * self.sc))),
        )

    def line(self, x1, y1, x2, y2, fill, width=2, a=1.0):
        if a <= 0.003 or self.k <= 0.003:
            return
        self.d.line(
            [(x1 * self.sc, y1 * self.sc), (x2 * self.sc, y2 * self.sc)],
            fill=self.col(fill, a),
            width=max(1, int(round(width * self.sc))),
        )

    def polyline(self, pts, fill, width=10, a=1.0, joint="curve"):
        if a <= 0.003 or len(pts) < 2 or self.k <= 0.003:
            return
        self.d.line(
            [(px * self.sc, py * self.sc) for px, py in pts],
            fill=self.col(fill, a),
            width=max(1, int(round(width * self.sc))),
            joint=joint,
        )

    def text(self, x, y, s, size, color, font="cjk", weight=None, anchor="lt", a=1.0, stroke=0):
        if a <= 0.003 or not s or self.k <= 0.003:
            return
        f = F(font, size, weight)
        self.d.text(
            (x * self.sc, y * self.sc),
            s,
            font=f,
            fill=self.col(color, a),
            anchor=anchor,
            stroke_width=int(round(stroke * self.sc)) if stroke else 0,
            stroke_fill=self.col(color, a) if stroke else None,
        )

    def tw(self, s, size, font="cjk", weight=None):
        return self.d.textlength(s, font=F(font, size, weight)) / self.sc


def anim(t, start, dur, dist=0.0):
    p = ease_out(clamp((t - start) / dur))
    return p, lerp(dist, 0, p)


def mark(c, cx, cy, half, a=1.0):
    c.rr(cx - half, cy - half, half * 2, half * 2, half * 0.58, fill=GREEN, a=a)
    c.rr(cx - half * 0.5, cy - half * 0.08, half, half * 0.16, half * 0.08, fill=WHITE, a=a)
    c.circle(cx, cy - half * 0.38, half * 0.15, fill=WHITE, a=a)
    c.circle(cx, cy + half * 0.38, half * 0.15, fill=WHITE, a=a)


def header_l(c, t, label, title, sub, dark=False, title_size=92, sub_size=30, x=110):
    fg = DARK_TEXT if dark else INK
    muted = DARK_MUTED if dark else MUTED
    green = MINT_BRIGHT if dark else GREEN
    p, _ = anim(t, 0.05, 0.45)
    c.text(x, 92, label, 24, green, "en", 600, "lt", a=p)
    y = 138
    for i, line in enumerate(title.split("\n")):
        p, dy = anim(t, 0.13 + i * 0.10, 0.55, 34)
        c.text(x - 2, y + dy, line, title_size, fg, "cjk", None, "lt", a=p, stroke=1)
        y += title_size * 1.14
    p, dy = anim(t, 0.32, 0.5, 20)
    c.text(x, y + 10 + dy, sub, sub_size, muted, "cjk", None, "lt", a=p)
    return y + 70


def bullets(c, t, items, x, y, start=0.35, dark=False, size=31, gap=62, max_w=780):
    fg = DARK_TEXT if dark else INK
    green = MINT_BRIGHT if dark else GREEN
    for i, item in enumerate(items):
        p, dx = anim(t, start + i * 0.06, 0.42, 24)
        if p <= 0.001:
            continue
        c.rr(x, y + i * gap + dx + 11, 15, 15, 5, fill=green, a=p)
        c.text(x + 34, y + i * gap + dx, item, size, fg, "cjk", None, "lt", a=p)


def chip_row(c, items, x, y, max_w, t, start, dark=False, size=26):
    fg = DARK_TEXT if dark else INK
    bg = (37, 43, 39) if dark else SOFT
    cx, cy = x, y
    for i, item in enumerate(items):
        p, dy = anim(t, start + i * 0.08, 0.42, 16)
        ww = c.tw(item, size, "cjk") + 44
        if cx + ww > x + max_w:
            cx = x
            cy += 72
        c.rr(cx, cy + dy, ww, 56, 18, fill=bg, a=p)
        c.text(cx + ww / 2, cy + dy + 28, item, size, fg, "cjk", None, "mm", a=p)
        cx += ww + 12
    return cy


def decor_light(c, t, variant=0):
    if variant == 0:
        c.circle(1660 + 28 * math.sin(t * 0.4), 170 + 16 * math.cos(t * 0.33), 310, fill=(235, 241, 235), a=0.85)
        c.circle(1710, 230, 200, fill=MINT, a=0.55)
    elif variant == 1:
        c.circle(1710 + 24 * math.sin(t * 0.35), 120, 280, fill=(235, 241, 235), a=0.8)
        c.circle(180, 980, 260, fill=(238, 238, 229), a=0.7)
    else:
        c.circle(1680 + 24 * math.sin(t * 0.4), 160, 300, fill=(235, 241, 235), a=0.8)
        c.circle(140, 940, 240, fill=MINT, a=0.35)


def draw_grid(c, t, dark=False, x0=0, x1=W, y0=0, y1=H):
    col = (34, 38, 35) if dark else (233, 230, 222)
    sp = 48
    drift = (t * 6) % sp
    gy = y0 + drift
    while gy < y1:
        gx = x0 + ((t * 9) % sp)
        while gx < x1:
            c.circle(gx, gy, 1.6, fill=col, a=0.55)
            gx += sp
        gy += sp


# ----------------------------------------------------------------- scenes


def scene_intro(c, t):
    decor_light(c, t, 0)
    pag = 0.55
    cx, cy = 1500, 560
    c.circle(cx, cy, 335, outline=(224, 230, 223), width=3, a=0.9)
    for i in range(7):
        ang = t * 0.55 + i * (2 * math.pi / 7)
        rr = 335
        c.circle(cx + rr * math.cos(ang), cy + rr * math.sin(ang), 8, fill=GREEN if i % 2 == 0 else (193, 209, 198), a=0.75)
    c.text(cx, cy - 215, "÷", 600, (228, 235, 227), "cjk", None, "mt", a=0.95)
    for gy in range(830, 1040, 34):
        for gx in range(1170, 1850, 34):
            c.circle(gx, gy, 2.0, fill=(205, 200, 190), a=0.5)

    pm = ease_out(clamp(t / 0.55))
    mark(c, 178, 218, 62 * (0.88 + 0.12 * pm), a=pm)
    p, _ = anim(t, 0.12, 0.45)
    c.text(260, 190, "LUMEN CALC · 2.0", 28, GREEN, "en", 600, "lt", a=p)

    p1, dy1 = anim(t, 0.24, 0.65, 44)
    c.text(104, 350 + dy1, "计算，", 148, INK, "cjk", None, "lt", a=p1, stroke=2)
    p2, dy2 = anim(t, 0.42, 0.65, 44)
    c.text(104, 530 + dy2, "也可以很安静。", 118, INK, "cjk", None, "lt", a=p2, stroke=2)

    p3 = ease_out(clamp((t - 0.8) / 0.5))
    if p3 > 0.01:
        c.rr(110, 700, 140 * p3, 9, 4.5, fill=GREEN, a=0.9)

    p4, dy4 = anim(t, 0.78, 0.55, 22)
    c.text(110, 740 + dy4, "计算器 · 公式预设 · 草稿白板 · 背单词", 40, MUTED, "cjk", None, "lt", a=p4)

    chip_row(c, ["完全离线", "无广告", "20 款字体", "MIT 开源"], 110, 850, 900, t, 1.02, size=28)


def scene_calc(c, t):
    decor_light(c, t, 1)
    draw_grid(c, t, False, x0=960, x1=1820, y0=120, y1=980)
    header_l(c, t, "CALCULATOR", "算得快，\n也看得清", "标准 / 科学 · 实时预览 · 历史与内存", title_size=96)
    bullets(
        c, t,
        ["标准 / 科学模式", "实时预览结果", "历史 · MC / MR / M+ / M−", "复制 / 粘贴 · 拍照识别", "分数 / π 备选结果"],
        110, 512, start=0.42, max_w=860,
    )

    p, dy = anim(t, 0.05, 0.55, 60)
    bob = 4 * math.sin(t * 1.15) * p
    bx, by, bw, bh = 1110, 95, 690, 890
    by += dy + bob
    c.rr(bx + 10, by + 18, bw, bh, 56, fill=(224, 220, 211), a=0.65 * p)
    c.rr(bx, by, bw, bh, 56, fill=SURFACE, outline=LINE, width=2, a=p)

    expr = "3.14159265 × 2"
    typed = expr[: int(len(expr) * clamp((t - 0.75) / 0.85))]
    c.text(bx + bw - 40, by + 42, typed, 28, MUTED, "en", 400, "rt", a=p)
    pr = ease_out(clamp((t - 1.65) / 0.85))
    c.text(bx + bw - 40, by + 88, f"{6.2831853 * pr:.7f}", 86, INK, "en", 500, "rt", a=p)
    pa = ease_out(clamp((t - 2.45) / 0.4))
    c.rr(bx + 40, by + 216, 104, 48, 15, fill=MINT, a=pa)
    c.text(bx + 92, by + 240, "2π", 25, GREEN, "en", 600, "mm", a=pa)
    c.rr(bx + 158, by + 216, 160, 48, 15, fill=SOFT, a=p)
    c.text(bx + 238, by + 240, "HISTORY", 19, MUTED, "en", 600, "mm", a=p)

    keys = [
        ["C", "%", "(", ")"],
        ["7", "8", "9", "÷"],
        ["4", "5", "6", "×"],
        ["1", "2", "3", "−"],
        ["0", ".", "←", "+"],
        ["="],
    ]
    kx, ky = bx + 30, by + 430
    kw, kh, gap = 150, 78, 10
    for r, row in enumerate(keys):
        for col, k in enumerate(row):
            delay = 0.36 + (r * 4 + col) * 0.018
            p2 = ease_out(clamp((t - delay) / 0.28))
            if p2 <= 0.001:
                continue
            if k == "=":
                bxx, bww = kx, kw * 4 + gap * 3
            else:
                bxx, bww = kx + col * (kw + gap), kw
            byy = ky + r * (kh + gap)
            sc = 0.92 + 0.08 * p2
            cx, cy = bxx + bww / 2, byy + kh / 2
            ww, hh = bww * sc, kh * sc
            if k == "=":
                fill, fg = GREEN, WHITE
            elif k == "C":
                fill, fg = ERR_BG, ERROR
            elif k in "÷×−+":
                fill, fg = AMBER_BG, AMBER
            else:
                fill, fg = SOFT, INK
            c.rr(cx - ww / 2, cy - hh / 2, ww, hh, 22 * sc, fill=fill, a=p2)
            c.text(cx, cy - 2, k, 36, fg, "cjk", None, "mm", a=p2)

    if t > 2.5:
        rt = (t - 2.5) / 0.7
        ccx = kx + (kw * 4 + gap * 3) / 2
        ccy = ky + 5 * (kh + gap) + kh / 2
        for j in range(2):
            rr_t = clamp((rt - j * 0.18) / 0.8)
            if 0 < rr_t < 1:
                c.circle(ccx, ccy, 30 + 85 * rr_t, outline=GREEN, width=4, a=(1 - rr_t) * 0.6 * p)

    # floating history panel
    ph, dyh = anim(t, 3.35, 0.5, 40)
    hx, hy, hw, hh = 930, 700 + dyh + bob, 270, 196
    c.rr(hx + 8, hy + 12, hw, hh, 28, fill=(224, 220, 211), a=0.6 * ph)
    c.rr(hx, hy, hw, hh, 28, fill=SURFACE, outline=LINE, width=2, a=ph)
    c.text(hx + 24, hy + 22, "历史", 24, MUTED, "cjk", None, "lt", a=ph)
    c.text(hx + 24, hy + 70, "8 × 7 = 56", 28, INK, "en", 500, "lt", a=ph)
    c.text(hx + 24, hy + 112, "12 ÷ 4 = 3", 28, MUTED, "en", 400, "lt", a=ph)
    c.text(hx + 24, hy + 154, "tap to reuse", 17, GREEN, "en", 500, "lt", a=ph)


def scene_presets(c, t):
    decor_light(c, t, 2)
    c.text(60, 690, "A = π r²", 300, (236, 238, 231), "en", 600, "lt", a=0.8)

    p, dy = anim(t, 0.05, 0.55, 55)
    x, y, w, h = 110, 110, 790, 820
    y += dy
    c.rr(x + 10, y + 18, w, h, 52, fill=(224, 220, 211), a=0.6 * p)
    c.rr(x, y, w, h, 52, fill=SURFACE, outline=LINE, width=2, a=p)
    c.text(x + 48, y + 44, "圆 · 面积", 40, INK, "cjk", None, "lt", a=p, stroke=1)
    c.text(x + 48, y + 106, "A = π r²", 56, GREEN, "en", 600, "lt", a=p)

    ccx, ccy = x + 395, y + 450
    cp = ease_out(clamp((t - 0.25) / 0.5))
    rad = 160 * (0.86 + 0.14 * cp)
    c.circle(ccx, ccy, rad, outline=GREEN, width=9, a=p * cp)
    lp = ease_in_out(clamp((t - 0.65) / 0.5))
    if lp > 0:
        c.line(ccx, ccy, ccx + rad * lp, ccy, fill=GREEN, width=5, a=p)
        c.circle(ccx + rad * lp, ccy, 9, fill=GREEN, a=p)
        c.text(ccx + rad * lp * 0.55, ccy - 38, "r = 3", 32, MUTED, "en", 500, "mt", a=lp * p)

    pr = ease_out(clamp((t - 0.8) / 0.9))
    vs = f"{28.274 * pr:.3f}"
    c.text(x + w - 48, y + h - 200, vs, 96, INK, "en", 600, "rt", a=p)
    c.text(x + w - 48, y + h - 110, "u²", 32, MUTED, "en", 500, "rt", a=p)

    chips = [("3.14", False), ("3.1416", True), ("3.14159", False), ("π 全精度", False)]
    cxp = x + 48
    for i, (lab, act) in enumerate(chips):
        p4, dy4 = anim(t, 1.0 + i * 0.07, 0.4, 12)
        is_en = lab[0] != "π"
        ww = c.tw(lab, 23, "en" if is_en else "cjk", 600) + 42
        c.rr(cxp, y + h - 92 + dy4, ww, 48, 14, fill=MINT if act else SOFT, a=p4)
        c.text(cxp + ww / 2, y + h - 68 + dy4, lab, 23, GREEN if act else MUTED, "en" if is_en else "cjk", 600, "mm", a=p4)
        cxp += ww + 10

    # right side
    header_l(c, t, "PRESETS & TOOLS", "公式预设，\n输入就出结果", "25 个公式 · π 精度可选 · 单位换算 · 文本计算 · 函数图像", title_size=84, sub_size=30, x=1000)
    tools = [("单位换算", "12.5 cm → 4.92 in"), ("文本计算", "20% off 80 → 64"), ("函数图像", "y = sin(x)"), ("程序员", "0xFF → 255")]
    gx, gy, cw, ch, gap = 1000, 470, 392, 196, 18
    for i, (title, val) in enumerate(tools):
        p2, dy2 = anim(t, 0.50 + i * 0.09, 0.45, 30)
        if p2 <= 0.001:
            continue
        px = gx + (i % 2) * (cw + gap)
        py = gy + (i // 2) * (ch + gap) + dy2
        c.rr(px, py, cw, ch, 28, fill=SURFACE, outline=LINE, width=2, a=p2)
        c.text(px + 28, py + 24, title, 28, MUTED, "cjk", None, "lt", a=p2)
        if i == 2:
            # little animated sine graph
            pts = []
            for k in range(60):
                fx = k / 59
                ang = fx * math.pi * 2.6 + t * 2.2
                pts.append((px + 34 + fx * (cw - 68), py + 120 - 38 * math.sin(ang) * (1 - 0.3 * fx)))
            c.line(px + 30, py + 120, px + cw - 30, py + 120, fill=LINE, width=2, a=p2)
            c.polyline(pts, GREEN, width=4, a=p2)
            c.text(px + 28, py + 158, "y = sin(x)", 22, MUTED, "en", 500, "lt", a=p2)
        elif i == 0:
            yy = py + 120
            c.text(px + 28, yy, "12.5 cm", 34, INK, "en", 500, "lt", a=p2)
            c.text(px + 28, yy + 52, "→ 4.92 in", 34, GREEN, "en", 600, "lt", a=p2)
            off = 8 * math.sin(t * 3)
            c.text(px + 210 + off, yy + 4, "→", 30, MUTED, "en", 500, "lt", a=p2 * 0.4)
        else:
            c.text(px + 28, py + 104, val, 34, INK, "en", 600, "lt", a=p2)
            if i == 3:
                c.rr(px + 28, py + 150, 112, 26, 8, fill=MINT, a=p2)
                c.text(px + 84, py + 163, "位运算", 17, GREEN, "cjk", None, "mm", a=p2)


def scene_notes(c, t):
    c.circle(1720 + 20 * math.sin(t * 0.4), 160, 300, fill=(21, 25, 23), a=0.9)
    c.circle(150, 960, 260, fill=(20, 24, 22), a=0.8)
    draw_grid(c, t, True, x0=0, x1=W, y0=0, y1=H)
    header_l(c, t, "SCRATCHPAD", "随手写，\n随手算", "多页 / 无限画布 · 双指缩放 · 图形自动摆正 · 导出 PNG / PDF", dark=True, title_size=96)
    bullets(
        c, t,
        ["单指书写 · 双指缩放", "多页 / 无限画布", "图形自动摆正 · 框选编辑", "便利贴 · 场景书签", "导出 PNG / PDF · OCR 识字"],
        110, 512, start=0.42, dark=True,
    )

    p, dy = anim(t, 0.05, 0.55, 55)
    x, y, w, h = 1040, 95, 750, 880
    c.rr(x, y + dy, w, h, 46, fill=DARK_SURF, outline=DARK_LINE, width=2, a=p)

    for gy in range(int(y + dy + 110), int(y + dy + h - 24), 34):
        for gx in range(x + 34, x + w - 20, 34):
            c.circle(gx, gy, 2.0, fill=(48, 54, 50), a=p * 0.9)

    bx, by = x + 40, y + dy + 34
    for i, col in enumerate([DARK_TEXT, GREEN, MINT_BRIGHT, AMBER, (217, 185, 138)]):
        c.circle(bx + i * 44 + 14, by + 18, 13, fill=col, a=p)
        if i == 2:
            c.circle(bx + i * 44 + 14, by + 18, 17, outline=WHITE, width=2, a=p)
    cxx = x + w - 40
    for lab, act in [("PDF", False), ("Sticky", False), ("Neat", True)]:
        ww = c.tw(lab, 19, "en", 600) + 32
        cxx -= ww
        c.rr(cxx, by - 4, ww, 42, 12, fill=MINT if act else (37, 43, 39), a=p)
        c.text(cxx + ww / 2, by + 17, lab, 19, GREEN if act else DARK_MUTED, "en", 600, "mm", a=p)
        cxx -= 9

    ctr = (x + w / 2, y + dy + 410)
    R = 150
    draw_t = ease_in_out(clamp((t - 0.45) / 1.05))
    snap_t = ease_out(clamp((t - 1.6) / 0.28))
    if draw_t > 0.01:
        pts = []
        n = 72
        for k in range(int(n * draw_t) + 1):
            a = 2 * math.pi * (k / n)
            wob = 1 + 0.05 * math.sin(3 * a + 0.7) + 0.03 * math.sin(5 * a)
            px = ctr[0] + R * wob * math.cos(a)
            py = ctr[1] + R * wob * math.sin(a)
            if snap_t > 0:
                px = lerp(px, ctr[0] + R * math.cos(a), snap_t)
                py = lerp(py, ctr[1] + R * math.sin(a), snap_t)
            pts.append((px, py))
        if len(pts) > 1:
            c.polyline(pts, MINT_BRIGHT, width=12, a=p)
            c.circle(pts[0][0], pts[0][1], 6, fill=MINT_BRIGHT, a=p)
            c.circle(pts[-1][0], pts[-1][1], 6, fill=MINT_BRIGHT, a=p)
    if 1.55 < t < 2.2:
        rt = clamp((t - 1.55) / 0.65)
        c.circle(ctr[0], ctr[1], R + 36 * rt, outline=MINT_BRIGHT, width=3, a=(1 - rt) * 0.55 * p)

    line_t = ease_in_out(clamp((t - 2.05) / 0.75))
    snap2 = ease_out(clamp((t - 2.7) / 0.25))
    if line_t > 0.01:
        p0, p1 = (x + 150, y + dy + 690), (x + w - 150, y + dy + 730)
        npts = 28
        pts = []
        for k in range(int(npts * line_t) + 1):
            f = k / npts
            base = (p0[0] + (p1[0] - p0[0]) * f, p0[1] + (p1[1] - p0[1]) * f)
            wob = math.sin(f * math.pi) * 28 * math.sin(f * 5 + 0.5) * (1 - snap2)
            pts.append((base[0], base[1] + wob))
        if len(pts) > 1:
            c.polyline(pts, (217, 185, 138), width=10, a=p)

    # selection box around circle + copied ghost circle
    ps = ease_out(clamp((t - 3.25) / 0.35))
    if ps > 0.01:
        s = 1 + 0.08 * (1 - ps)
        rr = (R + 34) * s
        c.rr(ctr[0] - rr, ctr[1] - rr, rr * 2, rr * 2, 20, outline=MINT_BRIGHT, width=2.5, a=ps * 0.9)
        for dxh, dyh in [(-rr, -rr), (rr, -rr), (-rr, rr), (rr, rr)]:
            c.circle(ctr[0] + dxh, ctr[1] + dyh, 7, fill=MINT_BRIGHT, a=ps)
    pcopy = ease_out(clamp((t - 3.8) / 0.45))
    if pcopy > 0.01:
        c.circle(ctr[0] + 46, ctr[1] + 44, R, outline=MINT_BRIGHT, width=7, a=pcopy * 0.45)

    pn, dyn = anim(t, 2.6, 0.45, 26)
    if pn > 0.01:
        nx, ny = x + 40, y + dy + h - 190 + dyn
        c.rr(nx, ny, 300, 136, 18, fill=MINT, a=pn * 0.96)
        c.text(nx + 22, ny + 20, "记住这个公式", 24, GREEN, "cjk", None, "lt", a=pn)
        c.text(nx + 22, ny + 62, "A = π r²", 36, INK, "en", 600, "lt", a=pn)

    pz, _ = anim(t, 0.9, 0.4)
    zoom = 100 + 56 * ease_out(clamp((t - 1.3) / 0.7))
    c.rr(x + w - 160, y + dy + h - 58, 122, 40, 12, fill=(37, 43, 39), a=0.9 * pz)
    c.text(x + w - 99, y + dy + h - 38, f"{int(zoom)}%", 19, DARK_TEXT, "en", 600, "mm", a=pz)


def scene_words(c, t):
    decor_light(c, t, 0)
    header_l(c, t, "VOCABULARY", "背单词，\n交给间隔重复", "Again / Hard / Good / Easy · 选择 / 拼写 / 听音 · 发音跟读", title_size=88)
    bullets(
        c, t,
        ["Again / Hard / Good / Easy", "选择 · 拼写 · 听音 三种测验", "TTS 发音 · 跟读练习", "Anki .apkg / CSV 导入", "每日目标 · 连续打卡 · XP 成就"],
        110, 500, start=0.42,
    )

    x, y, w, h = 1020, 95, 780, 450
    p, dy = anim(t, 0.05, 0.55, 55)
    c.rr(x + 10, y + 18 + dy, w, h, 50, fill=(224, 220, 211), a=0.6 * p)
    c.rr(x, y + dy, w, h, 50, fill=SURFACE, outline=LINE, width=2, a=p)
    c.text(x + w / 2, y + dy + 36, "Tap card to reveal", 22, MUTED, "en", 400, "mt", a=p * 0.85)
    p1, dy1 = anim(t, 0.25, 0.6, 24)
    c.text(x + w / 2, y + dy + 118 + dy1, "serendipity", 100, INK, "en", 600, "mt", a=p1)
    c.text(x + w / 2, y + dy + 246 + dy1, "/ˌserənˈdɪpəti/", 32, MUTED, "en", 400, "mt", a=p1)
    pr, dyr = anim(t, 0.95, 0.55, 20)
    if pr > 0.01:
        c.line(x + 170, y + dy + 316, x + w - 170, y + dy + 316, fill=LINE, width=2, a=pr * 0.9)
        c.text(x + w / 2, y + dy + 344 + dyr, "意外发现珍奇事物的运气", 44, GREEN, "cjk", None, "mt", a=pr)
        c.text(x + w / 2, y + dy + 418, "serendipity · 名词", 25, MUTED, "cjk", None, "mt", a=pr)

    btns = [("Again", ERR_BG, ERROR), ("Hard", AMBER_BG, AMBER), ("Good", MINT, GREEN), ("Easy", GREEN, WHITE)]
    bw, gap = 182, 14
    bx, by = x + 11, 580
    for i, (lab, bg, fg) in enumerate(btns):
        pb, dyb = anim(t, 1.5 + i * 0.07, 0.35, 20)
        if pb <= 0.001:
            continue
        cx = bx + i * (bw + gap) + bw / 2
        cy = by + dyb + 38
        sc = 0.9 + 0.1 * pb
        c.rr(cx - bw * sc / 2, cy - 38 * sc, bw * sc, 76 * sc, 22 * sc, fill=bg, a=pb)
        c.text(cx, cy - 2, lab, 28, fg, "en", 600, "mm", a=pb)

    # XP bar
    px_, dyx = anim(t, 1.9, 0.5, 16)
    c.rr(x, 692 + dyx, 128, 54, 18, fill=MINT, a=px_)
    c.text(x + 64, 719 + dyx, "Lv.3", 26, GREEN, "en", 600, "mm", a=px_)
    c.rr(x + 146, 692 + dyx, 380, 54, 18, fill=SOFT, a=px_)
    fillp = ease_out(clamp((t - 2.0) / 1.0))
    c.rr(x + 146, 692 + dyx, 380 * fillp, 54, 18, fill=GREEN, a=px_ * 0.9)
    c.text(x + 166, 719 + dyx, "连续 7 天 · 今日 8 / 10 词", 24, WHITE if fillp > 0.55 else INK, "cjk", None, "lm", a=px_)
    # floating +10 XP
    if 2.2 < t < 3.6:
        rt = clamp((t - 2.2) / 1.4)
        c.text(x + 560, 690 - 46 * rt, "+10 XP", 28, GREEN, "en", 600, "lt", a=(1 - rt) * 0.9)

    # mini quiz cards
    pqa, dyqa = anim(t, 2.45, 0.45, 26)
    if pqa > 0.01:
        ax, ay, aw, ah = x, 786 + dyqa, 375, 196
        c.rr(ax, ay, aw, ah, 26, fill=SURFACE, outline=LINE, width=2, a=pqa)
        c.text(ax + 26, ay + 20, "拼写", 24, MUTED, "cjk", None, "lt", a=pqa)
        c.text(ax + 26, ay + 54, "意外发现…", 26, INK, "cjk", None, "lt", a=pqa)
        typed = "serendipity"[: int(len("serendipity") * clamp((t - 2.7) / 0.9))]
        af = c.tw("serendipity", 34, "en", 600)
        c.rr(ax + 26, ay + 100, af + 28, 54, 14, fill=(240, 238, 231), outline=LINE, width=1.5, a=pqa)
        c.text(ax + 40, ay + 127, typed, 34, INK, "en", 600, "lm", a=pqa)
        pchk = ease_out(clamp((t - 3.75) / 0.3))
        if pchk > 0.01:
            c.circle(ax + aw - 44, ay + 127, 20, fill=GREEN, a=pchk)
            c.text(ax + aw - 44, ay + 124, "✓", 24, WHITE, "cjk", None, "mm", a=pchk)

    pqb, dyqb = anim(t, 2.6, 0.45, 26)
    if pqb > 0.01:
        bx2, by2, bw2, bh2 = x + 405, 786 + dyqb, 375, 196
        c.rr(bx2, by2, bw2, bh2, 26, fill=SURFACE, outline=LINE, width=2, a=pqb)
        c.text(bx2 + 26, by2 + 20, "听音", 24, MUTED, "cjk", None, "lt", a=pqb)
        c.circle(bx2 + 56, by2 + 116, 32, fill=GREEN, a=pqb)
        c.text(bx2 + 56, by2 + 114, "▶", 24, WHITE, "cjk", None, "mm", a=pqb)
        for i in range(9):
            hgt = (14 + 30 * abs(math.sin(t * 4.5 + i * 0.9))) * pqb
            c.rr(bx2 + 112 + i * 22, by2 + 116 - hgt / 2, 10, hgt, 5, fill=MINT_BRIGHT if i % 2 else GREEN, a=pqb)
        c.text(bx2 + 26, by2 + 166, "选择 · 拼写 · 听音", 20, MUTED, "cjk", None, "lt", a=pqb)


def scene_personal(c, t):
    decor_light(c, t, 1)
    header_l(c, t, "MAKE IT YOURS", "长成\n你喜欢的样子", "圆润 / 方正 · 5 套配色 · 3 档字号 · 20 款字体 · 桌面小组件", title_size=88)
    bullets(
        c, t,
        ["圆润 / 方正 两种 UI 风格", "5 套配色 · 含跟随壁纸", "标准 / 大 / 特大 字号", "20 款字体即点即换", "深色 / 浅色 / 跟随系统"],
        110, 500, start=0.42,
    )

    # style panels
    for i, (title, en, rad, x0) in enumerate([("圆润", "Rounded", 30, 1020), ("方正", "Sharp", 5, 1410)]):
        p, dy = anim(t, 0.10 + i * 0.09, 0.5, 40)
        y0 = 95 + dy
        c.rr(x0, y0, 370, 286, rad, fill=SURFACE, outline=LINE, width=2, a=p)
        c.text(x0 + 30, y0 + 24, title, 36, INK, "cjk", None, "lt", a=p, stroke=1)
        c.text(x0 + 30, y0 + 76, en, 20, MUTED, "en", 500, "lt", a=p)
        for k, col in enumerate([MINT, AMBER_BG, ERR_BG]):
            c.rr(x0 + 32 + k * 104, y0 + 124, 88, 112, rad, fill=col, outline=LINE if rad < 10 else None, width=1.5, a=p)
        c.rr(x0 + 32, y0 + 254, 306, 8, rad / 2 if rad > 10 else 2, fill=GREEN, a=p)

    # font panel
    pf, dyf = anim(t, 0.5, 0.5, 30)
    fx, fy, fw, fh = 1020, 410 + dyf, 760, 170
    c.rr(fx, fy, fw, fh, 28, fill=SURFACE, outline=LINE, width=2, a=pf)
    c.text(fx + 26, fy + 18, "20 款字体", 22, MUTED, "cjk", None, "lt", a=pf)
    samples = [("Aa", "Josefin Sans", "en", 600, 76), ("字", "Z Labs Pixel", "pixel", None, 66), ("Aa", "Italiana", "serif_en", None, 82)]
    act = (t * 0.75) % 3
    for i, (txt, name, font, wt, size) in enumerate(samples):
        cx = fx + 140 + i * 230
        c.text(cx, fy + 98, txt, size, INK, font, wt, "mm", a=pf)
        c.text(cx, fy + 146, name, 16, MUTED, "en", 500, "mm", a=pf)
    # sliding underline
    idx_f = int(act)
    frac = act - idx_f
    pos = (idx_f % 3) * 230 + 140 + 230 * frac
    c.rr(fx + pos - 70, fy + fh - 20, 140, 6, 3, fill=GREEN, a=pf * 0.85)

    # swatches
    psw, dys = anim(t, 0.72, 0.45, 22)
    sw = [GREEN, OCEAN, ROSE, AMBER, MINT_BRIGHT]
    for i, col in enumerate(sw):
        c.circle(1056 + i * 78, 650 + dys, 30, fill=col, a=psw)
    active = int(t * 1.4) % 5
    c.circle(1056 + active * 78, 650 + dys, 39, outline=GREEN, width=3, a=psw)
    c.text(1468, 650 + dys, "5 套配色", 24, MUTED, "cjk", None, "lm", a=psw)

    # text sizes
    pts, dyt = anim(t, 0.86, 0.45, 20)
    base_y = 830 + dyt
    for i, (lab, size) in enumerate([("标准", 30), ("大", 40), ("特大", 52)]):
        active_i = int(t * 0.9) % 3
        col = GREEN if i == active_i else MUTED
        c.text(1040 + i * 180, base_y, "Aa", size, col, "en", 600, "lm", a=pts)
        c.text(1040 + i * 180 + size + 48, base_y + 4, lab, 20, col, "cjk", None, "lm", a=pts)

    chip_row(c, ["圆润 / 方正", "Material You", "3 档字号", "深色 / 浅色"], 1020, 900, 760, t, 1.05, size=24)


def scene_system(c, t):
    decor_light(c, t, 2)
    header_l(c, t, "QUIETLY POWERFUL", "安静，\n但不简陋", "无网络权限 · 桌面小组件 · 快捷磁贴 · 每日提醒 · JSON 备份 · MIT 开源", title_size=96)
    bullets(
        c, t,
        ["无网络权限 · 完全离线", "桌面小组件 · 快捷磁贴", "每日 20:00 复习提醒", "JSON 备份 / 恢复", "MIT 开源 · 完全免费"],
        110, 512, start=0.42,
    )

    # widget card
    pw, dyw = anim(t, 0.10, 0.5, 40)
    wx, wy, ww, wh = 1020, 95 + dyw, 520, 230
    c.rr(wx + 8, wy + 10, ww, wh, 30, fill=(190, 198, 190), a=0.45 * pw)
    c.rr(wx, wy, ww, wh, 30, fill=GREEN, a=pw)
    c.text(wx + 28, wy + 24, "LUMEN CALC · WORD OF THE DAY", 18, (205, 232, 219), "en", 600, "lt", a=pw)
    swap = ease_in_out(clamp((t - 2.1) / 0.45))
    w1, w2 = "serendipity", "ephemeral"
    c.text(wx + 28, wy + 66, w1, 52, WHITE, "en", 600, "lt", a=pw * (1 - swap))
    c.text(wx + 28 + 20 * (1 - swap), wy + 66 + 16 * (1 - swap), w1, 52, WHITE, "en", 600, "lt", a=0)
    c.text(wx + 28, wy + 66 + 16 * swap, w2, 52, WHITE, "en", 600, "lt", a=pw * swap)
    c.text(wx + 28, wy + 140 + 16 * swap, "意外发现珍奇事物的运气" if swap < 0.5 else "短暂的；朝生暮死的", 26, (214, 236, 225), "cjk", None, "lt", a=pw * (1 - abs(swap - 0.35)) if 0 < swap < 1 else pw)
    c.rr(wx + ww - 150, wy + 168, 122, 44, 14, fill=(37, 74, 58), a=pw)
    c.text(wx + ww - 89, wy + 190, "Next ▶", 20, MINT_BRIGHT, "en", 600, "mm", a=pw)

    # notification
    pn, dyn = anim(t, 1.0, 0.5, 40)
    nx, ny, nw, nh = 1150, 360 + dyn, 520, 108
    c.rr(nx + 8, ny + 12, nw, nh, 26, fill=(224, 220, 211), a=0.55 * pn)
    c.rr(nx, ny, nw, nh, 26, fill=SURFACE, outline=LINE, width=2, a=pn)
    c.circle(nx + 54, ny + 54, 26, fill=MINT, a=pn)
    c.text(nx + 54, ny + 52, "◷", 26, GREEN, "cjk", None, "mm", a=pn)
    c.text(nx + 98, ny + 24, "Lumen Calc", 24, INK, "en", 600, "lt", a=pn)
    c.text(nx + 98, ny + 58, "20:00 · 该复习 12 个单词了", 24, MUTED, "cjk", None, "lt", a=pn)

    # quick tile
    pt, dyt = anim(t, 1.5, 0.45, 30)
    tx, ty = 1020, 530 + dyt
    c.rr(tx, ty, 330, 200, 28, fill=SURFACE, outline=LINE, width=2, a=pt)
    c.text(tx + 26, ty + 20, "快捷磁贴", 24, MUTED, "cjk", None, "lt", a=pt)
    c.rr(tx + 26, ty + 70, 278, 72, 22, fill=SOFT, a=pt)
    c.circle(tx + 68, ty + 106, 20, fill=GREEN, a=pt)
    c.text(tx + 68, ty + 104, "÷", 24, WHITE, "cjk", None, "mm", a=pt)
    c.text(tx + 102, ty + 106, "Lumen Calc", 26, INK, "en", 600, "lm", a=pt)
    c.text(tx + 26, ty + 158, "下拉通知栏，一键打开草稿纸", 18, MUTED, "cjk", None, "lt", a=pt)

    # offline badge
    po, dyo = anim(t, 1.85, 0.45, 24)
    ocx, ocy = 1570, 690 + dyo
    for j in range(2):
        phj = (t * 0.55 + j * 0.5) % 1.0
        c.circle(ocx, ocy, 78 + 62 * phj, outline=GREEN, width=3, a=(1 - phj) * 0.35 * po)
    c.circle(ocx, ocy, 78, fill=GREEN, a=po)
    c.polyline([(ocx - 30, ocy + 2), (ocx - 8, ocy + 24), (ocx + 34, ocy - 24)], WHITE, width=9, a=po)
    c.text(ocx, ocy + 104, "完全离线", 24, MUTED, "cjk", None, "mt", a=po)

    chip_row(c, ["JSON 备份", "MIT 开源", "Android 7.0+"], 1420, 880, 400, t, 2.1, size=22)


def scene_outro(c, t):
    decor_light(c, t, 0)
    c.circle(960, 540, 430, outline=(226, 231, 224), width=2, a=0.8)
    for i in range(6):
        ang = -t * 0.35 + i * (2 * math.pi / 6)
        c.circle(960 + 430 * math.cos(ang), 540 + 430 * math.sin(ang), 7, fill=GREEN if i % 2 == 0 else (196, 211, 200), a=0.6)

    pm = ease_out(clamp((t - 0.05) / 0.55))
    mark(c, 960, 190, 84 * (0.85 + 0.15 * pm), a=pm)
    p1, dy1 = anim(t, 0.22, 0.6, 26)
    c.text(960, 316 + dy1, "Lumen Calc", 124, INK, "en", 600, "mt", a=p1)
    p2, dy2 = anim(t, 0.36, 0.55, 20)
    c.text(960, 466 + dy2, "计算，也可以很安静。", 46, GREEN, "cjk", None, "mt", a=p2, stroke=1)
    p3, dy3 = anim(t, 0.5, 0.55, 16)
    c.text(960, 548 + dy3, "计算器 · 公式预设 · 草稿白板 · 背单词 · 20 款字体", 30, MUTED, "cjk", None, "mt", a=p3)
    p4, dy4 = anim(t, 0.66, 0.5, 18)
    ww = 590
    c.rr(960 - ww / 2, 642 + dy4, ww, 84, 26, fill=GREEN, a=p4)
    c.text(960, 684 + dy4, "github.com/NeF6/lumen-calc", 30, WHITE, "en", 600, "mm", a=p4)
    p5, dy5 = anim(t, 0.85, 0.5, 12)
    c.text(960, 770 + dy5, "完全离线 · 无广告 · MIT 开源", 26, MUTED, "cjk", None, "mt", a=p5)
    c.text(960, 822, "Music: “Wholesome” — Kevin MacLeod (incompetech.com) · CC BY 4.0", 19, (140, 136, 127), "en", 400, "mt", a=p5 * 0.9)


SCENES = [
    (0.0, 4.6, CREAM, scene_intro, 0),
    (4.6, 5.8, CREAM, scene_calc, 0),
    (10.4, 5.4, CREAM, scene_presets, 0),
    (15.8, 5.8, DARK, scene_notes, 0),
    (21.6, 6.0, CREAM, scene_words, 0),
    (27.6, 5.0, CREAM, scene_personal, 0),
    (32.6, 4.0, CREAM, scene_system, 0),
    (36.6, 3.4, CREAM, scene_outro, 0),
]


def bg_at(t):
    bg = CREAM
    for i, (st, du, col, _, _) in enumerate(SCENES):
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
    for st, du, col, fn, _ in SCENES:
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


# ----------------------------------------------------------------- cover

def make_cover():
    c = Layer(1.0)
    # background decor
    c.circle(1700, 120, 380, fill=(232, 240, 233), a=0.9)
    c.circle(1710, 130, 250, fill=MINT, a=0.55)
    c.circle(1800, 900, 360, fill=(236, 237, 229), a=0.75)
    c.circle(1540, 560, 380, outline=(222, 228, 221), width=3, a=0.9)
    for gy in range(890, 1070, 30):
        for gx in range(1000, 1340, 30):
            c.circle(gx, gy, 2.0, fill=(203, 198, 188), a=0.5)
    c.text(1240, 320, "÷", 640, (229, 235, 228), "cjk", None, "mt", a=0.9)

    # left editorial block
    mark(c, 174, 172, 62)
    c.text(258, 144, "LUMEN CALC · 2.0", 28, GREEN, "en", 600, "lt")
    c.text(98, 252, "Lumen Calc", 158, INK, "en", 600, "lt")
    c.text(106, 452, "计算，也可以很安静。", 78, GREEN, "cjk", None, "lt", stroke=1)
    c.text(108, 570, "计算器 · 公式预设 · 草稿白板 · 背单词", 38, MUTED, "cjk", None, "lt")
    # pills row
    pills = [("25 个公式", MINT, GREEN), ("20 款字体", AMBER_BG, AMBER), ("间隔重复", MINT, GREEN), ("完全离线", SOFT, INK)]
    cxp = 108
    for text_, bg, fg in pills:
        ww = c.tw(text_, 27, "cjk") + 46
        c.rr(cxp, 652, ww, 58, 20, fill=bg, a=0.95)
        c.text(cxp + ww / 2, 681, text_, 27, fg, "cjk", None, "mm")
        cxp += ww + 12

    c.rr(108, 770, 500, 82, 26, fill=GREEN)
    c.text(108 + 250, 811, "github.com/NeF6/lumen-calc", 29, WHITE, "en", 600, "mm")
    c.text(636, 790, "MIT 开源 · 无广告 · 无网络权限", 25, MUTED, "cjk", None, "lt")
    c.text(636, 830, "Android 7.0+ · 25 个公式 · 20 款字体", 23, MUTED, "cjk", None, "lt")
    c.text(108, 900, "2.0", 64, (222, 219, 210), "pixel", None, "lt")
    c.text(250, 916, "计算 · 书写 · 记忆", 26, (160, 156, 146), "cjk", None, "lt")

    # ---- collage cards
    def paste_card(panel, cx, cy, angle, shadow=True):
        im = panel.im
        im = im.resize((int(panel.w), int(panel.h)), Image.LANCZOS)
        if shadow:
            alpha = im.getchannel("A").filter(ImageFilter.GaussianBlur(14))
            sh = Image.new("RGBA", im.size, (25, 26, 22, 0))
            sh.putalpha(alpha.point(lambda p: int(p * 0.35)))
            sheet = Image.new("RGBA", (im.width + 80, im.height + 80), (0, 0, 0, 0))
            sheet.alpha_composite(sh, (48, 56))
            sheet.alpha_composite(im, (40, 40))
            im = sheet
        rot = im.rotate(angle, expand=True, resample=Image.BICUBIC)
        c.im.alpha_composite(rot, (int(cx * S - rot.width / 2), int(cy * S - rot.height / 2)))

    def new_panel(w, h, bg, radius, outline=None):
        p = Layer(1.0, w=w, h=h, scale=2.0)
        p.rr(0, 0, w, h, radius, fill=bg, outline=outline, width=2 if outline else 1)
        return p

    # 1) calculator card
    pw, ph = 500, 590
    p = new_panel(pw, ph, SURFACE, 46, LINE)
    p.text(pw - 36, 34, "3.14159265 × 2", 22, MUTED, "en", 400, "rt")
    p.text(pw - 36, 68, "6.2831853", 74, INK, "en", 500, "rt")
    p.rr(36, 184, 92, 42, 13, fill=MINT)
    p.text(82, 205, "2π", 22, GREEN, "en", 600, "mm")
    p.rr(142, 184, 130, 42, 13, fill=SOFT)
    p.text(207, 205, "HISTORY", 17, MUTED, "en", 600, "mm")
    kk = [["C", "%", "(", ")"], ["7", "8", "9", "÷"], ["4", "5", "6", "×"], ["1", "2", "3", "−"], ["0", ".", "←", "+"], ["="]]
    kx, ky, kw, kh, gap = 28, 262, 106, 60, 8
    for r, row in enumerate(kk):
        for col, k in enumerate(row):
            if k == "=":
                bx, bw = kx, kw * 4 + gap * 3
            else:
                bx, bw = kx + col * (kw + gap), kw
            by = ky + r * (kh + gap)
            if k == "=":
                fill, fg = GREEN, WHITE
            elif k == "C":
                fill, fg = ERR_BG, ERROR
            elif k in "÷×−+":
                fill, fg = AMBER_BG, AMBER
            else:
                fill, fg = SOFT, INK
            p.rr(bx, by, bw, kh, 18, fill=fill)
            p.text(bx + bw / 2, by + kh / 2 - 2, k, 28 if k != "=" else 30, fg, "cjk", None, "mm")
    paste_card(p, 1450, 390, 5)

    # 2) circle formula card
    p = new_panel(380, 280, SURFACE, 34, LINE)
    p.text(28, 22, "圆 · 面积", 27, MUTED, "cjk", None, "lt")
    p.text(28, 64, "A = π r²", 40, GREEN, "en", 600, "lt")
    p.circle(98, 182, 60, outline=GREEN, width=6)
    p.line(98, 182, 158, 182, fill=GREEN, width=4)
    p.circle(158, 182, 6, fill=GREEN)
    p.text(210, 150, "28.274", 52, INK, "en", 600, "lt")
    p.text(210, 214, "r = 3 · u²", 23, MUTED, "en", 500, "lt")
    paste_card(p, 1190, 700, -7)

    # 3) vocabulary card
    p = new_panel(410, 236, SURFACE, 32, LINE)
    p.text(28, 20, "VOCABULARY", 17, GREEN, "en", 600, "lt")
    p.text(28, 52, "serendipity", 58, INK, "en", 600, "lt")
    p.text(28, 132, "/ˌserənˈdɪpəti/", 22, MUTED, "en", 400, "lt")
    p.text(28, 170, "意外发现珍奇事物的运气", 26, GREEN, "cjk", None, "lt")
    for i, col in enumerate([ERR_BG, AMBER_BG, MINT, GREEN]):
        p.rr(28 + i * 92, 206, 80, 14, 7, fill=col)
    paste_card(p, 1650, 560, 6)

    # 4) dark scratchpad card
    p = new_panel(350, 280, DARK_SURF, 28, DARK_LINE)
    for gy in range(26, 250, 28):
        for gx in range(24, 326, 28):
            p.circle(gx, gy, 1.6, fill=(48, 54, 50))
    p.circle(150, 128, 66, outline=MINT_BRIGHT, width=7)
    p.line(150, 128, 200, 128, fill=MINT_BRIGHT, width=4)
    p.line(96, 226, 250, 232, fill=(217, 185, 138), width=6)
    p.rr(206, 184, 112, 56, 10, fill=MINT)
    p.text(220, 196, "A = πr²", 22, GREEN, "en", 600, "lt")
    p.rr(240, 26, 76, 30, 9, fill=(37, 43, 39))
    p.text(278, 41, "Neat", 14, MINT_BRIGHT, "en", 600, "mm")
    paste_card(p, 1630, 850, -5)

    # 5) swatch / fonts strip card
    p = new_panel(320, 92, SURFACE, 46, LINE)
    for i, col in enumerate([GREEN, OCEAN, ROSE, AMBER, MINT_BRIGHT]):
        p.circle(44 + i * 40, 46, 17, fill=col)
    p.text(252, 46, "20 款字体", 19, MUTED, "cjk", None, "mm")
    paste_card(p, 1180, 920, 4)

    # 6) small floating tag
    p = new_panel(190, 74, AMBER_BG, 24)
    p.text(95, 35, "π 精度可选", 22, AMBER, "cjk", None, "mm")
    paste_card(p, 1870, 380, 8, shadow=False)

    out = Image.new("RGBA", (SW, SH), CREAM + (255,))
    out.alpha_composite(c.im)
    img = out.convert("RGB").resize((W, H), Image.LANCZOS)
    img.save(COVER)
    print("cover", COVER)


def main():
    if "--cover" in sys.argv:
        make_cover()
        return
    test = 0
    if "--test" in sys.argv:
        test = int(sys.argv[sys.argv.index("--test") + 1])
    total = test if test else int(DUR * FPS)
    out = "/tmp/lumen_promo_landscape_test.mp4" if test else OUT
    cmd = [
        "ffmpeg", "-y", "-loglevel", "error",
        "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{W}x{H}", "-r", str(FPS), "-i", "-",
        "-i", MUSIC,
        "-c:v", "libx264", "-preset", "medium", "-crf", "19", "-pix_fmt", "yuv420p",
        "-c:a", "aac", "-b:a", "160k",
        "-shortest", "-movflags", "+faststart", out,
    ]
    proc = subprocess.Popen(cmd, stdin=subprocess.PIPE)
    t0 = time.time()
    for i in range(total):
        img = render_frame(i / FPS)
        proc.stdin.write(img.tobytes())
        if i % 60 == 0:
            el = time.time() - t0
            print(f"frame {i}/{total}  {el:.1f}s  ({el / max(1, i + 1):.2f}s/frame)", flush=True)
    proc.stdin.close()
    proc.wait()
    print("done", out, "time", round(time.time() - t0, 1))


if __name__ == "__main__":
    main()
