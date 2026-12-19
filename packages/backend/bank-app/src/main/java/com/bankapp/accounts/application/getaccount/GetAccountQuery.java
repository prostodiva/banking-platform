package com.bankapp.accounts.application.getaccount;

import java.util.UUID;

public record GetAccountQuery(UUID accountId, UUID callerId) {}
