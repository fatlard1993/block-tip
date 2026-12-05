#!/usr/bin/env python3
"""Generate Block Tip's mod menu icon: the card at the top of the screen naming the creeper under
the crosshair.

A screen's top half, cropped: clear sky over a strip of grass, a creeper standing facing you in
the middle of it with vanilla's crosshair on its chest, drawn inverting what is under it as the
game does. Across the top, the mod's card as TipHud lays it out for a mob: the half-black wash
with no border, the picture middle-click would hand you (the creeper spawn egg) drawn twelve
pixels at the head of the line, the name in the game's font with its shadow, and the health bar
along the card's bottom edge, a quarter of it gone. A creeper has no food or exchange to tell,
so its card is the one row.

The card is at GUI scale 2 and as wide as the icon, narrower than the real one's 212, and it sits
closer to the creeper than the top of a real screen does. The creeper is three icon pixels a
texel, cut from the front faces of its skin the way the model is put together.

Pure stdlib PNG reader and writer (zlib + struct) so it runs without Pillow, the same script
generated art approach as the rest of the suite. Deterministic: re-running produces identical
bytes. Source pixels are read out of the vanilla Minecraft jar, never smoothed.

Usage: python3 generate_icon.py [path/to/minecraft.jar]
"""


import glob
import os
import struct
import sys
import zipfile
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))

CLEAR = (0, 0, 0, 0)
_JAR = None


def minecraft_version():
    """The version this mod targets, so the icon is cut from the same jar the
    mod is built against rather than whatever happens to be cached."""
    path = os.path.join(HERE, "gradle.properties")
    if not os.path.exists(path):
        return None
    for line in open(path):
        key, sep, value = line.partition("=")
        if sep and key.strip() == "minecraft_version":
            return value.strip()
    return None


def find_jar():
    """Loom caches the remapped Minecraft jars after a build; that is where the
    vanilla art comes from. Override with an argument or $MINECRAFT_JAR."""
    global _JAR
    if _JAR:
        return _JAR
    if len(sys.argv) > 1:
        _JAR = sys.argv[1]
        return _JAR
    if os.environ.get("MINECRAFT_JAR"):
        _JAR = os.environ["MINECRAFT_JAR"]
        return _JAR
    cache = os.path.expanduser("~/.gradle/caches/fabric-loom")
    names = ("minecraft-merged.jar", "minecraft-client.jar")
    found = []
    version = minecraft_version()
    if version:
        for name in names:
            found += glob.glob(os.path.join(cache, version, name))
    if not found:
        for name in names:
            found += glob.glob(os.path.join(cache, "*", name))
    if not found:
        sys.exit("no cached Minecraft jar found: build the mod once, "
                 "or pass a jar path as the first argument")
    _JAR = max(found, key=os.path.getmtime)
    return _JAR


def vanilla(name):
    """Read assets/minecraft/textures/<name> out of the vanilla jar."""
    with zipfile.ZipFile(find_jar()) as jar:
        return decode_png(jar.read("assets/minecraft/textures/" + name))


def decode_png(data):
    """Minimal PNG reader: no interlacing, every colour type and bit depth
    vanilla actually ships. Returns rows of RGBA tuples."""
    pos = 8
    idat = b""
    width = height = depth = ctype = None
    palette = trns = None
    while pos < len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        tag = data[pos + 4:pos + 8]
        body = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if tag == b"IHDR":
            width, height, depth, ctype, _, _, interlace = struct.unpack(">IIBBBBB", body)
            assert interlace == 0, "interlaced PNG not supported"
        elif tag == b"PLTE":
            palette = body
        elif tag == b"tRNS":
            trns = body
        elif tag == b"IDAT":
            idat += body
        elif tag == b"IEND":
            break

    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ctype]
    stride = (width * channels * depth + 7) // 8
    step = max(1, (channels * depth) // 8)
    raw = zlib.decompress(idat)
    out = bytearray(stride * height)
    prev = bytearray(stride)
    p = 0
    for y in range(height):
        filt = raw[p]
        p += 1
        line = bytearray(raw[p:p + stride])
        p += stride
        if filt == 1:
            for i in range(step, stride):
                line[i] = (line[i] + line[i - step]) & 0xFF
        elif filt == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif filt == 3:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                line[i] = (line[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif filt == 4:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                b = prev[i]
                c = prev[i - step] if i >= step else 0
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        out[y * stride:(y + 1) * stride] = line
        prev = line

    pixels = []
    if depth < 8:
        per = 8 // depth
        mask = (1 << depth) - 1
        for y in range(height):
            base = y * stride
            row = []
            for x in range(width):
                i = x * channels
                value = (out[base + i // per] >> (8 - depth * (i % per + 1))) & mask
                if ctype == 3:
                    r, g, b = palette[value * 3:value * 3 + 3]
                    a = trns[value] if trns and value < len(trns) else 255
                    row.append((r, g, b, a))
                else:
                    v = value * 255 // mask
                    key = trns and (trns[0] << 8 | trns[1]) == value
                    row.append((v, v, v, 0 if key else 255))
            pixels.append(row)
        return pixels

    for y in range(height):
        base = y * stride
        row = []
        for x in range(width):
            i = base + x * channels
            if ctype == 6:
                row.append(tuple(out[i:i + 4]))
            elif ctype == 2:
                rgb = bytes(out[i:i + 3])
                key = trns and bytes(trns[1::2]) == rgb
                row.append((out[i], out[i + 1], out[i + 2], 0 if key else 255))
            elif ctype == 4:
                row.append((out[i], out[i], out[i], out[i + 1]))
            elif ctype == 0:
                # A grey image's tRNS names one grey level that is clear: iron_ingot.png uses it.
                key = trns and trns[1] == out[i]
                row.append((out[i], out[i], out[i], 0 if key else 255))
            else:
                r, g, b = palette[out[i] * 3:out[i] * 3 + 3]
                a = trns[out[i]] if trns and out[i] < len(trns) else 255
                row.append((r, g, b, a))
        pixels.append(row)
    return pixels


def write_png(path, pixels):
    """pixels: rows of RGBA tuples."""
    height = len(pixels)
    width = len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row) for row in pixels)

    def chunk(tag, body):
        c = tag + body
        return struct.pack(">I", len(body)) + c + struct.pack(">I", zlib.crc32(c))

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)
    print("wrote %s (%dx%d)" % (path, width, height))


def scale(pixels, n):
    """Nearest neighbour only: these are pixel textures, never smooth them."""
    return [[px for px in row for _ in range(n)] for row in pixels for _ in range(n)]

def here(path):
    """A texture this mod ships, read from the repo rather than the jar."""
    with open(os.path.join(HERE, path), "rb") as f:
        return decode_png(f.read())



def blend(dst, src):
    """src over dst, the way the GUI composites a translucent sprite."""
    a = src[3]
    if a == 255:
        return src
    if a == 0:
        return dst
    return tuple((src[i] * a + dst[i] * (255 - a)) // 255 for i in range(3)) + (255,)


def paste(canvas, sprite, left, top, colour=None):
    """Lay sprite over canvas with its alpha, optionally multiplied by an ARGB tint the way
    blitSprite tints, skipping anything off the edge."""
    for y, row in enumerate(sprite):
        for x, px in enumerate(row):
            if px[3] == 0 or not (0 <= top + y < len(canvas) and 0 <= left + x < len(canvas[0])):
                continue
            if colour:
                px = (px[0] * colour[0] // 255, px[1] * colour[1] // 255, px[2] * colour[2] // 255,
                      px[3] * colour[3] // 255)
            canvas[top + y][left + x] = blend(canvas[top + y][left + x], px)


def rect(canvas, left, top, width, height, colour):
    for y in range(top, top + height):
        for x in range(left, left + width):
            if 0 <= y < len(canvas) and 0 <= x < len(canvas[0]):
                canvas[y][x] = blend(canvas[y][x], colour)


def fill(colour, width, height):
    return [[colour] * width for _ in range(height)]


def crop(pixels, left, top, width, height):
    return [row[left:left + width] for row in pixels[top:top + height]]


def tint(pixels, colour):
    return [[(px[0] * colour[0] // 255, px[1] * colour[1] // 255, px[2] * colour[2] // 255, px[3])
             for px in row] for row in pixels]




OUT = os.path.join(HERE, "src/main/resources/assets/block-tip/icon.png")

SKY = (0x78, 0xA7, 0xFF, 255)
GRASS = (0x79, 0xC0, 0x5A, 255)     # plains grass tint
WHITE = (255, 255, 255, 255)
PANEL = (0, 0, 0, 0x80)             # TipHud.PANEL_BACKGROUND
HEALTH = (0xD0, 0x3A, 0x3A, 255)    # TipHud.HEALTH_COLOR

G = 2               # GUI scale: every GUI pixel is two icon pixels
N = 3               # the creeper: icon pixels per texel
PADDING = 3         # TipHud.PADDING
ICON_BOX = 16       # TipHud.ICON_BOX
ICON_DRAWN = 12     # TipHud.ICON_DRAWN
LINE = 10           # TipHud.LINE
PROGRESS_HEIGHT = 2  # TipHud.PROGRESS_HEIGHT
HEALTH_LEFT = 0.75
GROUND = 116        # where the grass starts


def mirror(pixels):
    return [row[::-1] for row in pixels]


def resample(pixels, size):
    """Nearest neighbour onto size x size, for the card's item drawn at three quarters, the
    way the GUI draws a 16 pixel sprite in a 12 pixel box."""
    h, w = len(pixels), len(pixels[0])
    return [[pixels[y * h // size][x * w // size] for x in range(size)] for y in range(size)]


def tile(canvas, texture, left, top, width, height):
    for y in range(height):
        for x in range(width):
            canvas[top + y][left + x] = texture[y % len(texture)][x % len(texture[0])]


def creeper_front():
    """A creeper standing facing you, 8x26: head, body and the two front legs side by side,
    cut from the front faces of the skin, the second leg the first mirrored."""
    skin = vanilla("entity/creeper/creeper.png")
    out = fill(CLEAR, 8, 26)
    paste(out, crop(skin, 8, 8, 8, 8), 0, 0)
    paste(out, crop(skin, 20, 20, 8, 12), 0, 8)
    leg = crop(skin, 4, 20, 4, 6)
    paste(out, leg, 0, 20)
    paste(out, mirror(leg), 4, 20)
    return out


def crosshair(canvas, cx, cy, n):
    """Vanilla's crosshair, n times, drawn the way the game draws it: inverting what is under it."""
    sprite = scale(vanilla("gui/sprites/hud/crosshair.png"), n)
    h, w = len(sprite), len(sprite[0])
    for y in range(h):
        for x in range(w):
            if sprite[y][x][3]:
                py, px = cy - h // 2 + y, cx - w // 2 + x
                c = canvas[py][px]
                canvas[py][px] = (255 - c[0], 255 - c[1], 255 - c[2], 255)


def text(canvas, string, left, top, colour, n=1):
    """Vanilla's bitmap font with its drop shadow, as the card's label draws it, n times.
    Returns the width in font pixels."""
    font = vanilla("font/ascii.png")
    shadow = (colour[0] // 4, colour[1] // 4, colour[2] // 4, 255)
    x = 0
    for ch in string:
        if ch == " ":
            x += 4
            continue
        code = ord(ch)
        glyph = crop(font, code % 16 * 8, code // 16 * 8, 8, 8)
        width = max(gx for row in glyph for gx, px in enumerate(row) if px[3]) + 1
        if canvas is not None:
            for d, c in ((1, shadow), (0, colour)):
                for gy, row in enumerate(glyph):
                    for gx, px in enumerate(row):
                        if px[3]:
                            rect(canvas, left + (x + gx + d) * n, top + (gy + d) * n, n, n, c)
        x += width + 1
    return x


def card(icon, name, picture, top):
    """The card for a mob, one row, centred across the top: picture, name, and the health bar
    along its bottom edge."""
    name_x = PADDING + ICON_DRAWN + 3                     # TipHud.NAME_X
    width = name_x + text(None, name, 0, 0, WHITE) + PADDING
    left = (128 - width * G) // 2
    height = PADDING * 2 + LINE
    rect(icon, left, top, width * G, height * G, PANEL)
    # The picture's box is centred on the name's row, the drawn sprite inset in it.
    icon_y = PADDING + (LINE - ICON_BOX) // 2 + (ICON_BOX - ICON_DRAWN) // 2
    paste(icon, resample(picture, ICON_DRAWN * G), left + PADDING * G, top + icon_y * G)
    text(icon, name, left + name_x * G, top + (PADDING + (LINE - 9) // 2) * G, WHITE, G)
    rect(icon, left, top + (height - PROGRESS_HEIGHT) * G, int(width * HEALTH_LEFT) * G,
         PROGRESS_HEIGHT * G, HEALTH)
    return width * G


def build_icon():
    icon = fill(SKY, 128, 128)
    tile(icon, scale(tint(vanilla("block/grass_block_top.png"), GRASS), 2), 0, GROUND, 128, 128 - GROUND)

    creeper = scale(creeper_front(), N)
    left = (128 - len(creeper[0])) // 2
    top = GROUND - len(creeper) + N                      # its feet a texel into the grass
    paste(icon, creeper, left, top)
    crosshair(icon, 64, top + 13 * N, G)                 # on the chest, under the face

    width = card(icon, "Creeper", vanilla("item/creeper_spawn_egg.png"), 2)
    assert width <= 128, "the card has to fit the icon whole"
    return icon


if __name__ == "__main__":
    icon = build_icon()
    assert len(icon) == 128 and len(icon[0]) == 128, "mod menu icons are 128x128"
    write_png(OUT, icon)
