package com.bankapp.payments.application.gettransfer;

import java.util.UUID;

public record GetTransferQuery(UUID transferId, UUID callerId) {}
