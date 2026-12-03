# -*- coding: utf-8 -*-
"""
Generator MCT MIDAS Civil (format 8.7.5, sama dengan jembatan_a80) -
Jembatan Girder Baja Komposit B30 Kohong KM.13, Kelas B, jalan hauling.
Sumber gambar: WSC-APP_B30_KHOHONG.  Satuan: kN, m.
Jalankan:  python gen_b30_mct.py   ->  B30_Kohong.mct  (jalankan di MODEL KOSONG)
"""

# ================================================================ GEOMETRI (dari gambar)
L = 30.0                      # bentang CL perletakan; girder 30.6 m
OVH = 0.3                     # ujung girder di luar CL perletakan
GY = [0.0, 1.8, 3.6, 5.4]     # 4 girder @1800 (Section A1/B1/C1)
H_G = 1.9                     # WB1900x350/600x14x20/28
ZC_G = None                   # dihitung dari penampang
CAMBER = 0.050                # Diagram Chamber: 50 mm parabolik
T_SLAB = 0.30                 # lantai beton fc'30 tebal 300 di tepi
CROSSFALL = 0.03              # -3% dari as
Y_DECK = (-0.8, 6.2)          # lebar lantai 7000
Y_CW = (-0.3, 5.7)            # jalur 6000 antar barier
Y_CROWN = 2.7
Y_BARRIER = (-0.55, 5.95)
DIA_X = [0.0, 6.0, 12.0, 18.0, 24.0, 30.0]       # A1 (ujung) & C1 @6000
DIA_ZT, DIA_ZB = -0.15, -1.75                     # batang atas/bawah diafragma dari sisi atas girder
WALK_X = [0.0, 1.0] + [3.0 + 2 * i for i in range(13)] + [29.0, 30.0]   # bracket B1 @2000
WALK_Y = (-1.0, -2.0)         # tepi dalam / luar lantai walkway (1000)
WALK_ZS = -1.565              # titik strut pada web G1

XS = [-OVH] + [float(i) for i in range(int(L) + 1)] + [L + OVH]
YD = sorted({Y_DECK[0], Y_BARRIER[0], Y_CW[0], 0.0, 0.2, 0.9, 1.8, 2.7, 3.6,
             4.5, 5.2, 5.4, Y_CW[1], Y_BARRIER[1], Y_DECK[1]})

def zc(x):
    return CAMBER * (1.0 - (2.0 * x / L - 1.0) ** 2)

# titik berat girder dari sisi atas (node girder di titik berat, CC)
_b = [(0.35 * 0.020, 0.010), (1.852 * 0.014, 0.020 + 0.926), (0.6 * 0.028, 1.9 - 0.014)]
YG = sum(a * y for a, y in _b) / sum(a for a, _ in _b)       # ~1.11 m dari atas

# ================================================================ BEBAN SNI 1725:2016
GC = 25.0
Q_SLAB = T_SLAB * GC
Q_BONDECK = 0.004 * 78.5
W_BARRIER = 0.45 * GC         # barier 1310 x 500, luas ~0.45 m2
W_WALK = 0.55                 # checkered 4 mm + handrail 4 pipa 2" + fence (U100/L70 = selfweight)
Q_ASPAL = 0.05 * 22.0
Q_HUJAN = 0.05 * 9.8
Q_BTR = 9.0                   # L <= 30 m
P_BGT = 49.0 * 1.4            # FBD 0.4
DLA_T = 0.3
TRUCK = [(0.0, 50.0), (5.0, 225.0), (9.0, 225.0)]
GAUGE = 1.75
Q_TP = 5.0
F_TB = 2 * 0.25 * 500.0       # 2 lajur x 25% truk
H_TB = 1.8 + T_SLAB / 2
P_EWS = 2.4
D_EWS = H_G + T_SLAB + 1.31
W_EWL = 1.46
CS_EQ = 0.32                  # ASUMSI Csm/R -> ganti dg data situs (SNI 2833)
DT_UN = 12.5                  # 27.5 C -> 15 / 40 C

# ================================================================ MODEL
nodes, elems, groups, rlinks = {}, [], {}, []
def node(x, y, z):
    n = len(nodes) + 1; nodes[n] = (x, y, z); return n
def elem(kind, mat, prop, ns, grp):
    e = len(elems) + 1; elems.append((e, kind, mat, prop, ns))
    groups.setdefault(grp, []).append(e); return e
def link(m, s): rlinks.append((m, s))

# girder di titik berat penampang
G = {(g, k): node(x, y, zc(x) - YG) for g, y in enumerate(GY) for k, x in enumerate(XS)}
# pelat lantai di bidang tengah
D = {(j, k): node(x, y, zc(x) + T_SLAB / 2) for j, y in enumerate(YD) for k, x in enumerate(XS)}
for g, y in enumerate(GY):
    for k in range(len(XS)):
        link(G[g, k], D[YD.index(y), k])            # aksi komposit (stud M25.4x200)

E_GIRDER = {g: [elem("BEAM", 1, 1, (G[g, k], G[g, k + 1]), "GIRDER") for k in range(len(XS) - 1)] for g in range(4)}
E_PLATE = {(j, k): elem("PLATE", 3, 1, (D[j, k], D[j, k + 1], D[j + 1, k + 1], D[j + 1, k]), "LANTAI")
           for j in range(len(YD) - 1) for k in range(len(XS) - 1)}

for x in DIA_X:                                       # diafragma V 2L120x120x11
    k = XS.index(x); z0 = zc(x)
    T = [node(x, y, z0 + DIA_ZT) for y in GY]; B = [node(x, y, z0 + DIA_ZB) for y in GY]
    for g in range(4):
        link(G[g, k], T[g]); link(G[g, k], B[g])
    grp = "DIAFRAGMA-A1" if x in (0.0, L) else "DIAFRAGMA-C1"
    for g in range(3):
        m = node(x, (GY[g] + GY[g + 1]) / 2, z0 + DIA_ZB)
        elem("BEAM", 2, 2, (T[g], T[g + 1]), grp)
        elem("BEAM", 2, 2, (B[g], m), grp); elem("BEAM", 2, 2, (m, B[g + 1]), grp)
        elem("BEAM", 2, 2, (T[g], m), grp); elem("BEAM", 2, 2, (T[g + 1], m), grp)

SUP_FIX, SUP_MOV, SUPM = [], [], {}                             # elastomer 600x350x45 di bawah flens bawah
for x, lst in ((0.0, SUP_FIX), (L, SUP_MOV)):
    k = XS.index(x)
    for g in range(4):
        b = node(x, GY[g], zc(x) - H_G)
        SUPM[G[g, k]] = b                             # titik perletakan = master rigid link
        lst.append(b)

WN, E_WLONG = {}, []                                  # walkway kiri (G1)
for x in WALK_X:
    k = XS.index(x); z0 = zc(x)
    nt = node(x, 0.0, z0)                             # pangkal bracket di sisi atas G1
    n1 = node(x, WALK_Y[0], z0); n2 = node(x, WALK_Y[1], z0)
    ns = node(x, 0.0, z0 + WALK_ZS)
    npst = node(x, WALK_Y[0], z0 + WALK_ZS * (1 - abs(WALK_Y[0]) / abs(WALK_Y[1])))
    link(G[0, k], nt); link(G[0, k], ns)
    elem("BEAM", 2, 3, (nt, n1), "WALKWAY-BRACKET"); elem("BEAM", 2, 3, (n1, n2), "WALKWAY-BRACKET")
    elem("BEAM", 2, 4, (ns, npst), "WALKWAY-BRACKET"); elem("BEAM", 2, 4, (npst, n2), "WALKWAY-BRACKET")
    elem("BEAM", 2, 4, (n1, npst), "WALKWAY-BRACKET")
    WN[x] = (n1, n2)
for i in range(len(WALK_X) - 1):
    a, b = WN[WALK_X[i]], WN[WALK_X[i + 1]]
    E_WLONG += [elem("BEAM", 2, 6, (a[0], b[0]), "WALKWAY-FRAME"), elem("BEAM", 2, 6, (a[1], b[1]), "WALKWAY-FRAME")]
    elem("BEAM", 2, 7, (a[i % 2], b[1 - i % 2]), "WALKWAY-FRAME")

# ================================================================ UTIL BEBAN
def x_trib(k):
    lo = (XS[k - 1] + XS[k]) / 2 if k else XS[0]
    hi = (XS[k] + XS[k + 1]) / 2 if k < len(XS) - 1 else XS[-1]
    return hi - lo
def y_trib(j, y0, y1):
    lo = (YD[j - 1] + YD[j]) / 2 if j else YD[0]
    hi = (YD[j] + YD[j + 1]) / 2 if j < len(YD) - 1 else YD[-1]
    return max(0.0, min(hi, y1) - max(lo, y0))
def ycen(j): return (YD[j] + YD[j + 1]) / 2
def in_cw(j): return Y_CW[0] - 1e-9 <= ycen(j) <= Y_CW[1] + 1e-9
def crown_t(j): return CROSSFALL * (3.0 - abs(ycen(j) - Y_CROWN)) if in_cw(j) else 0.0
def area(j, k): return (YD[j + 1] - YD[j]) * (XS[k + 1] - XS[k])
KLEN = (L + 2 * OVH) / (WALK_X[-1] - WALK_X[0])

class Case:
    def __init__(s, name, typ, desc):
        s.name, s.typ, s.desc = name, typ, desc
        s.sw, s.nl, s.bl, s.temp = None, {}, [], None
    def add(s, n, f):                                    # f = (fx, fy, fz)
        o = s.nl.get(n, (0.0, 0.0, 0.0)); s.nl[n] = tuple(a + b for a, b in zip(o, f))
    def area(s, jk, p, d):                               # tekanan merata pelat -> 4 node
        j, k = jk; f = p * area(j, k) / 4
        v = (f if d == 0 else 0, f if d == 1 else 0, f if d == 2 else 0)
        for n in (D[j, k], D[j, k + 1], D[j + 1, k + 1], D[j + 1, k]):
            s.add(n, v)
    def wheel(s, x, y, P):
        k = max(i for i in range(len(XS) - 1) if XS[i] <= x)
        j = max(i for i in range(len(YD) - 1) if YD[i] <= y)
        u = (x - XS[k]) / (XS[k + 1] - XS[k]); v = (y - YD[j]) / (YD[j + 1] - YD[j])
        for dj, dk, w in ((0, 0, (1 - u) * (1 - v)), (0, 1, u * (1 - v)), (1, 1, u * v), (1, 0, (1 - u) * v)):
            if w > 1e-9: s.add(D[j + dj, k + dk], (0, 0, P * w))
    def truck(s, x0, yc, rev=False, fac=1.0):
        for dx, P in TRUCK:
            x = x0 - dx if rev else x0 + dx
            for yw in (yc - GAUGE / 2, yc + GAUGE / 2):
                s.wheel(x, yw, -P / 2 * (1 + DLA_T) * fac)

C = []
def case(*a): c = Case(*a); C.append(c); return c

# --- beban mati
def dead(c, fac, d):
    """d: 0=X 1=Y 2=Z(bawah). fac: koefisien (1 utk gravitasi, Cs utk gempa)"""
    sgn = -1 if d == 2 else 1
    for jk, e in E_PLATE.items():
        c.area(jk, sgn * fac * (Q_SLAB + GC * crown_t(jk[0])), d)
    for yb in Y_BARRIER:
        j = YD.index(yb)
        for k in range(len(XS)):
            c.add(D[j, k], tuple(sgn * fac * W_BARRIER * x_trib(k) if i == d else 0 for i in range(3)))
ms_s = case("MS-BAJA", "D", "Berat sendiri baja SM490 SS400 + bondeck 4 mm + walkway - gamma 1.1")
ms_s.sw = (0, 0, -1)
for jk in E_PLATE: ms_s.area(jk, -Q_BONDECK, 2)
ms_s.bl = [(e, "GZ", -W_WALK / 2 * KLEN) for e in E_WLONG]
ms_c = case("MS-BETON", "D", "Pelat beton 300 mm + crown 3% + barier - gamma 1.3"); dead(ms_c, 1.0, 2)
ma = case("MA", "D", "Aspal 50 mm + genangan air 50 mm - gamma 2.0")
for jk in E_PLATE:
    if in_cw(jk[0]): ma.area(jk, -(Q_ASPAL + Q_HUJAN), 2)

# --- lalu lintas
def td(name, left, x_bgt, desc):
    c = case(name, "L", desc)
    z100, z50 = ((Y_CW[0], Y_CW[1] - 0.5), (Y_CW[1] - 0.5, Y_CW[1])) if left else \
                ((Y_CW[0] + 0.5, Y_CW[1]), (Y_CW[0], Y_CW[0] + 0.5))
    for jk in E_PLATE:
        yc = ycen(jk[0])
        if z100[0] <= yc <= z100[1]: c.area(jk, -Q_BTR, 2)
        elif z50[0] <= yc <= z50[1]: c.area(jk, -0.5 * Q_BTR, 2)
    k = XS.index(x_bgt)
    for j in range(len(YD)):
        f = P_BGT * (y_trib(j, *z100) + 0.5 * y_trib(j, *z50))
        if f > 1e-9: c.add(D[j, k], (0, 0, -f))
td("TD-M1", True, 15.0, "BTR 9 kPa + BGT 68.6 kN/m di L/2 - 100% sisi kiri")
td("TD-M2", False, 15.0, "BTR 9 kPa + BGT 68.6 kN/m di L/2 - 100% sisi kanan")
td("TD-V", True, 1.0, "BTR 9 kPa + BGT 68.6 kN/m dekat tumpuan - geser")
x1 = 15.0 - 5.65
c = case("TT-M", "L", "2 truk T 500 kN FBD 0.3 - momen maks"); c.truck(x1, 1.2); c.truck(x1, 4.2)
c = case("TT-V", "L", "2 truk T 500 kN FBD 0.3 - geser maks"); c.truck(10.0, 1.2, True); c.truck(10.0, 4.2, True)
c = case("TT-E", "L", "1 truk T eksentris x 1.2 - girder tepi"); c.truck(x1, Y_CW[0] + 0.6 + GAUGE / 2, fac=1.2)
tb = case("TB", "L", "Gaya rem 250 kN - 1.8 m di atas lantai")
A_cw = sum(area(*jk) for jk in E_PLATE if in_cw(jk[0]))
for jk in E_PLATE:
    if in_cw(jk[0]): tb.area(jk, F_TB / A_cw, 0)
for x, s in ((0.0, 1), (L, -1)):
    k = XS.index(x)
    for j in range(len(YD)):
        t = y_trib(j, *Y_CW)
        if t > 1e-9: tb.add(D[j, k], (0, 0, s * F_TB * H_TB / L * t / (Y_CW[1] - Y_CW[0])))
tp = case("TP", "L", "Pejalan kaki 5 kPa pada walkway 1.0 m")
tp.bl = [(e, "GZ", -Q_TP * 0.5 * KLEN) for e in E_WLONG]

# --- angin
q_ews = max(P_EWS * D_EWS, 4.4)
c_ewl = W_EWL * (1.8 + T_SLAB + YG) / (GY[-1] - GY[0])
case("EWS-KIRI", "W", "Angin struktur 2.4 kPa x 3.51 m dari kiri").bl = [(e, "GY", q_ews) for e in E_GIRDER[0]]
case("EWS-KANAN", "W", "Angin struktur 2.4 kPa x 3.51 m dari kanan").bl = [(e, "GY", -q_ews) for e in E_GIRDER[3]]
case("EWL-KIRI", "W", "Angin kendaraan 1.46 kN/m dari kiri").bl = \
    [(e, "GY", W_EWL) for e in E_GIRDER[0]] + [(e, "GZ", c_ewl) for e in E_GIRDER[0]] + [(e, "GZ", -c_ewl) for e in E_GIRDER[3]]
case("EWL-KANAN", "W", "Angin kendaraan 1.46 kN/m dari kanan").bl = \
    [(e, "GY", -W_EWL) for e in E_GIRDER[3]] + [(e, "GZ", c_ewl) for e in E_GIRDER[3]] + [(e, "GZ", -c_ewl) for e in E_GIRDER[0]]

# --- gempa: Cs x (MS + aspal)
for name, d in (("EQX", 0), ("EQY", 1)):
    c = case(name, "E", f"Gempa statik ekivalen Cs {CS_EQ} x (MS+MA aspal) - SNI 2833-2016 ASUMSI")
    c.sw = tuple(CS_EQ if i == d else 0 for i in range(3))
    dead(c, CS_EQ, d)
    for jk in E_PLATE:
        c.area(jk, CS_EQ * (Q_BONDECK + (Q_ASPAL if in_cw(jk[0]) else 0)), d)
    c.bl = [(e, "GX" if d == 0 else "GY", CS_EQ * W_WALK / 2 * KLEN) for e in E_WLONG]

# --- suhu
case("EUN-NAIK", "T", f"Suhu seragam naik {DT_UN} C").temp = DT_UN
case("EUN-TURUN", "T", f"Suhu seragam turun -{DT_UN} C").temp = -DT_UN

# ================================================================ TULIS MCT
def rng(ids):
    ids = sorted(ids); out = []; i = 0
    while i < len(ids):
        j = i
        while j + 1 < len(ids) and ids[j + 1] == ids[j] + 1: j += 1
        out.append(f"{ids[i]}to{ids[j]}" if j > i else str(ids[i])); i = j + 1
    return " ".join(out)

o = []; w = o.append
w("; ====================================================================")
w("; JEMBATAN GIRDER BAJA KOMPOSIT B30 KOHONG KM.13 - KELAS B (JALAN HAULING)")
w("; Bentang 30.0 m CL perletakan | 4 girder WB1900x350/600x14x20/28 @1800 SM490YA")
w("; Diafragma V 2L120x120x11 SS400 @6000 | walkway kiri 1.0 m | lantai fc'30 t=300")
w("; Camber 50 mm | crossfall 3% | SNI 1725-2016 / SNI 2833-2016")
w("; JALANKAN DI MODEL KOSONG (File > New Project) -> Tools > MCT Command Shell")
w("; ====================================================================\n")
w("*VERSION\n   8.7.5\n")
w("*UNIT\n; FORCE, LENGTH, HEAT, TEMPER\n   KN, M, BTU, C\n")
w("*PROJINFO\n   PROJECT=Jembatan Girder B30 Kohong KM.13 - bentang 30 m Kelas B\n   CLIENT=PT. Maruwai Coal\n")
w("*STRUCTYPE\n; iSTYP, iMASS, iSMAS, bMASSOFFSET, bSELFWEIGHT, GRAV, TEMPER, bALIGNBEAM, bALIGNSLAB, bROTRIGID\n     0, 1, 1, NO, YES, 9.806, 0, NO, NO, NO\n")
w("*MATERIAL\n; iMAT, TYPE, MNAME, SPHEAT, HEATCO, PLAST, TUNIT, bMASS, DAMPRATIO, [DATA1]")
w("; ELAST kN/m2, POISN, THERMAL, DEN kN/m3, MASS kN/m3/g")
w("    1, STEEL, SM490YA , 0, 0, , C, NO, 0.02, 2, 2.0000e+008, 0.3, 1.2000e-005, 76.98, 7.85")
w("    2, STEEL, SS400   , 0, 0, , C, NO, 0.02, 2, 2.0000e+008, 0.3, 1.2000e-005, 76.98, 7.85")
w("; beton fc'30: E = 4700 akar(30) = 25743 MPa; berat diinput di MS-BETON (DEN=0)")
w("    3, CONC , FC30    , 0, 0, , C, NO, 0.05, 2, 2.5743e+007, 0.2, 1.0000e-005, 0, 2.549")
w("")
w("*SECTION\n; iSEC, TYPE, SNAME, [OFFSET], bSD, bWE, SHAPE, [DATA]")
w("   1, DBUSER    , WB1900x350/600    , CC, 0, 0, 0, 0, 0, 0, YES, NO, H  , 2, 1.9, 0.35, 0.014, 0.020, 0.6, 0.028, 0, 0, 0, 0")
w("   2, DBUSER    , 2L120x120x11      , CC, 0, 0, 0, 0, 0, 0, YES, NO, 2L , 2, 0.12, 0.12, 0.011, 0.011, 0.012, 0, 0, 0, 0, 0")
w("   3, DBUSER    , 2U100x50x5x7.5    , CC, 0, 0, 0, 0, 0, 0, YES, NO, 2C , 2, 0.10, 0.05, 0.005, 0.0075, 0.012, 0, 0, 0, 0, 0")
w("   4, DBUSER    , 2L75x75x9         , CC, 0, 0, 0, 0, 0, 0, YES, NO, 2L , 2, 0.075, 0.075, 0.009, 0.009, 0.012, 0, 0, 0, 0, 0")
w("   6, DBUSER    , U100x50x5x7.5     , CC, 0, 0, 0, 0, 0, 0, YES, NO, C  , 2, 0.10, 0.05, 0.005, 0.0075, 0.05, 0.0075, 0, 0, 0, 0")
w("   7, DBUSER    , L70x70x6          , CC, 0, 0, 0, 0, 0, 0, YES, NO, L  , 2, 0.07, 0.07, 0.006, 0.006, 0, 0, 0, 0, 0, 0\n")
w("*THICKNESS\n; iTHK, TYPE, bSAME, THIK-IN, THIK-OUT, bOFFSET, OFFTYPE, VALUE")
w(f"    1, VALUE, YES, {T_SLAB}, 0,  NO, 0, 0\n")
w(f"*NODE\n; iNO, X, Y, Z        ({len(nodes)} simpul; girder di titik berat, {YG:.4f} m di bawah sisi atas)")
for n, (x, y, z) in nodes.items(): w(f"   {n}, {x:.4f}, {y:.4f}, {z:.5f}")
w("\n*ELEMENT\n; iEL, TYPE, iMAT, iPRO, iN1, iN2, ANGLE, iSUB")
for e, kind, mat, prop, ns in elems:
    if kind == "BEAM": w(f"   {e}, BEAM  , {mat}, {prop}, {ns[0]}, {ns[1]}, 0, 0")
w("\n*ELEMENT\n; iEL, TYPE, iMAT, iPRO, iN1, iN2, iN3, iN4, iSUB, iWID, LCAXIS")
for e, kind, mat, prop, ns in elems:
    if kind == "PLATE": w(f"   {e}, PLATE , {mat}, {prop}, {ns[0]}, {ns[1]}, {ns[2]}, {ns[3]}, 1, 0, 0")
w("\n*GROUP\n; NAME, NODE_LIST, ELEM_LIST, PLANE_TYPE")
for g, el in groups.items(): w(f"   {g}, , {rng(el)}, 0")
w("\n*CONSTRAINT\n; NODE_LIST, CONST(Dx,Dy,Dz,Rx,Ry,Rz), GROUP")
w(f"   {' '.join(map(str, SUP_FIX))}, 111000, ")
w(f"   {' '.join(map(str, SUP_MOV))}, 011000, ")
w("; x=0 FIXED (Detail 1) | x=30 MOVED (Detail Anchor) + lateral stopper EL45x600x350\n")
# di perletakan: node elastomer jadi master, node girder & node lain jadi slave
RL = [(SUPM.get(m, m), sl) for m, sl in rlinks] + [(b, g) for g, b in SUPM.items()]
w("*RIGIDLINK\n; iNO, MASTER_NODE, DOF, S_NODE_LIST, GROUP")
RLM = {}
for m, sl in RL: RLM.setdefault(m, []).append(sl)      # SATU baris per master (midas menimpa per master)
for i, (m, sl) in enumerate(RLM.items(), 1): w(f"   {i}, {m}, 111111, {' '.join(map(str, sl))}, ")
w("\n*STLDCASE\n; LCNAME, LCTYPE, DESC")
for c in C: w(f"   {c.name:9s}, {c.typ}, {c.desc}")
w("")
for c in C:
    w(f"*USE-STLD, {c.name}")
    if c.sw: w(f"*SELFWEIGHT, {c.sw[0]}, {c.sw[1]}, {c.sw[2]}, ")
    if c.nl:
        w("*CONLOAD\n; NODE_LIST, FX, FY, FZ, MX, MY, MZ, GROUP")
        for n, (fx, fy, fz) in sorted(c.nl.items()):
            if abs(fx) + abs(fy) + abs(fz) > 1e-9: w(f"   {n}, {fx:.4f}, {fy:.4f}, {fz:.4f}, 0, 0, 0, ")
    if c.bl:
        w("*BEAMLOAD\n; ELEM_LIST, CMD, TYPE, DIR, bPROJ, [ECCEN], D1, P1, D2, P2, D3, P3, D4, P4, GROUP")
        for e, d, q in c.bl: w(f"   {e}, BEAM, UNILOAD, {d}, NO, NO, LZ, 0, 0, NO, 0, {q:.4f}, 1, {q:.4f}, 0, 0, 0, 0, ")
    if c.temp is not None:
        w(f"*ELTEMPER\n; ELEM_LIST, TEMPER, GROUP\n   1to{len(elems)}, {c.temp}, ")
    w("")

# --- kombinasi SNI 1725-2016 Tabel 1 (tanpa envelope bersarang)
LL = ["TD-M1", "TD-M2", "TD-V", "TT-M", "TT-V", "TT-E"]
DLu = [("MS-BAJA", 1.1), ("MS-BETON", 1.3), ("MA", 2.0)]
DLs = [("MS-BAJA", 1), ("MS-BETON", 1), ("MA", 1)]
combs = []
TAG = {"-KIRI": " KR", "-KANAN": " KN"}
def cb(name, act, terms): combs.append((name, act, terms))
for ll in LL:
    cb(f"KUAT I {ll}", "STRENGTH", DLu + [(ll, 1.8), ("TB", 1.8), ("TP", 1.8), ("EUN-NAIK", 0.5)])
for ll in LL:
    cb(f"KUAT II {ll}", "STRENGTH", DLu + [(ll, 1.4), ("TB", 1.4), ("TP", 1.4), ("EUN-NAIK", 0.5)])
for s in ("-KIRI", "-KANAN"):
    cb(f"KUAT III{TAG[s]}", "STRENGTH", DLu + [(f"EWS{s}", 1.4), ("EUN-NAIK", 0.5)])
cb("KUAT III MIN", "STRENGTH", [("MS-BAJA", 0.9), ("MS-BETON", 0.75), ("MA", 0.7), ("EWS-KIRI", 1.4)])
cb("KUAT IV", "STRENGTH", DLu + [("EUN-NAIK", 0.5)])
for ll in LL:
    for s in ("-KIRI", "-KANAN"):
        cb(f"KUAT V {ll}{TAG[s]}", "STRENGTH", DLu + [(ll, 1.4), ("TB", 1.4), ("TP", 1.4), (f"EWS{s}", 0.4), (f"EWL{s}", 1.0), ("EUN-NAIK", 0.5)])
for ll in LL:
    cb(f"EKSTREM I-X {ll}", "STRENGTH", DLu + [(ll, 0.5), ("TB", 0.5), ("TP", 0.5), ("EQX", 1.0), ("EQY", 0.3)])
    cb(f"EKSTREM I-Y {ll}", "STRENGTH", DLu + [(ll, 0.5), ("TB", 0.5), ("TP", 0.5), ("EQX", 0.3), ("EQY", 1.0)])
for ll in LL:
    for s in ("-KIRI", "-KANAN"):
        cb(f"LAYAN I {ll}{TAG[s]}", "SERVICE", DLs + [(ll, 1), ("TB", 1), ("TP", 1), (f"EWS{s}", 0.3), (f"EWL{s}", 1), ("EUN-NAIK", 1.2)])
for ll in LL:
    cb(f"LAYAN II {ll}", "SERVICE", DLs + [(ll, 1.3), ("TB", 1.3), ("TP", 1.3), ("EUN-NAIK", 1.2)])
for ll in LL:
    cb(f"LENDUT {ll}", "SERVICE", [(ll, 1)])
w("*LOADCOMB\n; NAME=NAME, KIND, ACTIVE, bES, iTYPE, DESC, iSERV-TYPE, nLCOMTYPE")
for name, act, terms in combs:
    w(f"   NAME={name}, STEEL, {act}, 0, 0, SNI 1725-2016 Tabel 1, 0, 0")
    for i in range(0, len(terms), 5):
        w("        " + ", ".join(f"ST, {n}, {f}" for n, f in terms[i:i + 5]))
w("\n*ENDDATA")

with open("B30_Kohong.mct", "w", newline="\r\n") as f:
    f.write("\n".join(o) + "\n")
print(f"simpul {len(nodes)}, batang {sum(1 for e in elems if e[1]=='BEAM')}, pelat {len(E_PLATE)}, "
      f"rigid link {len(rlinks) + len(SUPM)}, kasus {len(C)}, kombinasi {len(combs)}, YG {YG:.4f}")
for c in C:
    F = [sum(v[i] for v in c.nl.values()) for i in range(3)]
    for e, d, q in c.bl:
        n1, n2 = next(x[4] for x in elems if x[0] == e)
        Lb = sum((a - b) ** 2 for a, b in zip(nodes[n1], nodes[n2])) ** 0.5
        F["XYZ".index(d[1])] += q * Lb
    print(f"  {c.name:9s} FX {F[0]:8.1f}  FY {F[1]:8.1f}  FZ {F[2]:8.1f}" + ("  +selfweight" if c.sw else ""))
