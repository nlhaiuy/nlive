package com.nlhaiuy.nlive.data

/** 支持登录的平台。登录在各平台官方页面完成，应用只保存 Cookie。 */
data class Account(
    val key: String,
    val name: String,
    val loginUrl: String,
    val cookieUrl: String,
    val marker: String,
    val desktop: Boolean
)

val accounts = listOf(
    Account(
        "bili", "B站", "https://passport.bilibili.com/h5-app/passport/login",
        "https://www.bilibili.com", "SESSDATA=", false
    ),
    Account(
        "douyu", "斗鱼", "https://passport.douyu.com/index/login?type=login&client_id=1",
        "https://www.douyu.com", "acf_auth=", true
    ),
    Account("huya", "虎牙", "https://i.huya.com/", "https://www.huya.com", "yyuid=", true),
    Account("douyin", "抖音", "https://www.douyin.com/", "https://www.douyin.com", "sessionid=", true)
)
