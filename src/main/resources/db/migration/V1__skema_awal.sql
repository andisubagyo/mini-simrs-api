-- Skema awal Mini SIMRS.
-- Ditulis dengan tipe portabel (H2, MySQL 8, MariaDB, PostgreSQL 14+):
-- tidak memakai tipe ENUM (padanan tiap database berbeda), status disimpan
-- sebagai VARCHAR dengan CHECK agar nilainya tetap terkontrol.
-- Nama tabel/kolom/constraint sengaja stabil agar migrasi berikutnya mudah.

create table poli (
    kode          varchar(3)  not null primary key,
    nama          varchar(50) not null,
    kuota_harian  integer     not null
);

create table pasien (
    id             bigint       not null auto_increment primary key,
    no_rm          varchar(12)  unique,
    nik            varchar(16)  not null unique,
    no_bpjs        varchar(13)  unique,
    nama           varchar(100) not null,
    jenis_kelamin  varchar(1)   not null check (jenis_kelamin in ('L', 'P')),
    tanggal_lahir  date         not null,
    alamat         varchar(255),
    no_hp          varchar(15),
    dibuat_pada    timestamp    not null
);

create table antrean (
    id               bigint      not null auto_increment primary key,
    kode_booking     varchar(20) not null unique,
    nomor_antrean    varchar(10) not null,
    angka_antrean    integer     not null,
    pasien_id        bigint      not null references pasien (id),
    poli_kode        varchar(3)  not null references poli (kode),
    tanggal          date        not null,
    jenis_pasien     varchar(10) not null,
    status           varchar(10) not null
                     check (status in ('MENUNGGU', 'DIPANGGIL', 'DILAYANI', 'SELESAI', 'BATAL')),
    -- 0 untuk antrean aktif; id baris itu sendiri untuk antrean BATAL.
    -- Dengan begitu pasien boleh punya banyak antrean batal di poli & tanggal
    -- yang sama, tetapi hanya satu antrean aktif.
    slot_aktif       bigint      not null,
    dibuat_pada      timestamp   not null,
    diperbarui_pada  timestamp,
    unique (pasien_id, poli_kode, tanggal, slot_aktif)
);

create index idx_antrean_poli_tanggal on antrean (poli_kode, tanggal);
create index idx_antrean_tanggal on antrean (tanggal);

create table audit_log (
    id          bigint       not null auto_increment primary key,
    waktu       timestamp    not null,
    aktor       varchar(50)  not null,
    aksi        varchar(12)  not null
                check (aksi in ('CREATE', 'UPDATE', 'DELETE', 'LOGIN', 'LOGIN_GAGAL')),
    entitas     varchar(30)  not null,
    kunci       varchar(40),
    keterangan  varchar(500)
);

create index idx_audit_waktu on audit_log (waktu);

create table idempotency_record (
    id           bigint       not null auto_increment primary key,
    kunci        varchar(100) not null,
    aktor        varchar(50)  not null,
    sidik_body   varchar(64)  not null,
    status_http  integer      not null,
    respons      clob         not null,
    dibuat_pada  timestamp    not null,
    unique (kunci, aktor)
);

create index idx_idem_waktu on idempotency_record (dibuat_pada);
