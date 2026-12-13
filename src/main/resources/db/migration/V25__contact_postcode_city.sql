-- Febo: an address on the tag needs a postcode and a town too, so whoever finds the pet can
-- actually get there. The address used to be one free line; it is now three fields:
-- contact_address (the street), contact_postcode ("123 45") and contact_city.
alter table pet add column contact_postcode varchar(6);
alter table pet add column contact_city varchar(100);

-- Split addresses saved as one line when they clearly end in a postcode and a town,
-- e.g. "Storgatan 12, 123 45 Lund" or "Storgatan 12 12345 Lund". Anything else stays in
-- contact_address as it is, and the owner is asked for the postcode and town the next
-- time they save the tag.
update pet p
   set contact_address  = trim(s.m[1]),
       contact_postcode = s.m[2] || ' ' || s.m[3],
       contact_city     = trim(s.m[4])
  from (select code, regexp_match(contact_address, '^\s*(.*[^\s,])[\s,]+(\d{3}) ?(\d{2})\s+([[:alpha:]][^0-9]*?)\s*$') as m
          from pet
         where contact_address is not null) s
 where p.code = s.code
   and s.m is not null;
