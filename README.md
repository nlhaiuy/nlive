# nlive

安卓端多直播平台观看应用，个人自用。支持 B站、斗鱼、虎牙、抖音的播放与推荐，全屏、分区、关注、观看历史、弹幕设置和屏蔽词、线路切换、定时关闭、链接进房、亮度音量手势、B站、斗鱼、抖音账号登录、后台听声、聊天列表和醒目留言、关注分组、备份恢复、WebDAV 同步、分享链接进房、下拉刷新。抖音暂不支持搜索。

## 安装与更新
推送到 main 后，GitHub Actions 自动打包签名并发布到 Releases。首次在 Releases 页面下载 nlive.apk 安装。
之后打开应用会检查新版本；装好并启动 Shizuku、授权本应用后，可静默安装。
签名使用仓库 Secrets：qianming（Base64 签名文件）、mima（密码）。

## 参考
抖音弹幕签名的算法结构和常量参考了 [SlotSun/dart_simple_live](https://github.com/SlotSun/dart_simple_live)（GPL-3.0）。
