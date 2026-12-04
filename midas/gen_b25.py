# -*- coding: utf-8 -*-
"""
Generator MCT MIDAS Civil (format 8.7.5) - JEMBATAN GIRDER B25 OMBAK KM.6
Analisis PENURUNAN CAMBER per tahap erection (girder 25 m diangkat satu per satu, utuh).

Output:
  B25_1_NONKOMPOSIT.mct  : baja saja (girder+diafragma+walkway), tanpa pelat.
                           CS1 girder, CS2 diafragma+walkway, CS3 bondeck+beton basah, CS3P pekerja
  B25_2_KOMPOSIT_3n.mct  : komposit, Ec/3 (jangka panjang) -> BARIER, MA
  B25_3_KOMPOSIT_n.mct   : komposit, Ec (jangka pendek)    -> TD, TT, TP (cek L/800)
  CAMBER_B25.md / .csv   : hitungan tangan profil camber per tahap
Satuan kN, m.  Setiap MCT dijalankan di MODEL KOSONG masing-masing.
"""
import math

# ======================================================= GEOMETRI (gambar B25)
L, OVH = 25.0, 0.3
GY = [0.0, 1.8, 3.6, 5.4]
H, BT, TT_, BB, TB_, TW = 1.4, 0.325, 0.020, 0.550, 0.028, 0.014     # WB1400x325/550x14x20/28
HW = H - TT_ - TB_
CAMBER = 0.070                                                # camber pabrikasi 70 mm (revisi klien; semula 50 mm)
T_SLAB, CROSSFALL = 0.30, 0.03
Y_DECK, Y_CW, Y_CROWN, Y_BAR = (-0.8, 6.2), (-0.3, 5.7), 2.7, (-0.55, 5.95)
DIA_X = [0.0, 5.0, 10.0, 15.0, 20.0, 25.0]                   # A1 & C1 @5000
DIA_ZT, DIA_ZB = -0.16, -(H - 0.16)
WALK_X = [0.0] + [1.25 + 2.5 * i for i in range(10)] + [25.0]   # B1 @2500
WALK_Y, WALK_ZS = (-1.0, -2.0), -1.005
XS = sorted({-OVH, L + OVH, *[i * 0.5 for i in range(int(2 * L) + 1)], *WALK_X})
YD = sorted({Y_DECK[0], Y_BAR[0], Y_CW[0], 0.0, 0.2, 0.9, 1.8, 2.7, 3.6, 4.5, 5.2, 5.4, Y_CW[1], Y_BAR[1], Y_DECK[1]})

# ======================================================= MATERIAL & PENAMPANG
ES, GS = 2.0e8, 76.98
EC = 4700 * math.sqrt(30) * 1000                              # 25743 MPa
N_MOD = ES / EC
A_ST = BT * TT_ + HW * TW + BB * TB_
YC = (BT * TT_ * TT_ / 2 + HW * TW * (TT_ + HW / 2) + BB * TB_ * (H - TB_ / 2)) / A_ST   # dari sisi atas
I_ST = (BT * TT_**3 / 12 + BT * TT_ * (YC - TT_ / 2)**2 + TW * HW**3 / 12 + HW * TW * (TT_ + HW / 2 - YC)**2
        + BB * TB_**3 / 12 + BB * TB_ * (H - TB_ / 2 - YC)**2)
F_DETAIL = 1.10      # stiffener 8/20 mm, pelat sambung, stud, baut: +10% berat girder & diafragma (ASUMSI)
A_2L120 = 2 * (0.12 + 0.109) * 0.011
A_2U100 = 2 * (0.10 * 0.005 + 2 * 0.045 * 0.0075)
A_2L75 = 2 * (0.075 + 0.066) * 0.009
A_U100 = A_2U100 / 2
A_L70 = (0.07 + 0.064) * 0.006

# ======================================================= BEBAN
GC = 25.0
Q_SLAB, Q_BONDECK = T_SLAB * GC, 0.004 * 78.5
W_BAR = 0.45 * GC
W_WALK = 0.55
Q_ASPAL, Q_HUJAN = 0.05 * 22.0, 0.05 * 9.8
Q_PEKERJA = 1.5                                                  # beban kerja saat pengecoran (ASUMSI, sementara)
Q_BTR = 9.0
P_BGT = 49.0 * 1.4
DLA_T, GAUGE = 0.3, 1.75
TRUCK = [(0.0, 50.0), (5.0, 225.0), (9.0, 225.0)]
Q_TP = 5.0

def zc(x): return CAMBER * (1.0 - (2.0 * x / L - 1.0) ** 2) if 0 <= x <= L else CAMBER * (1.0 - (2.0 * x / L - 1.0) ** 2)
def crown_t(y): return CROSSFALL * (3.0 - abs(y - Y_CROWN)) if Y_CW[0] <= y <= Y_CW[1] else 0.0

# ======================================================= PEMBANGUN MODEL
def build(mode):
    """mode: 'NK' non-komposit | 'K3' komposit Ec/3 | 'K1' komposit Ec"""
    comp = mode != "NK"
    nodes, elems, groups, rl = {}, [], {}, []
    def node(x, y, z):
        n = len(nodes) + 1; nodes[n] = (x, y, z); return n
    def elem(kind, mat, prop, ns, grp):
        e = len(elems) + 1; elems.append((e, kind, mat, prop, ns)); groups.setdefault(grp, []).append(e); return e
    G = {(g, k): node(x, y, zc(x) - YC) for g, y in enumerate(GY) for k, x in enumerate(XS)}
    EG = {g: [elem("BEAM", 1, 1, (G[g, k], G[g, k + 1]), "GIRDER") for k in range(len(XS) - 1)] for g in range(4)}
    D, EP = {}, {}
    if comp:
        D = {(j, k): node(x, y, zc(x) + T_SLAB / 2) for j, y in enumerate(YD) for k, x in enumerate(XS)}
        for g, y in enumerate(GY):
            for k in range(len(XS)): rl.append((G[g, k], D[YD.index(y), k]))
        EP = {(j, k): elem("PLATE", 3, 1, (D[j, k], D[j, k + 1], D[j + 1, k + 1], D[j + 1, k]), "LANTAI")
              for j in range(len(YD) - 1) for k in range(len(XS) - 1)}
    EDIA = []
    for x in DIA_X:
        k = XS.index(x); z0 = zc(x)
        T = [node(x, y, z0 + DIA_ZT) for y in GY]; B = [node(x, y, z0 + DIA_ZB) for y in GY]
        for g in range(4): rl += [(G[g, k], T[g]), (G[g, k], B[g])]
        grp = "DIAFRAGMA-A1" if x in (0.0, L) else "DIAFRAGMA-C1"
        for g in range(3):
            m = node(x, (GY[g] + GY[g + 1]) / 2, z0 + DIA_ZB)
            for a, b in ((T[g], T[g + 1]), (B[g], m), (m, B[g + 1]), (T[g], m), (T[g + 1], m)):
                EDIA.append(elem("BEAM", 2, 2, (a, b), grp))
    SUP = {}
    for x in (0.0, L):
        k = XS.index(x)
        for g in range(4): SUP[G[g, k]] = node(x, GY[g], zc(x) - H)
    WN, EWB, EWL = {}, [], []
    for x in WALK_X:
        k = XS.index(x); z0 = zc(x)
        nt = node(x, 0.0, z0); n1 = node(x, WALK_Y[0], z0); n2 = node(x, WALK_Y[1], z0)
        ns = node(x, 0.0, z0 + WALK_ZS); npst = node(x, WALK_Y[0], z0 + WALK_ZS * (1 - abs(WALK_Y[0]) / abs(WALK_Y[1])))
        rl += [(G[0, k], nt), (G[0, k], ns)]
        EWB += [elem("BEAM", 2, 3, (nt, n1), "WALKWAY-BRACKET"), elem("BEAM", 2, 3, (n1, n2), "WALKWAY-BRACKET"),
                elem("BEAM", 2, 4, (ns, npst), "WALKWAY-BRACKET"), elem("BEAM", 2, 4, (npst, n2), "WALKWAY-BRACKET"),
                elem("BEAM", 2, 4, (n1, npst), "WALKWAY-BRACKET")]
        WN[x] = (n1, n2)
    for i in range(len(WALK_X) - 1):
        a, b = WN[WALK_X[i]], WN[WALK_X[i + 1]]
        EWL += [elem("BEAM", 2, 6, (a[0], b[0]), "WALKWAY-FRAME"), elem("BEAM", 2, 6, (a[1], b[1]), "WALKWAY-FRAME")]
        EWB.append(elem("BEAM", 2, 7, (a[i % 2], b[1 - i % 2]), "WALKWAY-FRAME"))
    # perletakan = master rigid link
    RLM = {}
    for m, s in rl: RLM.setdefault(SUP.get(m, m), []).append(s)
    for g, b in SUP.items(): RLM.setdefault(b, []).append(g)
    return dict(nodes=nodes, elems=elems, groups=groups, RLM=RLM, G=G, EG=EG, D=D, EP=EP, EDIA=EDIA,
                EWB=EWB, EWL=EWL, SUP=list(SUP.values()), comp=comp)

def blen(M, e):
    _, _, _, _, (a, b) = M["elems"][e - 1]
    return math.dist(M["nodes"][a], M["nodes"][b])

# lever rule (pelat dianggap tumpuan sederhana di atas girder, kantilever ke girder tepi)
def lever(y):
    if y <= GY[0]: return {0: 1.0}
    if y >= GY[-1]: return {3: 1.0}
    i = max(g for g in range(3) if GY[g] <= y); t = (y - GY[i]) / (GY[i + 1] - GY[i])
    return {i: 1 - t, i + 1: t}
def share(qfun, y0, y1, n=4000):
    s = [0.0] * 4; dy = (y1 - y0) / n
    for i in range(n):
        y = y0 + (i + 0.5) * dy
        for g, f in lever(y).items(): s[g] += qfun(y) * f * dy
    return s

# ======================================================= KASUS BEBAN
class Case:
    def __init__(s, name, typ, desc): s.name, s.typ, s.desc, s.nl, s.bl = name, typ, desc, {}, []
    def add(s, n, fz):
        s.nl[n] = s.nl.get(n, 0.0) + fz

def cases_NK(M):
    C = []
    c = Case("CS1-GIRDER", "D", f"Tahap 1: berat girder WB1400 x {F_DETAIL} (stiffener+sambungan) - erection per girder")
    c.bl = [(e, -A_ST * GS * F_DETAIL) for g in range(4) for e in M["EG"][g]]; C.append(c)
    c = Case("CS2-DIAF-WALK", "D", "Tahap 2: diafragma 2L120 + bracket & rangka walkway + pelat bordes/handrail")
    for e in M["EDIA"]: c.bl.append((e, -A_2L120 * GS * F_DETAIL))
    for e in M["EWB"]:
        p = M["elems"][e - 1][3]
        c.bl.append((e, -{3: A_2U100, 4: A_2L75, 7: A_L70}[p] * GS))
    KL = (L + 2 * OVH) / L
    for e in M["EWL"]: c.bl.append((e, -(A_U100 * GS + W_WALK / 2 * KL)))
    C.append(c)
    for name, desc, qf in (("CS3-BONDECK", "Tahap 3a: bondeck 4 mm (bekisting tetap)", lambda y: Q_BONDECK),
                           ("CS3-BETON-BASAH", "Tahap 3b: beton basah 300 mm + crown 3% (dipikul baja saja)", lambda y: Q_SLAB + GC * crown_t(y)),
                           ("CS3-PEKERJA", "Sementara: beban kerja pengecoran 1.5 kPa (tidak permanen)", lambda y: Q_PEKERJA)):
        c = Case(name, "D" if "PEKERJA" not in name else "L", desc)
        s = share(qf, *Y_DECK)
        c.bl = [(e, -s[g]) for g in range(4) for e in M["EG"][g]]; c.share = s; C.append(c)
    return C

def deck_area(M, c, jk, p):
    j, k = jk; A = (YD[j + 1] - YD[j]) * (XS[k + 1] - XS[k]) / 4
    for n in (M["D"][j, k], M["D"][j, k + 1], M["D"][j + 1, k + 1], M["D"][j + 1, k]): c.add(n, p * A)
def x_trib(k):
    lo = (XS[k - 1] + XS[k]) / 2 if k else XS[0]; hi = (XS[k] + XS[k + 1]) / 2 if k < len(XS) - 1 else XS[-1]; return hi - lo
def y_trib(j, y0, y1):
    lo = (YD[j - 1] + YD[j]) / 2 if j else YD[0]; hi = (YD[j] + YD[j + 1]) / 2 if j < len(YD) - 1 else YD[-1]
    return max(0.0, min(hi, y1) - max(lo, y0))
def in_cw(j): return Y_CW[0] - 1e-9 <= (YD[j] + YD[j + 1]) / 2 <= Y_CW[1] + 1e-9

def cases_K(M, longterm):
    C = []
    if longterm:
        c = Case("CS4-BARIER", "D", "Tahap 4: barier beton 2 x 11.25 kN/m (dicor setelah lantai komposit)")
        for yb in Y_BAR:
            j = YD.index(yb)
            for k in range(len(XS)): c.add(M["D"][j, k], -W_BAR * x_trib(k))
        C.append(c)
        c = Case("CS4-MA", "D", "Tahap 4: aspal 50 mm + genangan 50 mm (SDL)")
        for jk in M["EP"]:
            if in_cw(jk[0]): deck_area(M, c, jk, -(Q_ASPAL + Q_HUJAN))
        C.append(c)
        return C
    xm = L / 2
    for name, left in (("TD-M1", True), ("TD-M2", False)):
        c = Case(name, "L", f"BTR 9 kPa + BGT 68.6 kN/m di L/2 - 100% sisi {'kiri' if left else 'kanan'}")
        z100, z50 = ((Y_CW[0], Y_CW[1] - 0.5), (Y_CW[1] - 0.5, Y_CW[1])) if left else ((Y_CW[0] + 0.5, Y_CW[1]), (Y_CW[0], Y_CW[0] + 0.5))
        for jk in M["EP"]:
            yc = (YD[jk[0]] + YD[jk[0] + 1]) / 2
            if z100[0] <= yc <= z100[1]: deck_area(M, c, jk, -Q_BTR)
            elif z50[0] <= yc <= z50[1]: deck_area(M, c, jk, -0.5 * Q_BTR)
        k = XS.index(xm)
        for j in range(len(YD)):
            f = P_BGT * (y_trib(j, *z100) + 0.5 * y_trib(j, *z50))
            if f > 1e-9: c.add(M["D"][j, k], -f)
        C.append(c)
    def wheel(c, x, y, P):
        k = max(i for i in range(len(XS) - 1) if XS[i] <= x); j = max(i for i in range(len(YD) - 1) if YD[i] <= y)
        u = (x - XS[k]) / (XS[k + 1] - XS[k]); v = (y - YD[j]) / (YD[j + 1] - YD[j])
        for dj, dk, w in ((0, 0, (1 - u) * (1 - v)), (0, 1, u * (1 - v)), (1, 1, u * v), (1, 0, (1 - u) * v)):
            if w > 1e-9: c.add(M["D"][j + dj, k + dk], P * w)
    def truck(c, x0, yc, fac=1.0):
        for dx, P in TRUCK:
            for yw in (yc - GAUGE / 2, yc + GAUGE / 2): wheel(c, x0 + dx, yw, -P / 2 * (1 + DLA_T) * fac)
    x1 = xm - 5.65
    c = Case("TT-M", "L", "2 truk T 500 kN FBD 0.3 - lendutan maks"); truck(c, x1, 1.2); truck(c, x1, 4.2); C.append(c)
    c = Case("TT-E", "L", "1 truk T eksentris x 1.2 - girder tepi"); truck(c, x1, Y_CW[0] + 0.6 + GAUGE / 2, 1.2); C.append(c)
    c = Case("TP", "L", "Pejalan kaki 5 kPa walkway")
    c.bl = [(e, -Q_TP * 0.5 * (L + 2 * OVH) / L) for e in M["EWL"]]; C.append(c)
    return C

# ======================================================= PENULIS MCT
def rng(ids):
    ids = sorted(ids); out = []; i = 0
    while i < len(ids):
        j = i
        while j + 1 < len(ids) and ids[j + 1] == ids[j] + 1: j += 1
        out.append(f"{ids[i]}to{ids[j]}" if j > i else str(ids[i])); i = j + 1
    return " ".join(out)

def write(M, C, combs, fname, title, ec):
    o = []; w = o.append
    w("; ====================================================================")
    w(f"; JEMBATAN GIRDER B25 OMBAK KM.6 - {title}")
    w("; Bentang 25.0 m | 4 girder WB1400x325/550x14x20/28 @1800 SM490YA | diafragma V 2L120 @5000")
    w("; Erection: girder 25.6 m diangkat UTUH satu per satu | camber pabrikasi 50 mm")
    w("; JALANKAN DI MODEL KOSONG (File > New Project) -> Tools > MCT Command Shell")
    w("; ====================================================================\n")
    w("*VERSION\n   8.7.5\n")
    w("*UNIT\n; FORCE, LENGTH, HEAT, TEMPER\n   KN, M, BTU, C\n")
    w("*STRUCTYPE\n; iSTYP, iMASS, iSMAS, bMASSOFFSET, bSELFWEIGHT, GRAV, TEMPER, bALIGNBEAM, bALIGNSLAB, bROTRIGID\n     0, 1, 1, NO, YES, 9.806, 0, NO, NO, NO\n")
    w("*MATERIAL\n; iMAT, TYPE, MNAME, SPHEAT, HEATCO, PLAST, TUNIT, bMASS, DAMPRATIO, [DATA1]")
    w("; DEN = 0: SEMUA berat diinput eksplisit per tahap (tidak memakai *SELFWEIGHT)")
    w("    1, STEEL, SM490YA , 0, 0, , C, NO, 0.02, 2, 2.0000e+008, 0.3, 1.2000e-005, 0, 7.85")
    w("    2, STEEL, SS400   , 0, 0, , C, NO, 0.02, 2, 2.0000e+008, 0.3, 1.2000e-005, 0, 7.85")
    if M["comp"]:
        w(f"; beton fc'30, Ec = 25743 MPa{'  / 3 (rangkak, rasio modular 3n)' if ec < EC else ''}")
        w(f"    3, CONC , FC30    , 0, 0, , C, NO, 0.05, 2, {ec:.4e}, 0.2, 1.0000e-005, 0, 2.549")
    w("\n*SECTION\n; iSEC, TYPE, SNAME, [OFFSET], bSD, bWE, SHAPE, [DATA]")
    w(f"   1, DBUSER    , WB1400x325/550    , CC, 0, 0, 0, 0, 0, 0, YES, NO, H  , 2, {H}, {BT}, {TW}, {TT_}, {BB}, {TB_}, 0, 0, 0, 0")
    w("   2, DBUSER    , 2L120x120x11      , CC, 0, 0, 0, 0, 0, 0, YES, NO, 2L , 2, 0.12, 0.12, 0.011, 0.011, 0.012, 0, 0, 0, 0, 0")
    w("   3, DBUSER    , 2U100x50x5x7.5    , CC, 0, 0, 0, 0, 0, 0, YES, NO, 2C , 2, 0.10, 0.05, 0.005, 0.0075, 0.012, 0, 0, 0, 0, 0")
    w("   4, DBUSER    , 2L75x75x9         , CC, 0, 0, 0, 0, 0, 0, YES, NO, 2L , 2, 0.075, 0.075, 0.009, 0.009, 0.012, 0, 0, 0, 0, 0")
    w("   6, DBUSER    , U100x50x5x7.5     , CC, 0, 0, 0, 0, 0, 0, YES, NO, C  , 2, 0.10, 0.05, 0.005, 0.0075, 0.05, 0.0075, 0, 0, 0, 0")
    w("   7, DBUSER    , L70x70x6          , CC, 0, 0, 0, 0, 0, 0, YES, NO, L  , 2, 0.07, 0.07, 0.006, 0.006, 0, 0, 0, 0, 0, 0\n")
    if M["comp"]:
        w(f"*THICKNESS\n; iTHK, TYPE, bSAME, THIK-IN, THIK-OUT, bOFFSET, OFFTYPE, VALUE\n    1, VALUE, YES, {T_SLAB}, 0,  NO, 0, 0\n")
    w(f"*NODE\n; iNO, X, Y, Z   (node girder di titik berat, {YC:.4f} m di bawah sisi atas; Z sudah termasuk camber 50 mm)")
    for n, (x, y, z) in M["nodes"].items(): w(f"   {n}, {x:.4f}, {y:.4f}, {z:.5f}")
    w("\n*ELEMENT\n; iEL, TYPE, iMAT, iPRO, iN1, iN2, ANGLE, iSUB")
    for e, k, mt, p, ns in M["elems"]:
        if k == "BEAM": w(f"   {e}, BEAM  , {mt}, {p}, {ns[0]}, {ns[1]}, 0, 0")
    if M["comp"]:
        w("\n*ELEMENT\n; iEL, TYPE, iMAT, iPRO, iN1, iN2, iN3, iN4, iSUB, iWID, LCAXIS")
        for e, k, mt, p, ns in M["elems"]:
            if k == "PLATE": w(f"   {e}, PLATE , {mt}, {p}, {ns[0]}, {ns[1]}, {ns[2]}, {ns[3]}, 1, 0, 0")
    w("\n*GROUP\n; NAME, NODE_LIST, ELEM_LIST, PLANE_TYPE")
    for g, el in M["groups"].items(): w(f"   {g}, , {rng(el)}, 0")
    s = M["SUP"]
    w("\n*CONSTRAINT\n; NODE_LIST, CONST(Dx,Dy,Dz,Rx,Ry,Rz), GROUP")
    w(f"   {' '.join(map(str, s[:4]))}, 111000, \n   {' '.join(map(str, s[4:]))}, 011000, ")
    w("; x=0 FIXED | x=25 MOVED (+ lateral stopper)\n")
    w("*RIGIDLINK\n; iNO, MASTER_NODE, DOF, S_NODE_LIST, GROUP")
    for i, (m, sl) in enumerate(M["RLM"].items(), 1): w(f"   {i}, {m}, 111111, {' '.join(map(str, sl))}, ")
    w("\n*STLDCASE\n; LCNAME, LCTYPE, DESC")
    for c in C: w(f"   {c.name:16s}, {c.typ}, {c.desc}")
    w("")
    for c in C:
        w(f"*USE-STLD, {c.name}")
        if c.nl:
            w("*CONLOAD\n; NODE_LIST, FX, FY, FZ, MX, MY, MZ, GROUP")
            for n, fz in sorted(c.nl.items()):
                if abs(fz) > 1e-9: w(f"   {n}, 0, 0, {fz:.4f}, 0, 0, 0, ")
        if c.bl:
            w("*BEAMLOAD\n; ELEM_LIST, CMD, TYPE, DIR, bPROJ, [ECCEN], D1, P1, D2, P2, D3, P3, D4, P4, GROUP")
            for e, q in c.bl: w(f"   {e}, BEAM, UNILOAD, GZ, NO, NO, LZ, 0, 0, NO, 0, {q:.4f}, 1, {q:.4f}, 0, 0, 0, 0, ")
        w("")
    w("*LOADCOMB\n; NAME=NAME, KIND, ACTIVE, bES, iTYPE, DESC, iSERV-TYPE, nLCOMTYPE")
    for name, act, terms in combs:
        w(f"   NAME={name}, STEEL, {act}, 0, 0, Penurunan camber B25, 0, 0")
        for i in range(0, len(terms), 5): w("        " + ", ".join(f"ST, {n}, {f}" for n, f in terms[i:i + 5]))
    w("\n*ENDDATA")
    with open(fname, "w", newline="\r\n") as f: f.write("\n".join(o) + "\n")
    tot = {c.name: sum(c.nl.values()) + sum(q * blen(M, e) for e, q in c.bl) for c in C}
    print(f"{fname}: simpul {len(M['nodes'])}, batang {sum(e[1]=='BEAM' for e in M['elems'])}, "
          f"pelat {len(M['EP'])}, rigid {len(M['RLM'])} | " + ", ".join(f"{k} {v:.1f}" for k, v in tot.items()))
    return tot

M = build("NK"); C = cases_NK(M)
T_NK = write(M, C, [("TAHAP 1", "SERVICE", [("CS1-GIRDER", 1)]),
                    ("TAHAP 1+2", "SERVICE", [("CS1-GIRDER", 1), ("CS2-DIAF-WALK", 1)]),
                    ("TAHAP 1+2+3", "SERVICE", [("CS1-GIRDER", 1), ("CS2-DIAF-WALK", 1), ("CS3-BONDECK", 1), ("CS3-BETON-BASAH", 1)]),
                    ("SAAT COR", "SERVICE", [("CS1-GIRDER", 1), ("CS2-DIAF-WALK", 1), ("CS3-BONDECK", 1), ("CS3-BETON-BASAH", 1), ("CS3-PEKERJA", 1)]),
                    ("KUAT KONSTRUKSI", "STRENGTH", [("CS1-GIRDER", 1.25), ("CS2-DIAF-WALK", 1.25), ("CS3-BONDECK", 1.25), ("CS3-BETON-BASAH", 1.25), ("CS3-PEKERJA", 1.5)])],
             "B25_1_NONKOMPOSIT.mct", "MODEL 1 NON-KOMPOSIT (tahap 1-3: baja memikul semua)", EC)
SH_NK = {c.name: c.share for c in C if hasattr(c, "share")}
M3 = build("K3"); T_K3 = write(M3, cases_K(M3, True), [("TAHAP 4 SDL", "SERVICE", [("CS4-BARIER", 1), ("CS4-MA", 1)])],
                              "B25_2_KOMPOSIT_3n.mct", "MODEL 2 KOMPOSIT JANGKA PANJANG Ec/3 (tahap 4: barier + MA)", EC / 3)
M1 = build("K1"); CK = cases_K(M1, False)
T_K1 = write(M1, CK, [(f"LENDUT {c.name}", "SERVICE", [(c.name, 1)] + ([("TP", 1)] if c.name != "TP" else [])) for c in CK if c.name != "TP"],
             "B25_3_KOMPOSIT_n.mct", "MODEL 3 KOMPOSIT JANGKA PENDEK Ec (beban hidup, cek L/800)", EC)

# ======================================================= HITUNGAN TANGAN CAMBER
def I_comp(beff, n):
    As, ys = A_ST, T_SLAB + YC                  # dari sisi atas pelat
    Ac, yc_ = beff * T_SLAB / n, T_SLAB / 2
    yb = (As * ys + Ac * yc_) / (As + Ac)
    return I_ST + As * (ys - yb) ** 2 + beff * T_SLAB ** 3 / 12 / n + Ac * (yc_ - yb) ** 2
BEFF = [0.8 + 0.9, 1.8, 1.8, 0.9 + 0.8]
def defl(w, EI, x): return w * x * (L ** 3 - 2 * L * x ** 2 + x ** 3) / (24 * EI)

wg = A_ST * GS * F_DETAIL
w_dia = sum(-q * blen(M, e) for e, q in C[1].bl if e in M["EDIA"]) / 4 / L
w_walk = sum(-q * blen(M, e) for e, q in C[1].bl if e not in M["EDIA"]) / L      # ke G1 (konservatif)
stages = []
w1 = [wg] * 4
w2 = [w_dia + (w_walk if g == 0 else 0) for g in range(4)]
w3 = [SH_NK["CS3-BONDECK"][g] + SH_NK["CS3-BETON-BASAH"][g] for g in range(4)]
wsdl = (2 * W_BAR + (Q_ASPAL + Q_HUJAN) * (Y_CW[1] - Y_CW[0])) / 4                 # dibagi rata 4 girder (komposit)
wp = SH_NK["CS3-PEKERJA"]
I3 = [I_comp(BEFF[g], 3 * N_MOD) for g in range(4)]
I1 = [I_comp(BEFF[g], N_MOD) for g in range(4)]
xs_out = [0, 2.5, 5, 7.5, 10, 12.5, 15, 17.5, 20, 22.5, 25]
rows = []
for g in range(4):
    for x in xs_out:
        c0 = zc(x) * 1000
        d1 = defl(w1[g], ES * I_ST, x) * 1000; d2 = defl(w2[g], ES * I_ST, x) * 1000
        d3 = defl(w3[g], ES * I_ST, x) * 1000; d4 = defl(wsdl, ES * I3[g], x) * 1000
        dp = defl(wp[g], ES * I_ST, x) * 1000
        rows.append((g + 1, x, c0, d1, d2, d3, dp, d4))
with open("CAMBER_B25.csv", "w") as f:
    f.write("girder,x_m,camber_pabrikasi_mm,d_tahap1_girder,d_tahap2_diaf_walk,d_tahap3_beton_basah,d_pekerja_sementara,d_tahap4_SDL_3n,sisa_setelah_t1,sisa_t2,sisa_t3,sisa_akhir\n")
    for g, x, c0, d1, d2, d3, dp, d4 in rows:
        f.write(f"G{g},{x},{c0:.1f},{d1:.1f},{d2:.1f},{d3:.1f},{dp:.1f},{d4:.1f},{c0-d1:.1f},{c0-d1-d2:.1f},{c0-d1-d2-d3:.1f},{c0-d1-d2-d3-d4:.1f}\n")
mid = [r for r in rows if r[1] == 12.5]
ll_lim = L / 800 * 1000
print(f"\nI_baja {I_ST:.5f} m4 | yc {YC:.4f} | n {N_MOD:.2f} | I_komp(n) {I1[1]:.5f} | I_komp(3n) {I3[1]:.5f}")
print(f"beban/girder kN/m: t1 {w1[0]:.2f} | t2 G1 {w2[0]:.2f} G2 {w2[1]:.2f} | t3 {', '.join(f'{v:.2f}' for v in w3)} | SDL {wsdl:.2f} | pekerja {', '.join(f'{v:.2f}' for v in wp)}")
for g, x, c0, d1, d2, d3, dp, d4 in mid:
    print(f"G{g} L/2: camber {c0:.1f} | t1 -{d1:.1f} -> {c0-d1:.1f} | t2 -{d2:.1f} -> {c0-d1-d2:.1f} | t3 -{d3:.1f} -> {c0-d1-d2-d3:.1f} | "
          f"(saat cor +pekerja -{dp:.1f} -> {c0-d1-d2-d3-dp:.1f}) | t4 -{d4:.1f} -> AKHIR {c0-d1-d2-d3-d4:.1f} mm")
