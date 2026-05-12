package com.example.rpc.market.app;

import com.example.rpc.market.api.MarketplaceCatalogService;
import com.example.rpc.market.api.SellerCenterService;
import com.example.rpc.market.api.TradeWorkflowService;
import com.example.rpc.market.api.UserAccountService;

import java.util.List;

public final class MarketplaceScenarioRunner {
    private final UserAccountService userAccountService;
    private final MarketplaceCatalogService catalogService;
    private final TradeWorkflowService tradeWorkflowService;
    private final SellerCenterService sellerCenterService;
    private final InteractionHistory history;

    public MarketplaceScenarioRunner(
            UserAccountService userAccountService,
            MarketplaceCatalogService catalogService,
            TradeWorkflowService tradeWorkflowService,
            SellerCenterService sellerCenterService,
            InteractionHistory history
    ) {
        this.userAccountService = userAccountService;
        this.catalogService = catalogService;
        this.tradeWorkflowService = tradeWorkflowService;
        this.sellerCenterService = sellerCenterService;
        this.history = history;
    }

    public void run(String[] args) {
        if (args.length == 0 || "demo".equals(args[0])) {
            runDemo();
            return;
        }
        switch (args[0]) {
            case "login" -> runLogin(args);
            case "search" -> runSearch(args);
            case "detail" -> runDetail(args);
            case "preview" -> runPreview(args);
            case "submit" -> runSubmit(args);
            case "dashboard" -> runDashboard(args);
            case "history" -> printHistory();
            default -> printUsage();
        }
    }

    private void runDemo() {
        System.out.print(runDemoText());
    }

    public String runDemoText() {
        StringBuilder output = new StringBuilder();
        UserAccountService.LoginResult login = login("linzheng", "123456");
        appendLine(output, formatLogin(login));

        MarketplaceCatalogService.CatalogSearchResult search = search("switch", "DIGITAL", "", false, 300_000);
        appendLine(output, formatSearch(search));

        MarketplaceCatalogService.ItemDetailResult detail = catalogService.getItemDetail("IT1002");
        history.add("DETAIL@" + detail.providerId() + "=IT1002");
        appendLine(output, formatDetail(detail));

        TradeWorkflowService.OrderPreview preview = tradeWorkflowService.previewOrder(
                new TradeWorkflowService.OrderPreviewRequest(
                        login.user().userId(),
                        "IT1002",
                        1,
                        "SELF_PICKUP",
                        "ESCROW",
                        true
                )
        );
        history.add("PREVIEW@" + preview.providerId() + "=" + preview.totalCent());
        appendLine(output, formatPreview(preview));

        TradeWorkflowService.OrderReceipt receipt = tradeWorkflowService.submitOrder(
                new TradeWorkflowService.OrderSubmitRequest(
                        login.user().userId(),
                        "IT1002",
                        1,
                        "SELF_PICKUP",
                        "ESCROW",
                        true,
                        "LZ-2026"
                )
        );
        history.add("SUBMIT@" + receipt.providerId() + "=" + receipt.orderNo());
        appendLine(output, formatReceipt(receipt));

        SellerCenterService.SellerDashboard dashboard = sellerCenterService.getDashboard("U2002");
        history.add("DASHBOARD@" + dashboard.providerId() + "=" + dashboard.sellerId());
        appendLine(output, formatDashboard(dashboard));
        appendLine(output, historyText());
        return output.toString();
    }

    private void runLogin(String[] args) {
        if (args.length < 3) {
            System.out.println("登录用法: login 用户名 密码");
            return;
        }
        System.out.println(formatLogin(login(args[1], args[2])));
    }

    private void runSearch(String[] args) {
        String keyword = args.length > 1 ? args[1] : "";
        String category = args.length > 2 ? args[2] : "";
        String campus = args.length > 3 ? args[3] : "";
        boolean onlyNegotiable = args.length > 4 && Boolean.parseBoolean(args[4]);
        int maxPriceCent = args.length > 5 ? parsePriceToCent(args[5]) : 0;
        System.out.println(formatSearch(search(keyword, category, campus, onlyNegotiable, maxPriceCent)));
    }

    private void runDetail(String[] args) {
        if (args.length < 2) {
            System.out.println("详情用法: detail 商品编号");
            return;
        }
        MarketplaceCatalogService.ItemDetailResult detail = catalogService.getItemDetail(args[1]);
        history.add("DETAIL@" + detail.providerId() + "=" + detail.item().itemId());
        System.out.println(formatDetail(detail));
    }

    private void runPreview(String[] args) {
        if (args.length < 7) {
            System.out.println("预览用法: preview 买家编号 商品编号 数量 配送方式 支付方式 是否见面验货后付款");
            return;
        }
        TradeWorkflowService.OrderPreview preview = tradeWorkflowService.previewOrder(
                new TradeWorkflowService.OrderPreviewRequest(
                        args[1],
                        args[2],
                        Integer.parseInt(args[3]),
                        args[4],
                        args[5],
                        Boolean.parseBoolean(args[6])
                )
        );
        history.add("PREVIEW@" + preview.providerId() + "=" + preview.totalCent());
        System.out.println(formatPreview(preview));
    }

    private void runSubmit(String[] args) {
        if (args.length < 8) {
            System.out.println("下单用法: submit 买家编号 商品编号 数量 配送方式 支付方式 是否见面验货后付款 联系暗号");
            return;
        }
        TradeWorkflowService.OrderReceipt receipt = tradeWorkflowService.submitOrder(
                new TradeWorkflowService.OrderSubmitRequest(
                        args[1],
                        args[2],
                        Integer.parseInt(args[3]),
                        args[4],
                        args[5],
                        Boolean.parseBoolean(args[6]),
                        args[7]
                )
        );
        history.add("SUBMIT@" + receipt.providerId() + "=" + receipt.orderNo());
        System.out.println(formatReceipt(receipt));
    }

    private void runDashboard(String[] args) {
        if (args.length < 2) {
            System.out.println("看板用法: dashboard 卖家编号");
            return;
        }
        SellerCenterService.SellerDashboard dashboard = sellerCenterService.getDashboard(args[1]);
        history.add("DASHBOARD@" + dashboard.providerId() + "=" + dashboard.sellerId());
        System.out.println(formatDashboard(dashboard));
    }

    private UserAccountService.LoginResult login(String username, String password) {
        UserAccountService.LoginResult result = userAccountService.login(new UserAccountService.AuthRequest(username, password));
        history.add("LOGIN@" + result.providerId() + "=" + result.user().username());
        return result;
    }

    public String loginText(String username, String password) {
        return formatLogin(login(username, password));
    }

    private MarketplaceCatalogService.CatalogSearchResult search(
            String keyword,
            String category,
            String campus,
            boolean onlyNegotiable,
            int maxPriceCent
    ) {
        MarketplaceCatalogService.CatalogSearchResult result = catalogService.search(
                new MarketplaceCatalogService.SearchItemsRequest(keyword, category, campus, onlyNegotiable, maxPriceCent)
        );
        history.add("SEARCH@" + result.providerId() + "=" + result.totalCount());
        return result;
    }

    public String searchText(String keyword, String category, String campus, boolean onlyNegotiable, int maxPriceCent) {
        return formatSearch(search(keyword, category, campus, onlyNegotiable, maxPriceCent));
    }

    public String detailText(String itemId) {
        MarketplaceCatalogService.ItemDetailResult detail = catalogService.getItemDetail(itemId);
        history.add("DETAIL@" + detail.providerId() + "=" + detail.item().itemId());
        return formatDetail(detail);
    }

    public String previewText(
            String buyerId,
            String itemId,
            int quantity,
            String deliveryMode,
            String paymentMode,
            boolean inspectBeforePay
    ) {
        TradeWorkflowService.OrderPreview preview = tradeWorkflowService.previewOrder(
                new TradeWorkflowService.OrderPreviewRequest(
                        buyerId,
                        itemId,
                        quantity,
                        deliveryMode,
                        paymentMode,
                        inspectBeforePay
                )
        );
        history.add("PREVIEW@" + preview.providerId() + "=" + preview.totalCent());
        return formatPreview(preview);
    }

    public String submitText(
            String buyerId,
            String itemId,
            int quantity,
            String deliveryMode,
            String paymentMode,
            boolean inspectBeforePay,
            String contactCode
    ) {
        TradeWorkflowService.OrderReceipt receipt = tradeWorkflowService.submitOrder(
                new TradeWorkflowService.OrderSubmitRequest(
                        buyerId,
                        itemId,
                        quantity,
                        deliveryMode,
                        paymentMode,
                        inspectBeforePay,
                        contactCode
                )
        );
        history.add("SUBMIT@" + receipt.providerId() + "=" + receipt.orderNo());
        return formatReceipt(receipt);
    }

    public String dashboardText(String sellerId) {
        SellerCenterService.SellerDashboard dashboard = sellerCenterService.getDashboard(sellerId);
        history.add("DASHBOARD@" + dashboard.providerId() + "=" + dashboard.sellerId());
        return formatDashboard(dashboard);
    }

    public String historyText() {
        return MarketplaceResultFormatter.history(history.all());
    }

    private int parsePriceToCent(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        double yuan = Double.parseDouble(value);
        return (int) Math.round(yuan * 100);
    }

    private String formatLogin(UserAccountService.LoginResult result) {
        return MarketplaceResultFormatter.login(result);
    }

    private String formatSearch(MarketplaceCatalogService.CatalogSearchResult result) {
        return MarketplaceResultFormatter.search(result);
    }

    private String formatDetail(MarketplaceCatalogService.ItemDetailResult result) {
        return MarketplaceResultFormatter.detail(result);
    }

    private String formatPreview(TradeWorkflowService.OrderPreview preview) {
        return MarketplaceResultFormatter.preview(preview);
    }

    private String formatReceipt(TradeWorkflowService.OrderReceipt receipt) {
        return MarketplaceResultFormatter.receipt(receipt);
    }

    private String formatDashboard(SellerCenterService.SellerDashboard dashboard) {
        return MarketplaceResultFormatter.dashboard(dashboard);
    }

    private void printHistory() {
        System.out.println(historyText());
    }

    private void appendLine(StringBuilder output, String line) {
        output.append(line).append(System.lineSeparator());
    }

    private void printUsage() {
        System.out.println("可用命令:");
        System.out.println("  demo");
        System.out.println("  login 用户名 密码");
        System.out.println("  search [关键词] [分类] [校区] [仅看可议价] [最高价格/元]");
        System.out.println("  detail 商品编号");
        System.out.println("  preview 买家编号 商品编号 数量 配送方式 支付方式 是否见面验货后付款");
        System.out.println("  submit 买家编号 商品编号 数量 配送方式 支付方式 是否见面验货后付款 联系暗号");
        System.out.println("  dashboard 卖家编号");
        System.out.println("  history");
        System.out.println("配送方式: SELF_PICKUP, CAMPUS_EXPRESS, DORM_DROP");
        System.out.println("支付方式: ESCROW, CAMPUS_CARD, BANK_TRANSFER");
    }
}
