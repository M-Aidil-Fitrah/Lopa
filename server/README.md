# Server Lopa

Menyimpan salinan rekaman dan target dari HP. Ditulis dengan Kotlin (Ktor) dan PostgreSQL.

## Memasang di Coolify

1. **Database**: New Resource, PostgreSQL. Biarkan "Make it publicly available" mati. Salin "Postgres URL (internal)".
2. **Server**: New Resource, pilih repo ini, lalu isi:

   | Pengaturan | Nilai |
   |---|---|
   | Build Pack | Dockerfile |
   | Base Directory | `/server` |
   | Watch Paths | `server/**` |
   | Ports Exposes | `8080` |
   | Domains | `https://` dengan subdomain sendiri, diarahkan ke IP VPS lewat A record |
   | Health Check Path | `/health` |
   | Memory Limit | `512M` |

3. **Environment Variables**:

   | Nama | Isi |
   |---|---|
   | `DATABASE_URL` | Alamat internal dari langkah 1 |
   | `LOPA_TOKEN` | Kata sandi antara HP dan server, minimal 32 karakter. Buat dengan `openssl rand -hex 32` |

4. **Cadangan**: di halaman PostgreSQL, buka Backups, jadwalkan setiap hari ke penyimpanan S3 di luar VPS.
5. Deploy, lalu buka `https://<subdomain>/health`. Jawabannya `ok`.
6. Di Lopa: Pengaturan, Sinkronisasi, isi alamat dan token yang sama.

## Memulihkan cadangan

```bash
pg_restore --clean --if-exists --no-owner -d "$DATABASE_URL" cadangan.dmp
```

## API

Semua alamat kecuali `/health` membutuhkan `Authorization: Bearer <token>`.

| Alamat | Fungsi |
|---|---|
| `PUT /v1/recordings/{id}` | Simpan satu rekaman beserta titik GPS-nya, JSON terkompresi gzip. `409` kalau server punya versi yang lebih baru |
| `GET /v1/recordings?since=<ms>` | Ringkasan yang berubah setelah waktu itu |
| `GET /v1/recordings/{id}` | Satu rekaman lengkap |
| `PUT /v1/items/{kind}/{id}` | Simpan satu data kecil, misalnya target. `409` kalau server punya versi yang lebih baru |
| `GET /v1/items` | Semua data kecil, termasuk tanda yang sudah dihapus |
| `GET /health` | `ok` kalau server dan databasenya hidup |

## Mengembangkan

```bash
./gradlew test
```

Ujinya menjalankan PostgreSQL sendiri, jadi tidak ada yang perlu dipasang.
