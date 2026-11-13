# -*- coding: utf-8 -*-
"""组装实验三提交目录并打包为 实验3_251840208_鄢靖东.zip。

目录结构（实验要求 3.2）：
    实验3_251840208_鄢靖东/
    ├── 实验报告.pdf      ← 由 报告/build_report.py 生成，本人撰写
    ├── UML/              ← *.puml 与 *.png
    └── code/             ← Maven 工程源码（不含 target、data）

用法：
    python package_submission.py           组装目录并打包；缺少实验报告.pdf 时不打包
    python package_submission.py --no-zip  只组装目录，便于检查
"""
import shutil
import sys
import zipfile
from pathlib import Path

LAB3 = Path(__file__).resolve().parent
ROOT = LAB3.parent
NAME = "实验3_251840208_鄢靖东"
OUT = ROOT / NAME
CODE_EXCLUDE = {"target", "data", ".idea", ".vscode"}


def copy_code(src: Path, dst: Path):
    for item in src.iterdir():
        if item.name in CODE_EXCLUDE or item.suffix in {".db", ".iml"}:
            continue
        if item.is_dir():
            shutil.copytree(item, dst / item.name,
                            ignore=shutil.ignore_patterns(*CODE_EXCLUDE, "*.db"))
        else:
            shutil.copy2(item, dst / item.name)


def main():
    if OUT.exists():
        shutil.rmtree(OUT)
    (OUT / "UML").mkdir(parents=True)
    (OUT / "code").mkdir()
    for f in sorted((LAB3 / "UML").iterdir()):
        if f.suffix in {".puml", ".png"}:
            shutil.copy2(f, OUT / "UML" / f.name)
    copy_code(LAB3 / "code", OUT / "code")

    report = LAB3 / "报告" / "实验报告.pdf"
    if report.exists():
        shutil.copy2(report, OUT / "实验报告.pdf")
    files = sorted(p for p in OUT.rglob("*") if p.is_file())
    print(f"已组装 {OUT}，共 {len(files)} 个文件")

    if "--no-zip" in sys.argv:
        return
    if not report.exists():
        sys.exit("缺少 报告/实验报告.pdf：请先写完 报告/正文.md 并运行 build_report.py，再打包。")
    zip_path = ROOT / f"{NAME}.zip"
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as zf:
        for p in files:
            zf.write(p, p.relative_to(ROOT).as_posix())
    print(f"已生成 {zip_path}")


if __name__ == "__main__":
    main()
