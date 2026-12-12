-- An optional second person to call if the owner can't be reached: a name and a phone number.
-- Shown on the pet's page when filled in (that is what it is for).
alter table pet add column second_contact_name varchar(100);
alter table pet add column second_contact_phone varchar(50);
