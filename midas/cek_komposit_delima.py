import math
FC, TS, E = 29.05e3, 0.25, 2.05e8          # kPa, m
def plates(H, bt, tt, tw, bb, tb):          # (top, bottom, area) dari sisi atas baja
    hw = H - tt - tb
    return [(0, tt, bt), (tt, tt + hw, tw), (tt + hw, H, bb)]
def steel_c(P):
    A = sum((b2 - b1) * w for b1, b2, w in P); return A, sum((b2 - b1) * w * (b1 + b2) / 2 for b1, b2, w in P) / A
def mp(P, beff, Fy):
    """plastis komposit, positif: kembalikan Mp, Dp (dari atas pelat), Dcp web"""
    Dt = TS + P[-1][1]
    def net(y):                              # gaya tekan - tarik bila PNA di y (dari atas pelat)
        C = 0.85 * FC * beff * min(y, TS); T = 0
        for b1, b2, w in P:
            t1, t2 = b1 + TS, b2 + TS
            c = max(0, min(y, t2) - t1) * w * Fy; t = max(0, t2 - max(y, t1)) * w * Fy
            C += c; T += t
        return C - T
    lo, hi = 0, Dt
    for _ in range(100):
        m = (lo + hi) / 2
        if net(m) > 0: hi = m
        else: lo = m
    y = (lo + hi) / 2
    M = 0.85 * FC * beff * min(y, TS) * (y - min(y, TS) / 2)
    for b1, b2, w in P:
        t1, t2 = b1 + TS, b2 + TS
        M += max(0, min(y, t2) - t1) * w * Fy * (y - (t1 + min(y, t2)) / 2) if y > t1 else 0
        M += max(0, t2 - max(y, t1)) * w * Fy * ((max(y, t1) + t2) / 2 - y)
    web = P[1]; Dcp = max(0, min(y, web[1] + TS) - (web[0] + TS))
    return M, y, Dt, Dcp
def check(nama, sec, beff, Fy, Pu, Mu):
    P = plates(*sec); A, yc = steel_c(P)
    Mc = Mu + Pu * (yc + TS / 2)
    Mp, Dp, Dt, Dcp = mp(P, beff, Fy)
    tw = sec[3]; compact = 2 * Dcp / tw <= 3.76 * math.sqrt(E / Fy)
    Mn = Mp if Dp <= 0.1 * Dt else Mp * (1.07 - 0.7 * Dp / Dt)
    print(f"{nama:22s} Fy {Fy/1000:.0f} | Mu_komposit = {Mu:.0f} + {Pu:.0f} x {yc+TS/2:.3f} = {Mc:.0f} kNm | "
          f"Mp {Mp:.0f} Dp/Dt {Dp/Dt:.3f} Mn {Mn:.0f} {'kompak' if compact else 'TIDAK kompak'} | rasio {Mc/Mn:.3f}")
A30 = (1.5, .300, .014, .012, .300, .014); A20e = (0.9, .280, .014, .012, .280, .019); A20m = (0.9, .280, .014, .012, .380, .019)
for Fy in (325e3, 365e3):
    check("A30 m102 G2 L/2", A30, 1.6, Fy, 4184.39, 2244.76)
for Fy in (325e3, 355e3):
    check("A20 m13 ujung", A20e, 1.6, Fy, 2291.57, 726.30)
    check("A20 m63 tengah", A20m, 1.6, Fy, 2937.15, 863.34)
    check("A20 m114 ujung", A20e, 1.6, Fy, 2395.93, 763.72)
