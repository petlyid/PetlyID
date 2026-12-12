-- Named V23: main ends at V22 (remove contact visibility).
-- When the owner reports the pet as lost. Null means it is not reported lost.
-- The public tag page then shows a clear "reported lost" banner.
alter table pet add column lost_since timestamp with time zone;
