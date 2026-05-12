package com.example.rpc.market.provider;

import com.example.rpc.framework.annotation.Inject;
import com.example.rpc.framework.annotation.RpcService;
import com.example.rpc.market.api.UserAccountService;

import java.util.List;

@RpcService(interfaceClass = UserAccountService.class)
public final class DefaultUserAccountService implements UserAccountService {
    @Inject
    private MarketplaceRepository repository;

    @Override
    public LoginResult login(AuthRequest request) {
        if (request == null || isBlank(request.username()) || isBlank(request.password())) {
            throw new IllegalArgumentException("Username and password must not be blank");
        }
        MarketplaceRepository.StoredUser user = repository.authenticate(request.username(), request.password());
        MarketplaceUser profile = toProfile(user);
        return new LoginResult(
                MarketNodeProfile.providerId(),
                profile,
                List.of(
                        "Complete the deal in a monitored public area on campus.",
                        "Check serial number and accessories before confirming receipt."
                ),
                List.of(
                        "Seller review coupon: RMB 5 off service fee next month.",
                        "Dorm delivery slot can be locked for 30 minutes after order creation."
                )
        );
    }

    private MarketplaceUser toProfile(MarketplaceRepository.StoredUser user) {
        return new MarketplaceUser(
                user.userId(),
                user.username(),
                user.role(),
                user.campus(),
                user.reputationScore(),
                user.verified(),
                user.maskedContact()
        );
    }

    private boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
