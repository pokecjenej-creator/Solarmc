"""Single-colour (currentColor) vector of the Solar Client sunset logo, for the launcher UI,
plus a 32x32 pixel version for the Minecraft themes."""
import math

APP = r"C:\Users\PC\Documents\miencraft client\OneLauncher-src\packages\oneclient_app\assets"

CX, CY = 40.0, 50.0          # horizon centre
SUN_R = 15.0                 # half-disk radius
RAY_IN, RAY_OUT = 19.0, 33.0
RAY_ANGLES = [168, 141, 115, 90, 65, 39, 12]
RAY_HALF = 9.5               # degrees


def pt(r, deg):
    a = math.radians(deg)
    return CX + r * math.cos(a), CY - r * math.sin(a)


def ray(deg):
    p = [pt(RAY_IN, deg - RAY_HALF * 0.75), pt(RAY_OUT, deg - RAY_HALF),
         pt(RAY_OUT, deg + RAY_HALF), pt(RAY_IN, deg + RAY_HALF * 0.75)]
    return "M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in p) + " Z"


sun = f"M{CX - SUN_R:.2f},{CY:.2f} A{SUN_R},{SUN_R} 0 0 1 {CX + SUN_R:.2f},{CY:.2f} Z"
rays = " ".join(ray(a) for a in RAY_ANGLES)
# water lines (x, y, width): long ones under the sun, short ripples at the sides
water = [(10, 54, 60), (14, 60, 52), (22, 66, 36), (30, 72, 20), (4, 60, 7), (69, 60, 7)]
bars = "".join(f'<rect x="{x}" y="{y}" width="{w}" height="3.6" rx="1.8"/>' for x, y, w in water)

svg = (f'<svg width="80" height="80" viewBox="0 0 80 80" fill="currentColor" xmlns="http://www.w3.org/2000/svg">'
       f'<path d="{sun} {rays}"/>{bars}</svg>')
open(APP + r"\icons\icon-logo.svg", "w", encoding="utf-8").write(svg)

# pixel version: rasterise the same shapes on a 32x32 grid
N = 32
S = N / 80.0
grid = [[False] * N for _ in range(N)]


PIX_RAYS = [160, 125, 90, 55, 20]   # fewer, wider rays read better at 32x32
PIX_HALF = 11.0


def inside(x, y):
    dx, dy = x - CX, CY - y
    if dy >= 0 and dx * dx + dy * dy <= SUN_R ** 2:
        return True
    r = math.hypot(dx, dy)
    if dy > 0 and RAY_IN <= r <= RAY_OUT:
        ang = math.degrees(math.atan2(dy, dx))
        if any(abs(ang - a) <= PIX_HALF for a in PIX_RAYS):
            return True
    for bx, by, bw in water:
        if bx <= x <= bx + bw and by <= y <= by + 3.6:
            return True
    return False


SUB = 4  # supersample: a pixel is on when at least half of it is covered
for gy in range(N):
    for gx in range(N):
        hits = sum(inside((gx + (i + 0.5) / SUB) / S, (gy + (j + 0.5) / SUB) / S) for i in range(SUB) for j in range(SUB))
        grid[gy][gx] = hits * 2 >= SUB * SUB
rects = []
for gy in range(N):
    gx = 0
    while gx < N:
        if grid[gy][gx]:
            s0 = gx
            while gx < N and grid[gy][gx]:
                gx += 1
            rects.append(f'<rect x="{s0}" y="{gy}" width="{gx - s0}" height="1"/>')
        else:
            gx += 1
pix = f'<svg width="32" height="32" viewBox="0 0 32 32" fill="currentColor" xmlns="http://www.w3.org/2000/svg">{"".join(rects)}</svg>'
open(APP + r"\icons\pixel\icon-logo.svg", "w", encoding="utf-8").write(pix)
print("\n".join("".join("#" if c else "." for c in row) for row in grid[6:30]))
