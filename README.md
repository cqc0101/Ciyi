# 词弈 · Ciyi

词弈（Ciyi）是一个用 Kotlin 和 Jetpack Compose 开发的安卓小游戏合集。游戏和词汇练习均在本机运行。支持 Android 7.0 及以上版本。

## 游戏与练习

| 模块 | 玩法 |
| --- | --- |
| 国际象棋 | 同屏双人或对战 AI，可选择 AI 难度和执棋颜色。支持王车易位、吃过路兵、四种升变和和棋判定。 |
| 五子棋 | 在 15×15 棋盘上双人对弈或挑战 AI，支持悔棋。横、竖或斜向连成五子及以上获胜，满盘无胜者判和。 |
| 数字华容道 | 提供 3×3、4×4 和 5×5 棋盘，记录步数和用时。3×3 提示沿最短路径走，较大的棋盘会保留一条可完成的提示路径。 |
| 数独 | 提供简单、中等、困难三档，生成的题目均有唯一解，支持候选数字笔记。 |
| 舒尔特方块 | 从 3×3 到 6×6，按数字顺序点击，按尺寸保存个人最佳用时。 |
| 单词本 | 内置四级、六级和考研词库，支持浏览、四选一练习以及导入自定义 TXT 或 JSON 词库。 |
| 俄罗斯方块 | 移动和旋转方块完成消行，记录得分与等级。 |

## 构建与运行

准备 JDK 17、Android SDK Platform 35 和 Android SDK Build-Tools 34.0.0。使用 Android Studio 打开项目根目录，完成 Gradle 同步后即可运行 `app` 模块。命令行构建时，可通过 `ANDROID_HOME` 或本机的 `local.properties` 指定 Android SDK 位置。

```bash
git clone https://github.com/cqc0101/Ciyi.git
cd Ciyi
```

Windows PowerShell

```powershell
.\gradlew.bat :app:assembleDebug
```

macOS 或 Linux

```bash
bash ./gradlew :app:assembleDebug
```

构建产物位于 `app/build/outputs/apk/debug/app-debug.apk`。可通过 Android Studio 安装，也可在已连接设备且配置好 ADB 时运行 `adb install -r app/build/outputs/apk/debug/app-debug.apk`。

## 外观与更新

词弈启动后打开单词本。顶部的游戏图标可展开游戏列表，右上角设置可切换雾白、墨绿、深蓝、浅粉和浅紫。首次打开使用雾白。

在「设置 → 软件更新」可检查 GitHub 上的新版本、下载 APK 并安装。首次安装更新可能需要允许词弈安装应用或确认系统安装。安装后，Android 允许时会打开新版，也可通过更新通知或桌面图标打开。更新包需要与当前应用包名及签名一致，且版本号更高。

## 导入自己的词库

进入「单词本」，使用文件导入按钮选择 UTF-8 编码的文件。TXT 每行一条，建议用竖线或 Tab 分隔单词与释义。

```text
apple | 苹果
pear | 梨
peach | 桃
plum | 李子
```

JSON 可以使用数组，每项包含 `word` 和 `definition`。

```json
[
  {"word": "apple", "definition": "苹果"},
  {"word": "pear", "definition": "梨"},
  {"word": "peach", "definition": "桃"},
  {"word": "plum", "definition": "李子"}
]
```

生成一道四选一练习需要能为正确答案找到三条不同的干扰释义。

## 与 Mizu 同步单词本

1. 在 Mizu Web 导出当前使用的网页 Firebase 配置，或从 Firebase 项目设置复制网页应用的 `firebaseConfig`。Mizu 桌面版「设置 → 同步」导出的网页配置也可直接使用。
2. 在安卓端打开「单词本 → 云同步」，粘贴配置或导入文件，再用同一 Firebase 项目下的邮箱和密码登录。项目需开启 Firebase Authentication 的邮箱／密码登录，并创建默认 Cloud Firestore 数据库。
3. 选择「我的单词本」可读取三端共享词条。点击「立即同步」可以重新读取，在前台查看云端词本时应用也会定期刷新。网页版的已有自建词本会出现在同一列表。
4. 从同步面板选择 TXT 或 JSON 词库，核对词条数后，在目标云端词本下点击「合并导入」。同词头会保留已有云端记录。导入「我的单词本」后，Mizu Web 会接收更新，桌面端可通过「恢复云端备份」读取。桌面端的恢复会应用整份 Mizu 备份。

个人词本使用 `mizuSync/{uid}`，网页版自建词本使用 `mizuWebBooks/{uid}`。安卓只合并目标词本的词条，保留已有云端快照中的待办、外观和展示设置。每本最多支持 1,500 条，词头最多 80 字符，释义最多 200 字符。

已有 Mizu 项目可以沿用对应的 Firestore 规则。若只能看到「我的单词本」，请核对自建词本路径的规则。若网页 API Key 设置了仅限网站来源，请使用同一 Firebase 项目下允许该客户端调用 Firebase Auth 的网页 API Key。勾选「在此设备保持登录」时，登录会话由 Android Keystore 加密保存在本机。

[查看 Mizu Web 的 Firestore 规则](https://github.com/cqc0101/Mizu-web/blob/main/public/firestore.rules) · [查看 Mizu 桌面版的同步说明](https://github.com/cqc0101/Mizu/blob/main/docs/firebase-sync.md) · [Firebase API Key 说明](https://firebase.google.com/docs/projects/api-keys)

## 代码与测试

- [游戏逻辑和 Compose 界面](app/src/main/java/com/gamecollection/games)按模块组织。
- [内置词库](app/src/main/assets)以 TXT 文件存放。
- [Firebase 同步测试](app/src/test/java/com/cqc/MizuFirebaseTest.kt)覆盖配置导入、账号校验、云端写入冲突和快照兼容。
- [算法回归测试](app/src/test/java/com/cqc/GameAlgorithmsTest.kt)覆盖国际象棋走法、五子棋胜负、华容道提示、数独唯一解、词汇抽样和舒尔特计时。

在 Windows PowerShell 执行 `.\gradlew.bat :app:testDebugUnitTest`，在 macOS 或 Linux 执行 `bash ./gradlew :app:testDebugUnitTest`。测试报告位于 `app/build/reports/tests/testDebugUnitTest/index.html`。
