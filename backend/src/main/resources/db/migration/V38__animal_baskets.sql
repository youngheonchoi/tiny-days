-- Personal farm data: deleted with the farm on withdrawal.
create table gm_basket_schedule (
    farm_id uuid primary key references gm_farm(farm_id) on delete cascade,
    arrival_dtm timestamp with time zone not null,
    first_basket boolean not null default true
);
create table gm_animal_basket (
    basket_id uuid primary key,
    farm_id uuid not null references gm_farm(farm_id) on delete cascade,
    source_id uuid not null,
    collected_dtm timestamp with time zone not null,
    ready_dtm timestamp with time zone not null,
    opened_dtm timestamp with time zone,
    constraint uq_basket_source unique(farm_id, source_id)
);
create index ix_basket_farm on gm_animal_basket(farm_id, opened_dtm);
-- Retire point gifts without changing historical migrations.
delete from gm_farm_gift;
