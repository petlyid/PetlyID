-- Named V21: V19 (remove pet email) and V20 (feedback form) are taken by other changes.
-- When the owner reports the pet as lost. Null means it is not reported lost.
-- The public tag page then shows a clear "reported lost" banner.
alter table pet add column lost_since timestamp with time zone;
