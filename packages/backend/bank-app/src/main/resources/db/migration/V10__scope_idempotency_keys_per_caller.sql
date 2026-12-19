alter table transfers add column caller_id uuid;

update transfers t
set caller_id = a.owner_id
from accounts a
where a.id = t.from_account_id;

alter table transfers alter column caller_id set not null;

alter table transfers drop constraint transfers_idempotency_key_key;

alter table transfers
    add constraint uq_transfers_caller_idempotency_key
    unique (caller_id, idempotency_key);
