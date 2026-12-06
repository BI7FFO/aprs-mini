package com.dsh.aprsmini;

import java.util.ArrayList;
import java.util.List;

/** A curated APRS symbol set with English and Chinese labels. */
public final class Icons {

    public static final class Icon {
        public final String symbol;
        public final String english;
        public final String chinese;

        Icon(String symbol, String english, String chinese) {
            this.symbol = symbol;
            this.english = english;
            this.chinese = chinese;
        }

        public String label() {
            return symbol + "  " + english + "  " + chinese;
        }
    }

    public static final List<Icon> ALL = new ArrayList<>();

    static {
        // Primary symbol table.
        add("/!", "Police, Sheriff", "警察 / 警长");
        add("/#", "Digipeater", "数字中继");
        add("/$", "Phone", "电话");
        add("/%", "DX Cluster", "DX 集群");
        add("/&", "HF Gateway", "短波网关");
        add("/'", "Small Aircraft", "小型飞机");
        add("/(", "Mobile Satellite", "移动卫星");
        add("/)", "Wheelchair", "轮椅");
        add("/*", "Snowmobile", "雪地摩托");
        add("/+", "Red Cross", "红十字会");
        add("/,", "Boy Scouts", "童子军");
        add("/-", "House", "房屋");
        add("/.", "X", "标记点");
        add("//", "Red Dot", "红点");
        add("/:", "Fire", "火灾");
        add("/;", "Campground", "露营地");
        add("/<", "Motorcycle", "摩托车");
        add("/=", "Railroad Engine", "火车头");
        add("/>", "Car", "汽车");
        add("/A", "Aid Station", "急救站");
        add("/B", "BBS", "公告板");
        add("/C", "Canoe", "独木舟");
        add("/E", "Eyeball", "目击者");
        add("/F", "Tractor", "拖拉机");
        add("/G", "Grid Square", "网格");
        add("/H", "Hotel", "酒店");
        add("/I", "TCP/IP", "网络台");
        add("/K", "School", "学校");
        add("/L", "User Log-On", "登录用户");
        add("/N", "NTS Station", "NTS 站");
        add("/O", "Balloon", "气球");
        add("/P", "Police", "警察");
        add("/R", "Recreational Vehicle", "房车");
        add("/S", "Space Shuttle", "航天飞机");
        add("/T", "SSTV", "慢扫描电视");
        add("/U", "Bus", "公交车");
        add("/V", "ATV", "全地形车");
        add("/W", "Weather Service", "气象服务");
        add("/X", "Helicopter", "直升机");
        add("/Y", "Yacht", "帆船");
        add("/[", "Jogger", "人员");
        add("/^", "Large Aircraft", "大型飞机");
        add("/_", "Weather Station", "气象站");
        add("/`", "Dish Antenna", "卫星天线");
        add("/a", "Ambulance", "救护车");
        add("/b", "Bicycle", "自行车");
        add("/c", "Incident Command", "应急指挥");
        add("/d", "Fire Station", "消防站");
        add("/e", "Horse", "马");
        add("/f", "Fire Truck", "消防车");
        add("/g", "Glider", "滑翔机");
        add("/h", "Hospital", "医院");
        add("/j", "Jeep", "吉普车");
        add("/k", "Truck", "卡车");
        add("/l", "Laptop", "笔记本电脑");
        add("/n", "Node", "节点");
        add("/o", "EOC", "应急中心");
        add("/p", "Rover", "漫游站");
        add("/r", "Antenna", "天线");
        add("/s", "Power Boat", "机动船");
        add("/t", "Truck Stop", "卡车停靠站");
        add("/u", "Truck 18-Wheeler", "铰接卡车");
        add("/v", "Van", "厢式货车");
        add("/w", "Water Station", "供水站");
        add("/y", "Yagi", "八木天线");
        add("/z", "Shelter", "避难所");

        // Alternate symbol table.
        add("\\$", "Bank", "银行");
        add("\\'", "Crash Site", "事故现场");
        add("\\(", "Cloudy", "多云");
        add("\\+", "Church", "教堂");
        add("\\,", "Girl Scout", "女童军");
        add("\\-", "Home (HF)", "短波家用台");
        add("\\9", "Petrol Station", "加油站");
        add("\\:", "Hail", "冰雹");
        add("\\;", "Park", "公园");
        add("\\<", "Gale Flag", "大风旗");
        add("\\@", "Hurricane", "飓风");
        add("\\E", "Smoke", "烟雾");
        add("\\H", "Haze", "雾霾");
        add("\\K", "Kenwood", "建伍电台");
        add("\\L", "Lighthouse", "灯塔");
        add("\\O", "Rocket", "火箭");
        add("\\P", "Parking", "停车场");
        add("\\R", "Restaurant", "餐厅");
        add("\\U", "Sunny", "晴天");
        add("\\X", "Pharmacy", "药店");
        add("\\`", "Rain", "雨");
        add("\\e", "Sleet", "雨夹雪");
        add("\\f", "Funnel Cloud", "漏斗云");
        add("\\g", "Gale", "大风");
        add("\\h", "HAM Store", "火腿器材店");
        add("\\j", "Work Zone", "施工区");
        add("\\k", "SUV", "越野车");
        add("\\p", "Partly Cloudy", "局部多云");
        add("\\r", "Restrooms", "洗手间");
        add("\\t", "Tornado", "龙卷风");
        add("\\w", "Flooding", "洪水");
        add("\\y", "Skywarn", "天空预警");
        add("\\{", "Fog", "雾");
    }

    private Icons() {
    }

    private static void add(String symbol, String english, String chinese) {
        ALL.add(new Icon(symbol, english, chinese));
    }

    public static Icon find(String symbol) {
        if (symbol == null) {
            return null;
        }
        for (Icon icon : ALL) {
            if (icon.symbol.equals(symbol)) {
                return icon;
            }
        }
        return null;
    }

    public static String label(String symbol) {
        Icon icon = find(symbol);
        return icon == null ? "/[  Jogger  人员" : icon.label();
    }

    public static String[] labels() {
        String[] result = new String[ALL.size()];
        for (int i = 0; i < ALL.size(); i++) {
            result[i] = ALL.get(i).label();
        }
        return result;
    }

    public static final String[] Q_CONSTRUCT_VALUES = {
            "qAC", "qAX", "qAU", "qAo", "qAO", "qAS", "qAr", "qAR", "qAZ", "qAI"
    };

    public static final String[] Q_CONSTRUCT_LABELS = {
            "qAC · 已验证普通 TCP 客户端（服务器常自动加）",
            "qAX · 未验证登录（已弃用）",
            "qAU · UDP 进入",
            "qAo · 客户端端口上的 gated 包",
            "qAO · 只发 / 不通消息网关，或接收型 IGate",
            "qAS · 服务器转发 / 服务器生成",
            "qAr · 远程 IGate 的旧式门控",
            "qAR · 双向 IGate 从 RF 上传",
            "qAZ · 服务器/客户端命令包",
            "qAI · 路径追踪包"
    };

    public static String[] SSID_LABELS = {
            "0 · 主站（固定台）",
            "1 · 一般附加站",
            "2 · 一般附加站",
            "3 · 一般附加站",
            "4 · 一般附加站",
            "5 · 其他网络（网络发送常用）",
            "6 · 特殊用途",
            "7 · 手持台",
            "8 · 船舶",
            "9 · 移动台",
            "10 · APRS-IS 网关",
            "11 · 气球 / 飞机",
            "12 · APRStt",
            "13 · 气象站",
            "14 · 卡车司机",
            "15 · 一般附加站"
    };

    public static String ssidDialogText() {
        return "SSID 输入规则：\n"
                + "· 最多 2 个字符，只允许字母或数字，自动转大写。\n"
                + "· 0–15 的数字可用音频（AX.25）方式发送。\n"
                + "· 带字母或 16–99 的 SSID 仅支持 APRS-IS 网络方式；保存时会自动关闭音频并打开网络。\n"
                + "· 留空表示完全不带 SSID：源呼号和登录都显示 CALL，不显示 -0，也不自动补 0。APRS-IS 支持不带 SSID；但 AX.25 地址没有“无 SSID”表示，空值只能当成字段 0，无法和显式 0 区分，因此空 SSID 仅支持网络。填 0 才会显式生成 CALL-0，并可用音频。\n\n"
                + "APRS 的 SSID 是业余无线电界的惯例，并非强制标准；常见约定如下：\n\n"
                + "0  · 主站（固定台，通常可收发消息）\n"
                + "1  · 一般附加站（digi、移动等）\n"
                + "2  · 一般附加站\n"
                + "3  · 一般附加站\n"
                + "4  · 一般附加站\n"
                + "5  · 其他网络（纯 APRS-IS 网络发送的常用默认值）\n"
                + "6  · 特殊用途\n"
                + "7  · 手持台\n"
                + "8  · 船舶 / 海事\n"
                + "9  · 移动台（汽车等）\n"
                + "10 · APRS-IS 网关（IGate）\n"
                + "11 · 气球 / 飞机\n"
                + "12 · APRStt\n"
                + "13 · 气象站\n"
                + "14 · 卡车司机\n"
                + "15 · 一般附加站\n\n"
                + "字母 SSID（如 -R、-Y、-D）没有统一的 APRS 规范含义，只是 APRS-IS 互联网侧标识，不同软件可能自定义；不能用于 AX.25 射频音频。\n\n"
                + "呼号与 SSID 组成的源地址最长 9 个字符。";
    }
}
