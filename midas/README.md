# MCT MIDAS Civil – Jembatan Girder B30 Kohong KM.13

File: `B30_Kohong.mct`. Format mengikuti MCT yang sudah terbukti jalan (`jembatan_a80`, MIDAS 8.7.5).
**Jalankan di model kosong** (File > New Project), lalu Tools > MCT Command Shell > Open > Run. Untuk mengubah parameter, edit `gen_b30_mct.py`, lalu jalankan `python gen_b30_mct.py`.

## Data dari gambar (WSC-APP_B30_KHOHONG)
| Item | Nilai |
|---|---|
| Fungsi | Jembatan jalan hauling Kelas B, BM100%, satu bentang sederhana |
| Bentang | 30,0 m CL perletakan (panjang girder 30,6 m, overhang 0,3 m), splice di 10,3 / 20,3 m dimodelkan menerus |
| Girder | 4 × WB1900×350/600×14×20/28 @1800 – **SM490YA** |
| Diafragma | Rangka V 2L120×120×11 (atas, bawah, diagonal) di x = 0 (A1), 6, 12, 18, 24 (C1), 30 (A1) – **SS400** |
| Walkway | Kantilever kiri 1,0 m, bracket 2U100×50×5×7,5 + strut 2L75×75×9 di x = 0, 1, 3, …, 29, 30 – **SS400** |
| Lantai | Beton fc' 30 MPa, tebal 300 mm (tepi), crossfall 3 %, lebar 7,0 m, jalur 6,0 m, barier 500 mm × 1310 mm |
| Camber | Parabolik, 50 mm di tengah bentang (masuk ke koordinat Z node) |
| Perletakan | Elastomer 600×350×45: x = 0 FIXED (Dx Dy Dz), x = 30 MOVED (Dy Dz, ada lateral stopper) |

## Load case (SNI 1725:2016)
MS_STL (baja + bondeck 4 mm + walkway), MS_CON (pelat + crown + barier), MA (aspal 50 mm + air 50 mm),
TD_M1/M2/V (BTR 9 kPa dengan aturan 100 % sejauh 5,5 m dan 50 % sisanya, BGT 49 kN/m × 1,4),
TT_M/V (2 truk T 500 kN, FBD 0,3), TT_E (1 truk eksentris × 1,2), TB 250 kN, TP 5 kPa,
EWS ±Y (2,4 kPa × 3,51 m), EWL ±Y (1,46 kN/m), EQ_X/EQ_Y, EUN +12,5 °C.

Kombinasi: ENV_LL, Kuat I–V, Ekstrem I (100/30), Layan I, Layan II, LENDUTAN-LL, ENV-KUAT, ENV-LAYAN.

## Pemodelan
- **Node girder** ada di titik berat penampang (1,132 m di bawah sisi atas).
- **Lantai** memakai elemen pelat di bidang tengah. Hubungannya ke girder memakai `*RIGIDLINK` (aksi komposit lewat stud).
- **Diafragma** memakai rigid link dari titik berat girder ke elevasi batang atas/bawah. **Bracket walkway** juga memakai rigid link ke sisi atas dan web G1.
- **Perletakan:** titik elastomer di bawah flens bawah adalah master `*RIGIDLINK`, sedangkan node girder di atasnya menjadi slave. Tidak ada batang dummy.
- **Beban merata** pada pelat diubah menjadi `*CONLOAD` di node. Beban walkway memakai `*BEAMLOAD` pada rangka U100.
- **Kombinasi** dibuat eksplisit untuk setiap kasus TD/TT (64 kombinasi, KIND = STEEL), tanpa envelope bersarang.

## Asumsi yang WAJIB dicek
1. **Gempa:** Cs = 0,32 adalah asumsi. Ganti `CS_EQ` dengan nilai dari data situs (SNI 2833).
2. **Beban hidup hanya mengikuti SNI.** Untuk jalan hauling, cek juga dump truck aktual sebagai beban khusus.
3. **Luas barier** diasumsikan ±0,45 m², dan berat walkway (pelat + handrail + fence) 0,55 kN/m'.
4. **Pelat** dimodelkan dengan tebal 300 mm seragam untuk kekakuan. Tambahan crown 3% hanya dihitung sebagai beban.
5. **Diafragma:** batang atas di 150 mm di bawah sisi atas, batang bawah di 150 mm di atas sisi bawah. Gap 2L/2U = 12 mm.
