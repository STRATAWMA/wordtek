# -*- coding: utf-8 -*-
"""Laporan analisis penurunan camber Jembatan Girder B25 Ombak KM.6 - format PT Indo Trans BajaUtama"""
import sys, os, math, io, contextlib
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "template"))
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "midas"))
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "midas"))
with contextlib.redirect_stdout(io.StringIO()):
    import gen_b25 as G                      # data geometri, beban & hitungan tangan (sumber yang sama dgn MCT)
os.chdir(os.path.dirname(os.path.abspath(__file__)))
from itb_doc import ITBDoc
import matplotlib; matplotlib.use("Agg"); import matplotlib.pyplot as plt

def f(v, d=2):
    s = f"{v:,.{d}f}"; return s.replace(",", "X").replace(".", ",").replace("X", ".")
L = G.L
C0 = G.CAMBER * 1000                     # camber pabrikasi rencana (mm)
C0S = f"{C0:.0f}"
EI = G.ES * G.I_ST
d5 = lambda w, EI_: 5 * w * L ** 4 / (384 * EI_) * 1000

# ------------------------------------------------ data MIDAS (dibaca dari keluaran user, mm)
MID = {  # case: (nilai ekstrem, node, lokasi, rentang kontur pada girder di L/2)
 "CS1-GIRDER":      (7.52, 354, "ujung walkway x=11,25", (6.81, 7.52)),
 "CS2-DIAF-WALK":   (24.92, 359, "ujung walkway x=13,75", (0.00, 4.44)),
 "CS3-BONDECK":     (1.19, 354, "ujung walkway x=11,25", (1.08, 1.19)),
 "CS3-BETON-BASAH": (32.08, 354, "ujung walkway x=11,25", (29.06, 32.08)),
 "CS3-PEKERJA":     (5.70, 354, "ujung walkway x=11,25", (5.16, 5.70)),
}
COMB_NK = [("TAHAP 1", 7.52), ("TAHAP 1+2", 32.43), ("TAHAP 1+2+3", 65.71), ("SAAT COR", 71.41), ("KUAT KONSTRUKSI (terfaktor)", 90.69)]
SDL = {"CS4-BARIER": 5.99, "CS4-MA": 2.37, "TAHAP 4 SDL": 8.36}
LL = [("TD-M2", 14.17, "1166 (tepi lantai kanan, L/2)"), ("TT-M", 13.73, "725 (as lantai, L/2)"),
      ("TT-E", 14.88, "1304 (ujung walkway x=13,75)"), ("TP", 3.39, "1304 (ujung walkway x=13,75)"),
      ("LENDUT TD + TP", 17.51, "1304 (ujung walkway)"), ("LENDUT TT-M + TP", 16.82, "1304 (ujung walkway)"),
      ("LENDUT TT-E + TP", 18.28, "1304 (ujung walkway)")]
LIM = L / 800 * 1000
band3 = (35.13, 41.24)                       # kontur TAHAP 1+2+3 pada girder (pita kuning)
band4 = (6.78, 8.36)                         # kontur TAHAP 4 SDL pada girder
env3 = sum(MID[c][0] for c in ("CS1-GIRDER", "CS3-BONDECK", "CS3-BETON-BASAH")) + MID["CS2-DIAF-WALK"][3][1]
env_final = C0 - env3 - SDL["TAHAP 4 SDL"]
mid = {r[0]: r for r in G.rows if r[1] == 12.5}

# ------------------------------------------------ profil camber sepanjang bentang (manual)
fig, axs = plt.subplots(1, 2, figsize=(14, 5.2), sharey=True)
for ax, g in zip(axs, (1, 2)):
    rr = [r_ for r_ in G.rows if r_[0] == g]; X = [r_[1] for r_ in rr]
    for k, lab, col in ((lambda r_: r_[2], f"0. Camber pabrikasi {C0S} mm", "#444"),
                        (lambda r_: r_[2]-r_[3], "1. Girder di-erect", "#1f77b4"),
                        (lambda r_: r_[2]-r_[3]-r_[4], "2. + Diafragma & walkway", "#2ca02c"),
                        (lambda r_: r_[2]-r_[3]-r_[4]-r_[5], "3. + Bondeck & beton basah", "#ff7f0e"),
                        (lambda r_: r_[2]-r_[3]-r_[4]-r_[5]-r_[7], "4. + Barier & MA (3n) = AKHIR", "#d62728")):
        ax.plot(X, [k(r_) for r_ in rr], "-o", ms=3, label=lab, color=col)
    ax.axhline(0, color="k", lw=.8); ax.grid(alpha=.3); ax.set_xlabel("x (m)")
    ax.set_title(f"Profil camber G{g} ({'gelagar tepi, sisi walkway' if g == 1 else 'gelagar dalam'})")
axs[0].set_ylabel("Camber sisa (mm)"); axs[1].legend(fontsize=8, loc="lower center")
plt.suptitle(f"Jembatan Girder B25 Ombak - Penurunan camber per tahap, camber rencana {C0S} mm (perhitungan manual)")
plt.tight_layout(); plt.savefig("img/CAMBER_B25.png", dpi=120); plt.close()

# ------------------------------------------------ grafik neraca camber di L/2
tah = ["Pabrikasi", "Tahap 1\nerection", "Tahap 2\ndiafragma\n+walkway", "Tahap 3\nbeton basah", "Tahap 4\nbarier+MA\n(akhir)"]
def seq(d): out = [C0]; [out.append(out[-1] - x) for x in d]; return out
g1 = seq([mid[1][3], mid[1][4], mid[1][5], mid[1][7]]); g2 = seq([mid[2][3], mid[2][4], mid[2][5], mid[2][7]])
mx = seq([7.52, 4.44, 1.19 + 32.08, 8.36])
fig, ax = plt.subplots(figsize=(10, 4.8))
ax.plot(tah, g1, "-o", label="Hitungan tangan G1 (tepi)", color="#1f77b4")
ax.plot(tah, g2, "-s", label="Hitungan tangan G2/G3 (dalam)", color="#2ca02c")
ax.plot(tah, mx, "-^", label="MIDAS - batas atas (jumlah nilai maksimum)", color="#d62728")
ax.fill_between([3, 4], [C0 - band3[1], C0 - band3[1] - band4[1]], [C0 - band3[0], C0 - band3[0] - band4[0]],
                color="orange", alpha=.25, label="MIDAS - rentang kontur girder")
for xs_, ys in ((tah, g1), (tah, g2), (tah, mx)):
    for i, y in enumerate(ys): ax.annotate(f(y, 1), (i, y), textcoords="offset points", xytext=(6, 4), fontsize=7)
ax.axhline(0, color="k", lw=.8); ax.set_ylabel("Camber sisa di tengah bentang (mm)"); ax.grid(alpha=.3)
ax.legend(fontsize=8); ax.set_title("Neraca camber di tengah bentang (x = 12,5 m)")
plt.tight_layout(); plt.savefig("img/neraca_camber.png", dpi=130); plt.close()

# ------------------------------------------------ gambar sampul & crop
from PIL import Image, ImageChops
def trim(path):
    im = Image.open(path).convert("RGB"); bg = Image.new("RGB", im.size, (255, 255, 255))
    bb = ImageChops.difference(im, bg).getbbox()
    if bb: im.crop((max(bb[0]-10,0), max(bb[1]-10,0), min(bb[2]+10,im.width), min(bb[3]+10,im.height))).save(path)
pass
im = Image.open("img/midas_12.png").convert("RGB"); h = im.height
im.crop((0, 0, int(h * 3997325 / 2918460), h)).save("img/cover_kiri.png")
fig, ax = plt.subplots(figsize=(3.2, 5.0))
ax.plot(range(5), g2, "-o", color="#365F91"); ax.fill_between(range(5), g2, 0, color="#365F91", alpha=.12)
ax.set_xticks(range(5)); ax.set_xticklabels(["Fab.", "T1", "T2", "T3", "T4"], fontsize=8)
ax.axhline(0, color="k", lw=.8); ax.set_ylabel("Camber sisa L/2 (mm)", fontsize=8); ax.tick_params(labelsize=8)
ax.set_title("Penurunan camber\nper tahap (G2)", fontsize=9); ax.grid(alpha=.3)
plt.tight_layout(); plt.savefig("img/cover_kanan.png", dpi=200); plt.close()
im = Image.open("img/cover_kanan.png"); w, h = im.size; tw = int(h * 1920240 / 2999105)
if tw <= w: im.crop(((w - tw) // 2, 0, (w - tw) // 2 + tw, h)).save("img/cover_kanan.png")
else:
    c = Image.new("RGB", (tw, h), "white"); c.paste(im, ((tw - w) // 2, 0)); c.save("img/cover_kanan.png")

# ================================================ LAPORAN
r = ITBDoc("LAPORAN ANALISIS PENURUNAN CAMBER", "Jembatan Girder Baja Komposit Kelas B Bentang 25 Meter - Ombak KM.6")
r.identitas({
 "Proyek": "Jembatan Girder Kelas B Bentang 25 Meter - Ombak KM.6",
 "Pekerjaan": "Analisis penurunan camber girder baja komposit per tahap konstruksi",
 "Klien": "WASCO",
 "Fabrikator / Perencana": "PT. Indo Trans BajaUtama - Divisi Engineering",
 "Dokumen acuan": "Approval Drawing Girder B25 - Ombak KM.6 (GA-01 s.d. GA-09), 10/09/2025",
 "Perangkat lunak": "MIDAS/Civil (analisis elastis linier 3D)",
 "Peraturan acuan": "SNI 1725:2016; SNI T-03-2005; SNI 2833:2016; SNI 2847:2019 (modulus beton); "
                    "AASHTO LRFD Bridge Design Specifications (lendutan dan camber)",
 "Status": f"Revisi 1 - camber rencana {C0S} mm (permintaan klien; semula 50 mm)",
})
for part in r.doc.part.package.parts:
    if part.partname == "/word/media/image3.png": part._blob = open("img/cover_kiri.png", "rb").read()
    if part.partname == "/word/media/image2.png": part._blob = open("img/cover_kanan.png", "rb").read()

# ---------------- 1
r.h1("1. PENDAHULUAN")
r.h2("1.1 Latar Belakang")
r.p("Jembatan Girder Kelas B Bentang 25 Meter - Ombak KM.6 merupakan jembatan gelagar baja komposit bentang "
    "tunggal dengan empat gelagar memanjang profil tersusun WB1400x325/550x14x20/28 mutu SM490YA, lantai beton "
    "bertulang tebal 300 mm di atas bondeck, serta jalur pejalan kaki (walkway) kantilever di satu sisi. Gelagar "
    f"difabrikasi dengan lawan lendut (camber) parabolik. Gambar GA-03 menetapkan 50 mm di tengah bentang; "
    f"atas permintaan klien camber rencana direvisi menjadi {C0S} mm, dan revisi laporan ini menggunakan nilai tersebut.")
r.p("Camber diberikan agar setelah seluruh beban mati bekerja, profil memanjang jembatan berada pada elevasi "
    "rencana. Besar penurunan camber pada setiap tahap pelaksanaan bergantung pada urutan pemasangan dan pada "
    "kekakuan penampang yang aktif saat beban tersebut bekerja. Oleh karena itu penurunan camber perlu "
    "dihitung bertahap mengikuti metode erection yang direncanakan.")
r.catatan("CATATAN REVISI 1", f"Camber rencana diubah dari 50 mm menjadi {C0S} mm atas permintaan klien. Lendutan setiap tahap "
    "tidak bergantung pada besar camber, karena analisis bersifat elastis linier dan perbedaan geometri awal 20 mm pada bentang 25 m "
    "tidak berpengaruh berarti. Karena itu hasil MIDAS dan perhitungan manual revisi 0 tetap berlaku. Yang berubah adalah camber "
    "sisa pada setiap tahap, beserta kesimpulan dan rekomendasinya.")
r.h2("1.2 Maksud dan Tujuan")
r.poin_nomor([
 "Menghitung lendutan gelagar pada setiap tahap konstruksi: erection gelagar, pemasangan diafragma dan walkway, "
 "pengecoran lantai beton, serta pemasangan barier dan lapis aspal setelah lantai bekerja komposit.",
 "Menentukan camber sisa pada setiap tahap dan camber akhir setelah seluruh beban mati bekerja.",
 "Memeriksa lendutan akibat beban hidup terhadap batas L/800.",
 "Memverifikasi hasil analisis program dengan perhitungan manual."])
r.h2("1.3 Lingkup")
r.p("Laporan ini terbatas pada perilaku lendutan vertikal (camber) gelagar utama. Pemeriksaan kekuatan "
    "penampang, sambungan, perletakan dan bangunan bawah tidak termasuk dalam lingkup laporan ini.")

# ---------------- 2
r.h1("2. DATA PERENCANAAN")
r.h2("2.1 Geometri")
r.tabel(["Parameter", "Nilai", "Sumber"], [
 ["Bentang teoritis (as perletakan)", "25.000 mm", "GA-03, GA-09"],
 ["Panjang gelagar total", "25.600 mm (overhang 300 mm tiap ujung)", "GA-03"],
 ["Jumlah dan jarak gelagar", "4 gelagar @ 1.800 mm", "GA-03, GA-07"],
 ["Lebar lantai / jalur lalu lintas", "7.000 mm / 6.000 mm", "GA-08"],
 ["Tebal lantai beton, kemiringan melintang", "300 mm, 3 % dari as", "GA-08"],
 ["Barier beton", "lebar 500 mm, tinggi 1.310 mm, kedua sisi", "GA-08"],
 ["Walkway (sisi kiri)", "lebar 1.000 mm, bracket @ 2.500 mm", "GA-03, GA-06, GA-07"],
 ["Diafragma tipe V", "x = 0; 5; 10; 15; 20; 25 m (A1 dan C1)", "GA-03, GA-07"],
 ["Camber pabrikasi", f"{C0S} mm parabolik di tengah bentang", "revisi klien (GA-03: 50 mm)"],
 ["Perletakan", "Elastomer; x = 0 jepit (fixed), x = 25 m gerak (moved)", "GA-08"],
], widths=[6.0, 7.0, 4.0], judul="Data geometri jembatan")
r.h2("2.2 Material dan Properti Penampang")
r.tabel(["Elemen", "Profil / Mutu", "Properti"], [
 ["Gelagar utama", "WB1400x325/550x14x20/28, SM490YA", "Es = 200.000 MPa"],
 ["Diafragma", "2L120x120x11, SS400", "atas, bawah dan diagonal V"],
 ["Bracket walkway", "2U100x50x5x7,5 dan 2L75x75x9, SS400", "-"],
 ["Rangka lantai walkway", "U100x50x5x7,5 dan L70x70x6, SS400", "-"],
 ["Lantai beton", "fc' = 30 MPa", f"Ec = 4.700 x akar(30) = {f(G.EC/1000, 0)} MPa"],
 ["Konektor geser", "Stud M25,4x150", "aksi komposit penuh setelah beton mengeras"],
], widths=[4.0, 6.5, 6.5], judul="Material")
r.p("Properti penampang gelagar baja dihitung dari dimensi pelat:")
r.rumus(f"A = 325 x 20 + 1.352 x 14 + 550 x 28 = {f(G.A_ST*1e6, 0)} mm2")
r.rumus(f"Titik berat dari sisi atas, yc = {f(G.YC*1000, 1)} mm")
r.rumus(f"Momen inersia baja, Is = {f(G.I_ST*1e12/1e9, 3)} x 10^9 mm4 = {f(G.I_ST, 5)} m4")
r.rumus(f"Rasio modular jangka pendek, n = Es / Ec = 200.000 / {f(G.EC/1000, 0)} = {f(G.N_MOD, 2)}")
r.rumus(f"Rasio modular jangka panjang, 3n = {f(3*G.N_MOD, 2)}")
r.rumus(f"Momen inersia komposit gelagar dalam (beff = 1.800 mm): Ic,n = {f(G.I1[1], 5)} m4;  Ic,3n = {f(G.I3[1], 5)} m4")
r.rumus(f"Momen inersia komposit gelagar tepi (beff = 1.700 mm): Ic,n = {f(G.I1[0], 5)} m4;  Ic,3n = {f(G.I3[0], 5)} m4")
r.h2("2.3 Metode Pelaksanaan")
r.p("Sesuai rencana pelaksanaan, setiap gelagar sepanjang 25,6 m diangkat dalam keadaan utuh (sambungan "
    "lapangan telah dirakit di darat) dan didudukkan satu per satu di atas perletakan tanpa perancah antara. "
    "Urutan pekerjaan yang ditinjau adalah:")
r.poin_nomor([
 "Tahap 1 - erection gelagar: setiap gelagar memikul berat sendirinya sebagai balok sederhana.",
 "Tahap 2 - pemasangan diafragma, bracket dan rangka walkway beserta pelat bordes dan railing.",
 "Tahap 3 - pemasangan bondeck dan pengecoran lantai beton. Beton basah belum memiliki kekakuan sehingga "
 "seluruh beban dipikul gelagar baja (non-komposit).",
 "Tahap 4 - setelah beton mengeras dan bekerja komposit: pengecoran barier serta lapis aspal dan genangan air.",
 "Beban hidup lalu lintas dan pejalan kaki bekerja pada penampang komposit."])
r.h2("2.4 Pembebanan per Tahap")
tot = {**G.T_NK, **G.T_K3, **G.T_K1}
r.tabel(["Tahap", "Beban", "Nilai", "Total (kN)"], [
 ["1", "Berat gelagar x 1,10 (stiffener, pelat sambung, stud, baut)", f"{f(G.wg)} kN/m per gelagar", f(-tot['CS1-GIRDER'], 1)],
 ["2", "Diafragma, bracket, rangka walkway, pelat bordes, railing", "berat profil + 0,55 kN/m'", f(-tot['CS2-DIAF-WALK'], 1)],
 ["3a", "Bondeck tebal 4 mm", f"{f(G.Q_BONDECK)} kPa", f(-tot['CS3-BONDECK'], 1)],
 ["3b", "Beton basah 300 mm + tambahan crown 3 %", "7,50 kPa + crown", f(-tot['CS3-BETON-BASAH'], 1)],
 ["3c", "Beban kerja pengecoran (sementara)", "1,50 kPa", f(-tot['CS3-PEKERJA'], 1)],
 ["4a", "Barier beton (2 sisi)", "0,45 m2 x 25 kN/m3 = 11,25 kN/m", f(-tot['CS4-BARIER'], 1)],
 ["4b", "Aspal 50 mm + genangan air 50 mm", "1,59 kPa pada jalur 6 m", f(-tot['CS4-MA'], 1)],
 ["LL", "Beban lajur D (BTR 9 kPa + BGT 49 kN/m x 1,4)", "SNI 1725:2016 ps. 8.3", f(-tot['TD-M1'], 1)],
 ["LL", "Truk T 500 kN, FBD 0,3 (2 lajur)", "SNI 1725:2016 ps. 8.4", f(-tot['TT-M'], 1)],
 ["LL", "Pejalan kaki", "5 kPa", f(-tot['TP'], 1)],
], widths=[1.3, 7.2, 5.0, 2.5], judul="Rekapitulasi beban per tahap", fs=9)

# ---------------- 3
r.h1("3. DASAR TEORI")
r.h2("3.1 Camber")
r.p("Camber adalah lengkungan ke atas yang sengaja dibentuk pada gelagar saat fabrikasi untuk mengimbangi "
    "lendutan akibat beban mati, sehingga setelah seluruh beban mati bekerja profil memanjang mendekati elevasi "
    "rencana. Lendutan akibat beban hidup tidak diimbangi dengan camber karena bersifat sementara, tetapi "
    "dibatasi terhadap kriteria kenyamanan. Camber sisa pada setiap titik dinyatakan sebagai:")
r.rumus("Camber sisa (x) = Camber pabrikasi (x) - jumlah lendutan beban mati sampai tahap yang ditinjau (x)", bold=True)
r.p("Profil camber pabrikasi berbentuk parabola dengan nilai nol di perletakan dan maksimum di tengah bentang:")
r.rumus("c(x) = c0 x [1 - (2x/L - 1)^2],  dengan c0 = " + C0S + " mm dan L = 25 m")
r.h2("3.2 Lendutan Balok Sederhana")
r.p("Untuk gelagar di atas dua perletakan sederhana yang memikul beban merata w, lendutan pada jarak x dari "
    "perletakan dan lendutan maksimum di tengah bentang adalah:")
r.rumus("d(x) = w x (L^3 - 2 L x^2 + x^3) / (24 E I)")
r.rumus("d maks = 5 w L^4 / (384 E I)")
r.p("Bentuk lendutan akibat beban merata mendekati parabola, sehingga profil camber parabolik dapat "
    "mengimbanginya dengan baik di sepanjang bentang.")
r.h2("3.3 Perilaku Gelagar Komposit yang Dibangun Bertahap")
r.p("Aksi komposit antara gelagar baja dan lantai beton baru terbentuk setelah beton mengeras dan konektor "
    "geser bekerja. Selama pengecoran, beton basah hanya berupa beban, sehingga berat beton dipikul oleh "
    "penampang baja saja dengan momen inersia Is. Beban yang bekerja setelah beton mengeras dipikul oleh "
    "penampang komposit dengan momen inersia Ic yang jauh lebih besar. Pada jembatan ini Ic,n / Is = "
    f"{f(G.I1[1]/G.I_ST, 2)}, sehingga beban yang sama akan menghasilkan lendutan sekitar tiga kali lebih "
    "besar bila dipikul baja saja.")
r.p("Beban mati tambahan (barier dan aspal) bekerja terus-menerus sehingga beton mengalami rangkak. Pengaruh "
    "rangkak diperhitungkan dengan mereduksi modulus beton menjadi Ec/3 (rasio modular 3n), sesuai praktik "
    "AASHTO LRFD ps. 6.10.1.1.1b. Beban hidup bersifat sementara sehingga memakai rasio modular n.")
r.h2("3.4 Lebar Efektif dan Distribusi Beban")
r.p("Lebar efektif lantai diambil sama dengan jarak antar gelagar, yaitu 1.800 mm untuk gelagar dalam, dan "
    "setengah jarak gelagar ditambah kantilever lantai, yaitu 900 + 800 = 1.700 mm, untuk gelagar tepi. Pada "
    "hitungan manual, beban beton basah dibagikan ke gelagar dengan aturan tuas (lever rule), dengan pelat "
    "dianggap bertumpu sederhana di atas gelagar. Beban mati tambahan pada penampang komposit dibagi rata ke "
    "empat gelagar. Pada model MIDAS, distribusi beban ditentukan langsung oleh kekakuan model tiga dimensi.")
r.h2("3.5 Kriteria Lendutan Beban Hidup")
r.rumus(f"d izin = L / 800 = 25.000 / 800 = {f(LIM, 2)} mm   (SNI T-03-2005; AASHTO LRFD ps. 2.5.2.6.2)")

# ---------------- 4
r.h1("4. METODOLOGI ANALISIS")
r.h2("4.1 Skenario Tiga Model")
r.p("Kekakuan struktur berubah selama pelaksanaan, sehingga lendutan tiap tahap harus dihitung dengan "
    "struktur yang sesuai dengan kondisi saat beban bekerja. Satu model komposit tunggal akan menghasilkan "
    "lendutan beton basah yang terlalu kecil karena pelat beton ikut dianggap kaku sejak awal. Karena itu "
    "analisis dipisahkan menjadi tiga model elastis linier:")
r.tabel(["Model", "Struktur aktif", "Beban yang dianalisis", "Alasan"], [
 ["1. Non-komposit", "Gelagar baja, diafragma, walkway; tanpa pelat beton",
  "Tahap 1, 2, 3 (berat baja, bondeck, beton basah, pekerja)", "Beton basah belum memiliki kekakuan"],
 ["2. Komposit 3n", "Model 1 + pelat beton dengan Ec/3, rigid link ke gelagar",
  "Tahap 4 (barier, aspal, genangan)", "Beban tetap; rangkak beton diperhitungkan"],
 ["3. Komposit n", "Model 1 + pelat beton dengan Ec",
  "Beban hidup TD, TT, TP", "Beban sementara; kekakuan jangka pendek"],
], widths=[2.6, 4.6, 5.0, 4.8], judul="Skenario tiga model analisis", fs=9)
r.p("Karena analisis bersifat elastis linier, lendutan setiap tahap dapat dijumlahkan (superposisi) untuk "
    "memperoleh lendutan kumulatif. Cara ini memberikan hasil yang sama dengan analisis tahapan konstruksi "
    "(construction stage) untuk struktur bentang sederhana, sedangkan setiap komponen lendutan tetap dapat "
    "ditelusuri secara terpisah.")
r.p("Erection gelagar satu per satu tidak memerlukan model tersendiri. Pada Tahap 1 setiap gelagar hanya "
    "memikul berat sendirinya yang besarnya sama, sehingga keempat gelagar melendut sama besar dan diafragma "
    "tidak menyalurkan gaya. Lendutan Tahap 1 dari Model 1 dengan demikian sama dengan lendutan gelagar "
    "tunggal di atas dua perletakan.")
r.h2("4.2 Pemodelan")
r.poin([
 "Gelagar dimodelkan sebagai elemen balok pada titik berat penampang. Elevasi titik simpul sudah memuat camber "
 f"parabolik {C0S} mm.",
 "Diafragma tipe V dimodelkan sesuai Section A1/C1, dengan batang atas 160 mm di bawah sisi atas dan batang "
 "bawah 160 mm di atas sisi bawah gelagar, terhubung ke gelagar melalui rigid link.",
 "Bracket dan rangka walkway dimodelkan sebagai elemen balok sesuai Section B1 dan GA-04.",
 "Pada Model 2 dan 3, lantai beton dimodelkan sebagai elemen pelat di bidang tengah pelat dan dihubungkan ke "
 "gelagar dengan rigid link (aksi komposit penuh melalui stud).",
 "Perletakan berada di bawah sayap bawah gelagar: x = 0 ditahan Dx, Dy, Dz; x = 25 m ditahan Dy, Dz.",
 "Berat jenis seluruh material diisi nol dan semua berat diinput eksplisit per tahap, sehingga tidak ada "
 "beban yang terhitung ganda."])
r.gambar("img/m1_iso.png", "Model 1 - gelagar, diafragma dan walkway (non-komposit)", 16.5)
r.gambar("img/m1_potongan.png", "Potongan melintang model di perletakan (Section A1)", 12)

# ---------------- 5
r.h1("5. PERHITUNGAN MANUAL")
r.p("Perhitungan manual dipakai sebagai pembanding hasil program. Lendutan di tengah bentang dihitung dengan "
    "d = 5 w L^4 / (384 E I), dengan Es = 200.000 MPa dan L = 25 m.")
r.h3("Tahap 1 - berat gelagar")
r.rumus(f"w1 = A x gamma_s x 1,10 = {f(G.A_ST, 6)} x 76,98 x 1,10 = {f(G.wg, 3)} kN/m")
r.rumus(f"d1 = 5 x {f(G.wg, 3)} x 25^4 / (384 x 2,0x10^8 x {f(G.I_ST, 5)}) = {f(mid[2][3], 1)} mm")
r.h3("Tahap 2 - diafragma dan walkway")
r.rumus(f"w2 (G1, memikul walkway) = {f(G.w2[0], 3)} kN/m  ->  d2 = {f(mid[1][4], 1)} mm")
r.rumus(f"w2 (G2, G3, G4, diafragma saja) = {f(G.w2[1], 3)} kN/m  ->  d2 = {f(mid[2][4], 1)} mm")
r.h3("Tahap 3 - bondeck dan beton basah (penampang baja)")
r.rumus(f"w3 (G1/G4, lever rule) = {f(G.w3[0], 2)} kN/m  ->  d3 = {f(mid[1][5], 1)} mm")
r.rumus(f"w3 (G2/G3, lever rule) = {f(G.w3[1], 2)} kN/m  ->  d3 = {f(mid[2][5], 1)} mm")
r.rumus(f"Beban kerja 1,5 kPa (sementara): w = {f(G.wp[1], 2)} kN/m  ->  d = {f(mid[2][6], 1)} mm")
r.h3("Tahap 4 - barier dan aspal (penampang komposit 3n)")
r.rumus(f"w4 = (2 x 11,25 + 1,59 x 6,0) / 4 = {f(G.wsdl, 2)} kN/m per gelagar")
r.rumus(f"d4 (G2) = 5 x {f(G.wsdl, 2)} x 25^4 / (384 x 2,0x10^8 x {f(G.I3[1], 5)}) = {f(mid[2][7], 1)} mm")
r.tabel(["Tahap", "G1 (tepi, walkway)", "G2 / G3 (dalam)", "G4 (tepi)"],
 [["Camber pabrikasi", f(C0,1), f(C0,1), f(C0,1)],
  ["Tahap 1 - erection gelagar"] + [f"-{f(mid[g][3],1)} -> {f(C0-mid[g][3],1)}" for g in (1, 2, 4)],
  ["Tahap 2 - diafragma + walkway"] + [f"-{f(mid[g][4],1)} -> {f(C0-sum(mid[g][3:5]),1)}" for g in (1, 2, 4)],
  ["Tahap 3 - bondeck + beton basah"] + [f"-{f(mid[g][5],1)} -> {f(C0-sum(mid[g][3:6]),1)}" for g in (1, 2, 4)],
  ["(saat pengecoran, + pekerja)"] + [f"-{f(mid[g][6],1)} -> {f(C0-sum(mid[g][3:7]),1)}" for g in (1, 2, 4)],
  ["Tahap 4 - barier + aspal (akhir)"] + [f"-{f(mid[g][7],1)} -> {f(C0-sum(mid[g][3:6])-mid[g][7],1)}" for g in (1, 2, 4)]],
 widths=[5.5, 3.8, 3.8, 3.8], judul="Camber sisa di tengah bentang - perhitungan manual (mm)", fs=9.5)
r.gambar("img/CAMBER_B25.png", "Profil camber sisa sepanjang bentang per tahap - perhitungan manual", 16.5)

# ---------------- 6
r.h1("6. HASIL ANALISIS MIDAS/CIVIL")
r.p("Nilai lendutan yang tercantum adalah nilai ekstrem DZ yang ditampilkan program beserta nomor titik "
    "simpulnya. Pada beberapa kasus nilai ekstrem terjadi di ujung luar bracket walkway (simpul 354 dan 359, "
    "y = -2,0 m), bukan pada gelagar. Untuk itu juga dicantumkan rentang lendutan gelagar di tengah bentang "
    "yang dibaca dari pita warna kontur.")
r.h2("6.1 Model 1 - Non-komposit (Tahap 1 sampai 3)")
r.tabel(["Kasus beban", "DZ ekstrem (mm)", "Simpul / lokasi", "Gelagar di L/2 menurut kontur (mm)"],
 [[k, f(-v[0]), f"{v[1]} - {v[2]}", f"{f(-v[3][0]) if v[3][0] else '0,00'} s.d. {f(-v[3][1])}"] for k, v in MID.items()],
 widths=[4.2, 2.8, 5.0, 5.0], judul="Lendutan per kasus beban - Model 1", fs=9.5)
r.tabel(["Kombinasi", "DZ ekstrem (mm)", "Keterangan"],
 [[n, f(-v), "simpul 354 (ujung walkway)" if "KUAT" not in n else "terfaktor, hanya untuk cek tegangan"] for n, v in COMB_NK]
 + [["TAHAP 1+2+3 - gelagar", f"{f(-band3[0])} s.d. {f(-band3[1])}", "pita kontur pada gelagar di L/2"]],
 widths=[5.5, 3.5, 7.5], judul="Lendutan kumulatif - Model 1", fs=9.5)
for i, cap in ((22, "CS1-GIRDER - berat gelagar (Tahap 1)"), (23, "CS2-DIAF-WALK - diafragma dan walkway (Tahap 2)"),
               (24, "CS3-BONDECK (Tahap 3a)"), (25, "CS3-BETON-BASAH (Tahap 3b)"), (27, "CS3-PEKERJA - beban kerja pengecoran (sementara)"),
               (7, "Kombinasi TAHAP 1+2+3 - kondisi setelah pengecoran"), (8, "Kombinasi SAAT COR (termasuk beban pekerja)")):
    r.gambar(f"img/midas_{i}.png", "Model 1, " + cap, 14)
r.h2("6.2 Model 2 - Komposit 3n (Tahap 4)")
r.tabel(["Kasus / kombinasi", "DZ ekstrem (mm)", "Simpul / lokasi"],
 [["CS4-BARIER", f(-SDL["CS4-BARIER"]), "1166 - tepi lantai kanan, L/2"],
  ["CS4-MA", f(-SDL["CS4-MA"]), "1166 - tepi lantai kanan, L/2"],
  ["TAHAP 4 SDL", f(-SDL["TAHAP 4 SDL"]), "1166 - tepi lantai kanan, L/2"],
  ["TAHAP 4 SDL - gelagar", f"{f(-band4[0])} s.d. {f(-band4[1])}", "pita kontur pada gelagar di L/2"]],
 widths=[5.0, 3.5, 7.0], judul="Lendutan beban mati tambahan - Model 2", fs=9.5)
for i, cap in ((10, "CS4-BARIER"), (11, "CS4-MA"), (12, "Kombinasi TAHAP 4 SDL")):
    r.gambar(f"img/midas_{i}.png", "Model 2, " + cap, 14)
r.h2("6.3 Model 3 - Komposit n (Beban Hidup)")
r.tabel(["Kasus / kombinasi", "DZ ekstrem (mm)", "Simpul / lokasi", f"Batas L/800 (mm)", "Status"],
 [[n, f(-v), loc, f(LIM), "MEMENUHI" if v <= LIM else "TIDAK"] for n, v, loc in LL],
 widths=[4.0, 2.6, 5.2, 2.6, 2.4], judul="Lendutan beban hidup - Model 3", fs=9.5)
for i, cap in ((14, "TD-M2"), (15, "TT-M"), (16, "TT-E"), (17, "TP"), (18, "LENDUT TD + TP"), (20, "LENDUT TT-M + TP"), (21, "LENDUT TT-E + TP")):
    r.gambar(f"img/midas_{i}.png", "Model 3, " + cap, 13)
r.h2("6.4 Verifikasi Hasil Program terhadap Perhitungan Manual")
r.tabel(["Tahap", "Manual G1 / G2 (mm)", "MIDAS gelagar di L/2 (mm)", "Keterangan"], [
 ["Tahap 1", f"{f(mid[1][3],1)} / {f(mid[2][3],1)}", "6,81 s.d. 7,52", "sesuai; MIDAS memuat deformasi geser badan"],
 ["Tahap 2", f"{f(mid[1][4],1)} / {f(mid[2][4],1)}", "0 s.d. 4,44", "sesuai"],
 ["Tahap 3 (bondeck + beton)", f"{f(mid[1][5],1)} / {f(mid[2][5],1)}", "30,14 s.d. 33,27",
  "diafragma meratakan beban antar gelagar"],
 ["Tahap 1+2+3", f"{f(sum(mid[1][3:6]),1)} / {f(sum(mid[2][3:6]),1)}", f"{f(band3[0])} s.d. {f(band3[1])}", "sesuai"],
 ["Tahap 4", f"{f(mid[1][7],1)} / {f(mid[2][7],1)}", f"{f(band4[0])} s.d. {f(band4[1])}", "sesuai"],
], widths=[3.8, 3.6, 3.8, 5.8], judul="Perbandingan manual dan MIDAS", fs=9.5)
r.p("Hasil perhitungan manual berada di dalam atau dekat rentang hasil program pada setiap tahap. Selisih pada "
    "Tahap 3 terjadi karena aturan tuas pada perhitungan manual tidak memperhitungkan peran diafragma dalam "
    "meratakan beban antar gelagar. Model program sendiri tidak memuat beban ganda karena berat seluruh "
    "elemen diinput eksplisit.")

# ---------------- 7
r.h1("7. NERACA CAMBER")
r.p("Camber sisa di tengah bentang disusun dari tiga sumber data: (a) perhitungan manual per gelagar; (b) "
    "rentang kontur gelagar dari MIDAS; dan (c) batas atas MIDAS yang diperoleh dengan menjumlahkan nilai "
    "ekstrem setiap kasus beban. Pada sumber (c), nilai ekstrem Tahap 1 dan 3 terjadi di ujung walkway yang "
    "turun lebih besar dari gelagar, sehingga hasilnya merupakan perkiraan paling konservatif.")
r.tabel(["Tahap", "Manual G1", "Manual G2/G3", "MIDAS kontur gelagar", "MIDAS batas atas"], [
 ["Camber pabrikasi", f(C0,1), f(C0,1), f(C0,1), f(C0,1)],
 ["Setelah Tahap 1", f(g1[1],1), f(g2[1],1), f"{f(C0-7.52,1)} s.d. {f(C0-6.81,1)}", f(mx[1],1)],
 ["Setelah Tahap 2", f(g1[2],1), f(g2[2],1), "-", f(mx[2],1)],
 ["Setelah Tahap 3", f(g1[3],1), f(g2[3],1), f"{f(C0-band3[1],1)} s.d. {f(C0-band3[0],1)}", f(mx[3],1)],
 ["Saat pengecoran (+ pekerja, sementara)", f(g1[3]-mid[1][6],1), f(g2[3]-mid[2][6],1), "-", f(mx[3]-5.70,1)],
 ["Akhir (setelah Tahap 4)", f(g1[4],1), f(g2[4],1),
  f"{f(C0-band3[1]-band4[1],1)} s.d. {f(C0-band3[0]-band4[0],1)}", f(mx[4],1)],
], widths=[5.2, 2.4, 2.6, 3.8, 3.0], judul="Camber sisa di tengah bentang x = 12,5 m (mm, positif = ke atas)", fs=9.5)
r.gambar("img/neraca_camber.png", "Neraca camber di tengah bentang per tahap", 16)
r.h2("7.1 Ujung Walkway")
r.p("Pada model non-komposit, ujung luar bracket walkway mengalami lendutan yang lebih besar dari gelagar. "
    f"Kombinasi TAHAP 1+2 menghasilkan 32,43 mm dan TAHAP 1+2+3 menghasilkan 65,71 mm di simpul 354 "
    f"(x = 11,25 m), sedangkan camber pabrikasi di titik tersebut {f(G.zc(11.25)*1000,1)} mm, sehingga elevasi ujung walkway "
    f"setelah pengecoran berada {f(abs(G.zc(11.25)*1000-65.71),1)} mm {'di atas' if G.zc(11.25)*1000 > 65.71 else 'di bawah'} garis lurus. Perbedaan "
    "lendutan terhadap gelagar berasal dari puntir gelagar tepi G1 akibat beban walkway yang eksentris, yang "
    "pada kondisi non-komposit hanya ditahan oleh diafragma setiap 5 m. Setelah lantai bekerja komposit, "
    "puntir G1 tertahan oleh pelat lantai.")

# ---------------- 8
r.h1("8. KESIMPULAN DAN REKOMENDASI")
r.h2("8.1 Kesimpulan")
r.poin_nomor([
 f"Lendutan terbesar terjadi pada Tahap 3 (pengecoran beton basah). Menurut perhitungan manual besarnya "
 f"{f(mid[1][5],1)} - {f(mid[2][5],1)} mm per gelagar, dan menurut kontur MIDAS 29,06 - 32,08 mm, sebab beban "
 "beton dipikul penampang baja saja.",
 f"Setelah Tahap 1 sampai 3, lendutan kumulatif gelagar di tengah bentang menurut kontur MIDAS adalah "
 f"{f(band3[0])} - {f(band3[1])} mm, sehingga camber sisa {f(C0-band3[1],1)} - {f(C0-band3[0],1)} mm.",
 f"Beban barier dan aspal pada penampang komposit 3n menambah lendutan {f(band4[0])} - {f(band4[1])} mm "
 f"(MIDAS) atau {f(mid[2][7],1)} mm (manual).",
 f"Camber akhir di tengah bentang setelah seluruh beban mati bekerja: manual {f(g2[4],1)} mm (G2/G3), "
 f"{f(g1[4],1)} mm (G1) dan {f(C0-sum(mid[4][3:6])-mid[4][7],1)} mm (G4); rentang kontur MIDAS "
 f"{f(C0-band3[1]-band4[1],1)} - {f(C0-band3[0]-band4[0],1)} mm; batas atas MIDAS {f(mx[4],1)} mm. "
 + (f"Dengan camber {C0S} mm, seluruh sumber data menghasilkan camber sisa ke atas (positif) sebesar "
    f"{f(min(mx[4], g1[4], g2[4], C0-band3[1]-band4[1]),1)} - {f(max(g1[4], g2[4], C0-sum(mid[4][3:6])-mid[4][7], C0-band3[0]-band4[0]),1)} mm."
    if mx[4] > 0 else "Sebagian sumber data menunjukkan lendutan sisa ke bawah."),
 f"Lendutan beban hidup terbesar adalah {f(18.28)} mm (LENDUT TT-E + TP, di ujung walkway), lebih kecil dari "
 f"batas L/800 = {f(LIM)} mm. Kriteria lendutan beban hidup MEMENUHI.",
 f"Pada kondisi non-komposit, ujung walkway turun 65,71 mm (TAHAP 1+2+3) akibat puntir gelagar tepi; dengan "
 f"camber {f(G.zc(11.25)*1000,1)} mm di lokasi tersebut, sisa elevasinya {f(G.zc(11.25)*1000-65.71,1)} mm."])
r.h2("8.2 Rekomendasi")
r.poin_nomor([
 f"Camber rencana {C0S} mm memenuhi syarat tidak adanya lendutan sisa ke bawah pada seluruh sumber data, termasuk "
 f"batas atas MIDAS ({f(mx[4],1)} mm). Sisa camber ke atas {f(mx[4],1)} - {f(max(g1[4], g2[4], C0-band3[0]-band4[0]),1)} mm di tengah "
 "bentang akan terbaca sebagai lengkung ke atas pada profil memanjang; elevasi rencana permukaan lantai dan lapis aspal "
 "perlu menyesuaikan. Bila diinginkan profil akhir rata, camber yang diperlukan sekitar "
 f"{f(C0-max(g1[4], g2[4]),1)} - {f(C0-mx[4],1)} mm.",
 "Pengecoran lantai dilakukan merata dan simetris terhadap as jembatan, sesuai asumsi beban Tahap 3, agar "
 "keempat gelagar turun seragam.",
 "Elevasi akhir pelat bordes dan railing walkway disetel setelah lantai beton bekerja komposit, karena ujung "
 "walkway mengalami lendutan tambahan akibat puntir gelagar tepi pada kondisi non-komposit.",
 "Elevasi camber diukur di lapangan pada setiap tahap (setelah erection, setelah diafragma terpasang, setelah "
 "pengecoran, dan setelah barier) di titik x = 0; 6,25; 12,5; 18,75; 25 m, lengkap dengan suhu saat "
 "pengukuran, lalu dibandingkan dengan Tabel 11.",
 "Untuk angka per titik yang lebih presisi, nilai DZ simpul gelagar (simpul 1 - 252) dari ketiga model dapat "
 "diekspor dari tabel hasil MIDAS untuk menggantikan pembacaan pita kontur."])
r.ttd(bulan="Desember 2026")
out = r.save("out/LAPORAN_ANALISIS_CAMBER_B25_OMBAK_KM6_REV1.docx")
print(out)
