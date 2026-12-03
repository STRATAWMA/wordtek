# -*- coding: utf-8 -*-
"""
Generator MCT MIDAS Civil - Jembatan Girder Baja Komposit B30 Kohong KM.13
Sumber gambar: WSC-APP_B30_KHOHONG (PT. Widya Sapta Contractor)
Satuan: kN, m.  Jalankan:  python gen_b30_mct.py  ->  B30_Kohong.mct
"""

# ---------------------------------------------------------------- GEOMETRI
L = 30.0                      # bentang CL perletakan (girder total 30.6 m)
OVH = 0.3                     # overhang girder di luar CL perletakan
GY = [0.0, 1.8, 3.6, 5.4]     # 4 girder @1800
H_G = 1.9                     # tinggi girder WB1900
CAMBER = 0.050                # camber parabolik 50 mm di tengah bentang
T_SLAB = 0.30                 # tebal lantai beton (tepi), fc' 30 MPa
CROSSFALL = 0.03              # 3% dari as jembatan
Y_DECK = (-0.8, 6.2)          # lantai 7000 mm
Y_CW = (-0.3, 5.7)            # jalur lalu lintas 6000 mm (antar barier 500)
Y_CROWN = 2.7
Y_BARRIER = (-0.55, 5.95)     # as barier
DIA_X = [0.0, 6.0, 12.0, 18.0, 24.0, 30.0]       # A1 (ujung) & C1 (tengah)
DIA_ZT, DIA_ZB = -0.15, -1.75                     # elevasi batang atas/bawah diafragma
WALK_X = [0.0, 1.0] + [3.0 + 2 * i for i in range(13)] + [29.0, 30.0]  # bracket walkway (B1)
WALK_Y = (-1.0, -2.0)         # tepi dalam/luar walkway (lebar bersih 1000)
WALK_ZS = -1.565              # titik sokong (strut) pada web G1

XS = [-OVH] + [float(i) for i in range(int(L) + 1)] + [L + OVH]
YD = sorted(set([Y_DECK[0], Y_BARRIER[0], Y_CW[0], 0.0, 0.2, 0.9, 1.8, 2.7, 3.6,
                 4.5, 5.2, 5.4, Y_CW[1], Y_BARRIER[1], Y_DECK[1]]))

def zc(x):
    """camber parabolik (0 di perletakan, 50 mm di tengah)"""
    return CAMBER * (1.0 - (2.0 * x / L - 1.0) ** 2)

# ---------------------------------------------------------------- BEBAN (SNI 1725:2016)
GC = 25.0                     # berat isi beton bertulang kN/m3
Q_SLAB = T_SLAB * GC          # 7.5 kPa
Q_BONDECK = 0.004 * 78.5      # bondeck t=4 mm
W_BARRIER = 0.45 * GC         # luas barier ~0.45 m2 (t=1310, b=500) -> kN/m
W_WALK = 0.55                 # checkered plate 4 mm + handrail 4xpipa 2" + tiang + fence, kN/m' (U100/L70 dari selfweight)
Q_ASPAL = 0.05 * 22.0         # overlay aspal 50 mm (MA)
Q_HUJAN = 0.05 * 9.8          # genangan air 50 mm (MA)
Q_BTR = 9.0                   # L<=30 m -> q = 9.0 kPa
P_BGT = 49.0 * 1.4            # BGT x (1+FBD 0.4)
DLA_T = 0.3                   # FBD truk
TRUCK = [(0.0, 50.0), (5.0, 225.0), (9.0, 225.0)]  # gandar truk T (jarak 5 m & 4 m)
GAUGE = 1.75
Q_TP = 5.0                    # pejalan kaki kPa
F_TB = 2 * 0.25 * 500.0       # rem: 25% berat truk x 2 lajur = 250 kN
H_TB = 1.8 + T_SLAB / 2       # lengan rem dari bidang tengah pelat
P_EWS = 2.4                   # PB balok 0.0024 MPa, VDZ=VB (Z<=10 m)
D_EWS = H_G + T_SLAB + 1.31   # tinggi terekspos (girder+pelat+barier masif)
W_EWL = 1.46                  # angin pada kendaraan, 1.8 m di atas lantai
CS_EQ = 0.32                  # Csm/R asumsi (SNI 2833: SDS~0.32, R=1.0) -> CEK DATA SITUS
DT_UN = 12.5                  # EUn: 27.5 -> 15/40 C (lantai beton di atas gelagar baja)

# ---------------------------------------------------------------- PEMBANGUN
nodes, elems, rigid = {}, [], {}
nid = [0]
def node(x, y, z):
    nid[0] += 1
    nodes[nid[0]] = (x, y, z)
    return nid[0]
eid = [0]
groups = {}
def elem(kind, mat, prop, ns, grp, extra=None):
    eid[0] += 1
    elems.append((eid[0], kind, mat, prop, ns, extra))
    groups.setdefault(grp, []).append(eid[0])
    return eid[0]

# girder (node di sisi atas flens atas; offset penampang CT)
G = {}
for g, y in enumerate(GY):
    for k, x in enumerate(XS):
        G[g, k] = node(x, y, zc(x))
# lantai (bidang tengah pelat)
D = {}
for j, y in enumerate(YD):
    for k, x in enumerate(XS):
        D[j, k] = node(x, y, zc(x) + T_SLAB / 2)
for g, y in enumerate(GY):
    j = YD.index(y)
    for k in range(len(XS)):
        rigid.setdefault(G[g, k], []).append(D[j, k])

E_GIRDER = []
for g in range(4):
    for k in range(len(XS) - 1):
        E_GIRDER.append(elem("BEAM", 1, 1, (G[g, k], G[g, k + 1]), "GIRDER", g))
E_PLATE = {}
for j in range(len(YD) - 1):
    for k in range(len(XS) - 1):
        E_PLATE[j, k] = elem("PLATE", 3, 1, (D[j, k], D[j, k + 1], D[j + 1, k + 1], D[j + 1, k]), "DECK")

# diafragma tipe V (2L120x120x11)
for x in DIA_X:
    k = XS.index(x); z0 = zc(x)
    T, B = [], []
    for g in range(4):
        T.append(node(x, GY[g], z0 + DIA_ZT)); B.append(node(x, GY[g], z0 + DIA_ZB))
        rigid[G[g, k]] += [T[-1], B[-1]]
    grp = "DIAF_A1" if x in (0.0, L) else "DIAF_C1"
    for g in range(3):
        m = node(x, (GY[g] + GY[g + 1]) / 2, z0 + DIA_ZB)
        elem("BEAM", 2, 2, (T[g], T[g + 1]), grp)
        elem("BEAM", 2, 2, (B[g], m), grp); elem("BEAM", 2, 2, (m, B[g + 1]), grp)
        elem("BEAM", 2, 2, (T[g], m), grp); elem("BEAM", 2, 2, (T[g + 1], m), grp)

# perletakan: kolom kaku (bearing stiffener) ke titik elastomer 600x350x45
SUP_FIX, SUP_MOV = [], []
for x, lst in ((0.0, SUP_FIX), (L, SUP_MOV)):
    k = XS.index(x)
    for g in range(4):
        b = node(x, GY[g], zc(x) - H_G)
        rigid[G[g, k]].append(b)
        lst.append(b)

# bracket walkway sisi kiri (G1): 2U100x50x5x7.5 + strut/post 2L75x75x9
E_WALK = {}
WN = {}
for x in WALK_X:
    k = XS.index(x); z0 = zc(x)
    n1 = node(x, WALK_Y[0], z0); n2 = node(x, WALK_Y[1], z0)
    ns = node(x, 0.0, z0 + WALK_ZS)
    zp = z0 + WALK_ZS * (1 - abs(WALK_Y[0]) / abs(WALK_Y[1]))
    npst = node(x, WALK_Y[0], zp)
    rigid[G[0, k]].append(ns)
    elem("BEAM", 2, 3, (G[0, k], n1), "WALKWAY")
    E_WALK[x] = elem("BEAM", 2, 3, (n1, n2), "WALKWAY")
    elem("BEAM", 2, 4, (ns, npst), "WALKWAY"); elem("BEAM", 2, 4, (npst, n2), "WALKWAY")
    elem("BEAM", 2, 4, (n1, npst), "WALKWAY")
    WN[x] = (n1, n2)
# rangka lantai walkway: U100x50x5x7.5 memanjang (2 garis) + diagonal L70x70x6 zig-zag
E_WLONG = []
for i in range(len(WALK_X) - 1):
    a, b = WN[WALK_X[i]], WN[WALK_X[i + 1]]
    E_WLONG.append(elem("BEAM", 2, 8, (a[0], b[0]), "WALKWAY"))
    E_WLONG.append(elem("BEAM", 2, 8, (a[1], b[1]), "WALKWAY"))
    elem("BEAM", 2, 7, (a[i % 2], b[1 - i % 2]), "WALKWAY")

# sambungan kaku girder-lantai/diafragma/strut: batang kaku vertikal (pengganti rigid link)
for m, sl in rigid.items():
    up = sorted([n for n in sl if nodes[n][2] > nodes[m][2]], key=lambda n: nodes[n][2])
    dn = sorted([n for n in sl if nodes[n][2] < nodes[m][2]], key=lambda n: -nodes[n][2])
    for seq in (up, dn):
        prev = m
        for n in seq:
            elem("BEAM", 4, 6, (prev, n), "RIGID")  # batang kaku (stiffener/elastomer)
            prev = n

# ---------------------------------------------------------------- UTIL BEBAN
KLEN = (L + 2 * OVH) / (WALK_X[-1] - WALK_X[0])   # walkway 30.6 m, rangka model 30 m
def walk_trib(x):
    i = WALK_X.index(x)
    a = WALK_X[i - 1] if i else -OVH
    b = WALK_X[i + 1] if i < len(WALK_X) - 1 else L + OVH
    lo = (a + x) / 2 if i else -OVH
    hi = (x + b) / 2 if i < len(WALK_X) - 1 else L + OVH
    return hi - lo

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
def crown_t(j):
    y = ycen(j)
    return CROSSFALL * (3.0 - abs(y - Y_CROWN)) if in_cw(j) else 0.0

def wheel(conload, x, y, P):
    """bagi beban roda ke 4 node lantai (bilinear)"""
    k = max(i for i in range(len(XS) - 1) if XS[i] <= x)
    j = max(i for i in range(len(YD) - 1) if YD[i] <= y)
    u = (x - XS[k]) / (XS[k + 1] - XS[k]); v = (y - YD[j]) / (YD[j + 1] - YD[j])
    for (dj, dk, w) in ((0, 0, (1 - u) * (1 - v)), (0, 1, u * (1 - v)),
                        (1, 1, u * v), (1, 0, (1 - u) * v)):
        if w > 1e-9:
            n = D[j + dj, k + dk]
            conload[n] = conload.get(n, 0.0) + P * w

def truck(conload, x_first, y_center, reverse=False, factor=1.0):
    for dx, P in TRUCK:
        x = x_first - dx if reverse else x_first + dx
        for yw in (y_center - GAUGE / 2, y_center + GAUGE / 2):
            wheel(conload, x, yw, -P / 2 * (1 + DLA_T) * factor)

# ---------------------------------------------------------------- TULIS MCT
o = []
w = o.append
w("; MIDAS Civil MCT - Jembatan Girder Baja Komposit B30 Kohong KM.13 (Kelas B, jalan hauling)")
w("; Bentang 30.0 m CL perletakan, 4 girder WB1900x350/600x14x20/28 @1800, lantai beton 300 mm fc'30")
w("; Beban & kombinasi: SNI 1725:2016, gempa SNI 2833:2016 (koef. statik ekivalen, ASUMSI)")
w("; File ini dibuat oleh gen_b30_mct.py - ubah parameter di sana lalu generate ulang")
w("")
w("*UNIT\n   KN, M, KJ, C\n")
w("*STRUCTYPE\n; iSTYP, iMASS, iSMAS, bMASSOFFSET, bSELFWEIGHT, GRAV, TEMP, bALIGNBEAM, bALIGNSLAB, bROTRIGID")
w("   0, 1, 1, NO, YES, 9.806, 0, NO, NO, NO\n")
w("*MATERIAL\n; iMAT, TYPE, MNAME, SPHEAT, HEATCO, PLAST, TUNIT, bMASS, DAMPRATIO, 2, ELAST, POISN, THERMAL, DEN, MASS")
w("    1, STEEL, SM490YA, 0, 0, , C, NO, 0.02, 2, 2.0000e+008, 0.3, 1.2000e-005, 76.98, 7.85      ; girder utama (fy 355/365 MPa)")
w("    2, STEEL, SS400  , 0, 0, , C, NO, 0.02, 2, 2.0000e+008, 0.3, 1.2000e-005, 76.98, 7.85      ; profil diafragma & walkway (fy 245 MPa)")
w("    3, CONC , FC30   , 0, 0, , C, NO, 0.05, 2, 2.5743e+007, 0.2, 1.0000e-005, 0, 2.549          ; lantai fc'30 (berat diinput di MS_CON)")
w("    4, STEEL, DUMMY  , 0, 0, , C, NO, 0.02, 2, 2.0000e+011, 0.3, 1.2000e-005, 0, 0             ; batang kaku (pengganti rigid link)\n")
w("*SECTION\n; iSEC, TYPE, SNAME, [OFFSET], bSD, bWE, SHAPE, 2, D1..D10")
w("    1, DBUSER, WB1900x350/600, CT, 0, 0, 0, 0, 0, 0, YES, NO, H , 2, 1.9, 0.35, 0.014, 0.020, 0.6, 0.028, 0, 0, 0, 0")
w("    2, DBUSER, 2L120x120x11  , CC, 0, 0, 0, 0, 0, 0, YES, NO, 2L, 2, 0.12, 0.12, 0.011, 0.011, 0.012, 0, 0, 0, 0, 0")
w("    3, DBUSER, 2U100x50x5x7.5, CC, 0, 0, 0, 0, 0, 0, YES, NO, 2C, 2, 0.10, 0.05, 0.005, 0.0075, 0.012, 0, 0, 0, 0, 0")
w("    4, DBUSER, 2L75x75x9     , CC, 0, 0, 0, 0, 0, 0, YES, NO, 2L, 2, 0.075, 0.075, 0.009, 0.009, 0.012, 0, 0, 0, 0, 0")
w("    6, DBUSER, RIGID-LINK    , CC, 0, 0, 0, 0, 0, 0, YES, NO, SB, 2, 0.15, 0.15, 0, 0, 0, 0, 0, 0, 0, 0")
w("    7, DBUSER, L70x70x6      , CC, 0, 0, 0, 0, 0, 0, YES, NO, L , 2, 0.07, 0.07, 0.006, 0.006, 0, 0, 0, 0, 0, 0")
w("    8, DBUSER, U100x50x5x7.5 , CC, 0, 0, 0, 0, 0, 0, YES, NO, C , 2, 0.10, 0.05, 0.005, 0.0075, 0.05, 0.0075, 0, 0, 0, 0\n")
w("*THICKNESS\n; iTHK, TYPE, bSAME, THIK-IN, THIK-OUT, bOFFSET, OFFTYPE, VALUE")
w(f"    1, VALUE, YES, {T_SLAB}, 0, NO, 0, 0\n")
w("*NODE\n; iNO, X, Y, Z")
for n, (x, y, z) in nodes.items():
    w(f"   {n}, {x:.4f}, {y:.4f}, {z:.5f}")
w("")
w("*ELEMENT\n; iEL, TYPE, iMAT, iPRO, iN1, iN2, ANGLE, iSUB\n; iEL, TYPE, iMAT, iPRO, iN1, iN2, iN3, iN4, iSUB, iWID")
for e, kind, mat, prop, ns, _ in elems:
    if kind == "BEAM":
        w(f"   {e}, BEAM , {mat}, {prop}, {ns[0]}, {ns[1]}, 0, 0")
    else:
        w(f"   {e}, PLATE, {mat}, {prop}, {ns[0]}, {ns[1]}, {ns[2]}, {ns[3]}, 1, 0")
w("")
w("*GROUP\n; NAME, NODE_LIST, ELEM_LIST, PLANE_TYPE")
for gname, el in groups.items():
    w(f"   {gname}, , {' '.join(map(str, el))}, 0")
w("")
w("*CONSTRAINT\n; NODE_LIST, CONST(Dx,Dy,Dz,Rx,Ry,Rz), GROUP")
w(f"   {' '.join(map(str, SUP_FIX))}, 111000,     ; perletakan FIXED (x=0)")
w(f"   {' '.join(map(str, SUP_MOV))}, 011000,     ; perletakan MOVED (x=30) + lateral stopper\n")

# ---- load case
CASES = [
    ("MS_STL", "D", "Berat sendiri baja + bondeck + walkway (gamma 1.1)"),
    ("MS_CON", "D", "Pelat beton + crown 3% + barier (gamma 1.3)"),
    ("MA", "D", "Aspal 50 mm + genangan 50 mm (gamma 2.0)"),
    ("TD_M1", "L", "BTR 9 kPa + BGT 68.6 kN/m @L/2, 100% kiri"),
    ("TD_M2", "L", "BTR 9 kPa + BGT 68.6 kN/m @L/2, 100% kanan"),
    ("TD_V", "L", "BTR 9 kPa + BGT dekat tumpuan (geser)"),
    ("TT_M", "L", "2 truk T 500 kN (FBD 0.3) momen maks"),
    ("TT_V", "L", "2 truk T 500 kN (FBD 0.3) geser maks"),
    ("TT_E", "L", "1 truk T eksentris x m=1.2 (girder tepi)"),
    ("TB", "BRK", "Gaya rem 250 kN, 1.8 m di atas lantai"),
    ("TP", "L", "Pejalan kaki 5 kPa pada walkway"),
    ("EWS_PY", "W", "Angin struktur +Y (2.4 kPa)"),
    ("EWS_NY", "W", "Angin struktur -Y (2.4 kPa)"),
    ("EWL_PY", "WL", "Angin kendaraan +Y 1.46 kN/m"),
    ("EWL_NY", "WL", "Angin kendaraan -Y 1.46 kN/m"),
    ("EQ_X", "E", "Gempa statik ekivalen arah X"),
    ("EQ_Y", "E", "Gempa statik ekivalen arah Y"),
    ("EUN", "T", "Temperatur seragam +12.5 C"),
]
w("*STLDCASE\n; LCNAME, LCTYPE, DESC")
for n, t, d in CASES:
    w(f"   {n}, {t}, {d.replace(',', ' -')}")
w("")

def pres_block(items, direc):
    out = ["*PRESSURE\n; ELEM_LIST, CMD, ETYP, LTYP, DIR, VX, VY, VZ, bPROJ, PU, P1, P2, P3, P4, GROUP"]
    for e, p in items:
        if abs(p) > 1e-9:
            out.append(f"   {e}, PRES, PLATE, FACE, {direc}, 0, 0, 0, NO, {p:.4f}, 0, 0, 0, 0,")
    return "\n".join(out) + "\n"

def con_block(loads):
    out = ["*CONLOAD\n; NODE_LIST, FX, FY, FZ, MX, MY, MZ, GROUP"]
    for n, (fx, fy, fz) in loads.items():
        out.append(f"   {n}, {fx:.4f}, {fy:.4f}, {fz:.4f}, 0, 0, 0,")
    return "\n".join(out) + "\n"

def beam_block(items):
    out = ["*BEAMLOAD\n; ELEM_LIST, CMD, TYPE, DIR, bPROJ, [ECCEN], [VALUE], GROUP"]
    for e, d, q in items:
        out.append(f"   {e}, BEAM, UNILOAD, {d}, NO, NO, aDir[1], , , , 0, {q:.4f}, 1, {q:.4f}, 0, 0, 0, 0, , NO, 0, 0, NO,")
    return "\n".join(out) + "\n"

def begin(case): w(f"*USE-STLD, {case}\n")

def dl_parts():
    """beban mati per pelat (kPa), barier (kN/node), walkway (kN/m pada bracket)"""
    slab = {e: Q_SLAB + GC * crown_t(j) for (j, k), e in E_PLATE.items()}
    ma_asp = {e: (Q_ASPAL if in_cw(j) else 0.0) for (j, k), e in E_PLATE.items()}
    bar = {}
    for yb in Y_BARRIER:
        j = YD.index(yb)
        for k in range(len(XS)):
            bar[D[j, k]] = W_BARRIER * x_trib(k)
    walk = {e: W_WALK / 2 * KLEN for e in E_WLONG}
    return slab, ma_asp, bar, walk

slab, ma_asp, bar, walk = dl_parts()

# MS_STL
begin("MS_STL")
w("*SELFWEIGHT, 0, 0, -1, \n")
w(pres_block([(e, -Q_BONDECK) for e in E_PLATE.values()], "GZ"))
w(beam_block([(e, "GZ", -q) for e, q in walk.items()]))
# MS_CON
begin("MS_CON")
w(pres_block([(e, -q) for e, q in slab.items()], "GZ"))
w(con_block({n: (0, 0, -f) for n, f in bar.items()}))
# MA
begin("MA")
w(pres_block([(e, -(Q_ASPAL + Q_HUJAN)) for (j, k), e in E_PLATE.items() if in_cw(j)], "GZ"))

# TD
def td_case(name, full_left, x_bgt):
    begin(name)
    if full_left: z100, z50 = (Y_CW[0], Y_CW[1] - 0.5), (Y_CW[1] - 0.5, Y_CW[1])
    else:         z100, z50 = (Y_CW[0] + 0.5, Y_CW[1]), (Y_CW[0], Y_CW[0] + 0.5)
    items = []
    for (j, k), e in E_PLATE.items():
        yc = ycen(j)
        if z100[0] <= yc <= z100[1]: items.append((e, -Q_BTR))
        elif z50[0] <= yc <= z50[1]: items.append((e, -0.5 * Q_BTR))
    w(pres_block(items, "GZ"))
    k = XS.index(x_bgt); cl = {}
    for j in range(len(YD)):
        f = P_BGT * (y_trib(j, *z100) + 0.5 * y_trib(j, *z50))
        if f > 1e-9: cl[D[j, k]] = (0, 0, -f)
    w(con_block(cl))
td_case("TD_M1", True, 15.0)
td_case("TD_M2", False, 15.0)
td_case("TD_V", True, 1.0)

# TT  (lajur rencana 2 x 3.0 m, as lajur y=1.2 & 4.2)
x1 = 15.0 - 5.65              # gandar tengah & resultan simetris thd L/2
for name, specs in (("TT_M", [(x1, 1.2, False, 1.0), (x1, 4.2, False, 1.0)]),
                    ("TT_V", [(10.0, 1.2, True, 1.0), (10.0, 4.2, True, 1.0)]),
                    ("TT_E", [(x1, Y_CW[0] + 0.6 + GAUGE / 2, False, 1.2)])):
    begin(name); cl = {}
    for xf, yc, rev, fac in specs:
        truck(cl, xf, yc, rev, fac)
    w(con_block({n: (0, 0, f) for n, f in cl.items()}))

# TB
begin("TB")
A_cw = sum((YD[j + 1] - YD[j]) * (XS[k + 1] - XS[k]) for (j, k) in E_PLATE if in_cw(j))
w(pres_block([(e, F_TB / A_cw) for (j, k), e in E_PLATE.items() if in_cw(j)], "GX"))
cpl = F_TB * H_TB / L; cl = {}
for x, s in ((0.0, +1), (L, -1)):
    k = XS.index(x)
    for j in range(len(YD)):
        t = y_trib(j, *Y_CW)
        if t > 1e-9: cl[D[j, k]] = (0, 0, s * cpl * t / (Y_CW[1] - Y_CW[0]))
w(con_block(cl))

# TP
begin("TP")
w(beam_block([(e, "GZ", -Q_TP * 0.5 * KLEN) for e in E_WLONG]))

# EWs / EWl
g1 = E_GIRDER[:len(XS) - 1]; g4 = E_GIRDER[3 * (len(XS) - 1):]
q_ews = max(P_EWS * D_EWS, 4.4)
begin("EWS_PY"); w(beam_block([(e, "GY", q_ews) for e in g1]))
begin("EWS_NY"); w(beam_block([(e, "GY", -q_ews) for e in g4]))
c_ewl = W_EWL * (1.8 + T_SLAB) / (GY[-1] - GY[0])
begin("EWL_PY"); w(beam_block([(e, "GY", W_EWL) for e in g1] + [(e, "GZ", c_ewl) for e in g1] + [(e, "GZ", -c_ewl) for e in g4]))
begin("EWL_NY"); w(beam_block([(e, "GY", -W_EWL) for e in g4] + [(e, "GZ", c_ewl) for e in g4] + [(e, "GZ", -c_ewl) for e in g1]))

# EQ  = Cs x (MS + aspal)
for name, d, sw in (("EQ_X", "GX", "%s, 0, 0" % CS_EQ), ("EQ_Y", "GY", "0, %s, 0" % CS_EQ)):
    begin(name)
    w(f"*SELFWEIGHT, {sw}, \n")
    w(pres_block([(e, CS_EQ * (slab[e] + Q_BONDECK + ma_asp[e])) for e in E_PLATE.values()], d))
    w(con_block({n: ((CS_EQ * f, 0, 0) if d == "GX" else (0, CS_EQ * f, 0)) for n, f in bar.items()}))
    w(beam_block([(e, d, CS_EQ * q) for e, q in walk.items()]))

# EUn
begin("EUN")
w(f"*SYSTEMPER, {DT_UN}, \n")

# ---------------------------------------------------------------- KOMBINASI SNI 1725:2016
w("*LOADCOMB\n; NAME=NAME, KIND, ACTIVE, bES, iTYPE, DESC, iSERV-TYPE, nLCOMTYPE\n;      ANAL1, LCNAME1, FACT1, ...")
def comb(name, desc, terms, itype=0):
    w(f"   NAME={name}, GEN, ACTIVE, 0, {itype}, {desc}, 0, 0")
    w("        " + ", ".join(f"{a}, {n}, {f}" for a, n, f in terms))
LL = ["TD_M1", "TD_M2", "TD_V", "TT_M", "TT_V", "TT_E"]
comb("ENV_LL", "Envelope TD/TT", [("ST", c, 1.0) for c in LL], itype=1)
DLu = [("ST", "MS_STL", 1.1), ("ST", "MS_CON", 1.3), ("ST", "MA", 2.0)]
DLs = [("ST", "MS_STL", 1.0), ("ST", "MS_CON", 1.0), ("ST", "MA", 1.0)]
comb("KUAT-I", "SNI1725 Kuat I", DLu + [("CB", "ENV_LL", 1.8), ("ST", "TB", 1.8), ("ST", "TP", 1.8), ("ST", "EUN", 0.5)])
comb("KUAT-II", "SNI1725 Kuat II", DLu + [("CB", "ENV_LL", 1.4), ("ST", "TB", 1.4), ("ST", "TP", 1.4), ("ST", "EUN", 0.5)])
for s in ("PY", "NY"):
    comb(f"KUAT-III-{s}", "SNI1725 Kuat III", DLu + [("ST", f"EWS_{s}", 1.4), ("ST", "EUN", 0.5)])
comb("KUAT-IV", "SNI1725 Kuat IV", DLu + [("ST", "EUN", 0.5)])
for s in ("PY", "NY"):
    comb(f"KUAT-V-{s}", "SNI1725 Kuat V", DLu + [("CB", "ENV_LL", 1.4), ("ST", "TB", 1.4), ("ST", "TP", 1.4),
                                               ("ST", f"EWS_{s}", 0.4), ("ST", f"EWL_{s}", 1.0), ("ST", "EUN", 0.5)])
comb("EKSTREM-I-X", "SNI1725 Ekstrem I 100X+30Y", DLu + [("CB", "ENV_LL", 0.5), ("ST", "TB", 0.5), ("ST", "TP", 0.5),
                                                       ("ST", "EQ_X", 1.0), ("ST", "EQ_Y", 0.3)])
comb("EKSTREM-I-Y", "SNI1725 Ekstrem I 30X+100Y", DLu + [("CB", "ENV_LL", 0.5), ("ST", "TB", 0.5), ("ST", "TP", 0.5),
                                                       ("ST", "EQ_X", 0.3), ("ST", "EQ_Y", 1.0)])
for s in ("PY", "NY"):
    comb(f"LAYAN-I-{s}", "SNI1725 Layan I", DLs + [("CB", "ENV_LL", 1.0), ("ST", "TB", 1.0), ("ST", "TP", 1.0),
                                                ("ST", f"EWS_{s}", 0.3), ("ST", f"EWL_{s}", 1.0), ("ST", "EUN", 1.2)])
comb("LAYAN-II", "SNI1725 Layan II (leleh baja/slip baut)", DLs + [("CB", "ENV_LL", 1.3), ("ST", "TB", 1.3), ("ST", "TP", 1.3), ("ST", "EUN", 1.2)])
comb("LENDUTAN-LL", "Cek lendutan L/800 (TD/TT saja)", [("CB", "ENV_LL", 1.0)])
comb("ENV-KUAT", "Envelope Kuat & Ekstrem",
     [("CB", c, 1.0) for c in ("KUAT-I", "KUAT-II", "KUAT-III-PY", "KUAT-III-NY", "KUAT-IV",
                               "KUAT-V-PY", "KUAT-V-NY", "EKSTREM-I-X", "EKSTREM-I-Y")], itype=1)
comb("ENV-LAYAN", "Envelope Layan", [("CB", c, 1.0) for c in ("LAYAN-I-PY", "LAYAN-I-NY", "LAYAN-II")], itype=1)
w("\n*ENDDATA")

with open("B30_Kohong.mct", "w", newline="\r\n") as f:
    f.write("\n".join(o) + "\n")
print(f"node {len(nodes)}, elemen {len(elems)}, rigid master {len(rigid)}, A_cw {A_cw:.2f} m2")
