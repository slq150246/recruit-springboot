/*
 * 文件说明：城市/学历归一化工具：把简历中的省份区县和“在读”学历转换为系统受控值。
 * 主要公开能力：normalizeCity、normalizeEducation、normalizeResumeDegree。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.util;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Normalizes free-form resume values into the platform's controlled values.
 * The frontend city picker only offers city-level names (北京/石家庄/杭州),
 * while resumes commonly contain "北京顺义区" or "河北石家庄".
 */
public final class LocationNormalizer {

    private static final Set<String> DIRECT_CITIES = Set.of("北京", "上海", "天津", "重庆", "香港", "澳门");

    private static final List<String> PROVINCES = List.of(
            "黑龙江", "内蒙古", "北京", "上海", "天津", "重庆", "河北", "山西", "辽宁", "吉林",
            "江苏", "浙江", "安徽", "福建", "江西", "山东", "河南", "湖北", "湖南", "广东",
            "广西", "海南", "四川", "贵州", "云南", "西藏", "陕西", "甘肃", "青海", "宁夏",
            "新疆", "香港", "澳门", "台湾"
    );

    private static final List<String> CITIES = List.of(
            "北京", "上海", "天津", "重庆", "石家庄", "唐山", "秦皇岛", "邯郸", "邢台", "保定", "张家口", "承德", "沧州", "廊坊", "衡水",
            "太原", "大同", "阳泉", "长治", "晋城", "朔州", "晋中", "运城", "忻州", "临汾", "吕梁",
            "呼和浩特", "包头", "乌海", "赤峰", "通辽", "鄂尔多斯", "呼伦贝尔", "巴彦淖尔", "乌兰察布", "兴安盟", "锡林郭勒盟", "阿拉善盟",
            "沈阳", "大连", "鞍山", "抚顺", "本溪", "丹东", "锦州", "营口", "阜新", "辽阳", "盘锦", "铁岭", "朝阳", "葫芦岛",
            "长春", "吉林", "四平", "辽源", "通化", "白山", "松原", "白城", "延边",
            "哈尔滨", "齐齐哈尔", "鸡西", "鹤岗", "双鸭山", "大庆", "伊春", "佳木斯", "七台河", "牡丹江", "黑河", "绥化", "大兴安岭",
            "南京", "无锡", "徐州", "常州", "苏州", "南通", "连云港", "淮安", "盐城", "扬州", "镇江", "泰州", "宿迁",
            "杭州", "宁波", "温州", "嘉兴", "湖州", "绍兴", "金华", "衢州", "舟山", "台州", "丽水",
            "合肥", "芜湖", "蚌埠", "淮南", "马鞍山", "淮北", "铜陵", "安庆", "黄山", "滁州", "阜阳", "宿州", "六安", "亳州", "池州", "宣城",
            "福州", "厦门", "莆田", "三明", "泉州", "漳州", "南平", "龙岩", "宁德",
            "南昌", "景德镇", "萍乡", "九江", "新余", "鹰潭", "赣州", "吉安", "宜春", "抚州", "上饶",
            "济南", "青岛", "淄博", "枣庄", "东营", "烟台", "潍坊", "济宁", "泰安", "威海", "日照", "临沂", "德州", "聊城", "滨州", "菏泽",
            "郑州", "开封", "洛阳", "平顶山", "安阳", "鹤壁", "新乡", "焦作", "濮阳", "许昌", "漯河", "三门峡", "南阳", "商丘", "信阳", "周口", "驻马店", "济源",
            "武汉", "黄石", "十堰", "宜昌", "襄阳", "鄂州", "荆门", "孝感", "荆州", "黄冈", "咸宁", "随州", "恩施", "仙桃", "潜江", "天门", "神农架",
            "长沙", "株洲", "湘潭", "衡阳", "邵阳", "岳阳", "常德", "张家界", "益阳", "郴州", "永州", "怀化", "娄底", "湘西",
            "广州", "韶关", "深圳", "珠海", "汕头", "佛山", "江门", "湛江", "茂名", "肇庆", "惠州", "梅州", "汕尾", "河源", "阳江", "清远", "东莞", "中山", "潮州", "揭阳", "云浮",
            "南宁", "柳州", "桂林", "梧州", "北海", "防城港", "钦州", "贵港", "玉林", "百色", "贺州", "河池", "来宾", "崇左",
            "海口", "三亚", "三沙", "儋州",
            "成都", "自贡", "攀枝花", "泸州", "德阳", "绵阳", "广元", "遂宁", "内江", "乐山", "南充", "眉山", "宜宾", "广安", "达州", "雅安", "巴中", "资阳", "阿坝", "甘孜", "凉山",
            "贵阳", "六盘水", "遵义", "安顺", "毕节", "铜仁", "黔西南", "黔东南", "黔南",
            "昆明", "曲靖", "玉溪", "保山", "昭通", "丽江", "普洱", "临沧", "楚雄", "红河", "文山", "西双版纳", "大理", "德宏", "怒江", "迪庆",
            "拉萨", "日喀则", "昌都", "林芝", "山南", "那曲", "阿里",
            "西安", "铜川", "宝鸡", "咸阳", "渭南", "延安", "汉中", "榆林", "安康", "商洛",
            "兰州", "嘉峪关", "金昌", "白银", "天水", "武威", "张掖", "平凉", "酒泉", "庆阳", "定西", "陇南", "临夏", "甘南",
            "西宁", "海东", "海北", "黄南", "海南", "果洛", "玉树", "海西",
            "银川", "石嘴山", "吴忠", "固原", "中卫",
            "乌鲁木齐", "克拉玛依", "吐鲁番", "哈密", "昌吉", "博尔塔拉", "巴音郭楞", "阿克苏", "克孜勒苏", "喀什", "和田", "伊犁", "塔城", "阿勒泰", "石河子", "阿拉尔", "图木舒克", "五家渠", "北屯", "铁门关", "可克达拉", "昆玉", "胡杨河", "新星",
            "香港", "澳门", "台北", "新北", "桃园", "台中", "台南", "高雄", "基隆", "新竹", "嘉义"
    );

    private static final List<String> CITIES_BY_LENGTH = CITIES.stream()
            .distinct()
            .sorted(Comparator.comparingInt(String::length).reversed())
            .toList();

    private static final List<String> PROVINCES_BY_LENGTH = PROVINCES.stream()
            .sorted(Comparator.comparingInt(String::length).reversed())
            .toList();

    private LocationNormalizer() {
    }

    // 方法说明：normalizeCity：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public static String normalizeCity(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String text = raw.replace("中国", "").replaceAll("\\s+", "").trim();
        if (text.isEmpty()) {
            return null;
        }
        for (String province : PROVINCES_BY_LENGTH) {
            int index = text.indexOf(province);
            if (index < 0) {
                continue;
            }
            if (DIRECT_CITIES.contains(province)) {
                return province;
            }
            String rest = text.substring(index + province.length());
            rest = stripAdminSuffix(rest);
            String city = findCity(rest);
            if (city != null) {
                return city;
            }
            if (rest.isEmpty()) {
                city = findCity(text);
                if (city != null) {
                    return city;
                }
            }
            return null;
        }
        return findCity(text);
    }

    // 方法说明：normalizeEducation：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public static String normalizeEducation(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String text = raw.trim();
        if (text.contains("博士")) {
            return "博士";
        }
        if (text.contains("硕士") || text.contains("研究生") || text.toUpperCase(Locale.ROOT).contains("MBA")) {
            return "硕士";
        }
        if (text.contains("本科") || text.contains("学士")) {
            return "本科";
        }
        if (text.contains("大专") || text.contains("专科")) {
            return "大专";
        }
        if (text.contains("中专") || text.contains("中技") || text.contains("技校")) {
            return "中专/中技";
        }
        if (text.contains("高中")) {
            return "高中";
        }
        if (text.contains("初中") || text.contains("小学")) {
            return "初中及以下";
        }
        if (text.contains("其他")) {
            return "其他";
        }
        return null;
    }

    /**
     * The online-resume editor has a smaller degree list than the profile form.
     */
    public static String normalizeResumeDegree(String raw) {
        String education = normalizeEducation(raw);
        if (education == null) {
            return null;
        }
        if ("高中".equals(education) || "中专/中技".equals(education) || "初中及以下".equals(education)) {
            return "高中及以下";
        }
        if ("其他".equals(education)) {
            return null;
        }
        return education;
    }

    private static String stripAdminSuffix(String value) {
        String result = value;
        String[] suffixes = {"壮族自治区", "回族自治区", "维吾尔自治区", "特别行政区", "自治区", "省", "市"};
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String suffix : suffixes) {
                if (result.startsWith(suffix)) {
                    result = result.substring(suffix.length());
                    changed = true;
                    break;
                }
            }
        }
        return result;
    }

    private static String findCity(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        for (String city : CITIES_BY_LENGTH) {
            if (text.contains(city)) {
                return city;
            }
        }
        return null;
    }
}
