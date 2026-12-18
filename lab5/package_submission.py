# -*- coding: utf-8 -*-
"""组装实验五提交目录并打包为 实验5_251840208_鄢靖东.zip。

压缩包结构（实验说明“提交要求”）：
    实验5_251840208_鄢靖东.zip
    ├── report.pdf        由 报告/build_report.py 生成的 实验报告.pdf
    └── code/             构建上下文根目录：Dockerfile、pom.xml、maven-repo/、src/ 等

不打包 target/、数据库文件、IDE 配置和 .env；打包前检查这些文件确实不在其中，
并确认解压后大小不超过 512 MB、压缩包不超过 200 MB。

用法：
    python package_submission.py           组装目录并打包；缺少实验报告.pdf 时不打包
    python package_submission.py --no-zip  只组装目录，便于检查
"""
import shutil
import sys
import zipfile
from pathlib import Path

LAB5 = Path(__file__).resolve().parent
ROOT = LAB5.parent
NAME = "实验5_251840208_鄢靖东"
OUT = ROOT / NAME
SKIP = ["target", "data", ".cifuzz-corpus", ".idea", ".vscode", ".venv", "__pycache__",
        "*.db", "*.db-*", "*.sqlite3", "*.iml", ".env"]
FORBIDDEN_SUFFIX = (".db", ".sqlite3", ".iml")
FORBIDDEN_NAME = {".env", "target", "data", ".venv", "__pycache__", ".idea"}
MB = 1024 * 1024


def check(files):
    """确认组装结果中没有不该提交的文件，且离线构建需要的文件都在。"""
    for p in files:
        rel = p.relative_to(OUT)
        if p.name.endswith(FORBIDDEN_SUFFIX) or FORBIDDEN_NAME & set(rel.parts):
            sys.exit(f"不应提交的文件：{rel}")
    code = OUT / "code"
    for need in ["Dockerfile", ".dockerignore", "pom.xml", "maven-repo", "src/main"]:
        if not (code / need).exists():
            sys.exit(f"code/ 中缺少 {need}")
    if not any((code / "maven-repo").rglob("*.jar")):
        sys.exit("maven-repo/ 为空：请先在 code/ 下运行 download-deps.sh")


def main():
    if OUT.exists():
        shutil.rmtree(OUT)
    OUT.mkdir()
    shutil.copytree(LAB5 / "code", OUT / "code", ignore=shutil.ignore_patterns(*SKIP))

    report = LAB5 / "报告" / "实验报告.pdf"
    if report.exists():
        shutil.copy2(report, OUT / "report.pdf")
    files = sorted(p for p in OUT.rglob("*") if p.is_file())
    check(files)
    size = sum(p.stat().st_size for p in files)
    print(f"已组装 {OUT}，共 {len(files)} 个文件，{size / MB:.1f} MB")
    if size > 512 * MB:
        sys.exit("解压后超过 512 MB，需要精简或在报告中说明")

    if "--no-zip" in sys.argv:
        return
    if not report.exists():
        sys.exit("缺少 报告/实验报告.pdf：请先运行 报告/build_report.py 生成正式版，再打包。")
    zip_path = ROOT / f"{NAME}.zip"
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as zf:
        for p in files:
            zf.write(p, p.relative_to(OUT).as_posix())
    zipped = zip_path.stat().st_size
    print(f"已生成 {zip_path}，{zipped / MB:.1f} MB")
    if zipped > 200 * MB:
        sys.exit("压缩包超过 200 MB")


if __name__ == "__main__":
    main()
