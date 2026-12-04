# B25 Ombak KM.6: analisis penurunan camber

> **Revisi 1 (camber rencana 70 mm, permintaan klien):** `gen_b25.py` memakai CAMBER = 0,070. Tabel camber di bawah adalah revisi 0 (50 mm). Angka revisi 1 ada di `CAMBER_B25.csv` dan laporan `LAPORAN_ANALISIS_CAMBER_B25_OMBAK_KM6_REV1`. Lendutan per tahap tidak berubah.

Gambar: APPROVAL DRAWING GIRDER B25 (PT Indo Trans Bajautama). Bentang 25,0 m (girder 25,6 m), 4 × **WB1400×325/550×14×20/28** @1800, diafragma V 2L120×120×11 @5000, walkway kiri dengan bracket @2500, lantai fc' 30 tebal 300 mm, camber pabrikasi **50 mm**.
Erection: **setiap girder 25,6 m diangkat utuh, satu per satu**, tanpa perancah.

## Tiga model, sesuai kekakuan di tiap tahap
| File | Struktur yang memikul | Load case |
|---|---|---|
| `B25_1_NONKOMPOSIT.mct` | Baja saja (girder + diafragma + walkway), tanpa pelat | CS1-GIRDER, CS2-DIAF-WALK, CS3-BONDECK, CS3-BETON-BASAH, CS3-PEKERJA |
| `B25_2_KOMPOSIT_3n.mct` | Komposit, Ec/3 (rangkak, jangka panjang) | CS4-BARIER, CS4-MA |
| `B25_3_KOMPOSIT_n.mct` | Komposit, Ec (jangka pendek) | TD-M1, TD-M2, TT-M, TT-E, TP (cek L/800 = 31,25 mm) |

Setiap MCT dijalankan di **model kosong** masing-masing. Semua material diberi berat jenis 0, karena semua berat diinput eksplisit per tahap. Jadi tidak ada beban yang terhitung dua kali dengan *SELFWEIGHT*.

**Camber sisa di satu titik = 50 mm (pabrikasi) − DZ CS1 − DZ CS2 − DZ CS3 (model 1) − DZ TAHAP 4 SDL (model 2).**

## Hitungan tangan di tengah bentang (pembanding hasil MIDAS)
| Tahap | G1 (tepi, sisi walkway) | G2/G3 (dalam) | G4 (tepi) |
|---|---|---|---|
| 0. Camber pabrikasi | 50,0 | 50,0 | 50,0 |
| 1. Girder di-erect (berat sendiri × 1,10) | −7,1 → **42,9** | −7,1 → **42,9** | −7,1 → **42,9** |
| 2. + diafragma + walkway | −3,6 → **39,3** | −1,0 → **41,9** | −1,0 → **41,9** |
| 3. + bondeck + beton basah (baja saja) | −28,7 → **10,6** | −34,6 → **7,3** | −28,7 → **13,2** |
| (sementara saat cor, + pekerja 1,5 kPa) | −5,3 → 5,4 | −5,6 → 1,7 | −5,3 → 7,9 |
| 4. + barier + MA (komposit 3n) | −7,6 → **3,0** | −7,5 → **−0,2** | −7,6 → **5,5** |

Profil lengkap per 2,5 m ada di `CAMBER_B25.csv` dan `CAMBER_B25.png`.
Nilai penampang: I baja = 0,01234 m⁴. I komposit = 0,0384 m⁴ (n = 7,8) dan 0,0272 m⁴ (3n).

**Kesimpulan awal:** camber 50 mm hampir habis termakan beban mati. Sisa akhirnya sekitar 0–5 mm, jadi profil akhir jembatan **praktis rata**. Tahap paling kritis adalah **pengecoran beton basah**, yang menurunkan 29–35 mm karena hanya dipikul baja.

## Asumsi
1. Berat girder dan diafragma dikali 1,10 untuk stiffener 8/20 mm, pelat sambung, stud, dan baut.
2. Beton basah dibagi ke girder dengan lever rule (pelat dianggap tumpuan sederhana di atas girder). Beban walkway dipikul G1 saja.
3. Barier dicor **setelah** lantai komposit. Barier + MA dibagi rata ke 4 girder pada hitungan tangan; di MIDAS dibagi oleh model.
4. Beban pekerja 1,5 kPa saat pengecoran bersifat sementara, tidak mengurangi camber permanen.
5. Lebar efektif pelat: girder dalam 1,8 m, girder tepi 1,7 m.
