package com.example.rpc.market.provider;

import com.example.rpc.framework.annotation.LocalComponent;
import com.example.rpc.market.api.MarketplaceCatalogService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@LocalComponent
public final class MarketplaceRepository {
    private final Map<String, StoredUser> usersById = new LinkedHashMap<>();
    private final Map<String, StoredUser> usersByUsername = new LinkedHashMap<>();
    private final Map<String, StoredItem> itemsById = new LinkedHashMap<>();

    public MarketplaceRepository() {
        seedUsers();
        seedItems();
    }

    public StoredUser authenticate(String username, String password) {
        StoredUser user = usersByUsername.get(normalize(username));
        if (user == null || !user.password().equals(password)) {
            throw new IllegalArgumentException("Invalid username or password");
        }
        return user;
    }

    public StoredUser findUser(String userId) {
        StoredUser user = usersById.get(userId);
        if (user == null) {
            throw new IllegalArgumentException("Unknown user: " + userId);
        }
        return user;
    }

    public StoredItem findItem(String itemId) {
        StoredItem item = itemsById.get(itemId);
        if (item == null) {
            throw new IllegalArgumentException("Unknown item: " + itemId);
        }
        return item;
    }

    public List<StoredItem> search(MarketplaceCatalogService.SearchItemsRequest request) {
        String keyword = normalize(request.keyword());
        String category = normalize(request.category());
        String campus = normalize(request.campus());
        int maxPriceCent = request.maxPriceCent() <= 0 ? Integer.MAX_VALUE : request.maxPriceCent();

        return itemsById.values().stream()
                .filter(item -> item.statusTag().equals("ON_SALE"))
                .filter(item -> keyword.isBlank()
                        || normalize(item.title()).contains(keyword)
                        || normalize(item.description()).contains(keyword)
                        || item.tags().stream().map(this::normalize).anyMatch(tag -> tag.contains(keyword)))
                .filter(item -> category.isBlank() || normalize(item.category()).equals(category))
                .filter(item -> campus.isBlank() || normalize(item.campus()).equals(campus))
                .filter(item -> !request.onlyNegotiable() || item.negotiable())
                .filter(item -> item.priceCent() <= maxPriceCent)
                .toList();
    }

    public List<StoredItem> findItemsBySeller(String sellerId) {
        return itemsById.values().stream()
                .filter(item -> item.sellerId().equals(sellerId))
                .filter(item -> item.statusTag().equals("ON_SALE"))
                .toList();
    }

    private void seedUsers() {
        addUser(new StoredUser("U1001", "linzheng", "123456", "buyer", "Yangpu", 92, true, "188****8842"));
        addUser(new StoredUser("U1002", "hanmei", "buyer321", "buyer", "Minhang", 84, true, "136****5520"));
        addUser(new StoredUser("U2001", "chenxi", "seller123", "seller", "Xuhui", 96, true, "139****6631"));
        addUser(new StoredUser("U2002", "zhoumo", "seller456", "seller", "Yangpu", 88, true, "137****2098"));
    }

    private void seedItems() {
        addItem(new StoredItem(
                "IT1001",
                "U2001",
                "ThinkPad X1 Carbon 2022",
                "DIGITAL",
                "Xuhui",
                368_000,
                "95% new, original charger included, battery cycle normal.",
                "95_NEW",
                false,
                "ON_SALE",
                1,
                List.of("office", "lightweight", "graduate"),
                List.of("SELF_PICKUP", "CAMPUS_EXPRESS"),
                "Meet at the library lobby on working days after 18:00.",
                "2026-04-10 20:30",
                186
        ));
        addItem(new StoredItem(
                "IT1002",
                "U2002",
                "Nintendo Switch OLED",
                "DIGITAL",
                "Yangpu",
                155_000,
                "Includes dock, protective case and Zelda cartridge.",
                "90_NEW",
                true,
                "ON_SALE",
                1,
                List.of("gaming", "weekend", "console"),
                List.of("SELF_PICKUP", "DORM_DROP"),
                "Can inspect on site before confirming the deal.",
                "2026-04-12 09:10",
                243
        ));
        addItem(new StoredItem(
                "BK2001",
                "U2001",
                "Postgraduate Math Notes Set",
                "BOOK",
                "Xuhui",
                8_800,
                "Bound notes plus 3 mock papers, suitable for engineering exam prep.",
                "WELL_USED",
                true,
                "ON_SALE",
                2,
                List.of("exam", "notes", "engineering"),
                List.of("SELF_PICKUP", "CAMPUS_EXPRESS"),
                "Seller can split the set if buyer only needs key chapters.",
                "2026-04-14 13:45",
                98
        ));
        addItem(new StoredItem(
                "HM3001",
                "U2002",
                "Dorm Mini Fridge",
                "HOME",
                "Yangpu",
                68_000,
                "Cooling works well, minor scratch on the right side.",
                "80_NEW",
                true,
                "ON_SALE",
                1,
                List.of("dorm", "summer", "appliance"),
                List.of("SELF_PICKUP", "DORM_DROP"),
                "Need two people to move it. Elevator available.",
                "2026-04-08 17:20",
                135
        ));
        addItem(new StoredItem(
                "SP4001",
                "U2001",
                "Yonex Badminton Racket",
                "SPORTS",
                "Xuhui",
                42_000,
                "Fresh stringing completed last month, suitable for doubles.",
                "90_NEW",
                false,
                "ON_SALE",
                1,
                List.of("badminton", "club", "sports"),
                List.of("SELF_PICKUP", "CAMPUS_EXPRESS"),
                "Pickup near the stadium gate after 19:00.",
                "2026-04-11 11:05",
                121
        ));
    }

    private void addUser(StoredUser user) {
        usersById.put(user.userId(), user);
        usersByUsername.put(normalize(user.username()), user);
    }

    private void addItem(StoredItem item) {
        itemsById.put(item.itemId(), item);
    }

    private String normalize(String text) {
        return text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
    }

    public record StoredUser(
            String userId,
            String username,
            String password,
            String role,
            String campus,
            int reputationScore,
            boolean verified,
            String maskedContact
    ) {
    }

    public record StoredItem(
            String itemId,
            String sellerId,
            String title,
            String category,
            String campus,
            int priceCent,
            String description,
            String conditionLabel,
            boolean negotiable,
            String statusTag,
            int stock,
            List<String> tags,
            List<String> deliveryModes,
            String pickupNote,
            String postedAt,
            int viewCount
    ) {
    }
}
