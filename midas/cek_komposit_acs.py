# -*- coding: utf-8 -*-
"""
Cek lentur KOMPOSIT girder (AASHTO-LRFD 6.10.7.1) dari laporan MIDAS Steel Code Check (*.acs)
untuk model pelat lantai + rigid link (A20/A30 Delima).
MIDAS memeriksa girder sebagai baja telanjang dengan interaksi P+M; gaya tarik Pu pada girder adalah
pasangan gaya aksi komposit, sehingga momen komposit = Muy + Pu x (yc + ts/2).
Pakai:  python cek_komposit_acs.py  Girder_30_m_delima.acs  [Fy_MPa]
"""
import sys, re, math
FC, TS, BEFF, E = 29.05e3, 0.25, 1.6, 2.05e8
SEC = {"WB1500x300x12x14": (1.5, .300, .014, .012, .300, .014),
       "WB900x280x12x14/19": (0.9, .280, .014, .012, .280, .019),
       "WB900x280/380x12x14/19": (0.9, .280, .014, .012, .380, .019)}
def plates(H, bt, tt, tw, bb, tb):
    hw = H - tt - tb; return [(0, tt, bt), (tt, tt + hw, tw), (tt + hw, H, bb)]
def mn(P, Fy):
    Dt = TS + P[-1][1]
    def net(y):
        C = 0.85 * FC * BEFF * min(y, TS); T = 0
        for b1, b2, w in P:
            t1, t2 = b1 + TS, b2 + TS
            C += max(0, min(y, t2) - t1) * w * Fy; T += max(0, t2 - max(y, t1)) * w * Fy
        return C - T
    lo, hi = 0, Dt
    for _ in range(100):
        m = (lo + hi) / 2; lo, hi = (lo, m) if net(m) > 0 else (m, hi)
    y = (lo + hi) / 2
    M = 0.85 * FC * BEFF * min(y, TS) * (y - min(y, TS) / 2)
    for b1, b2, w in P:
        t1, t2 = b1 + TS, b2 + TS
        if y > t1: M += (min(y, t2) - t1) * w * Fy * (y - (t1 + min(y, t2)) / 2)
        M += max(0, t2 - max(y, t1)) * w * Fy * ((max(y, t1) + t2) / 2 - y)
    Dcp = max(0, min(y, P[1][1] + TS) - (P[1][0] + TS))
    ok = 2 * Dcp / P[1][2] <= 3.76 * math.sqrt(E / Fy)
    return (M if y <= 0.1 * Dt else M * (1.07 - 0.7 * y / Dt)), ok
txt = open(sys.argv[1], encoding="latin-1").read().replace("\r", "")
fy_user = float(sys.argv[2]) * 1000 if len(sys.argv) > 2 else None
print(f"{'MEMB':>6} {'LCB':>4} {'PENAMPANG':24s} {'Fy':>5} {'Pu':>8} {'Muy':>8} {'Mu,komp':>8} {'phiMn':>8} {'RASIO':>6}")
for blk in txt.split("*. MEMBER NO")[1:]:
    d = re.search(r"Designation = (\S+)", blk).group(1)
    if d not in SEC: continue
    memb = int(re.match(r"\s*=\s*(\d+)", blk).group(1)); lcb = int(re.search(r"LOADCOMB NO =\s*(\d+)", blk).group(1))
    Fy = fy_user or float(re.search(r"Fy\s+=\s*([\d.e+-]+)", blk).group(1))
    Pu = float(re.search(r"^\s+TOTAL\s+(-?[\d.]+)", blk, re.M).group(1))
    Mu = float(re.search(r"Muy\s+=.*?=\s+(-?[\d.]+) kN-m", blk).group(1))
    P = plates(*SEC[d]); A = sum((b - a) * w for a, b, w in P); yc = sum((b - a) * w * (a + b) / 2 for a, b, w in P) / A
    Mc = abs(Mu) + max(Pu, 0) * (yc + TS / 2); M_n, ok = mn(P, Fy)
    print(f"{memb:6d} {lcb:4d} {d:24s} {Fy/1000:5.0f} {Pu:8.1f} {Mu:8.1f} {Mc:8.1f} {M_n:8.1f} {Mc/M_n:6.3f} {'OK' if Mc <= M_n and ok else 'NG'}")
