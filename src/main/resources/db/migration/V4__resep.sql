-- Resep obat per kunjungan.
-- Satu kunjungan bisa punya banyak baris obat. Baris resep hanya ditambah
-- selama kunjungan BERLANGSUNG; setelah SELESAI rekam medis tidak diubah.

create table resep (
    id            bigint       not null auto_increment primary key,
    kunjungan_id  bigint       not null references kunjungan (id),
    obat          varchar(150) not null,
    dosis         varchar(50)  not null,
    jumlah        integer      not null check (jumlah > 0),
    aturan_pakai  varchar(100),
    dibuat_pada   timestamp    not null
);

create index idx_resep_kunjungan on resep (kunjungan_id);
