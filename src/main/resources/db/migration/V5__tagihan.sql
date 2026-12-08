-- Tagihan per kunjungan
-- Satu kunjungan punya satu tagihan; tagihan punya banyak baris biaya.
-- Setelah lunas, tagihan dikunci (lihat TagihanService).

create table tagihan (
    id             bigint      not null auto_increment primary key,
    kunjungan_id   bigint      not null unique references kunjungan (id),
    status         varchar(15) not null
                   check (status in ('BELUM_DIBAYAR', 'LUNAS')),
    dibayar_pada   timestamp,
    dibuat_pada    timestamp   not null
);

create table tagihan_item (
    id           bigint       not null auto_increment primary key,
    tagihan_id   bigint       not null references tagihan (id),
    keterangan   varchar(150) not null,
    kategori     varchar(15)  not null
                 check (kategori in ('KONSULTASI', 'OBAT', 'TINDAKAN', 'ADMINISTRASI')),
    harga        bigint       not null check (harga >= 0),
    dibuat_pada  timestamp    not null
);

create index idx_tagihan_item_tagihan on tagihan_item (tagihan_id);
