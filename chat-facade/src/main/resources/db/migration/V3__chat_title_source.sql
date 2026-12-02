-- Who named the chat: DEFAULT (nobody yet), FIRST_MESSAGE, MODEL or USER; a USER title is never replaced.
alter table chat add column title_source text not null default 'DEFAULT';

-- The summary is asked of the model once per chat, whatever its outcome.
alter table chat add column title_requested boolean not null default false;

update chat set title_source = 'USER' where title not in ('Новый чат', 'New chat');
