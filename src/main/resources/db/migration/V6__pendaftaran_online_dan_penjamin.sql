-- Pendaftaran online: permintaan pasien -> konfirmasi petugas.
-- slot_pending = 0 selama MENUNGGU_KONFIRMASI, = id saat selesai; unique index
-- di atasnya menegakkan "satu permintaan tertunda per NIK + poli + tanggal"
-- tanpa partial index yang tidak portabel (pola sama dengan antrean.slot_aktif).

create table pendaftaran_online (
    id              bigint       not null auto_increment primary key,
    kode            varchar(20)  not null unique,
    nama            varchar(100) not null,
    nik             varchar(16)  not null,
    no_bpjs         varchar(13),
    no_hp           varchar(15),
    jenis_kelamin   varchar(1)   not null check (jenis_kelamin in ('L', 'P')),
    tanggal_lahir   date         not null,
    poli_kode       varchar(3)   not null references poli (kode),
    jadwal_id       bigint       references jadwal_dokter (id),
    tanggal         date         not null,
    keluhan         varchar(500) not null,
    penjamin        varchar(10)  not null
                    check (penjamin in ('TUNAI', 'BPJS', 'ASURANSI')),
    nomor_polis     varchar(30),
    status          varchar(20)  not null
                    check (status in ('MENUNGGU_KONFIRMASI', 'DIKONFIRMASI', 'DITOLAK')),
    alasan_tolak    varchar(255),
    slot_pending    bigint       not null,
    antrean_id      bigint       unique references antrean (id),
    dibuat_pada     timestamp    not null,
    ditangani_pada  timestamp,
    ditangani_oleh  varchar(50)
);

create unique index idx_pendaftaran_pending
    on pendaftaran_online (nik, poli_kode, tanggal, slot_pending);
create index idx_pendaftaran_status on pendaftaran_online (status, tanggal);

alter table kunjungan add column penjamin varchar(10);
alter table kunjungan add column nomor_polis varchar(30);
