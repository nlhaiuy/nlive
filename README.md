# LiveHub

安卓端多直播平台观看应用，个人自用。支持 B站、斗鱼、虎牙、抖音的播放与推荐，全屏、关注列表。抖音暂不支持搜索和弹幕。

## 安装与更新
推送到 main 后，GitHub Actions 自动打包签名并发布到 Releases。首次在 Releases 页面下载 LiveHub.apk 安装。
之后打开应用会检查新版本；装好并启动 Shizuku、授权本应用后，可静默安装。
签名使用仓库 Secrets：qianming（Base64 签名文件）、mima（密码）。
