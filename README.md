# 软件工程实验：校园二手交易平台

软件工程课程实验仓库（2026 秋）。三次实验都围绕同一个系统：面向校内同学的二手交易平台，依次完成需求分析、设计和实现。

| 实验 | 内容 | 位置 | 标签 |
| --- | --- | --- | --- |
| 实验一 需求分析 | 两轮访谈整理出的 16 条需求（12 条功能需求、4 条非功能需求）及与大模型的交互记录 | [requirements.md](requirements.md)、[chat.txt](chat.txt) | `lab1-ai-draft`、`lab1-final` |
| 实验二 软件设计与建模 | 6 张 UML 图（PlantUML）和 15 个界面设计 | [lab2/](lab2/) | `lab2-final` |
| 实验三 软件实现与构建 | Java 21 + Maven + Swing + SQLite 桌面程序，修订后的 UML | [lab3/](lab3/) | `lab3-final` |

## 实验三快速开始

需要 JDK 21，无需安装 Maven：

```bash
cd lab3/code
./mvnw clean verify          # Windows 使用 mvnw.cmd：风格检查 + 编译 + 117 个单元测试 + 打包
java -jar target/campus-market-1.0.0.jar
```

演示账号：管理员 `admin / Admin123`，普通用户 `251840001 / abc123`。更多说明见 [lab3/code/README.md](lab3/code/README.md)。

## 目录结构

```
.
├── requirements.md     实验一：需求规格说明
├── chat.txt            实验一：与大模型的需求访谈记录
├── lab2/
│   ├── UML/            实验二：UML 图（.puml 与 .png）
│   └── UI界面/         实验二：界面设计
└── lab3/
    ├── code/           实验三：Maven 工程源码与单元测试
    ├── UML/            实验三：按实现修订后的 UML 图
    └── package_submission.py  组装提交目录的脚本
```
