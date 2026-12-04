-- A user can hide a resume highlight they don't want to be asked about (for example one the reader
-- got wrong). Hidden highlights are kept, never asked about, and can be shown again.
alter table resume_claims add column hidden boolean not null default false;
