package com.bankapp.accounts.application.getaccount;

import com.bankapp.accounts.domain.AccountRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GetAccountHandler {

    private final AccountRepository accounts;

    public GetAccountHandler(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional(readOnly = true)
    public Optional<AccountView> handle(GetAccountQuery query) {
        return accounts
            .findById(query.accountId())
            .filter(a -> a.isOwnedBy(query.callerId()))
            .map(AccountView::from);
    }
}
