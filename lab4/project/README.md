# 校园二手交易平台（桌面版）

软件工程实验三：根据实验一的需求与实验二的 UML 设计实现的桌面应用程序。实验四在此基础上做了静态分析、形式化验证、测试与缺陷修复，本目录是修复后的版本。

- 语言与运行环境：Java 21
- 构建工具：Maven 3.9（项目自带 Maven Wrapper，无需单独安装 Maven）
- 界面：Swing + FlatLaf
- 数据库：SQLite（嵌入式，数据保存在 `data/campus-market.db`）
- 密码存储：BCrypt（工作因子 10）
- 测试：JUnit 5（178 个用例，含集成测试和模糊测试回放），JaCoCo 覆盖率报告
- 模糊测试：Jazzer（jazzer-junit）
- 静态分析：SpotBugs + FindSecBugs
- 代码风格：Checkstyle + Google Java Style，构建时检查，任何告警都会导致构建失败

## 构建与运行

需要 JDK 21。在本目录下执行：

```bash
# Windows
mvnw.cmd clean verify
# Linux / macOS
./mvnw clean verify
```

`verify` 会依次做代码风格检查、编译、单元测试、打包，并生成覆盖率报告。

运行程序：

```bash
java -jar target/campus-market-1.0.0.jar
```

首次启动会在当前目录创建 `data/campus-market.db` 并写入演示数据。可以用
`-Dcampusmarket.db=路径` 指定其他数据库文件；删除该文件即可恢复为初始演示数据。

演示账号：

| 角色 | 账号 | 密码 |
| --- | --- | --- |
| 管理员 | admin | Admin123 |
| 普通用户（林同学） | 251840001 | abc123 |
| 普通用户（王同学） | 251840002 | abc123 |
| 普通用户（陈同学） | 13800138003 | abc123 |
| 普通用户（周同学） | 251840004 | abc123 |

## 其他常用命令

| 命令 | 作用 |
| --- | --- |
| `mvnw.cmd test` | 只运行单元测试 |
| `mvnw.cmd checkstyle:check@google-style` | 只做代码风格检查 |
| `mvnw.cmd exec:java` | 不打包直接运行 |
| `mvnw.cmd compile spotbugs:spotbugs` | SpotBugs 静态分析，报告在 `target/spotbugsXml.xml` |
| `set JAZZER_FUZZ=1` 后 `mvnw.cmd test -Djacoco.skip -Dtest=SearchPriceFuzzTest` | 对一个目标模糊测试 60 秒 |

测试覆盖率报告：`target/site/jacoco/index.html`。

## 目录结构

```
code
├── pom.xml                         Maven 构建配置
├── mvnw / mvnw.cmd / .mvn          Maven Wrapper
├── config/checkstyle/              Google 风格检查配置
└── src
    ├── main/java/com/campusmarket
    │   ├── App.java                程序入口
    │   ├── AppContext.java         组装各层对象
    │   ├── DemoData.java           演示数据
    │   ├── model/                  领域模型（User、Item、Reservation、Report 等）
    │   ├── repository/             数据访问（JDBC + SQLite）
    │   ├── service/                业务服务（与类图中的 Service 一一对应）
    │   ├── exception/              业务异常与错误类型
    │   ├── util/                   金额、时间工具
    │   └── ui/                     Swing 界面（user/ 普通用户，admin/ 管理员）
    ├── main/resources/schema.sql   数据库表结构
    ├── test/java/...               单元测试、集成测试、模糊测试
    └── test/resources/             模糊测试找到的崩溃输入（作为回归用例重放）
```

## Checkstyle 配置说明

`config/checkstyle/google_checks.xml` 取自 Checkstyle 10.21.1 自带的官方 Google 风格配置，
只改了一处：`SummaryJavadoc` 的结束符改为中文句号“。”，因为本项目的 Javadoc 使用中文书写。
