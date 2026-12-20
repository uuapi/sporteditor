package io.github.uuapi.sporteditor.target

/**
 * Static catalog of supported target packages, reconstructed from the Sport Editor 2.5.1
 * xposed_scope declaration and its package -> hook class map.
 */
object TargetCatalog {

    val all: List<TargetApp> = listOf(
        TargetApp("com.tencent.mm", "微信", HookStrategy.WECHAT, TargetSpecial.WECHAT_GETTER),
        TargetApp("com.huawei.health", "华为运动健康", HookStrategy.SENSOR, TargetSpecial.HUAWEI_MODEL),
        TargetApp("com.alibaba.android.rimet", "钉钉", HookStrategy.SENSOR_LISTENER),
        TargetApp("com.tencent.mobileqq", "QQ", HookStrategy.SENSOR_LISTENER),
        TargetApp("com.yuedong.sport", "悦动圈", HookStrategy.SENSOR, TargetSpecial.YUEDONG),
        TargetApp("com.xunmeng.pinduoduo", "拼多多", HookStrategy.SENSOR),
        TargetApp("com.qsmy.walkmonkey", "WalkMonkey", HookStrategy.SENSOR),
        TargetApp("com.pa.health", "平安健康", HookStrategy.SENSOR),
        TargetApp("cn.ledongli.ldl", "乐动力", HookStrategy.SENSOR),
        TargetApp("com.pingan.papd", "平安 PAPD", HookStrategy.SENSOR),
        TargetApp("com.sec.android.app.shealth", "三星健康", HookStrategy.SENSOR),
        TargetApp("com.codoon.gps", "咕咚", HookStrategy.SENSOR),
        TargetApp("me.chunyu.Pedometer", "春雨计步器", HookStrategy.SENSOR),
        TargetApp("com.pingan.lifeinsurance", "平安人寿", HookStrategy.SENSOR),
        TargetApp("com.sina.weibo", "微博", HookStrategy.SENSOR),
        TargetApp("com.eg.android.AlipayGphone", "支付宝", HookStrategy.ALIPAY),
        TargetApp("cn.xuexi.android", "学习强国", HookStrategy.SENSOR),
        TargetApp("gz.lifesense.weidong", "乐心健康", HookStrategy.SENSOR),
        TargetApp("com.yundongquan.sya", "运动圈", HookStrategy.SENSOR),
        TargetApp("cn.lnts.android.sghome", "SG Home", HookStrategy.SENSOR),
        TargetApp("com.borui.gsjk", "博瑞健康", HookStrategy.SENSOR),
        TargetApp("co.runner.app", "Runner", HookStrategy.SENSOR),
        TargetApp("com.my.mypedometer", "My Pedometer", HookStrategy.SENSOR),
        TargetApp("com.ss.android.ugc.aweme.lite", "抖音极速版", HookStrategy.SENSOR),
        TargetApp("com.gotokeep.keep", "Keep", HookStrategy.SENSOR),
        TargetApp("com.xiaomi.hm.health", "小米运动健康", HookStrategy.SENSOR),
        TargetApp("com.heytap.health", "OPPO 健康", HookStrategy.SENSOR_LISTENER, TargetSpecial.OPPO_ENGINE),
        TargetApp("com.taobao.taobao", "淘宝", HookStrategy.SENSOR),
        TargetApp("com.jingdong.app.mall", "京东", HookStrategy.SENSOR),
        // v1.2.0: current campus-running targets (generic sensor pipeline only; native integrity /
        // face checks / server-side trajectory audits are outside the scope of this module).
        TargetApp("com.zjwh.android_wh_physicalfitness", "运动世界校园", HookStrategy.SENSOR),
        TargetApp("com.bxkj.student", "体适能", HookStrategy.SENSOR),
    )

    private val byPackage: Map<String, TargetApp> = all.associateBy { it.packageName }

    fun find(packageName: String?): TargetApp? = byPackage[packageName]

    fun contains(packageName: String?): Boolean = byPackage.containsKey(packageName)

    /** Packages grouped by strategy, preserving catalog order. */
    fun grouped(): Map<HookStrategy, List<TargetApp>> = all.groupBy { it.strategy }
}
