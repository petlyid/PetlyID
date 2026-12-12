-- No more "Visa på djurets sida" switches (Febo): every contact detail the owner fills in is
-- shown on the pet's page. A name or address an owner chose to hide is deleted, not made
-- public, since they never agreed to show it. The phone number was always shown and stays.
update pet set contact_name = null where show_contact_name = false;
update pet set contact_address = null where show_contact_address = false;
alter table pet drop column show_contact_name;
alter table pet drop column show_contact_phone;
alter table pet drop column show_contact_address;
