# 😴 Mager Recorder

Versi Android dari aplikasi **Macro Recorder**: rekam ketukan & geseran di layar sekali, lalu putar ulang otomatis, bisa berulang, dan bisa dipercepat.

## Fitur
- ⏺ **Rekam**: ketukan, tekan lama, geser/swipe, plus tombol Kembali & Home
- ▶ **Putar ulang** sesuai jeda aslinya
- 🔁 **Ulangi** N kali atau tanpa batas (0)
- ⚡ **Kecepatan** 0,5x – 10x
- 🪟 **Panel melayang** yang bisa digeser, tetap tampil di atas aplikasi lain
- ✎ **Edit makro**: ganti nama, ubah jeda tiap langkah, hapus langkah
- 🛑 **Tombol Volume Bawah** = berhenti darurat
- Tidak butuh root, tidak butuh internet

## Build APK lewat GitHub (tanpa Android Studio)
1. Buat repo baru di GitHub, misalnya `mager-recorder`.
2. Upload **seluruh isi folder ini** lewat *Add file → Upload files*, lalu seret semua isi folder.
   - Tambahkan juga workflow-nya: *Add file → Create new file*, beri nama `.github/workflows/build.yml`, lalu tempel isi file `WORKFLOW-build.yml`, kemudian *Commit*.
   - (Kalau kamu memakai `MagerRecorder.zip`, folder `.github` sudah ada di dalamnya.)
3. Buka tab **Actions** dan tunggu workflow **Build APK Mager Recorder** selesai (±3–5 menit, centang hijau).
4. Klik hasil build-nya, lalu unduh **MagerRecorder-APK** di bagian *Artifacts* (bentuknya ZIP, isinya `MagerRecorder.apk`).
5. Pindahkan ke HP dan instal. Izinkan "instal dari sumber tidak dikenal" kalau diminta.

## Cara pakai di HP
1. Buka Mager Recorder → **Buka Pengaturan Aksesibilitas** → aktifkan **Mager Recorder**.
   - Di Android 13 ke atas, kalau tombolnya abu-abu: buka *Info Aplikasi → ⋮ → Izinkan setelan terbatas*, lalu coba lagi.
2. Tekan **Mulai Rekam**, lalu lakukan ketukan/geseran seperti biasa. Layar akan sedikit kemerahan selama merekam.
3. Tekan **⏹** di panel untuk berhenti. Makro otomatis tersimpan.
4. Tekan **▶** di panel (atau **Putar** di daftar) untuk memutar ulang.

> Catatan: ketikan keyboard fisik dan gerakan mouse ala Windows tidak ada di Android, jadi yang direkam adalah sentuhan layar. Saat merekam, jeda singkat (±0,1 dtk) setelah tiap sentuhan itu normal karena sentuhanmu sedang diteruskan ke aplikasi.
