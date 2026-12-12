-- Every text field on the pet takes up to 50 characters (Febo), so the owner's own name for
-- the animal ("Annat") needs room for 50 instead of 40. Making a column wider keeps all data.
alter table pet alter column species_other type varchar(50);
