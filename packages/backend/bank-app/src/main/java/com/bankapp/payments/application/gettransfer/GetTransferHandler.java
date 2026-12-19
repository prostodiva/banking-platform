package com.bankapp.payments.application.gettransfer;

import com.bankapp.payments.domain.TransferRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.bankapp.accounts.application.port.AccountOwnershipQuery;
import com.bankapp.payments.domain.Transfer;

@Service
public class GetTransferHandler {

    private final TransferRepository transfers;
    private final AccountOwnershipQuery ownership;

    public GetTransferHandler(
        TransferRepository transfers,
        AccountOwnershipQuery ownership
    ) {
        this.transfers = transfers;
        this.ownership = ownership;
    }

    @Transactional(readOnly = true)
    public Optional<TransferView> handle(GetTransferQuery query) {
        return transfers
            .findById(query.transferId())
            .filter(t -> ownsEitherAccount(t, query.callerId()))
            .map(TransferView::from);
    }

    private boolean ownsEitherAccount(Transfer transfer, UUID callerId) {
        return ownership.ownerOf(transfer.getFromAccountId())
                .filter(callerId::equals)
                .isPresent()
            || ownership.ownerOf(transfer.getToAccountId())
                .filter(callerId::equals)
                .isPresent();
    }
}
