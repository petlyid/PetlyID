-- Named V18: V11 to V17 are taken on main; V19 and up are kept for other changes waiting to be merged.
-- When the owner reports the pet as lost. Null means it is not reported lost.
-- The public tag page then shows a clear "reported lost" banner.
alter table pet add column lost_since timestamp with time zone;
