# Solusi hasil code check AASHTO-LRFD12: A20 dan A30 Delima

Sumber: `Girder_20_m_delima.acs`, `Girder_30_m_delima.acs` (MIDAS/Civil 8.7.5). Hitungan ulang ada di `cek_komposit_delima.py`.

## 1. A30, elemen 102 (girder G2 di L/2), LCB 1 = KUAT I TD-M1, rasio 1,141 NG

**Penyebab.** Model memakai pelat lantai + rigid link (aksi komposit). Akibatnya momen total terbagi menjadi momen pada girder (2.245 kNm) dan pasangan gaya: girder tarik 4.184 kN, pelat tekan dengan besar yang sama. *Steel Code Check* MIDAS mengecek penampang **baja telanjang** dengan rumus interaksi P + M (6.9.2.2). Gaya tarik dari aksi komposit dihitung sebagai beban aksial murni, sehingga hasilnya 0,520 + 8/9 × (0,654 + 0,045) = 1,141. Cek ini tidak cocok untuk girder komposit.

**Cek yang benar (AASHTO 6.10.7.1, penampang komposit, momen positif):**
```
Mu_komposit = Muy + Pu x (yc_baja + ts/2) = 2.245 + 4.184 x 0,875 = 5.906 kNm
beff = 1.600 mm, ts = 250 mm, fc' = 29 MPa (K-350)
Fy 325 MPa : Mp = 7.563 kNm, Dp/Dt = 0,123 -> Mn = 7.443 kNm -> rasio 0,79  OK
Fy 365 MPa : Mp = 8.368 kNm, Dp/Dt = 0,138 -> Mn = 8.148 kNm -> rasio 0,73  OK
PNA berada di pelat (Dcp = 0), penampang kompak
```
**Tahap pengecoran (baja saja, perkiraan tangan, perlu dikonfirmasi dengan model non-komposit):**
```
Mu = [1,25 x (2,16 + 11,35) + 1,5 x 2,4] x 29,4^2 / 8 = 2.214 kNm   (girder dalam, pekerja 1,5 kPa)
Lb = 3,95 m (jarak diafragma terbesar), rt = 0,066 m, Lp = 1,67 m, Lr = 6,25 m
Mnc_LTB = 0,829 x Rpc x Myc = 3.004 kNm -> rasio 0,74  OK
```

## 2. A20, girder: OK (0,71 / 0,93 / 0,74). Dengan cek komposit, rasionya 0,49–0,60.

## 3. A20, elemen 1256 (batang bawah diafragma ujung ke lateral stopper), LCB 40 = EKSTREM I-Y TT-E, rasio 1,078 NG
- Pu tekan = 254 kN, dengan **208 kN dari gempa EQY (Cs = 0,40, ASUMSI)**.
- L120×120×8 langsing: b/t = 15 > 13,13, sehingga Q = 0,949. KL/r siku tunggal = 72 + 0,75 L/r = 88, dan φPn = 258 kN.
- A30 di lokasi yang sama memakai 2L120×120×8 (elemen 1983): rasio 0,979, juga ditentukan oleh EQ (tarik 357 kN, 321 kN dari gempa).

**Solusi, pilih salah satu dan urutkan dari yang paling sah:**
1. **Ganti Cs dengan data situs** (SNI 2833:2016, peta gempa 2017, kelas situs dari data tanah). Cs = 0,40 hanya asumsi.
2. **Pakai 2L120×120×8 + 2L60×60×6 di bay stopper A20**, seperti pada A30. File-nya: `A20_DELIMA_OPSI_2L120.mct`, dengan nomor elemen yang sama. Perkiraan rasio ≈ 0,35–0,45. Ini perubahan gambar, jadi perlu persetujuan.
3. Alternatif paling ringan: **L120×120×10**. b/t = 12 < 13,13, sehingga Q = 1. Perkiraan φPn ≈ 325 kN, rasio ≈ 0,86.

## 4. Setelan MIDAS yang perlu dibetulkan
- **Fy material:** SM490YA/YB = **365 MPa** (t ≤ 16 mm) atau **355 MPa** (16 < t ≤ 40). Saat ini MIDAS memakai 325 MPa. Ubah di Design > Steel Design > *Modify Steel Material*: A30 = 365, A20 = 355.
- **Cek girder:** pakai cek komposit (hitungan di atas, atau *Composite Steel Girder Design* di MIDAS). Jangan pakai interaksi P + M baja telanjang.
- **Jangan** mengubah K, Lb, atau faktor beban, dan jangan mematikan kombinasi EKSTREM, hanya agar hasilnya OK.

## 5. File MCT solusi
| File | Isi | Cara pakai |
|---|---|---|
| `A30_DELIMA_SOLUSI.mct` | Model layan (komposit) + `*DGN-MATL` Fy JIS (SM490YA 365/355/325; SS400 245/235/215 menurut tebal) + `*DGN-STEEL` AASHTO-LRFD12 | Model kosong → Run → Analysis → Steel Code Check |
| `A20_DELIMA_SOLUSI.mct` | sama, ditambah **bay stopper diafragma ujung memakai 2L120×120×8 + 2L60×60×6** | idem |
| `A30_DELIMA_KONSTRUKSI.mct` / `A20_DELIMA_KONSTRUKSI.mct` | Tahap pengecoran: baja saja + beton basah (lever rule) + pekerja 1,5 kPa. **Batang girder dipotong tepat di titik diafragma**, sehingga Lb = jarak diafragma (cek LTB baja telanjang valid) | Kombinasi KONSTRUKSI (1,25 DC + 1,5 pekerja) dan LENDUTAN COR |
| `cek_komposit_acs.py` | Membaca file .acs MIDAS dan menghitung rasio lentur komposit girder | `python cek_komposit_acs.py Girder_30_m.acs 365` |

**Catatan:**
- **Girder di model SOLUSI** tetap akan tampil rasio ±1,0 pada *Steel Code Check*. Ini karena cek baja telanjang P+M memang tidak berlaku untuk girder komposit. Keputusan aman/tidaknya diambil dari `cek_komposit_acs.py` (girder komposit) dan model KONSTRUKSI (girder baja saja).
- **Model KONSTRUKSI A20:** batang 3,0–6,5 m dan 13,5–17,0 m memakai penampang ujung (280×19) sampai ke diafragma. Ini konservatif, karena perubahan penampang ada di 6,0 / 14,0 m.
- **Pelat dek baja SS400 (bekisting tetap)** belum dimasukkan karena tebalnya tidak tercantum di gambar.
