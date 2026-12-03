# 植入的缺陷

为了检验三种分析工具，在实验三代码的副本中植入了 5 个缺陷，改动见 `planted.patch`（在实验三的代码目录 `lab3/code` 的副本中执行 `git apply planted.patch` 即可得到植入版本）。修复后的正式代码中不包含这些缺陷。

Java 有垃圾回收，没有 C 语言意义上的 Memory Leak 和 Double Free，所以按 Java 中对应的缺陷来植入：内存泄漏对应为数据库语句等资源没有释放。

| 编号 | 类型 | 位置 | 改动 | 后果 |
| --- | --- | --- | --- | --- |
| P1 | CWE-476 空指针解引用 | LogService.java 第 47 行 | 把“先判空再取昵称”改成先调用 `actor.nickname()` 再判空 | 超时释放任务以 null 作为操作人写日志时空指针，超时预约无法释放 |
| P2 | CWE-772 资源未释放 | Database.java 第 211 行 | `queryLong` 不再使用 try-with-resources | 每次统计查询泄漏一个 PreparedStatement 和 ResultSet |
| P3 | CWE-369 除以 0 | ItemQuery.java 第 32 行 | `size <= 0` 改为 `size < 0` | 每页条数为 0 时不再换成默认值，`PageResult.totalPages` 除以 0 |
| P4 | CWE-129 数组越界 | StatsService.java 第 65 行 | 默认值 `new long[] {0, 0}` 改为 `new long[] {0}` | 没有成交记录的分类访问 `done[1]` 越界，平台统计页打不开 |
| P5 | CWE-190 整数溢出 | ItemRepository.java 第 140 行 | `(long) (page - 1) * size` 改为 `(long) ((page - 1) * size)` | 页码很大时先在 int 范围内溢出，OFFSET 变成负数 |

各工具的检出情况：

| 编号 | SpotBugs | 大模型 | JBMC | 原有单元测试 |
| --- | --- | --- | --- | --- |
| P1 | 检出 | 检出 | 检出 | 检出（4 个用例失败） |
| P2 | 检出 | 检出 | 未检出 | 未检出 |
| P3 | 未检出 | 检出 | 检出（需要验证入口） | 未检出 |
| P4 | 未检出 | 检出 | 未检出 | 检出（4 个用例失败） |
| P5 | 未检出 | 检出 | 未检出 | 未检出 |
