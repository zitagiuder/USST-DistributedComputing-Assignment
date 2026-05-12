package com.example.rpc.market.app;

import com.example.rpc.market.api.MarketplaceCatalogService;
import com.example.rpc.market.api.SellerCenterService;
import com.example.rpc.market.api.TradeWorkflowService;
import com.example.rpc.market.api.UserAccountService;

import java.util.List;

public final class MarketplaceResultFormatter {
    private MarketplaceResultFormatter() {
    }

    public static String login(UserAccountService.LoginResult result) {
        StringBuilder output = start("登录结果", result.providerId());
        UserAccountService.MarketplaceUser user = result.user();
        line(output, "用户", user.username() + " (" + user.userId() + ")");
        line(output, "角色/校区", localizeRole(user.role()) + " / " + localizeCampus(user.campus()));
        line(output, "信用分", Integer.toString(user.reputationScore()));
        line(output, "认证状态", user.verified() ? CliStyle.success("已认证") : CliStyle.warning("未认证"));
        line(output, "联系方式", user.maskedContact());
        list(output, "欢迎提示", result.welcomeTips().stream().map(MarketplaceResultFormatter::localizeText).toList());
        list(output, "优惠权益", result.coupons().stream().map(MarketplaceResultFormatter::localizeText).toList());
        return output.toString();
    }

    public static String search(MarketplaceCatalogService.CatalogSearchResult result) {
        StringBuilder output = start("商品搜索结果", result.providerId());
        line(output, "关键词", result.normalizedKeyword());
        line(output, "匹配数量", Integer.toString(result.totalCount()));
        if (result.items().isEmpty()) {
            line(output, "商品列表", CliStyle.warning("未找到匹配商品"));
        } else {
            output.append("  ").append(CliStyle.accent("商品列表")).append(System.lineSeparator());
            for (MarketplaceCatalogService.ItemCard item : result.items()) {
                output.append("    - ")
                        .append(CliStyle.success(item.itemId()))
                        .append(" | ")
                        .append(item.title())
                        .append(" | ")
                        .append(formatPrice(item.priceCent()))
                        .append(" | 卖家=")
                        .append(item.sellerName())
                        .append(" | 成色=")
                        .append(localizeCondition(item.conditionLabel()))
                        .append(" | ")
                        .append(item.negotiable() ? "可议价" : "一口价")
                        .append(System.lineSeparator());
            }
        }
        list(output, "系统提示", result.notices().stream().map(MarketplaceResultFormatter::localizeText).toList());
        return output.toString();
    }

    public static String detail(MarketplaceCatalogService.ItemDetailResult result) {
        MarketplaceCatalogService.ItemDetail item = result.item();
        StringBuilder output = start("商品详情", result.providerId());
        line(output, "商品", item.title() + " (" + item.itemId() + ")");
        line(output, "分类/校区", localizeCategory(item.category()) + " / " + localizeCampus(item.campus()));
        line(output, "价格", formatPrice(item.priceCent()));
        line(output, "卖家", item.sellerName() + " | 信用=" + item.sellerReputation());
        line(output, "库存/议价", item.stock() + " / " + (item.negotiable() ? "可议价" : "不可议价"));
        line(output, "配送方式", joinLocalizedModes(item.deliveryModes()));
        line(output, "取货说明", localizeText(item.pickupNote()));
        line(output, "发布时间", item.postedAt());
        list(output, "标签", item.tags());
        list(output, "服务亮点", result.serviceHighlights().stream().map(MarketplaceResultFormatter::localizeText).toList());
        return output.toString();
    }

    public static String preview(TradeWorkflowService.OrderPreview preview) {
        StringBuilder output = start("订单预览", preview.providerId());
        line(output, "商品", preview.itemTitle() + " (" + preview.itemId() + ")");
        line(output, "买家/卖家", preview.buyerName() + " / " + preview.sellerName());
        line(output, "数量", Integer.toString(preview.quantity()));
        line(output, "商品小计", formatPrice(preview.itemSubtotalCent()));
        line(output, "服务费", formatPrice(preview.platformFeeCent()));
        line(output, "配送费", formatPrice(preview.deliveryFeeCent()));
        line(output, "应付合计", CliStyle.success(formatPrice(preview.totalCent())));
        line(output, "风控评分", Integer.toString(preview.riskControlScore()));
        line(output, "交付地点", localizeText(preview.meetupPoint()));
        list(output, "检查点", preview.checkpoints().stream().map(MarketplaceResultFormatter::localizeText).toList());
        line(output, "建议", localizeText(preview.recommendation()));
        return output.toString();
    }

    public static String receipt(TradeWorkflowService.OrderReceipt receipt) {
        StringBuilder output = start("订单回执", receipt.providerId());
        line(output, "订单号", CliStyle.success(receipt.orderNo()));
        line(output, "状态", localizeStatus(receipt.status()));
        line(output, "商品", receipt.itemTitle());
        line(output, "买家/卖家", receipt.buyerName() + " / " + receipt.sellerName());
        line(output, "实付金额", CliStyle.success(formatPrice(receipt.totalCent())));
        line(output, "交付地点", localizeText(receipt.meetupPoint()));
        line(output, "履约中心", localizeText(receipt.fulfillmentHub()));
        list(output, "履约时间线", receipt.timeline().stream().map(MarketplaceResultFormatter::localizeText).toList());
        line(output, "校验说明", localizeText(receipt.verificationNote()));
        return output.toString();
    }

    public static String dashboard(SellerCenterService.SellerDashboard dashboard) {
        StringBuilder output = start("卖家看板", dashboard.providerId());
        line(output, "卖家", dashboard.sellerName() + " (" + dashboard.sellerId() + ")");
        line(output, "在售商品", Integer.toString(dashboard.activeItemCount()));
        line(output, "热门商品", Integer.toString(dashboard.hotItemCount()));
        line(output, "总浏览量", Integer.toString(dashboard.totalViewCount()));
        output.append("  ").append(CliStyle.accent("商品概览")).append(System.lineSeparator());
        for (MarketplaceCatalogService.ItemCard item : dashboard.activeItems()) {
            output.append("    - ")
                    .append(CliStyle.success(item.itemId()))
                    .append(" | ")
                    .append(item.title())
                    .append(" | ")
                    .append(formatPrice(item.priceCent()))
                    .append(" | 状态=")
                    .append(localizeStatus(item.statusTag()))
                    .append(System.lineSeparator());
        }
        list(output, "提醒", dashboard.alerts().stream().map(MarketplaceResultFormatter::localizeText).toList());
        return output.toString();
    }

    public static String history(List<String> entries) {
        StringBuilder output = new StringBuilder();
        output.append(CliStyle.section("调用轨迹")).append(System.lineSeparator());
        if (entries.isEmpty()) {
            line(output, "记录", CliStyle.warning("暂无调用记录"));
            return output.toString();
        }
        for (int index = 0; index < entries.size(); index++) {
            output.append("  ")
                    .append(index + 1)
                    .append(". ")
                    .append(localizeHistory(entries.get(index)))
                    .append(System.lineSeparator());
        }
        return output.toString();
    }

    private static StringBuilder start(String title, String providerId) {
        StringBuilder output = new StringBuilder();
        output.append(CliStyle.section(title)).append(System.lineSeparator());
        line(output, "Provider", CliStyle.provider(providerId));
        return output;
    }

    private static void line(StringBuilder output, String label, String value) {
        output.append("  ")
                .append(CliStyle.accent(label))
                .append(": ")
                .append(value)
                .append(System.lineSeparator());
    }

    private static void list(StringBuilder output, String label, List<String> values) {
        output.append("  ").append(CliStyle.accent(label)).append(System.lineSeparator());
        if (values == null || values.isEmpty()) {
            output.append("    - ").append(CliStyle.warning("无")).append(System.lineSeparator());
            return;
        }
        for (String value : values) {
            output.append("    - ").append(value).append(System.lineSeparator());
        }
    }

    private static String localizeHistory(String entry) {
        int atIndex = entry.indexOf('@');
        int equalsIndex = entry.indexOf('=');
        if (atIndex < 0 || equalsIndex < atIndex) {
            return entry;
        }
        String action = switch (entry.substring(0, atIndex)) {
            case "LOGIN" -> "登录";
            case "SEARCH" -> "搜索";
            case "DETAIL" -> "详情";
            case "PREVIEW" -> "预览";
            case "SUBMIT" -> "下单";
            case "DASHBOARD" -> "看板";
            default -> entry.substring(0, atIndex);
        };
        String provider = entry.substring(atIndex + 1, equalsIndex);
        String value = entry.substring(equalsIndex + 1);
        return action + " | Provider=" + CliStyle.provider(provider) + " | 结果=" + value;
    }

    private static String formatPrice(int cent) {
        return "RMB %.2f".formatted(cent / 100.0);
    }

    private static String localizeRole(String value) {
        return switch (value) {
            case "buyer" -> "买家";
            case "seller" -> "卖家";
            default -> value;
        };
    }

    private static String localizeCategory(String value) {
        return switch (value) {
            case "DIGITAL" -> "数码";
            case "BOOK" -> "图书";
            case "HOME" -> "寝室生活";
            case "SPORTS" -> "运动";
            default -> value;
        };
    }

    private static String localizeCampus(String value) {
        return switch (value) {
            case "Yangpu" -> "杨浦校区";
            case "Xuhui" -> "徐汇校区";
            case "Minhang" -> "闵行校区";
            default -> value;
        };
    }

    private static String localizeCondition(String value) {
        return switch (value) {
            case "95_NEW" -> "95 新";
            case "90_NEW" -> "9 成新";
            case "80_NEW" -> "8 成新";
            case "WELL_USED" -> "明显使用痕迹";
            default -> value;
        };
    }

    private static String localizeStatus(String value) {
        return switch (value) {
            case "ON_SALE" -> CliStyle.success("在售");
            case "WAITING_PICKUP" -> CliStyle.success("待取货");
            case "PENDING_REVIEW" -> CliStyle.warning("待人工复核");
            default -> value;
        };
    }

    private static String localizeMode(String value) {
        return switch (value) {
            case "SELF_PICKUP" -> "线下自提";
            case "CAMPUS_EXPRESS" -> "校园快递";
            case "DORM_DROP" -> "送到宿舍";
            case "ESCROW" -> "平台担保";
            case "CAMPUS_CARD" -> "校园卡";
            case "BANK_TRANSFER" -> "银行转账";
            default -> value;
        };
    }

    private static String joinLocalizedModes(List<String> values) {
        return values.stream()
                .map(MarketplaceResultFormatter::localizeMode)
                .reduce((left, right) -> left + ", " + right)
                .orElse("无");
    }

    private static String localizeText(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String localized = text;
        localized = localized.replace("Complete the deal in a monitored public area on campus.", "请在校园公共监控区域完成交易。");
        localized = localized.replace("Check serial number and accessories before confirming receipt.", "确认收货前请核对序列号和配件。");
        localized = localized.replace("Seller review coupon: RMB 5 off service fee next month.", "卖家评价券: 下月服务费可减 RMB 5。");
        localized = localized.replace("Dorm delivery slot can be locked for 30 minutes after order creation.", "下单后可锁定 30 分钟宿舍配送时段。");
        localized = localized.replace("Results are filtered from the campus second-hand inventory replica.", "结果来自校园二手商品库存副本。");
        localized = localized.replace("Current fulfillment desk: ", "当前履约服务台: ");
        localized = localized.replace("Seller reputation >= ", "卖家信用分不低于 ");
        localized = localized.replace("Inspection policy available through ", "支持通过该服务台完成验货: ");
        localized = localized.replace("Provider replica: ", "Provider 副本: ");
        localized = localized.replace("Fulfillment desk: ", "履约服务台: ");
        localized = localized.replace("Payment mode: ", "支付方式: ");
        localized = localized.replace("Delivery mode: ", "配送方式: ");
        localized = localized.replace("Order captured by ", "订单已由 Provider 接收: ");
        localized = localized.replace("Seller confirmation SLA: within 30 minutes", "卖家需在 30 分钟内确认。");
        localized = localized.replace("Buyer verification code locked: ", "买家联系暗号已锁定: ");
        localized = localized.replace("Order can proceed to meetup scheduling immediately", "订单可立即进入见面交付排期。");
        localized = localized.replace("Manual review is required before releasing the order", "放行订单前需要人工复核。");
        localized = localized.replace("Response generated by replica ", "响应来自 Provider 副本: ");
        localized = localized.replace("Fulfillment desk on duty: ", "值班履约服务台: ");
        localized = localized.replace("At least one item is currently in the hot-trade tier.", "至少有一个商品处于热门交易档位。");
        localized = localized.replace("Use escrow and complete face-to-face inspection before releasing payment.", "建议使用平台担保，并在线下验货后再放款。");
        localized = localized.replace("Buyer should request a live video confirmation before transfer.", "转账前建议买家要求实时视频确认。");
        localized = localized.replace("Current transaction path is stable. Confirm accessories and serial number on site.", "当前交易路径稳定，请现场确认配件和序列号。");
        localized = localized.replace("Escrow hold will be released after buyer confirmation.", "平台担保款将在买家确认后释放。");
        localized = localized.replace("Campus card transfer requires both parties to sign offline receipt.", "校园卡转账需要双方线下签收。");
        localized = localized.replace("Bank transfer should only happen after item inspection.", "银行转账应在验货后进行。");
        localized = localized.replace("Payment mode recorded.", "支付方式已记录。");
        localized = localized.replace("Inspection-before-pay has been enabled for this order.", "该订单已启用先验货后付款。");
        localized = localized.replace("Order is marked as no-inspection and carries higher dispute risk.", "该订单未启用验货，纠纷风险较高。");
        localized = localized.replace("Contact code: ", "联系暗号: ");
        localized = localized.replace("Local-Campus-Service-Desk", "本地校园服务台");
        localized = localized.replace("Yangpu-Service-Desk", "杨浦校区服务台");
        localized = localized.replace("Xuhui-Service-Desk", "徐汇校区服务台");
        localized = localized.replace("Server-A-Service-Desk", "服务器 A 服务台");
        localized = localized.replace("Server-B-Service-Desk", "服务器 B 服务台");
        localized = localized.replace("Test-Local-Hub", "测试本地服务台");
        localized = localized.replace("Test-RPC-Hub", "测试 RPC 服务台");
        localized = localized.replace("Can inspect on site before confirming the deal.", "可现场验货后再确认交易。");
        localized = localized.replace("Yangpu dorm service desk", "杨浦校区宿舍服务台");
        localized = localized.replace("Xuhui dorm service desk", "徐汇校区宿舍服务台");
        localized = localized.replace("Minhang dorm service desk", "闵行校区宿舍服务台");
        localized = localized.replace("Yangpu express locker A3", "杨浦校区快递柜 A3");
        localized = localized.replace("Xuhui express locker A3", "徐汇校区快递柜 A3");
        localized = localized.replace("Minhang express locker A3", "闵行校区快递柜 A3");
        localized = localized.replace("SELF_PICKUP", localizeMode("SELF_PICKUP"));
        localized = localized.replace("CAMPUS_EXPRESS", localizeMode("CAMPUS_EXPRESS"));
        localized = localized.replace("DORM_DROP", localizeMode("DORM_DROP"));
        localized = localized.replace("ESCROW", localizeMode("ESCROW"));
        localized = localized.replace("CAMPUS_CARD", localizeMode("CAMPUS_CARD"));
        localized = localized.replace("BANK_TRANSFER", localizeMode("BANK_TRANSFER"));
        return localized;
    }
}
