-- Pets no longer have a contact email (Febo): the phone number, the name, the address and an
-- extra contact person are enough. The emails owners saved are deleted with the columns.
-- The account's own login email (app_user.email) is not touched.
alter table pet drop column contact_email;
alter table pet drop column show_contact_email;
