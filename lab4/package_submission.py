# -*- coding: utf-8 -*-
"""组装实验四提交目录并打包为 实验4_251840208_鄢靖东.zip。

目录结构（实验要求 3.2）：
    实验4_251840208_鄢靖东/
    ├── 实验报告.pdf      由 报告/build_report.py 生成
    ├── project/          修复后的项目源代码（不含 target、data、模糊测试语料）
    ├── analyze/          软件分析结果：SpotBugs、Claude（大模型）、JBMC（形式化验证）、planted（植入缺陷）
    └── test/             软件测试记录，另附实验四新增的测试代码、崩溃输入和 CI 配置的副本

用法：
    python package_submission.py           组装目录并打包；缺少实验报告.pdf 时不打包
    python package_submission.py --no-zip  只组装目录，便于检查
"""
import shutil
import sys
import zipfile
from pathlib import Path

LAB4 = Path(__file__).resolve().parent
ROOT = LAB4.parent
NAME = "实验4_251840208_鄢靖东"
OUT = ROOT / NAME
SKIP = {"target", "data", ".cifuzz-corpus", ".idea", ".vscode", ".work"}
TEST_SRC = LAB4 / "project" / "src" / "test"
# 实验四新增或修改的测试文件（相对 src/test/java/com/campusmarket）
NEW_TESTS = [
    "util/MoneyTest.java",
    "TradeFlowIntegrationTest.java",
    "fuzz/SearchPriceFuzzTest.java",
    "fuzz/PasswordHasherFuzzTest.java",
    "fuzz/ItemFormFuzzTest.java",
    "service/PasswordHasherTest.java",
    "service/AuthServiceTest.java",
    "service/StatsAndLogServiceTest.java",
    "repository/SqlScriptTest.java",
    "model/ItemQueryTest.java",
    "ui/admin/BarChartTest.java",
]


def copy_tree(src: Path, dst: Path):
    shutil.copytree(src, dst, ignore=shutil.ignore_patterns(*SKIP, "*.db", "*.iml"))


def main():
    if OUT.exists():
        shutil.rmtree(OUT)
    OUT.mkdir()
    copy_tree(LAB4 / "project", OUT / "project")
    copy_tree(LAB4 / "analyze", OUT / "analyze")
    copy_tree(LAB4 / "test", OUT / "test")

    java = TEST_SRC / "java" / "com" / "campusmarket"
    for rel in NEW_TESTS:
        dst = OUT / "test" / "测试代码" / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(java / rel, dst)
    crashes = TEST_SRC / "resources" / "com" / "campusmarket" / "fuzz"
    for f in crashes.rglob("crash-*"):
        dst = OUT / "test" / "fuzz" / "crash-inputs" / f.parent.parent.name / f.parent.name / f.name
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(f, dst)

    report = LAB4 / "报告" / "实验报告.pdf"
    if report.exists():
        shutil.copy2(report, OUT / "实验报告.pdf")
    files = sorted(p for p in OUT.rglob("*") if p.is_file())
    print(f"已组装 {OUT}，共 {len(files)} 个文件")

    if "--no-zip" in sys.argv:
        return
    if not report.exists():
        sys.exit("缺少 报告/实验报告.pdf：请先运行 报告/build_report.py 生成正式版，再打包。")
    zip_path = ROOT / f"{NAME}.zip"
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as zf:
        for p in files:
            zf.write(p, p.relative_to(ROOT).as_posix())
    print(f"已生成 {zip_path}")


if __name__ == "__main__":
    main()
