-- Kunjungan klinis (encounter).
-- Dibuka saat antrean mulai DILAYANI, ditutup dengan ringkasan klinis.
-- Satu antrean hanya punya satu kunjungan; catatan klinis tidak dihapus
-- (rekam medis wajib disimpan sesuai Permenkes 24/2022).

create table kunjungan (
    id          bigint       not null auto_increment primary key,
    antrean_id  bigint       not null unique references antrean (id),
    jenis       varchar(15)  not null
                check (jenis in ('RAWAT_JALAN', 'RAWAT_INAP', 'IGD')),
    status      varchar(15)  not null
                check (status in ('BERLANGSUNG', 'SELESAI', 'BATAL')),
    keluhan     varchar(500),
    diagnosis   varchar(10),
    catatan     varchar(1000),
    mulai       timestamp    not null,
    selesai     timestamp
);

create index idx_kunjungan_mulai on kunjungan (mulai);
