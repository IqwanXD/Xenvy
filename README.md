# Xenvy

![Platform](https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white)
![Min SDK](https://img.shields.io/badge/minSdk-21-blue)
![Version](https://img.shields.io/badge/version-0.32-orange)
![Language](https://img.shields.io/badge/language-Java-b07219)
![License](https://img.shields.io/badge/license-MIT-green)
![Open Source](https://img.shields.io/badge/open%20source-%E2%9D%A4-red)

Xenvy adalah aplikasi Android sederhana untuk menghubungkan perangkat ke **proxy HTTP gratis** yang tercepat dan paling stabil, lengkap dengan pilihan negara dan pemantauan kecepatan secara realtime.

## Fitur

- **Pilih negara** lewat dropdown, atau biarkan Xenvy memilih dari semua proxy.
- **Seleksi otomatis**: semua kandidat diuji paralel, lalu proxy dengan latensi dan jitter terkecil dipakai.
- **Failover**: proxy yang putus otomatis diganti dengan cadangan, atau dicari ulang.
- **Kecepatan realtime** unduh dan unggah, diukur lewat proxy yang aktif.
- **Durasi koneksi** dan latensi proxy yang sedang dipakai.
- **Tema gelap dan terang**, bisa diganti dari ikon di header.
- Koneksi berjalan di latar belakang (foreground service) dengan notifikasi yang bisa dihentikan langsung dari panel notifikasi.

## Persyaratan

- Android 5.0 (API 21) atau lebih baru.
- Akses untuk mengubah proxy sistem, lewat salah satu cara berikut:
  - **Shizuku** (direkomendasikan, tanpa root), atau
  - **Root** (`su`).

## Cara Pakai

1. Buka Xenvy, lalu lewati layar pembuka dengan mengetuk layar.
2. Pilih negara (opsional) lewat dropdown.
3. Ketuk tombol power untuk menghubungkan.
4. Ketuk lagi untuk memutuskan.

## Build

Proyek ini tidak memakai AndroidX, AppCompat, atau Material. Buka folder `KoneksiAman` di Android Studio lalu jalankan build seperti biasa, atau dari terminal dengan Gradle 8.13:

```bash
gradle :app:assembleDebug
```

Setiap push ke `main`/`master` dan setiap tag `v*` juga dibangun otomatis oleh GitHub Actions (`.github/workflows/build.yml`) dan menghasilkan artefak `Xenvy-debug-apk`.

## Struktur Singkat

| Berkas | Fungsi |
| --- | --- |
| `XenvyService.java` | Pemilik koneksi: foreground service, notifikasi, dan status yang dibagikan ke layar |
| `ProxyController.java` | Ambil daftar proxy, seleksi, pemasangan, monitor, dan pengukur kecepatan |
| `MainActivity.java` | Layar utama: negara, tombol power, timer, dan kecepatan |
| `WelcomeActivity.java` | Layar pembuka dengan animasi orbit, bintang, dan perisai |
| `CountryPicker.java` | Dropdown pilih negara |
| `Ui.java` | Tema, warna, font, dan toast |
| `core/` | Bagian Shizuku API |

## Peringatan

Proxy gratis tidak dijamin aman atau privat. Jangan kirim data sensitif (kata sandi, data pribadi, transaksi) saat terhubung. Xenvy hanya membantu memilih dan memasang proxy, dan tidak mengenkripsi lalu lintas Anda.

## Lisensi

Proyek ini dilisensikan di bawah [MIT License](LICENSE).

```
MIT License

Copyright (c) 2026 Xenvy contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
