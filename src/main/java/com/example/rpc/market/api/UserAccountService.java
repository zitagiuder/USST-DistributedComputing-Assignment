package com.example.rpc.market.api;

import java.util.List;

public interface UserAccountService {
    LoginResult login(AuthRequest request);

    record AuthRequest(String username, String password) {
    }

    record MarketplaceUser(
            String userId,
            String username,
            String role,
            String campus,
            int reputationScore,
            boolean verified,
            String maskedContact
    ) {
    }

    record LoginResult(
            String providerId,
            MarketplaceUser user,
            List<String> welcomeTips,
            List<String> coupons
    ) {
    }
}
