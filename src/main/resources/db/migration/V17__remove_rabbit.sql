-- "Kanin" is no longer one of the choices. Rabbits already saved become OTHER, with
-- "Kanin" as the owner's own name for the animal (shown instead of "Annat"), so nothing is lost.
update pet set species = 'OTHER', species_other = coalesce(nullif(trim(species_other), ''), 'Kanin')
    where species = 'RABBIT';

alter table pet drop constraint pet_species_check;
alter table pet add constraint pet_species_check
    check (species in ('DOG', 'CAT', 'HORSE', 'OTHER'));
