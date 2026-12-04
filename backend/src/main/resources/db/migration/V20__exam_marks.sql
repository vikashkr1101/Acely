-- Study "exam style": a question can carry marks (2 / 5 / 10). Null = an ordinary interview-style
-- question. The marks awarded are never stored — they are computed from the 0-100 score.
alter table questions add column marks integer;
