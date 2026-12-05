# 软件测试记录

测试代码都在 `project/src/test` 中，随 `mvnw verify` 自动运行（共 179 个用例）。提交目录的 `测试代码/` 是实验四新增和修改的测试文件的副本，方便单独查看。

| 内容 | 测试代码 | 本目录中的记录 |
| --- | --- | --- |
| 单元测试：价格解析与换算（Money），42 个用例 | util/MoneyTest.java | `unit/`：只运行 MoneyTest 时的 JaCoCo 覆盖率报告（语句、分支覆盖率均为 100%）和用例结果 |
| 集成测试：自底向上分四步组装 23 个模块（按类计算） | TradeFlowIntegrationTest.java | `integration/`：用例结果 |
| 模糊测试：Jazzer 0.30.0，3 个目标 | fuzz/*FuzzTest.java | `fuzz/`：崩溃用例说明、崩溃输入、模糊测试日志 |
| 缺陷修复的回归测试 | PasswordHasherTest、SqlScriptTest、ItemQueryTest、BarChartTest，以及 AuthServiceTest、StatsAndLogServiceTest 中新增的方法 | `修复前测试结果.log`（148 个用例，26 个失败）、`修复后测试结果.log`（179 个用例全部通过） |
| 持续集成 | 仓库根目录 `.github/workflows/ci.yml` | `ci/`：配置文件副本 |

全部测试的覆盖率见 `全部测试覆盖率.csv`（JaCoCo 导出）：service、repository、model、util 四个包的语句覆盖率 94.6%，分支覆盖率 87.6%。

## 运行方法

在 `project` 目录下（需要 JDK 21）：

```bash
mvnw.cmd verify                              # 风格检查、编译、全部测试、模糊测试回放、覆盖率、打包
mvnw.cmd test -Dtest=MoneyTest jacoco:report # 只运行单元测试并生成覆盖率报告
mvnw.cmd test -Dtest=TradeFlowIntegrationTest
```

进行模糊测试（每个目标 60 秒，找到的崩溃输入保存到 `src/test/resources/com/campusmarket/fuzz/`）：

```bash
set JAZZER_FUZZ=1
mvnw.cmd test -Djacoco.skip -Dtest=SearchPriceFuzzTest
```

不设置 `JAZZER_FUZZ` 时只重放已保存的输入，可以用来复现崩溃。
