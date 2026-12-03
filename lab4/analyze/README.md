# 软件分析结果

| 目录 | 工具 | 内容 |
| --- | --- | --- |
| SpotBugs/ | SpotBugs 4.10.5 + FindSecBugs 1.14.0（静态分析） | `spotbugs-original.xml` 原始代码、`spotbugs-planted.xml` 植入版本、`spotbugs-fixed.xml` 修复后的完整报告 |
| Claude/ | Claude Opus 5.5（大语言模型） | `prompt.md` 使用的 prompt，`分析结果.md` 模型输出与逐条核实 |
| JBMC/ | JBMC 6.11.0（有界模型检查，形式化验证） | `harness/` 验证入口，`run_jbmc.sh` 全部验证命令，`logs/` 每次运行的完整输出 |
| planted/ | — | 植入的 5 个缺陷：`planted.patch` 与说明 |

每个工具目录下的 `true_positive.json`、`false_positive.json` 是人工核实后的结果，`来源` 字段区分原项目代码和植入缺陷。

SpotBugs 的运行方式：在 `project` 目录执行 `mvnw compile spotbugs:spotbugs`，配置见 `pom.xml` 中的 spotbugs-maven-plugin（effort=Max，threshold=Low）。
