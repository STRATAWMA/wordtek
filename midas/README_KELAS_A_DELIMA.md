# MCT MIDAS: jembatan girder Kelas A A30 dan A20, PT. Delima Utama

File: `A30_DELIMA.mct` dan `A20_DELIMA.mct`. Format MIDAS 8.7.5, sama dengan model B25/B30 yang sudah berhasil di-run.
**Jalankan di model kosong** (File > New Project), lalu Tools > MCT Command Shell. Untuk mengubah parameter, edit `gen_kelas_a.py`, lalu jalankan `python gen_kelas_a.py`.

## Data dari gambar approval (GA-01 s.d. GA-07, 10/11/2025)
| | A30 | A20 |
|---|---|---|
| Panjang girder / bentang as perletakan | 30,0 m / 29,4 m | 20,0 m / 19,4 m |
| Girder (SM490YA) | WB1500×300×12×14, seragam | 0–6 m dan 14–20 m: WB900×280×12×14/19. 6–14 m: WB900×280/380×12×14/19 (flens bawah 380×19) |
| Sambungan lapangan | x = 6, 12, 18, 24 m (dimodelkan menerus) | x = 6, 14 m |
| Girder | 6 @ 1.600 | 6 @ 1.600 |
| Diafragma (SS400) | Λ: L120×120×8 atas/bawah, L60×60×6 diagonal. Bay tengah diafragma ujung: 2L120×120×8 + 2L60×60×6 | Λ: L120×120×8 atas/bawah, L60×60×6 diagonal. Bay tengah diafragma ujung (lateral stopper): **2L120×120×8 + 2L60×60×6** (direvisi dari siku tunggal, mengikuti A30) |
| Posisi diafragma dari ujung girder* | 0,3; 3,75; 7,10; 11,05; 15,00; 18,95; 22,90; 26,25; 29,7 | 0,3; 3,0; 6,5; 10,0; 13,5; 17,0; 19,7 |
| Elevasi batang diafragma* | 170 mm di bawah sisi atas / 160 mm di atas sisi bawah | 200 mm di bawah sisi atas / 150 mm di atas sisi bawah |
| Camber (parabolik) | 180 mm | 100 mm |
| Lantai | 9.600 = parapet 300 + trotoar 1.000 + jalan 7.000 + trotoar 1.000 + parapet 300. Pelat 250 mm K-350, crossfall 2 % | sama |
| Perletakan | elastomer 60×300×300 per girder + lateral stopper (elastomer 36×200×200) di tengah bay 3 | sama |

\* Diukur dari skala gambar denah dan detail, karena jaraknya tidak diberi dimensi. Toleransi sekitar ±0,1 m. **Mohon dikonfirmasi ke drafter.**

## Fy desain
`*DGN-MATL` memuat Fy menurut tebal pelat (JIS): SM490YA 365 (t ≤ 16) / 355 (≤ 40) / 325 MPa. SS400 245 / 235 / 215 MPa.

## Pemodelan
- **Node girder** ada di sisi atas flens atas, dengan offset penampang CT. Dengan cara ini perubahan penampang di A20 tidak menggeser as.
- **Pelat lantai** memakai elemen pelat di bidang tengah, terhubung ke girder dengan `*RIGIDLINK` (satu baris per master).
- **Diafragma** terhubung ke girder dengan rigid link pada elevasi batang atas dan bawah.
- **Perletakan:** semua titik ditahan Dz. Dx ditahan di ujung kiri saja. Dy ditahan oleh lateral stopper di kedua ujung.

## Load case (SNI 1725:2016) dan kombinasi
- **Beban mati:**
  - MS-BAJA: self-weight girder + diafragma.
  - MS-BETON: pelat 250 mm, crown 2%, trotoar 250 mm, parapet 300×500, railing.
  - MA: aspal 50 mm + genangan 50 mm.
- **Beban lalu lintas:**
  - TD-M1/M2/V: BTR 9 kPa (100% sejauh 5,5 m, 50% sisa 1,5 m) + BGT 49 kN/m × 1,4.
  - TT-M/V: 2 truk T 500 kN, FBD 0,3.
  - TT-E: 1 truk eksentris × 1,2.
  - TB: rem 250 kN.
  - TP: pejalan kaki 5 kPa di kedua trotoar.
- **Angin:** EWS dan EWL, kiri dan kanan.
- **Gempa:** EQX, EQY.
- **Suhu:** EUN ±12,5 °C.
- **Kombinasi:** 64 kombinasi (Kuat I–V, Ekstrem I, Layan I–II, Lendutan), KIND = STEEL.

## Asumsi yang WAJIB dicek
1. **Gempa:** Cs = 0,40 adalah **asumsi** (lokasi di Papua). Ganti `CS_EQ` dengan nilai dari data situs (SNI 2833:2016).
2. **Trotoar** dianggap beton solid setebal 250 mm di atas pelat. Parapet 300 × 500 mm.
3. **Diafragma tengah (DF2)** dianggap sama dengan detail DF1 (GA-05), dengan siku tunggal.
4. **Berat girder** belum termasuk stiffener 12 mm, pelat sambung, dan stud.

## Cek girder komposit
*Steel Code Check* MIDAS memeriksa girder sebagai baja telanjang dengan interaksi P+M. Gaya tarik Pu pada girder di model ini adalah pasangan gaya aksi komposit pelat–girder. Untuk laporan, kekuatan lentur girder dicek sebagai **penampang komposit** (AASHTO 6.10.7.1) dengan `cek_komposit_acs.py <file.acs> <Fy>`. Hasil dari .acs sebelumnya: A30 rasio 0,73, A20 rasio 0,49–0,56 (Fy 365/355).
