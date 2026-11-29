# Game Space

Launcher game Android yang gratis total: tanpa iklan, tanpa token/energi, tanpa akun.

## Fitur
- **Tab Game**: grid game kamu. Ketuk untuk main, tekan lama untuk menghapus.
- **Tab Tambah**: semua aplikasi terpasang. Game yang ditandai Android terdeteksi otomatis.
- **Tab Lab**: nyalakan/matikan panel mengambang dan beri izin yang dibutuhkan.
- **Panel mengambang**: gelembung merah yang bisa digeser di atas game. Ketuk untuk membuka:
  - RAM terpakai, suhu baterai, persen baterai, refresh rate layar (update tiap detik)
  - Bersihkan RAM (menutup proses latar)
  - Jangan Ganggu on/off
  - Tutup panel

## Cara build
**Android Studio**: File > Open > pilih folder `GameSpace`, tunggu Gradle sync, lalu klik Run ▶.

**Tanpa Android Studio (GitHub)**: upload folder ini ke repo GitHub baru. Tab Actions akan
membangun APK otomatis; unduh dari bagian Artifacts lalu pasang di HP.

## Ganti nama / warna
- Nama aplikasi: `app/src/main/res/values/strings.xml`
- Warna tema: `MainActivity.kt` (`darkColorScheme`)
- Ikon: `app/src/main/res/drawable/ic_fg.xml`

## Batasan
- FPS game asli tidak ditampilkan: Android tidak memberi akses itu tanpa root/Shizuku.
- Bersihkan RAM hanya menutup proses latar yang diizinkan Android, efeknya kecil di Android baru.
