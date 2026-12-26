package com.gatherpoint.mvp.core.ui

import com.gatherpoint.mvp.core.location.LocationHelper

/**
 * Pure local static metadata for Chinese cities (zero Amap API quota usage).
 */
data class ChinaCity(
    val name: String,
    val province: String,
    val pinyin: String,
    val initials: String,
    val groupLetter: Char,
) {
    val shortName: String
        get() = name
            .removeSuffix("特别行政区")
            .removeSuffix("自治州")
            .removeSuffix("地区")
            .removeSuffix("市")
            .removeSuffix("盟")
            .removeSuffix("县")
            .ifBlank { name }
}

private fun city(
    name: String,
    province: String,
    pinyin: String,
    initials: String,
): ChinaCity = ChinaCity(
    name = name,
    province = province,
    pinyin = pinyin.lowercase(),
    initials = initials.lowercase(),
    groupLetter = initials.firstOrNull()?.uppercaseChar() ?: '#',
)

/**
 * 12 popular cities displayed as a clean 4×3 grid at the top of CityPickerSheet.
 */
val HOT_CHINA_CITIES: List<String> = listOf(
    "杭州市", "上海市", "北京市", "深圳市",
    "广州市", "成都市", "南京市", "苏州市",
    "武汉市", "西安市", "重庆市", "长沙市",
)

/**
 * Comprehensive local directory of China municipalities, provincial capitals,
 * prefecture-level cities, SARs, and popular tourist / county-level cities.
 */
val ALL_CHINA_CITIES: List<ChinaCity> = listOf(
    // A
    city("阿坝州", "四川省", "aba", "ab"),
    city("阿克苏地区", "新疆", "akesu", "aks"),
    city("阿拉尔市", "新疆", "alaer", "ale"),
    city("阿拉善盟", "内蒙古", "alashan", "als"),
    city("阿勒泰地区", "新疆", "aletai", "alt"),
    city("阿里地区", "西藏", "ali", "al"),
    city("安吉县", "浙江省", "anji", "aj"),
    city("安康市", "陕西省", "ankang", "ak"),
    city("安庆市", "安徽省", "anqing", "aq"),
    city("鞍山市", "辽宁省", "anshan", "as"),
    city("安顺市", "贵州省", "anshun", "as"),
    city("安阳市", "河南省", "anyang", "ay"),
    city("澳门特别行政区", "澳门", "aomen", "am"),
    // B
    city("白城市", "吉林省", "baicheng", "bc"),
    city("百色市", "广西", "baise", "bs"),
    city("白山市", "吉林省", "baishan", "bs"),
    city("白银市", "甘肃省", "baiyin", "by"),
    city("保定市", "河北省", "baoding", "bd"),
    city("宝鸡市", "陕西省", "baoji", "bj"),
    city("保山市", "云南省", "baoshan", "bs"),
    city("包头市", "内蒙古", "baotou", "bt"),
    city("巴彦淖尔市", "内蒙古", "bayannaoer", "byne"),
    city("巴音郭楞州", "新疆", "bayinguoleng", "bygl"),
    city("巴中市", "四川省", "bazhong", "bz"),
    city("北海市", "广西", "beihai", "bh"),
    city("北京市", "北京", "beijing", "bj"),
    city("蚌埠市", "安徽省", "bengbu", "bb"),
    city("本溪市", "辽宁省", "benxi", "bx"),
    city("毕节市", "贵州省", "bijie", "bj"),
    city("滨州市", "山东省", "binzhou", "bz"),
    city("博尔塔拉州", "新疆", "boertala", "betl"),
    city("亳州市", "安徽省", "bozhou", "bz"),
    // C
    city("沧州市", "河北省", "cangzhou", "cz"),
    city("长春市", "吉林省", "changchun", "cc"),
    city("常德市", "湖南省", "changde", "cd"),
    city("昌都市", "西藏", "changdu", "cd"),
    city("昌吉州", "新疆", "changji", "cj"),
    city("长沙市", "湖南省", "changsha", "cs"),
    city("常熟市", "江苏省", "changshu", "cs"),
    city("长治市", "山西省", "changzhi", "cz"),
    city("常州市", "江苏省", "changzhou", "cz"),
    city("朝阳市", "辽宁省", "chaoyang", "cy"),
    city("潮州市", "广东省", "chaozhou", "cz"),
    city("承德市", "河北省", "chengde", "cd"),
    city("成都市", "四川省", "chengdu", "cd"),
    city("郴州市", "湖南省", "chenzhou", "cz"),
    city("赤峰市", "内蒙古", "chifeng", "cf"),
    city("池州市", "安徽省", "chizhou", "cz"),
    city("重庆市", "重庆", "chongqing", "cq"),
    city("崇左市", "广西", "chongzuo", "cz"),
    city("楚雄州", "云南省", "chuxiong", "cx"),
    city("滁州市", "安徽省", "chuzhou", "cz"),
    city("淳安县", "浙江省", "chunan", "ca"),
    city("慈溪市", "浙江省", "cixi", "cx"),
    // D
    city("大连市", "辽宁省", "dalian", "dl"),
    city("大理州", "云南省", "dali", "dl"),
    city("丹东市", "辽宁省", "dandong", "dd"),
    city("儋州市", "海南省", "danzhou", "dz"),
    city("大庆市", "黑龙江省", "daqing", "dq"),
    city("大同市", "山西省", "datong", "dt"),
    city("大兴安岭地区", "黑龙江省", "daxinganling", "dxal"),
    city("达州市", "四川省", "dazhou", "dz"),
    city("德宏州", "云南省", "dehong", "dh"),
    city("德清县", "浙江省", "deqing", "dq"),
    city("德阳市", "四川省", "deyang", "dy"),
    city("德州市", "山东省", "dezhou", "dz"),
    city("定西市", "甘肃省", "dingxi", "dx"),
    city("迪庆州", "云南省", "diqing", "dq"),
    city("东莞市", "广东省", "dongguan", "dg"),
    city("东营市", "山东省", "dongying", "dy"),
    city("敦煌市", "甘肃省", "dunhuang", "dh"),
    // E
    city("鄂尔多斯市", "内蒙古", "eerduosi", "eeds"),
    city("恩施州", "湖北省", "enshi", "es"),
    city("鄂州市", "湖北省", "ezhou", "ez"),
    // F
    city("防城港市", "广西", "fangchenggang", "fcg"),
    city("凤凰县", "湖南省", "fenghuang", "fh"),
    city("佛山市", "广东省", "foshan", "fs"),
    city("抚顺市", "辽宁省", "fushun", "fs"),
    city("阜新市", "辽宁省", "fuxin", "fx"),
    city("阜阳市", "安徽省", "fuyang", "fy"),
    city("福州市", "福建省", "fuzhou", "fz"),
    city("抚州市", "江西省", "fuzhou", "fz"),
    // G
    city("甘南州", "甘肃省", "gannan", "gn"),
    city("赣州市", "江西省", "ganzhou", "gz"),
    city("甘孜州", "四川省", "ganzi", "gz"),
    city("广安市", "四川省", "guangan", "ga"),
    city("广元市", "四川省", "guangyuan", "gy"),
    city("广州市", "广东省", "guangzhou", "gz"),
    city("贵港市", "广西", "guigang", "gg"),
    city("桂林市", "广西", "guilin", "gl"),
    city("贵阳市", "贵州省", "guiyang", "gy"),
    city("果洛州", "青海省", "guoluo", "gl"),
    city("固原市", "宁夏", "guyuan", "gy"),
    // H
    city("海北州", "青海省", "haibei", "hb"),
    city("海东市", "青海省", "haidong", "hd"),
    city("海口市", "海南省", "haikou", "hk"),
    city("海宁市", "浙江省", "haining", "hn"),
    city("海南州", "青海省", "hainan", "hn"),
    city("海西州", "青海省", "haixi", "hx"),
    city("哈密市", "新疆", "hami", "hm"),
    city("邯郸市", "河北省", "handan", "hd"),
    city("杭州市", "浙江省", "hangzhou", "hz"),
    city("汉中市", "陕西省", "hanzhong", "hz"),
    city("哈尔滨市", "黑龙江省", "haerbin", "heb"),
    city("鹤壁市", "河南省", "hebi", "hb"),
    city("河池市", "广西", "hechi", "hc"),
    city("合肥市", "安徽省", "hefei", "hf"),
    city("鹤岗市", "黑龙江省", "hegang", "hg"),
    city("黑河市", "黑龙江省", "heihe", "hh"),
    city("衡水市", "河北省", "hengshui", "hs"),
    city("衡阳市", "湖南省", "hengyang", "hy"),
    city("和田地区", "新疆", "hetian", "ht"),
    city("河源市", "广东省", "heyuan", "hy"),
    city("菏泽市", "山东省", "heze", "hz"),
    city("贺州市", "广西", "hezhou", "hz"),
    city("红河州", "云南省", "honghe", "hh"),
    city("淮安市", "江苏省", "huaian", "ha"),
    city("淮北市", "安徽省", "huaibei", "hb"),
    city("怀化市", "湖南省", "huaihua", "hh"),
    city("淮南市", "安徽省", "huainan", "hn"),
    city("黄冈市", "湖北省", "huanggang", "hg"),
    city("黄南州", "青海省", "huangnan", "hn"),
    city("黄山市", "安徽省", "huangshan", "hs"),
    city("黄石市", "湖北省", "huangshi", "hs"),
    city("呼和浩特市", "内蒙古", "huhehaote", "hhht"),
    city("惠州市", "广东省", "huizhou", "hz"),
    city("葫芦岛市", "辽宁省", "huludao", "hld"),
    city("呼伦贝尔市", "内蒙古", "hulunbeier", "hlbe"),
    city("湖州市", "浙江省", "huzhou", "hz"),
    // J
    city("佳木斯市", "黑龙江省", "jiamusi", "jms"),
    city("吉安市", "江西省", "jian", "ja"),
    city("江门市", "广东省", "jiangmen", "jm"),
    city("江阴市", "江苏省", "jiangyin", "jy"),
    city("焦作市", "河南省", "jiaozuo", "jz"),
    city("嘉兴市", "浙江省", "jiaxing", "jx"),
    city("嘉峪关市", "甘肃省", "jiayuguan", "jyg"),
    city("揭阳市", "广东省", "jieyang", "jy"),
    city("吉林市", "吉林省", "jilin", "jl"),
    city("济南市", "山东省", "jinan", "jn"),
    city("金昌市", "甘肃省", "jinchang", "jc"),
    city("晋城市", "山西省", "jincheng", "jc"),
    city("景德镇市", "江西省", "jingdezhen", "jdz"),
    city("荆门市", "湖北省", "jingmen", "jm"),
    city("荆州市", "湖北省", "jingzhou", "jz"),
    city("金华市", "浙江省", "jinhua", "jh"),
    city("济宁市", "山东省", "jining", "jn"),
    city("晋江市", "福建省", "jinjiang", "jj"),
    city("晋中市", "山西省", "jinzhong", "jz"),
    city("锦州市", "辽宁省", "jinzhou", "jz"),
    city("九江市", "江西省", "jiujiang", "jj"),
    city("酒泉市", "甘肃省", "jiuquan", "jq"),
    city("鸡西市", "黑龙江省", "jixi", "jx"),
    // K
    city("开封市", "河南省", "kaifeng", "kf"),
    city("喀什地区", "新疆", "kashi", "ks"),
    city("克拉玛依市", "新疆", "kelamayi", "klmy"),
    city("克孜勒苏州", "新疆", "kezilesu", "kzls"),
    city("昆明市", "云南省", "kunming", "km"),
    city("昆山市", "江苏省", "kunshan", "ks"),
    // L
    city("来宾市", "广西", "laibin", "lb"),
    city("廊坊市", "河北省", "langfang", "lf"),
    city("兰州市", "甘肃省", "lanzhou", "lz"),
    city("拉萨市", "西藏", "lasa", "ls"),
    city("乐山市", "四川省", "leshan", "ls"),
    city("凉山州", "四川省", "liangshan", "ls"),
    city("连云港市", "江苏省", "lianyungang", "lyg"),
    city("聊城市", "山东省", "liaocheng", "lc"),
    city("辽阳市", "辽宁省", "liaoyang", "ly"),
    city("辽源市", "吉林省", "liaoyuan", "ly"),
    city("丽江市", "云南省", "lijiang", "lj"),
    city("临沧市", "云南省", "lincang", "lc"),
    city("临汾市", "山西省", "linfen", "lf"),
    city("临夏州", "甘肃省", "linxia", "lx"),
    city("临沂市", "山东省", "linyi", "ly"),
    city("林芝市", "西藏", "linzhi", "lz"),
    city("丽水市", "浙江省", "lishui", "ls"),
    city("六安市", "安徽省", "luan", "la"),
    city("六盘水市", "贵州省", "liupanshui", "lps"),
    city("柳州市", "广西", "liuzhou", "lz"),
    city("陇南市", "甘肃省", "longnan", "ln"),
    city("龙岩市", "福建省", "longyan", "ly"),
    city("娄底市", "湖南省", "loudi", "ld"),
    city("漯河市", "河南省", "luohe", "lh"),
    city("洛阳市", "河南省", "luoyang", "ly"),
    city("泸州市", "四川省", "luzhou", "lz"),
    city("吕梁市", "山西省", "lvliang", "ll"),
    // M
    city("马鞍山市", "安徽省", "maanshan", "mas"),
    city("满洲里市", "内蒙古", "manzhouli", "mzl"),
    city("茂名市", "广东省", "maoming", "mm"),
    city("眉山市", "四川省", "meishan", "ms"),
    city("梅州市", "广东省", "meizhou", "mz"),
    city("绵阳市", "四川省", "mianyang", "my"),
    city("牡丹江市", "黑龙江省", "mudanjiang", "mdj"),
    // N
    city("南昌市", "江西省", "nanchang", "nc"),
    city("南充市", "四川省", "nanchong", "nc"),
    city("南京市", "江苏省", "nanjing", "nj"),
    city("南宁市", "广西", "nanning", "nn"),
    city("南平市", "福建省", "nanping", "np"),
    city("南通市", "江苏省", "nantong", "nt"),
    city("南阳市", "河南省", "nanyang", "ny"),
    city("那曲市", "西藏", "naqu", "nq"),
    city("内江市", "四川省", "neijiang", "nj"),
    city("宁波市", "浙江省", "ningbo", "nb"),
    city("宁德市", "福建省", "ningde", "nd"),
    city("怒江州", "云南省", "nujiang", "nj"),
    // P
    city("盘锦市", "辽宁省", "panjin", "pj"),
    city("攀枝花市", "四川省", "panzhihua", "pzh"),
    city("平顶山市", "河南省", "pingdingshan", "pds"),
    city("平凉市", "甘肃省", "pingliang", "pl"),
    city("萍乡市", "江西省", "pingxiang", "px"),
    city("普洱市", "云南省", "puer", "pe"),
    city("莆田市", "福建省", "putian", "pt"),
    city("濮阳市", "河南省", "puyang", "py"),
    // Q
    city("黔东南州", "贵州省", "qiandongnan", "qdn"),
    city("黔南州", "贵州省", "qiannan", "qn"),
    city("黔西南州", "贵州省", "qianxinan", "qxn"),
    city("青岛市", "山东省", "qingdao", "qd"),
    city("庆阳市", "甘肃省", "qingyang", "qy"),
    city("清远市", "广东省", "qingyuan", "qy"),
    city("秦皇岛市", "河北省", "qinhuangdao", "qhd"),
    city("钦州市", "广西", "qinzhou", "qz"),
    city("琼海市", "海南省", "qionghai", "qh"),
    city("齐齐哈尔市", "黑龙江省", "qiqihaer", "qqhe"),
    city("七台河市", "黑龙江省", "qitaihe", "qth"),
    city("泉州市", "福建省", "quanzhou", "qz"),
    city("曲靖市", "云南省", "qujing", "qj"),
    city("衢州市", "浙江省", "quzhou", "qz"),
    // R
    city("日喀则市", "西藏", "rikaze", "rkz"),
    city("日照市", "山东省", "rizhao", "rz"),
    city("瑞安市", "浙江省", "ruian", "ra"),
    city("瑞丽市", "云南省", "ruili", "rl"),
    // S
    city("三门峡市", "河南省", "sanmenxia", "smx"),
    city("三明市", "福建省", "sanming", "sm"),
    city("三沙市", "海南省", "sansha", "ss"),
    city("三亚市", "海南省", "sanya", "sy"),
    city("上海市", "上海", "shanghai", "sh"),
    city("商洛市", "陕西省", "shangluo", "sl"),
    city("商丘市", "河南省", "shangqiu", "sq"),
    city("上饶市", "江西省", "shangrao", "sr"),
    city("山南市", "西藏", "shannan", "sn"),
    city("汕头市", "广东省", "shantou", "st"),
    city("汕尾市", "广东省", "shanwei", "sw"),
    city("韶关市", "广东省", "shaoguan", "sg"),
    city("绍兴市", "浙江省", "shaoxing", "sx"),
    city("邵阳市", "湖南省", "shaoyang", "sy"),
    city("沈阳市", "辽宁省", "shenyang", "sy"),
    city("深圳市", "广东省", "shenzhen", "sz"),
    city("石河子市", "新疆", "shihezi", "shz"),
    city("石家庄市", "河北省", "shijiazhuang", "sjz"),
    city("十堰市", "湖北省", "shiyan", "sy"),
    city("石嘴山市", "宁夏", "shizuishan", "szs"),
    city("双鸭山市", "黑龙江省", "shuangyashan", "sys"),
    city("朔州市", "山西省", "shuozhou", "sz"),
    city("四平市", "吉林省", "siping", "sp"),
    city("松原市", "吉林省", "songyuan", "sy"),
    city("绥化市", "黑龙江省", "suihua", "sh"),
    city("遂宁市", "四川省", "suining", "sn"),
    city("随州市", "湖北省", "suizhou", "sz"),
    city("宿迁市", "江苏省", "suqian", "sq"),
    city("苏州市", "江苏省", "suzhou", "sz"),
    city("宿州市", "安徽省", "suzhou", "sz"),
    // T
    city("塔城地区", "新疆", "tacheng", "tc"),
    city("泰安市", "山东省", "taian", "ta"),
    city("台北市", "台湾", "taibei", "tb"),
    city("太仓市", "江苏省", "taicang", "tc"),
    city("台中市", "台湾", "taizhong", "tz"),
    city("太原市", "山西省", "taiyuan", "ty"),
    city("台州市", "浙江省", "taizhou", "tz"),
    city("泰州市", "江苏省", "taizhou", "tz"),
    city("唐山市", "河北省", "tangshan", "ts"),
    city("腾冲市", "云南省", "tengchong", "tc"),
    city("天津市", "天津", "tianjin", "tj"),
    city("天水市", "甘肃省", "tianshui", "ts"),
    city("铁岭市", "辽宁省", "tieling", "tl"),
    city("铜川市", "陕西省", "tongchuan", "tc"),
    city("通化市", "吉林省", "tonghua", "th"),
    city("通辽市", "内蒙古", "tongliao", "tl"),
    city("铜陵市", "安徽省", "tongling", "tl"),
    city("铜仁市", "贵州省", "tongren", "tr"),
    city("桐乡市", "浙江省", "tongxiang", "tx"),
    city("吐鲁番市", "新疆", "tulufan", "tlf"),
    // W
    city("万宁市", "海南省", "wanning", "wn"),
    city("潍坊市", "山东省", "weifang", "wf"),
    city("威海市", "山东省", "weihai", "wh"),
    city("渭南市", "陕西省", "weinan", "wn"),
    city("文昌市", "海南省", "wenchang", "wc"),
    city("温岭市", "浙江省", "wenling", "wl"),
    city("文山州", "云南省", "wenshan", "ws"),
    city("温州市", "浙江省", "wenzhou", "wz"),
    city("乌海市", "内蒙古", "wuhai", "wh"),
    city("武汉市", "湖北省", "wuhan", "wh"),
    city("芜湖市", "安徽省", "wuhu", "wh"),
    city("乌兰察布市", "内蒙古", "wulanchabu", "wlcb"),
    city("乌鲁木齐市", "新疆", "wulumuqi", "wlmq"),
    city("武威市", "甘肃省", "wuwei", "ww"),
    city("无锡市", "江苏省", "wuxi", "wx"),
    city("婺源县", "江西省", "wuyuan", "wy"),
    city("梧州市", "广西", "wuzhou", "wz"),
    city("吴忠市", "宁夏", "wuzhong", "wz"),
    // X
    city("厦门市", "福建省", "xiamen", "xm"),
    city("西安市", "陕西省", "xian", "xa"),
    city("香港特别行政区", "香港", "xianggang", "xg"),
    city("湘潭市", "湖南省", "xiangtan", "xt"),
    city("湘西州", "湖南省", "xiangxi", "xx"),
    city("襄阳市", "湖北省", "xiangyang", "xy"),
    city("咸宁市", "湖北省", "xianning", "xn"),
    city("咸阳市", "陕西省", "xianyang", "xy"),
    city("孝感市", "湖北省", "xiaogan", "xg"),
    city("锡林郭勒盟", "内蒙古", "xilinguole", "xlgl"),
    city("兴安盟", "内蒙古", "xingan", "xa"),
    city("邢台市", "河北省", "xingtai", "xt"),
    city("西宁市", "青海省", "xining", "xn"),
    city("新乡市", "河南省", "xinxiang", "xx"),
    city("信阳市", "河南省", "xinyang", "xy"),
    city("新余市", "江西省", "xinyu", "xy"),
    city("忻州市", "山西省", "xinzhou", "xz"),
    city("西双版纳州", "云南省", "xishuangbanna", "xsbn"),
    city("宣城市", "安徽省", "xuancheng", "xc"),
    city("许昌市", "河南省", "xuchang", "xc"),
    city("徐州市", "江苏省", "xuzhou", "xz"),
    // Y
    city("雅安市", "四川省", "yaan", "ya"),
    city("延安市", "陕西省", "yanan", "ya"),
    city("延边州", "吉林省", "yanbian", "yb"),
    city("盐城市", "江苏省", "yancheng", "yc"),
    city("阳江市", "广东省", "yangjiang", "yj"),
    city("阳泉市", "山西省", "yangquan", "yq"),
    city("阳朔县", "广西", "yangshuo", "ys"),
    city("扬州市", "江苏省", "yangzhou", "yz"),
    city("延吉市", "吉林省", "yanji", "yj"),
    city("烟台市", "山东省", "yantai", "yt"),
    city("宜宾市", "四川省", "yibin", "yb"),
    city("宜昌市", "湖北省", "yichang", "yc"),
    city("宜春市", "江西省", "yichun", "yc"),
    city("伊春市", "黑龙江省", "yichun", "yc"),
    city("伊犁州", "新疆", "yili", "yl"),
    city("银川市", "宁夏", "yinchuan", "yc"),
    city("营口市", "辽宁省", "yingkou", "yk"),
    city("鹰潭市", "江西省", "yingtan", "yt"),
    city("义乌市", "浙江省", "yiwu", "yw"),
    city("宜兴市", "江苏省", "yixing", "yx"),
    city("益阳市", "湖南省", "yiyang", "yy"),
    city("永州市", "湖南省", "yongzhou", "yz"),
    city("岳阳市", "湖南省", "yueyang", "yy"),
    city("乐清市", "浙江省", "yueqing", "yq"),
    city("榆林市", "陕西省", "yulin", "yl"),
    city("玉林市", "广西", "yulin", "yl"),
    city("运城市", "山西省", "yuncheng", "yc"),
    city("云浮市", "广东省", "yunfu", "yf"),
    city("玉树州", "青海省", "yushu", "ys"),
    city("玉溪市", "云南省", "yuxi", "yx"),
    city("余姚市", "浙江省", "yuyao", "yy"),
    // Z
    city("枣庄市", "山东省", "zaozhuang", "zz"),
    city("张家港市", "江苏省", "zhangjiagang", "zjg"),
    city("张家界市", "湖南省", "zhangjiajie", "zjj"),
    city("张家口市", "河北省", "zhangjiakou", "zjk"),
    city("张掖市", "甘肃省", "zhangye", "zy"),
    city("漳州市", "福建省", "zhangzhou", "zz"),
    city("湛江市", "广东省", "zhanjiang", "zj"),
    city("肇庆市", "广东省", "zhaoqing", "zq"),
    city("昭通市", "云南省", "zhaotong", "zt"),
    city("郑州市", "河南省", "zhengzhou", "zz"),
    city("镇江市", "江苏省", "zhenjiang", "zj"),
    city("中山市", "广东省", "zhongshan", "zs"),
    city("中卫市", "宁夏", "zhongwei", "zw"),
    city("周口市", "河南省", "zhoukou", "zk"),
    city("舟山市", "浙江省", "zhoushan", "zs"),
    city("珠海市", "广东省", "zhuhai", "zh"),
    city("诸暨市", "浙江省", "zhuji", "zj"),
    city("驻马店市", "河南省", "zhumadian", "zmd"),
    city("株洲市", "湖南省", "zhuzhou", "zz"),
    city("淄博市", "山东省", "zibo", "zb"),
    city("自贡市", "四川省", "zigong", "zg"),
    city("资阳市", "四川省", "ziyang", "zy"),
    city("遵义市", "贵州省", "zunyi", "zy"),
).sortedWith(compareBy<ChinaCity> { it.groupLetter }.thenBy { it.pinyin }.thenBy { it.name })

private val GROUPED_CHINA_CITIES: List<Pair<Char, List<ChinaCity>>> =
    ALL_CHINA_CITIES.groupBy { it.groupLetter }
        .entries
        .sortedBy { it.key }
        .map { it.key to it.value }

fun chinaCitiesGroupedByLetter(): List<Pair<Char, List<ChinaCity>>> = GROUPED_CHINA_CITIES

fun findChinaCity(raw: String): ChinaCity? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val normalized = LocationHelper.ensureCitySuffix(trimmed)
    return ALL_CHINA_CITIES.firstOrNull {
        it.name == trimmed || it.name == normalized || it.shortName == trimmed
    }
}

/**
 * Pure local instant search over Chinese name, province, full pinyin, and initials.
 */
fun searchChinaCities(query: String): List<ChinaCity> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    val ranked = ALL_CHINA_CITIES.mapNotNull { item ->
        val score = when {
            item.name.lowercase() == q || item.shortName.lowercase() == q -> 0
            item.name.lowercase().startsWith(q) || item.shortName.lowercase().startsWith(q) -> 1
            item.pinyin == q || item.initials == q -> 2
            item.pinyin.startsWith(q) || item.initials.startsWith(q) -> 3
            item.name.lowercase().contains(q) -> 4
            item.pinyin.contains(q) || item.initials.contains(q) -> 5
            item.province.lowercase().contains(q) -> 6
            else -> return@mapNotNull null
        }
        score to item
    }
    return ranked
        .sortedWith(compareBy<Pair<Int, ChinaCity>> { it.first }.thenBy { it.second.pinyin })
        .map { it.second }
}
