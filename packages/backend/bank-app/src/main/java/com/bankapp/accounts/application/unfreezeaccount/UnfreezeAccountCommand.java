package com.bankapp.accounts.application.unfreezeaccount;

import java.util.UUID;

public record UnfreezeAccountCommand(UUID accountId, UUID callerId) {}
