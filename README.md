# GameCollection

GameCollection 是一个用 Kotlin 和 Jetpack Compose 开发的安卓小游戏合集。游戏和词汇练习均在本机运行。支持 Android 7.0 及以上版本。

## 游戏与练习

| 模块 | 玩法 |
| --- | --- |
| 国际象棋 | 同屏双人或对战 AI，可选择 AI 难度和执棋颜色。支持王车易位、吃过路兵、四种升变和和棋判定。 |
| 五子棋 | 在 15×15 棋盘上双人对弈或挑战 AI，支持悔棋。横、竖或斜向连成五子及以上获胜，满盘无胜者判和。 |
| 数字华容道 | 提供 3×3、4×4 和 5×5 棋盘，记录步数和用时。3×3 提示沿最短路径走，较大的棋盘会保留一条可完成的提示路径。 |
| 数独 | 提供简单、中等、困难三档，生成的题目均有唯一解，支持候选数字笔记。 |
| 舒尔特方块 | 从 3×3 到 6×6，按数字顺序点击，按尺寸保存个人最佳用时。 |
| 单词本 | 内置四级、六级和考研词库，支持浏览、四选一练习以及导入自定义 TXT 或 JSON 词库。 |

## 构建与运行

准备 JDK 17、Android SDK Platform 35 和 Android SDK Build-Tools 34.0.0。使用 Android Studio 打开项目根目录，完成 Gradle 同步后即可运行 `app` 模块。命令行构建时，可通过 `ANDROID_HOME` 或本机的 `local.properties` 指定 Android SDK 位置。

```bash
git clone https://github.com/cqc0101/GameCollection.git
cd GameCollection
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

## 代码与测试

- [游戏逻辑和 Compose 界面](app/src/main/java/com/gamecollection/games)按模块组织。
- [内置词库](app/src/main/assets)以 TXT 文件存放。
- [算法回归测试](app/src/test/java/com/cqc/GameAlgorithmsTest.kt)覆盖国际象棋走法、五子棋胜负、华容道提示、数独唯一解、词汇抽样和舒尔特计时。

在 Windows PowerShell 执行 `.\gradlew.bat :app:testDebugUnitTest`，在 macOS 或 Linux 执行 `bash ./gradlew :app:testDebugUnitTest`。测试报告位于 `app/build/reports/tests/testDebugUnitTest/index.html`。
