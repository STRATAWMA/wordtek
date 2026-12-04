# -*- coding: utf-8 -*-
"""
Generator MCT MIDAS Civil (format 8.7.5) - JEMBATAN GIRDER BAJA KOMPOSIT KELAS A, PT. DELIMA UTAMA
  A30 : bentang 30 m (CL perletakan 29,4 m), 6 x WB1500x300x12x14 @1600
  A20 : bentang 20 m (CL perletakan 19,4 m), 6 x WB900x280x12x14/19 (ujung) + WB900x280/380x12x14/19 (tengah)
Sumber: APPROVAL GIRDER A30 / A20 PT. DELIMA (PT Indo Trans Bajautama, 10/11/2025).
Jalankan:  python gen_kelas_a.py  ->  A30_DELIMA.mct, A20_DELIMA.mct   (kN, m; jalankan di MODEL KOSONG)
"""
import math

CFG = {
 "A30": dict(
    judul="JEMBATAN GIRDER BAJA KELAS A BENTANG 30 M - PT. DELIMA UTAMA",
    LG=30.0, OVH=0.3, CAMBER=0.180,
    # segmen girder (x dari ujung girder): (x0, x1, H, Btop, ttop, tw, Bbot, tbot, nama)
    SEG=[(0.0, 30.0, 1.5, 0.300, 0.014, 0.012, 0.300, 0.014, "WB1500x300x12x14")],
    SPLICE=[6.0, 12.0, 18.0, 24.0],
    DIA=[0.3, 3.75, 7.10, 11.05, 15.00, 18.95, 22.90, 26.25, 29.7],   # diukur dari skala denah GA-03
    DIA_ZT=-0.17, DIA_ZB=-1.34,                                          # dari Detail Sambungan Diafragma GA-05
    DOUBLE_MID_END=True),                                                # bay tengah diafragma ujung: 2L120 + 2L60
 "A20": dict(
    judul="JEMBATAN GIRDER BAJA KELAS A BENTANG 20 M - PT. DELIMA UTAMA",
    LG=20.0, OVH=0.3, CAMBER=0.100,
    SEG=[(0.0, 6.0, 0.9, 0.280, 0.014, 0.012, 0.280, 0.019, "WB900x280x12x14/19"),
         (6.0, 14.0, 0.9, 0.280, 0.014, 0.012, 0.380, 0.019, "WB900x280/380x12x14/19"),
         (14.0, 20.0, 0.9, 0.280, 0.014, 0.012, 0.280, 0.019, "WB900x280x12x14/19")],
    SPLICE=[6.0, 14.0],
    DIA=[0.3, 3.0, 6.5, 10.0, 13.5, 17.0, 19.7],                         # diukur dari skala denah GA-03
    DIA_ZT=-0.20, DIA_ZB=-0.75,                                          # dari Detail Sambungan Diafragma GA-05
    DOUBLE_MID_END=False),
}

# penampang melintang (GA-06, sama untuk A20 & A30)
NG, SG = 6, 1.6
GY = [round(i * SG, 3) for i in range(NG)]                    # 0 .. 8.0
Y_DECK = (-0.8, 8.8)                                   # 9600
Y_PAR = ((-0.8, -0.5), (8.5, 8.8))                     # parapet 300
Y_TRO = ((-0.5, 0.5), (7.5, 8.5))                      # trotoar 1000
Y_CW = (0.5, 7.5)                                      # jalur 7000
Y_CROWN, CROSSFALL = 4.0, 0.02
T_SLAB = 0.25
H_TRO = 0.25                                           # isi trotoar di atas pelat (500-250)
H_PAR = 0.50                                           # parapet di atas pelat (750-250)
YD = sorted({-0.8, -0.65, -0.5, 0.0, 0.5, 0.8, 1.6, 2.0, 2.4, 3.2, 4.0, 4.8, 5.6, 6.0, 6.4, 7.2, 7.5, 8.0, 8.5, 8.65, 8.8})

# material
ES, GS = 2.0e8, 76.98
FC = 0.83 * 35.0                                       # K-350 -> fc' ~ 29,05 MPa
EC = 4700 * math.sqrt(FC) * 1000
GC = 25.0

# beban SNI 1725:2016
Q_ASPAL, Q_HUJAN = 0.05 * 22.0, 0.05 * 9.8
W_PAR = 0.3 * H_PAR * GC + 0.15                       # parapet + railing pipa 2,5" & tiang
Q_BTR = 9.0                                            # L <= 30 m
P_BGT = 49.0 * 1.4
DLA_T, GAUGE = 0.3, 1.75
TRUCK = [(0.0, 50.0), (5.0, 225.0), (9.0, 225.0)]
Q_TP = 5.0
F_TB = 2 * 0.25 * 500.0
P_EWS, W_EWL = 2.4, 1.46
CS_EQ = 0.40                                           # ASUMSI Csm/R - Papua, WAJIB diganti dgn data situs (SNI 2833)
DT_UN = 12.5

def build(key, nk=False):
    c = CFG[key]; LG, OVH = c["LG"], c["OVH"]; L = LG - 2 * OVH
    def zc(xg): return c["CAMBER"] * (1 - (2 * xg / LG - 1) ** 2)       # xg dari ujung girder
    xs = {round(i * 0.5, 3) for i in range(int(2 * LG) + 1)} | {round(x, 3) for x in c["DIA"]} | {OVH, LG - OVH}
    XS = sorted(xs) if not nk else sorted({0.0, LG} | {round(x, 3) for x in c["DIA"]})
    nodes, elems, groups, RLM = {}, [], {}, {}
    def node(x, y, z):
        n = len(nodes) + 1; nodes[n] = (round(x - OVH, 4), y, z); return n          # X global: 0 di perletakan kiri
    def elem(kind, mat, prop, ns, grp):
        e = len(elems) + 1; elems.append((e, kind, mat, prop, ns)); groups.setdefault(grp, []).append(e); return e
    def link(m, s): RLM.setdefault(m, []).append(s)
    def seg_id(xm):
        for i, s in enumerate(c["SEG"]):
            if s[0] - 1e-9 <= xm <= s[1] + 1e-9: return i
    # girder: node di sisi atas flens atas, offset penampang CT
    G = {(g, k): node(x, y, zc(x)) for g, y in enumerate(GY) for k, x in enumerate(XS)}
    EG = {g: [] for g in range(NG)}
    for g in range(NG):
        for k in range(len(XS) - 1):
            si = seg_id((XS[k] + XS[k + 1]) / 2)
            EG[g].append(elem("BEAM", 1, 1 + si, (G[g, k], G[g, k + 1]), "GIRDER"))
    # pelat lantai di bidang tengah
    D, EP = {}, {}
    if not nk:
        D = {(j, k): node(x, y, zc(x) + T_SLAB / 2) for j, y in enumerate(YD) for k, x in enumerate(XS)}
        for g, y in enumerate(GY):
            for k in range(len(XS)): link(G[g, k], D[YD.index(y), k])
        EP = {(j, k): elem("PLATE", 3, 1, (D[j, k], D[j, k + 1], D[j + 1, k + 1], D[j + 1, k]), "LANTAI")
              for j in range(len(YD) - 1) for k in range(len(XS) - 1)}
    nsec = len(c["SEG"])
    S_L120, S_L60, S_2L120, S_2L60 = nsec + 1, nsec + 2, nsec + 3, nsec + 4
    STOP = []
    for x in c["DIA"]:
        k = XS.index(round(x, 3)); z0 = zc(x); ujung = x in (c["DIA"][0], c["DIA"][-1])
        T = [node(x, y, z0 + c["DIA_ZT"]) for y in GY]; B = [node(x, y, z0 + c["DIA_ZB"]) for y in GY]
        for g in range(NG): link(G[g, k], T[g]); link(G[g, k], B[g])
        grp = "DIAFRAGMA-DF1" if ujung else "DIAFRAGMA-DF2"
        for g in range(NG - 1):
            dbl = ujung and c["DOUBLE_MID_END"] and g == 2
            sc, sd = (S_2L120, S_2L60) if dbl else (S_L120, S_L60)
            mt = node(x, (GY[g] + GY[g + 1]) / 2, z0 + c["DIA_ZT"])                 # puncak Λ
            elem("BEAM", 2, sc, (T[g], mt), grp); elem("BEAM", 2, sc, (mt, T[g + 1]), grp)
            if ujung and g == 2:                                                      # lateral stopper di tengah bay 3
                mb = node(x, (GY[g] + GY[g + 1]) / 2, z0 + c["DIA_ZB"]); STOP.append(mb)
                elem("BEAM", 2, sc, (B[g], mb), grp); elem("BEAM", 2, sc, (mb, B[g + 1]), grp)
            else:
                elem("BEAM", 2, sc, (B[g], B[g + 1]), grp)
            elem("BEAM", 2, sd, (B[g], mt), grp); elem("BEAM", 2, sd, (B[g + 1], mt), grp)
    # perletakan elastomer 60x300x300 di bawah flens bawah (master rigid link)
    SUP = {}
    H0 = c["SEG"][0][2]
    for xg in (OVH, LG - OVH):
        k = XS.index(round(xg, 3))
        for g in range(NG): SUP[G[g, k]] = node(xg, GY[g], zc(xg) - H0)
    RL = {}
    for m, sl in RLM.items(): RL.setdefault(SUP.get(m, m), []).extend(sl)
    for g, b in SUP.items(): RL.setdefault(b, []).append(g)
    return dict(nk=nk, c=c, L=L, LG=LG, OVH=OVH, XS=XS, nodes=nodes, elems=elems, groups=groups, RL=RL, G=G, EG=EG,
                D=D, EP=EP, SUP=list(SUP.values()), STOP=STOP, secs=(S_L120, S_L60, S_2L120, S_2L60))

class Case:
    def __init__(s, name, typ, desc): s.name, s.typ, s.desc, s.sw, s.nl, s.bl, s.temp = name, typ, desc, None, {}, [], None
    def add(s, n, f):
        o = s.nl.get(n, (0.0, 0.0, 0.0)); s.nl[n] = tuple(a + b for a, b in zip(o, f))

def loads(M):
    XS, D, EP, L, OVH = M["XS"], M["D"], M["EP"], M["L"], M["OVH"]
    def ycen(j): return (YD[j] + YD[j + 1]) / 2
    def inside(j, zone): return zone[0] - 1e-9 <= ycen(j) <= zone[1] + 1e-9
    def in_cw(j): return inside(j, Y_CW)
    def in_tro(j): return any(inside(j, z) for z in Y_TRO)
    def crown(j): return CROSSFALL * (3.5 - abs(ycen(j) - Y_CROWN)) if in_cw(j) else 0.0
    def x_trib(k):
        lo = (XS[k - 1] + XS[k]) / 2 if k else XS[0]; hi = (XS[k] + XS[k + 1]) / 2 if k < len(XS) - 1 else XS[-1]; return hi - lo
    def y_trib(j, y0, y1):
        lo = (YD[j - 1] + YD[j]) / 2 if j else YD[0]; hi = (YD[j] + YD[j + 1]) / 2 if j < len(YD) - 1 else YD[-1]
        return max(0.0, min(hi, y1) - max(lo, y0))
    def area(c, jk, p, d):
        j, k = jk; f = p * (YD[j + 1] - YD[j]) * (XS[k + 1] - XS[k]) / 4
        v = tuple(f if i == d else 0 for i in range(3))
        for n in (D[j, k], D[j, k + 1], D[j + 1, k + 1], D[j + 1, k]): c.add(n, v)
    def wheel(c, xg, y, P):
        k = max(i for i in range(len(XS) - 1) if XS[i] <= xg); j = max(i for i in range(len(YD) - 1) if YD[i] <= y)
        u = (xg - XS[k]) / (XS[k + 1] - XS[k]); v = (y - YD[j]) / (YD[j + 1] - YD[j])
        for dj, dk, w in ((0, 0, (1 - u) * (1 - v)), (0, 1, u * (1 - v)), (1, 1, u * v), (1, 0, (1 - u) * v)):
            if w > 1e-9: c.add(D[j + dj, k + dk], (0, 0, P * w))
    def truck(c, x0, yc, rev=False, fac=1.0):            # x0 dari perletakan kiri
        for dx, P in TRUCK:
            x = (x0 - dx if rev else x0 + dx) + OVH
            for yw in (yc - GAUGE / 2, yc + GAUGE / 2): wheel(c, x, yw, -P / 2 * (1 + DLA_T) * fac)
    def dead(c, fac, d):
        s = -1 if d == 2 else 1
        for jk in EP:
            j = jk[0]; q = T_SLAB * GC + GC * crown(j) + (H_TRO * GC if in_tro(j) else 0)
            area(c, jk, s * fac * q, d)
        for yp in (-0.65, 8.65):
            j = YD.index(yp)
            for k in range(len(XS)): c.add(D[j, k], tuple(s * fac * W_PAR * x_trib(k) if i == d else 0 for i in range(3)))
    C = []
    def case(*a): x = Case(*a); C.append(x); return x
    c = case("MS-BAJA", "D", "Berat sendiri girder SM490 + diafragma SS400 - gamma 1.1"); c.sw = (0, 0, -1)
    c = case("MS-BETON", "D", "Pelat 250 mm + crown 2% + trotoar 250 mm + parapet & railing - gamma 1.3"); dead(c, 1.0, 2)
    c = case("MA", "D", "Aspal 50 mm + genangan air 50 mm pada jalur 7 m - gamma 2.0")
    for jk in EP:
        if in_cw(jk[0]): area(c, jk, -(Q_ASPAL + Q_HUJAN), 2)
    xm = L / 2 + OVH
    def td(name, left, xb, desc):
        c = case(name, "L", desc)
        z100, z50 = ((Y_CW[0], Y_CW[0] + 5.5), (Y_CW[0] + 5.5, Y_CW[1])) if left else ((Y_CW[1] - 5.5, Y_CW[1]), (Y_CW[0], Y_CW[1] - 5.5))
        for jk in EP:
            if inside(jk[0], z100): area(c, jk, -Q_BTR, 2)
            elif inside(jk[0], z50): area(c, jk, -0.5 * Q_BTR, 2)
        k = min(range(len(XS)), key=lambda i: abs(XS[i] - xb))
        for j in range(len(YD)):
            f = P_BGT * (y_trib(j, *z100) + 0.5 * y_trib(j, *z50))
            if f > 1e-9: c.add(D[j, k], (0, 0, -f))
    td("TD-M1", True, xm, "BTR 9 kPa + BGT 68.6 kN/m di L/2 - 100% 5.5 m sisi kiri")
    td("TD-M2", False, xm, "BTR 9 kPa + BGT 68.6 kN/m di L/2 - 100% 5.5 m sisi kanan")
    td("TD-V", True, OVH + 1.0, "BTR 9 kPa + BGT 68.6 kN/m dekat tumpuan - geser")
    x1 = L / 2 - 5.65
    c = case("TT-M", "L", "2 truk T 500 kN FBD 0.3 - momen maks"); truck(c, x1, 2.25); truck(c, x1, 5.75)
    c = case("TT-V", "L", "2 truk T 500 kN FBD 0.3 - geser maks"); truck(c, 10.0, 2.25, True); truck(c, 10.0, 5.75, True)
    c = case("TT-E", "L", "1 truk T eksentris x 1.2 - girder tepi"); truck(c, x1, Y_CW[0] + 0.6 + GAUGE / 2, fac=1.2)
    c = case("TB", "L", "Gaya rem 250 kN - 1.8 m di atas lantai")
    A_cw = sum((YD[j + 1] - YD[j]) * (XS[k + 1] - XS[k]) for (j, k) in EP if in_cw(j))
    for jk in EP:
        if in_cw(jk[0]): area(c, jk, F_TB / A_cw, 0)
    for xg, s in ((OVH, 1), (OVH + L, -1)):
        k = XS.index(round(xg, 3))
        for j in range(len(YD)):
            t = y_trib(j, *Y_CW)
            if t > 1e-9: c.add(D[j, k], (0, 0, s * F_TB * (1.8 + T_SLAB / 2) / L * t / (Y_CW[1] - Y_CW[0])))
    c = case("TP", "L", "Pejalan kaki 5 kPa pada 2 trotoar")
    for jk in EP:
        if in_tro(jk[0]): area(c, jk, -Q_TP, 2)
    H = M["c"]["SEG"][0][2]
    q_ews = max(P_EWS * (H + T_SLAB + H_PAR), 4.4)
    EG = M["EG"]; e1, e6 = EG[0], EG[NG - 1]; arm = 1.8 + T_SLAB
    cw = W_EWL * arm / (GY[-1] - GY[0])
    case("EWS-KIRI", "W", f"Angin struktur {q_ews:.2f} kN/m dari kiri").bl = [(e, "GY", q_ews) for e in e1]
    case("EWS-KANAN", "W", f"Angin struktur {q_ews:.2f} kN/m dari kanan").bl = [(e, "GY", -q_ews) for e in e6]
    case("EWL-KIRI", "W", "Angin kendaraan 1.46 kN/m dari kiri").bl = [(e, "GY", W_EWL) for e in e1] + [(e, "GZ", cw) for e in e1] + [(e, "GZ", -cw) for e in e6]
    case("EWL-KANAN", "W", "Angin kendaraan 1.46 kN/m dari kanan").bl = [(e, "GY", -W_EWL) for e in e6] + [(e, "GZ", cw) for e in e6] + [(e, "GZ", -cw) for e in e1]
    for name, d in (("EQX", 0), ("EQY", 1)):
        c = case(name, "E", f"Gempa statik ekivalen Cs {CS_EQ} x (MS + aspal) - ASUMSI, cek SNI 2833-2016")
        c.sw = tuple(CS_EQ if i == d else 0 for i in range(3)); dead(c, CS_EQ, d)
        for jk in EP:
            if in_cw(jk[0]): area(c, jk, CS_EQ * Q_ASPAL, d)
    case("EUN-NAIK", "T", f"Suhu seragam naik {DT_UN} C").temp = DT_UN
    case("EUN-TURUN", "T", f"Suhu seragam turun -{DT_UN} C").temp = -DT_UN
    return C, q_ews

def lever_share(qf, y0, y1, n=4000):
    s = [0.0] * NG; dy = (y1 - y0) / n
    for i in range(n):
        y = y0 + (i + 0.5) * dy
        if y <= GY[0]: f = {0: 1.0}
        elif y >= GY[-1]: f = {NG - 1: 1.0}
        else:
            g = max(i_ for i_ in range(NG - 1) if GY[i_] <= y); t = (y - GY[g]) / SG; f = {g: 1 - t, g + 1: t}
        for g, v in f.items(): s[g] += qf(y) * v * dy
    return s

Q_PEKERJA = 1.5          # beban kerja saat pengecoran (sementara), kPa
def loads_nk(M):
    C = []
    c = Case("MS-BAJA", "D", "Berat sendiri girder + diafragma (baja saja)"); c.sw = (0, 0, -1); C.append(c)
    crown = lambda y: CROSSFALL * (3.5 - abs(y - Y_CROWN)) if Y_CW[0] <= y <= Y_CW[1] else 0.0
    for name, typ, desc, qf in (
        ("BETON-BASAH", "D", "Pelat basah 250 mm + crown 2% dipikul baja saja (lever rule)", lambda y: T_SLAB * GC + GC * crown(y)),
        ("PEKERJA", "L", "Beban kerja pengecoran 1.5 kPa (sementara)", lambda y: Q_PEKERJA)):
        sh = lever_share(qf, *Y_DECK); c = Case(name, typ, desc)
        c.bl = [(e, "GZ", -sh[g]) for g in range(NG) for e in M["EG"][g]]; C.append(c)
    return C, 0.0

def combos_nk():
    return [("KONSTRUKSI", "STRENGTH", [("MS-BAJA", 1.25), ("BETON-BASAH", 1.25), ("PEKERJA", 1.5)]),
            ("KONSTRUKSI MAX", "STRENGTH", [("MS-BAJA", 1.4), ("BETON-BASAH", 1.4), ("PEKERJA", 1.4)]),
            ("LENDUTAN COR", "SERVICE", [("MS-BAJA", 1), ("BETON-BASAH", 1)]),
            ("LENDUTAN COR PEKERJA", "SERVICE", [("MS-BAJA", 1), ("BETON-BASAH", 1), ("PEKERJA", 1)])]

def combos():
    LL = ["TD-M1", "TD-M2", "TD-V", "TT-M", "TT-V", "TT-E"]
    DLu = [("MS-BAJA", 1.1), ("MS-BETON", 1.3), ("MA", 2.0)]; DLs = [("MS-BAJA", 1), ("MS-BETON", 1), ("MA", 1)]
    T = {"-KIRI": " KR", "-KANAN": " KN"}; out = []
    def cb(n, a, t): out.append((n, a, t))
    for ll in LL: cb(f"KUAT I {ll}", "STRENGTH", DLu + [(ll, 1.8), ("TB", 1.8), ("TP", 1.8), ("EUN-NAIK", 0.5)])
    for ll in LL: cb(f"KUAT II {ll}", "STRENGTH", DLu + [(ll, 1.4), ("TB", 1.4), ("TP", 1.4), ("EUN-NAIK", 0.5)])
    for s in T: cb(f"KUAT III{T[s]}", "STRENGTH", DLu + [(f"EWS{s}", 1.4), ("EUN-NAIK", 0.5)])
    cb("KUAT III MIN", "STRENGTH", [("MS-BAJA", 0.9), ("MS-BETON", 0.75), ("MA", 0.7), ("EWS-KIRI", 1.4)])
    cb("KUAT IV", "STRENGTH", DLu + [("EUN-NAIK", 0.5)])
    for ll in LL:
        for s in T: cb(f"KUAT V {ll}{T[s]}", "STRENGTH", DLu + [(ll, 1.4), ("TB", 1.4), ("TP", 1.4), (f"EWS{s}", 0.4), (f"EWL{s}", 1.0), ("EUN-NAIK", 0.5)])
    for ll in LL:
        cb(f"EKSTREM I-X {ll}", "STRENGTH", DLu + [(ll, 0.5), ("TB", 0.5), ("TP", 0.5), ("EQX", 1.0), ("EQY", 0.3)])
        cb(f"EKSTREM I-Y {ll}", "STRENGTH", DLu + [(ll, 0.5), ("TB", 0.5), ("TP", 0.5), ("EQX", 0.3), ("EQY", 1.0)])
    for ll in LL:
        for s in T: cb(f"LAYAN I {ll}{T[s]}", "SERVICE", DLs + [(ll, 1), ("TB", 1), ("TP", 1), (f"EWS{s}", 0.3), (f"EWL{s}", 1), ("EUN-NAIK", 1.2)])
    for ll in LL: cb(f"LAYAN II {ll}", "SERVICE", DLs + [(ll, 1.3), ("TB", 1.3), ("TP", 1.3), ("EUN-NAIK", 1.2)])
    for ll in LL: cb(f"LENDUT {ll}", "SERVICE", [(ll, 1), ("TP", 1)])
    return out

def rng(ids):
    ids = sorted(ids); out = []; i = 0
    while i < len(ids):
        j = i
        while j + 1 < len(ids) and ids[j + 1] == ids[j] + 1: j += 1
        out.append(f"{ids[i]}to{ids[j]}" if j > i else str(ids[i])); i = j + 1
    return " ".join(out)

def write(key, nk=False, dgn=False, fname=None, tag=""):
    M = build(key, nk); c = M["c"]
    C, q_ews = loads_nk(M) if nk else loads(M)
    CB = combos_nk() if nk else combos()
    S_L120, S_L60, S_2L120, S_2L60 = M["secs"]
    o = []; w = o.append
    w("; ====================================================================")
    w(f"; {c['judul']}{tag}")
    w(f"; Girder {c['LG']:.1f} m, CL perletakan {M['L']:.1f} m | 6 girder @1600 SM490YA | diafragma Λ L120/L60 SS400")
    w(f"; Lantai 9600 (parapet+trotoar 1000+jalan 7000+trotoar 1000+parapet), t=250 K-350 | camber {c['CAMBER']*1000:.0f} mm")
    w("; SNI 1725-2016 / SNI T-03-2005 / SNI 2833-2016 | JALANKAN DI MODEL KOSONG (File > New Project)")
    w("; ====================================================================\n")
    w("*VERSION\n   8.7.5\n")
    w("*UNIT\n; FORCE, LENGTH, HEAT, TEMPER\n   KN, M, BTU, C\n")
    w(f"*PROJINFO\n   PROJECT={c['judul']}\n   CLIENT=PT. DELIMA UTAMA\n")
    w("*STRUCTYPE\n; iSTYP, iMASS, iSMAS, bMASSOFFSET, bSELFWEIGHT, GRAV, TEMPER, bALIGNBEAM, bALIGNSLAB, bROTRIGID\n     0, 1, 1, NO, YES, 9.806, 0, NO, NO, NO\n")
    w("*MATERIAL\n; iMAT, TYPE, MNAME, SPHEAT, HEATCO, PLAST, TUNIT, bMASS, DAMPRATIO, [DATA1]")
    w("    1, STEEL, SM490YA , 0, 0, , C, NO, 0.02, 2, 2.0000e+008, 0.3, 1.2000e-005, 76.98, 7.85")
    w("    2, STEEL, SS400   , 0, 0, , C, NO, 0.02, 2, 2.0000e+008, 0.3, 1.2000e-005, 76.98, 7.85")
    w(f"; K-350 -> fc' = {FC:.2f} MPa, Ec = 4700 akar(fc') = {EC/1000:.0f} MPa; berat pelat diinput di MS-BETON (DEN=0)")
    w(f"    3, CONC , K350    , 0, 0, , C, NO, 0.05, 2, {EC:.4e}, 0.2, 1.0000e-005, 0, 2.549\n")
    if dgn:
        t = lambda mpa: f"{mpa / 9806.65:.10f}"
        w("; ---- Fy desain sesuai JIS G3106 / G3101 (satuan sementara TONF-MM, format sama dgn A80)")
        w("*UNIT\n; FORCE, LENGTH, HEAT, TEMPER\n   TONF, MM, BTU, C\n")
        w("*DGN-MATL\n; iMAT, TYPE, MNAME, 2, ELAST, POISN, FU, FY1..FY6, AFT, AFT2, AFT3, FY, AFV..")
        w("; SM490YA/YB: t<=16 365 | 16<t<=40 355 | 40<t<=100 325 MPa ; Fu 490 MPa")
        tail = ", 0, 0, 0, 0, 2, 0, , , , 0, 0,NO,0.0000e+000,     0,, 0, 0,0, 0, 0,0, 0, 0,0, 0, 0,0, 0, 0,0"
        w(f"    1, STEEL, SM490YA           , 2, 2.0394e+001,   0.3, {t(490)}, {t(365)}, {t(355)}, {t(325)}, {t(325)}, {t(325)}, {t(325)}, 16, 40, 100, {t(355)}" + tail)
        w("; SS400: t<=16 245 | 16<t<=40 235 | >40 215 MPa ; Fu 400 MPa")
        w(f"    2, STEEL, SS400             , 2, 2.0394e+001,   0.3, {t(400)}, {t(245)}, {t(235)}, {t(215)}, {t(215)}, {t(215)}, {t(215)}, 16, 40, 100, {t(235)}" + tail)
        w("\n*DGN-STEEL\n; CODE=CODE, bBRACED, bDEFLECT, iWTL\n   CODE=AASHTO-LRFD12, YES, YES, 0\n   0, 0, 0, 0, 0\n")
        w("*UNIT\n; FORCE, LENGTH, HEAT, TEMPER\n   KN, M, BTU, C\n")
    w("*SECTION\n; iSEC, TYPE, SNAME, [OFFSET], bSD, bWE, SHAPE, [DATA]   (girder: offset CT = node di sisi atas flens atas)")
    for i, (x0, x1, H, Bt, tt, tw, Bb, tb, nm) in enumerate(c["SEG"], 1):
        w(f"   {i}, DBUSER    , {nm:22s}, CT, 0, 0, 0, 0, 0, 0, YES, NO, H  , 2, {H}, {Bt}, {tw}, {tt}, {Bb}, {tb}, 0, 0, 0, 0")
    w(f"   {S_L120}, DBUSER    , L120x120x8            , CC, 0, 0, 0, 0, 0, 0, YES, NO, L  , 2, 0.12, 0.12, 0.008, 0.008, 0, 0, 0, 0, 0, 0")
    w(f"   {S_L60}, DBUSER    , L60x60x6              , CC, 0, 0, 0, 0, 0, 0, YES, NO, L  , 2, 0.06, 0.06, 0.006, 0.006, 0, 0, 0, 0, 0, 0")
    w(f"   {S_2L120}, DBUSER    , 2L120x120x8           , CC, 0, 0, 0, 0, 0, 0, YES, NO, 2L , 2, 0.12, 0.12, 0.008, 0.008, 0.012, 0, 0, 0, 0, 0")
    w(f"   {S_2L60}, DBUSER    , 2L60x60x6             , CC, 0, 0, 0, 0, 0, 0, YES, NO, 2L , 2, 0.06, 0.06, 0.006, 0.006, 0.012, 0, 0, 0, 0, 0\n")
    if not nk: w(f"*THICKNESS\n; iTHK, TYPE, bSAME, THIK-IN, THIK-OUT, bOFFSET, OFFTYPE, VALUE\n    1, VALUE, YES, {T_SLAB}, 0,  NO, 0, 0\n")
    w("*NODE\n; iNO, X, Y, Z   (X=0 di as perletakan kiri; Z memuat camber)")
    for n, (x, y, z) in M["nodes"].items(): w(f"   {n}, {x:.4f}, {y:.4f}, {z:.5f}")
    w("\n*ELEMENT\n; iEL, TYPE, iMAT, iPRO, iN1, iN2, ANGLE, iSUB")
    for e, k, mt, p, ns in M["elems"]:
        if k == "BEAM": w(f"   {e}, BEAM  , {mt}, {p}, {ns[0]}, {ns[1]}, 0, 0")
    if not nk: w("\n*ELEMENT\n; iEL, TYPE, iMAT, iPRO, iN1, iN2, iN3, iN4, iSUB, iWID, LCAXIS")
    for e, k, mt, p, ns in M["elems"]:
        if k == "PLATE": w(f"   {e}, PLATE , {mt}, {p}, {ns[0]}, {ns[1]}, {ns[2]}, {ns[3]}, 1, 0, 0")
    w("\n*GROUP\n; NAME, NODE_LIST, ELEM_LIST, PLANE_TYPE")
    for g, el in M["groups"].items(): w(f"   {g}, , {rng(el)}, 0")
    s = M["SUP"]
    w("\n*CONSTRAINT\n; NODE_LIST, CONST(Dx,Dy,Dz,Rx,Ry,Rz), GROUP")
    w(f"   {' '.join(map(str, s[:NG]))}, 101000, ")
    w(f"   {' '.join(map(str, s[NG:]))}, 001000, ")
    w(f"   {' '.join(map(str, M['STOP']))}, 010000, ")
    w("; elastomer 60x300x300: Dz semua; Dx di ujung kiri; Dy oleh lateral stopper (elastomer 36x200x200) di tengah bay 3, kedua ujung\n")
    w("*RIGIDLINK\n; iNO, MASTER_NODE, DOF, S_NODE_LIST, GROUP")
    for i, (m, sl) in enumerate(M["RL"].items(), 1): w(f"   {i}, {m}, 111111, {' '.join(map(str, sl))}, ")
    w("\n*STLDCASE\n; LCNAME, LCTYPE, DESC")
    for x in C: w(f"   {x.name:10s}, {x.typ}, {x.desc.replace(',', ' -')}")
    w("")
    nel = len(M["elems"])
    for x in C:
        w(f"*USE-STLD, {x.name}")
        if x.sw: w(f"*SELFWEIGHT, {x.sw[0]}, {x.sw[1]}, {x.sw[2]}, ")
        if x.nl:
            w("*CONLOAD\n; NODE_LIST, FX, FY, FZ, MX, MY, MZ, GROUP")
            for n, (fx, fy, fz) in sorted(x.nl.items()):
                if abs(fx) + abs(fy) + abs(fz) > 1e-9: w(f"   {n}, {fx:.4f}, {fy:.4f}, {fz:.4f}, 0, 0, 0, ")
        if x.bl:
            w("*BEAMLOAD\n; ELEM_LIST, CMD, TYPE, DIR, bPROJ, [ECCEN], D1, P1, D2, P2, D3, P3, D4, P4, GROUP")
            for e, d, q in x.bl: w(f"   {e}, BEAM, UNILOAD, {d}, NO, NO, LZ, 0, 0, NO, 0, {q:.4f}, 1, {q:.4f}, 0, 0, 0, 0, ")
        if x.temp is not None: w(f"*ELTEMPER\n; ELEM_LIST, TEMPER, GROUP\n   1to{nel}, {x.temp}, ")
        w("")
    w("*LOADCOMB\n; NAME=NAME, KIND, ACTIVE, bES, iTYPE, DESC, iSERV-TYPE, nLCOMTYPE")
    for n, a, t in CB:
        w(f"   NAME={n}, STEEL, {a}, 0, 0, {'Tahap pengecoran (AASHTO 3.4.2.1)' if nk else 'SNI 1725-2016 Tabel 1'}, 0, 0")
        for i in range(0, len(t), 5): w("        " + ", ".join(f"ST, {a_}, {f_}" for a_, f_ in t[i:i + 5]))
    w("\n*ENDDATA")
    fn = fname or f"{key}_DELIMA.mct"
    with open(fn, "w", newline="\r\n") as f: f.write("\n".join(o) + "\n")
    # rekap
    def L_(e):
        a, b = M["elems"][e - 1][4]; return math.dist(M["nodes"][a], M["nodes"][b])
    A = {i + 1: s[3] * s[4] + (s[2] - s[4] - s[7]) * s[5] + s[6] * s[7] for i, s in enumerate(c["SEG"])}
    A.update({S_L120: (0.12 + 0.112) * 0.008, S_L60: (0.06 + 0.054) * 0.006, S_2L120: 2 * (0.12 + 0.112) * 0.008, S_2L60: 2 * (0.06 + 0.054) * 0.006})
    Wst = sum(A[p] * L_(e) * GS for e, k, mt, p, ns in M["elems"] if k == "BEAM")
    print(f"{fn}: simpul {len(M['nodes'])}, batang {sum(e[1]=='BEAM' for e in M['elems'])}, pelat {len(M['EP'])}, "
          f"rigid master {len(M['RL'])}, kasus {len(C)}, kombinasi {len(CB)}, EWS {q_ews:.2f} kN/m")
    print(f"   berat baja (selfweight) {Wst:.1f} kN")
    for x in C:
        F = [sum(v[i] for v in x.nl.values()) for i in range(3)]
        for e, d, q in x.bl: F["XYZ".index(d[1])] += q * L_(e)
        print(f"   {x.name:10s} FX {F[0]:9.1f} FY {F[1]:9.1f} FZ {F[2]:9.1f}" + ("  +selfweight" if x.sw else ""))
    return M

if __name__ == "__main__":
    for k in ("A30", "A20"): write(k)
    # ---- SOLUSI
    CFG["A20"]["DOUBLE_MID_END"] = True          # bay lateral stopper A20: 2L120x120x8 + 2L60x60x6 (seperti A30)
    for k in ("A30", "A20"):
        write(k, dgn=True, fname=f"{k}_DELIMA_SOLUSI.mct", tag=" - SOLUSI (Fy JIS + stopper 2L)")
        write(k, nk=True, dgn=True, fname=f"{k}_DELIMA_KONSTRUKSI.mct", tag=" - TAHAP PENGECORAN (BAJA SAJA)")
