# 拾音匣

本机音乐库 + 下载管理器，纯本地、不联网抓取任何平台曲目。

## 能做什么
- 导入手机里已有的音频文件（mp3/m4a/flac/wav/ogg…），自动尝试读取 ID3 的歌名与歌手
- 粘贴**你自有或已获授权**的音频直链，下载后保存到应用私有目录
- 列表支持搜索、收藏筛选、按添加时间排序
- 改名、改歌手标签（只改本地记录，不动文件本身）
- 离线播放、进度拖动、单曲循环、上一首/下一首、顺序连播

## 不能做什么
- 不解析、不抓取 SoundCloud / 网易云 / QQ 音乐等平台的曲目
- 不提供任何绕过版权保护的下载能力

## 构建
仓库已带 GitHub Actions，push 到 `main` 自动用 aapt2 + javac + d8 + apksigner 打包，产物发布到 Release。

```bash
git push   # 约 30~60 秒后 Release 里出现 shiyin-xia.apk
```

## 目录
- `index.html`：全部界面与逻辑（单文件，浏览器里直接打开也能用）
- `src/com/duwo/shiyin/MainActivity.java`：WebView 壳 + 原生文件桥（选文件、写盘、列目录、删除）
- `build.sh`：无 Gradle 的极简打包脚本
- `.github/workflows/build-apk.yml`：云端构建与发布

图标不单独存文件，构建时从 `index.html` 内嵌的 base64 解出，避免仓库里出现二进制。
