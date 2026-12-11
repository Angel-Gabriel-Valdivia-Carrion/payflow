-- accounts: balance = money the customer owns, held_amount = part of it reserved by active holds.
-- available = balance - held_amount (never stored, always derived).
CREATE TABLE accounts (
    id          UUID           PRIMARY KEY,
    owner_name  VARCHAR(120)   NOT NULL,
    balance     NUMERIC(19, 2) NOT NULL DEFAULT 0,
    held_amount NUMERIC(19, 2) NOT NULL DEFAULT 0,
    version     BIGINT         NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ    NOT NULL,
    updated_at  TIMESTAMPTZ    NOT NULL,
    -- Last line of defence: even a bug in Java cannot create money or overdraw an account.
    CONSTRAINT chk_accounts_balance_non_negative CHECK (balance >= 0),
    CONSTRAINT chk_accounts_held_non_negative    CHECK (held_amount >= 0),
    CONSTRAINT chk_accounts_held_within_balance  CHECK (held_amount <= balance)
);

-- funds_holds: a reservation of money on an account, identified by an external reference
-- (later: the transfer id). The UNIQUE reference makes "place hold" idempotent.
CREATE TABLE funds_holds (
    id         UUID           PRIMARY KEY,
    account_id UUID           NOT NULL REFERENCES accounts (id),
    reference  VARCHAR(100)   NOT NULL,
    amount     NUMERIC(19, 2) NOT NULL,
    status     VARCHAR(20)    NOT NULL,
    created_at TIMESTAMPTZ    NOT NULL,
    updated_at TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_funds_holds_reference UNIQUE (reference),
    CONSTRAINT chk_funds_holds_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_funds_holds_status CHECK (status IN ('ACTIVE', 'CAPTURED', 'RELEASED'))
);

CREATE INDEX idx_funds_holds_account_id ON funds_holds (account_id);
