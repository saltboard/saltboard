# Saltboard — data Garmin Anda, tampil memikat, di Android

**Bahasa Indonesia** · [Deutsch](README.de.md) · [English](../../README.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md)

Saltboard adalah aplikasi Android gratis dan bersumber terbuka yang menampilkan data Garmin Connect **milik Anda sendiri** dengan cara yang lebih tenang dan ramah. Ini proyek hobi, tidak resmi, dan tidak berafiliasi dengan Garmin.

> **Tahap awal pengembangan.** Selama nomor versinya diawali 0 (0.x), Saltboard bisa banyak berubah di setiap rilis: fitur, layar, dan setelan bisa berpindah, berubah, atau hilang. Versi 1.0.0 akan hadir saat masukan pengguna menunjukkan bahwa aplikasi ini sudah siap. Versi dengan akhiran `-beta` (misalnya `0.2.0-beta.1`) adalah pratinjau dari rilis dengan nomor tersebut.

## Mengapa Saltboard

- **Data Anda dalam sekali lihat**: **Hari ini** menampilkan hari Anda (langkah, tidur, denyut jantung, HRV, Body Battery, stres), **Tren** menampilkan satu minggu atau satu bulan, **Aktivitas** menampilkan olahraga Anda dengan peta, grafik, dan lap, sedangkan **Saya** menampilkan perkembangan Anda selama berbulan-bulan dan bertahun-tahun, misalnya VO2max dan denyut jantung istirahat dibandingkan dengan nilai Anda yang biasa.
- **Mengutamakan privasi sejak awal**: tanpa akun, tanpa server Saltboard, tanpa pelacakan penggunaan, tanpa iklan. Data Anda tetap berada di ponsel Anda.
- **Kunci Anda sendiri**: Saltboard membaca data Anda langsung dari [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api) resmi Garmin dengan kunci yang hanya Anda miliki.
- **Pendamping Garmin Connect**: aplikasi ini hanya membaca dan tidak pernah menulis apa pun ke akun Garmin Anda.
- **Delapan belas bahasa**: Arab, Belanda, Indonesia, Inggris, Italia, Jepang, Jerman, Korea, Polandia, Portugis (Brasil dan Portugal), Prancis, Rusia, Sinhala, Spanyol, Tamil, dan Tionghoa (Sederhana dan Tradisional).

## Tangkapan layar

Datanya rekaan dan bukan milik orang sungguhan. Tangkapan layar menampilkan aplikasi dalam bahasa Inggris.

<table>
<tr>
<td align="center" valign="top" width="33%"><b>Hari ini</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="Hari ini: langkah menuju target, aktivitas hari itu, Body Battery, menit intensitas, kalori, dan tidur" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Tren</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="Tren, satu bulan: rata-rata langkah per hari dan kalender yang menandai hari-hari ketika target tercapai" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Aktivitas</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="Aktivitas: daftar berisi lari, bersepeda, renang, dan olahraga lain, masing-masing dengan warnanya sendiri" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>Satu aktivitas</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="Satu aktivitas: sesi wakesurf dengan ombak, waktu di atas ombak, jarak, dan jalurnya di peta" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Saya</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="Saya: VO2max dari tahun ke tahun, usia kebugaran, dan denyut jantung istirahat" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Gambar untuk dibagikan</b><br>
<a href="../screenshots/share-image.webp"><img alt="Gambar untuk dibagikan: lari dengan rute, jarak, durasi, dan pace, di atas ilustrasi pelari di pantai saat matahari terbenam" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## Unduh

| Saluran | Penjelasan | Unduh | Halaman rilis |
|---|---|---|---|
| **Stabil** | Rilis terbaru (beta 0.x hingga 1.0.0). Mulailah dari sini. | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [rilis terbaru](https://github.com/saltboard/saltboard/releases/latest) |
| **Nightly** | Dibuat sekali setiap malam jika ada perubahan. Bisa bermasalah. | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [nightly terbaru](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **Canary** | Dibuat ulang setelah setiap perubahan. Paling mungkin bermasalah. | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [canary](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **Persyaratan**: ponsel ARM 64-bit dengan Android 12 atau yang lebih baru. Saltboard tidak tersedia di Google Play.
- **Berpindah saluran**: ketiganya ditandatangani dengan kunci yang sama sehingga Anda bisa berpindah antarsaluran; Android hanya memasang versi yang lebih tinggi di atas versi yang lebih rendah. **Setelan → Pembaruan** dapat memberi tahu Anda tentang versi baru di saluran Anda (nonaktif secara default).
- **Memeriksa hasil unduhan**: catatan rilis mencantumkan SHA-256 file APK dan sidik jari sertifikat penandatanganannya.

## Mulai menggunakan

1. **Pasang**: buka APK yang sudah diunduh dan izinkan pemasangan dari sumber tersebut. Play Protect mungkin memperingatkan tentang developer yang tidak dikenal (_Detail lainnya → Tetap instal_).
2. **Buat kunci Personal API Anda**: masuk ke Garmin Connect di web dan buka **Settings → Personal API Key** (<https://connect.garmin.com/app/settings/personalApiToken>); tombol **Buat kunci** di Saltboard membuka halaman yang sama. Ketuk **Create Key**, baca dan setujui ketentuan Personal API dari Garmin, lalu salin kuncinya. Kunci hanya ditampilkan satu kali.
3. **Masuk**: buka Saltboard, tempelkan kunci, lalu ketuk **Masuk**. Kunci disimpan dalam bentuk terenkripsi di ponsel Anda.

### Aturan untuk kunci Anda

Aturan ini berasal dari ketentuan dan tanya jawab Personal API Garmin:

- **Hanya untuk Anda**: setiap pengguna memerlukan kuncinya sendiri, untuk akses pribadi dan nonkomersial ke datanya sendiri. Saltboard tidak pernah menyertakan kunci.
- **Jangan pernah membagikannya**: jangan kepada teman, jangan di laporan masalah, jangan di tangkapan layar.
- **Kunci akan kedaluwarsa**: setelah jangka waktu yang Anda pilih saat membuatnya (30 hari hingga satu tahun). Buat kunci baru, lalu gunakan **Setelan → Ganti kunci**. Jangka waktu yang lebih pendek membatasi kerugian jika suatu saat ponsel Anda disusupi.
- **Akses bisa dibatasi**: Garmin dapat membatasi atau menangguhkan akses. Karena itu, Saltboard menyimpan data di ponsel dan tidak pernah memuat ulang hari yang sudah berakhir.

## Pendamping Garmin Connect, bukan pengganti

Anda tetap memerlukan aplikasi **Garmin Connect**. Aplikasi itulah yang menyinkronkan jam tangan Anda, dan di sanalah Anda mengelola perangkat, setelan, target, latihan, program latihan, dan semua fitur sosial. Saltboard hanya **membaca** data Anda dan menampilkannya dengan cara berbeda; setiap aktivitas memiliki tombol **Buka di Garmin Connect**.

**Tidak resmi.** Saltboard adalah proyek independen. Saltboard tidak berafiliasi dengan, didukung, atau disponsori oleh Garmin. Garmin, Garmin Connect, Body Battery, dan merek Garmin lainnya adalah merek dagang dari Garmin Ltd. atau anak perusahaannya; Saltboard menggunakan nama-nama ini hanya untuk menyebutkan asal data Anda dan tidak menampilkan logo Garmin.

## Privasi

Kunci dan data Anda tetap berada di ponsel Anda. Tidak ada server Saltboard dan tidak ada pelacakan penggunaan, dan data Anda tidak pernah dibagikan, dijual, atau digunakan untuk melatih model AI. Aplikasi ini hanya terhubung ke Garmin (data Anda), OpenFreeMap (peta), dan GitHub (paling banyak sekali sehari: untuk mengetahui apakah pembaruan diwajibkan dan, jika Anda mengaktifkan pemeriksaan pembaruan, apakah ada versi yang lebih baru). Jika Anda mengaktifkan foto profil Garmin, foto itu dimuat dari server yang ditentukan Garmin. Rinciannya ada di [kebijakan privasi](../../PRIVACY.md) (dalam bahasa Inggris).

## Dibuat dengan AI

Saltboard dibuat dengan AI. Semua teksnya juga dibuat oleh AI: teks bahasa Inggris ditulis dengan AI, dan bahasa lainnya, termasuk halaman ini, diterjemahkan dari bahasa Inggris dengan AI tanpa ditinjau oleh penutur asli. AI bisa membuat kesalahan: di kode, di angka, dan di teks.

- **Kata yang salah**: laporkan di aplikasi (**Setelan → Bahasa → Laporkan kesalahan terjemahan**) atau lewat formulir [kesalahan terjemahan](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml).
- **Hal lain yang tampak salah**: gunakan formulir [laporan bug](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml). Jangan pernah melampirkan kunci atau data kesehatan Anda.

## Bukan saran medis

Saltboard menampilkan tren dari perangkat Garmin Anda, bukan saran medis. Aplikasi ini ditujukan untuk kebugaran umum, bukan alat kesehatan, dan tidak dimaksudkan untuk mendiagnosis, mengobati, atau mencegah penyakit apa pun. Jika Anda merasa tidak sehat, konsultasikan dengan dokter.

---

Hal lainnya ada di [README berbahasa Inggris](../../README.md).
