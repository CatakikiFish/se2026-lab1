# 软件工程实验：校园二手交易平台

软件工程课程实验仓库（2026 秋）。各次实验都围绕同一个系统：面向校内同学的二手交易平台，依次完成需求分析、设计、实现，分析、测试与修复，最后按课程公共约定提供 HTTP 接口并用 Docker 离线构建和运行。

| 实验 | 内容 | 位置 | 标签 |
| --- | --- | --- | --- |
| 实验一 需求分析 | 两轮访谈整理出的 16 条需求（12 条功能需求、4 条非功能需求）及与大模型的交互记录 | [requirements.md](requirements.md)、[chat.txt](chat.txt) | `lab1-ai-draft`、`lab1-final` |
| 实验二 软件设计与建模 | 6 张 UML 图（PlantUML）和 15 个界面设计 | [lab2/](lab2/) | `lab2-final` |
| 实验三 软件实现与构建 | Java 21 + Maven + Swing + SQLite 桌面程序，修订后的 UML | [lab3/](lab3/) | `lab3-final` |
| 实验四 软件分析、测试与修复 | SpotBugs、大模型、JBMC 三种工具的分析结果，单元、集成、模糊测试，GitHub Actions 持续集成，修复后的项目 | [lab4/](lab4/) | `lab4-final` |
| 实验五 API 设计与 Docker 容器化 | 按公共约定 `common-v1` 实现的 13 个接口和自选的预约接口，复用原有业务层；两阶段 Dockerfile，依赖离线构建 | [lab5/](lab5/) | `lab5-final` |

## 快速开始

最新版本在 `lab5/code`。本机开发需要 JDK 21，无需安装 Maven：

```bash
cd lab5/code
./mvnw clean verify          # Windows 使用 mvnw.cmd：风格检查 + 编译 + 282 个测试 + 打包
java -jar target/campus-market-1.0.0.jar     # 桌面版
```

桌面版演示账号：管理员 `admin / Admin123`，普通用户 `251840001 / abc123`。

HTTP 服务用 Docker 运行。离线依赖 `maven-repo/` 不放在仓库中，第一次构建前在能联网的电脑上生成：

```bash
cd lab5/code
./download-deps.sh
docker build --platform linux/amd64 --network=none -t course-api:lab .
export COURSE_BOOTSTRAP_TOKEN="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
docker run -d --name course-lab -p 127.0.0.1:8080:8080 \
  --mount source=course-data,target=/data -e COURSE_BOOTSTRAP_TOKEN course-api:lab
curl -i --retry 5 --retry-connrefused http://127.0.0.1:8080/v1/ready
```

接口列表和设计说明见 [lab5/code/README.md](lab5/code/README.md)。实验三、四提交时的版本分别在 [lab3/code](lab3/code) 和 [lab4/project](lab4/project)。

## 目录结构

```
.
├── requirements.md     实验一：需求规格说明
├── chat.txt            实验一：与大模型的需求访谈记录
├── lab2/
│   ├── UML/            实验二：UML 图（.puml 与 .png）
│   └── UI界面/         实验二：界面设计
├── lab3/
│   ├── code/           实验三：Maven 工程源码与单元测试
│   ├── UML/            实验三：按实现修订后的 UML 图
│   └── package_submission.py  组装提交目录的脚本
├── lab4/
│   ├── project/        实验四：修复后的项目（含新增测试与模糊测试）
│   ├── analyze/        实验四：SpotBugs、Claude、JBMC 的分析结果与植入缺陷
│   ├── test/           实验四：测试记录、覆盖率报告、崩溃用例
│   └── package_submission.py
└── lab5/
    ├── code/           实验五：HTTP 服务与桌面版共用的工程，含 Dockerfile 和离线依赖脚本
    └── package_submission.py
```

持续集成配置在 [.github/workflows/ci.yml](.github/workflows/ci.yml)，每次推送到 main 分支时运行两个任务：在 `lab4/project` 中执行 `mvnw verify` 和 SpotBugs；在 `lab5/code` 中执行 `mvnw verify`，再下载离线依赖、断网构建镜像，启动容器检查就绪接口和初始化接口。
