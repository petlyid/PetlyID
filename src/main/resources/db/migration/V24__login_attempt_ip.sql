-- Login rate limiting also per visitor address (see LoginAttemptService): an email is now
-- locked only for the address that keeps guessing, so a stranger can no longer lock the
-- owner out, and one address can only try a few emails. Old rows count as "unknown".
alter table login_attempt add column ip varchar(64) not null default 'unknown';

drop index login_attempt_email_time_idx;
create index login_attempt_email_ip_time_idx on login_attempt (email, ip, attempted_at);
create index login_attempt_ip_time_idx on login_attempt (ip, attempted_at);
