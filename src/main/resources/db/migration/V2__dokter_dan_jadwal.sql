-- Dokter dan jadwal praktik.
-- Antrean sekarang terikat ke satu sesi dokter (jadwal_dokter), sehingga
-- kuota dihitung per sesi dan pendaftaran hanya sah pada hari dokter praktik.

create table dokter (
    id            bigint      not null auto_increment primary key,
    kode_dokter   varchar(10) not null unique,
    nama          varchar(100) not null,
    spesialisasi  varchar(60),
    no_sip        varchar(30),
    aktif         boolean     not null
);

create table jadwal_dokter (
    id           bigint     not null auto_increment primary key,
    dokter_id    bigint     not null references dokter (id),
    poli_kode    varchar(3) not null references poli (kode),
    hari         varchar(9) not null
                 check (hari in ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY',
                                 'FRIDAY', 'SATURDAY', 'SUNDAY')),
    jam_mulai    time       not null,
    jam_selesai  time       not null,
    kuota        integer    not null,
    check (jam_selesai > jam_mulai),
    check (kuota > 0),
    unique (dokter_id, poli_kode, hari, jam_mulai)
);

create index idx_jadwal_poli_hari on jadwal_dokter (poli_kode, hari);

alter table antrean add column jadwal_id bigint references jadwal_dokter (id);
create index idx_antrean_jadwal on antrean (jadwal_id, tanggal);
