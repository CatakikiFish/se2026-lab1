#!/usr/bin/env bash
# 重新执行实验四中全部 JBMC 验证，输出保存到 logs/ 目录。
#
# 用法（Git Bash）：
#   JBMC=/path/to/jbmc.exe ORIGINAL=原始版本 classes 目录 PLANTED=植入版本 classes 目录 \
#   FIXED=修复后 classes 目录 ./run_jbmc.sh
# 三个 classes 目录都由 mvnw compile 生成；Windows 下目录请写成 E:/... 形式。
# JBMC 来自 CBMC 6.11.0 Windows 安装包（cbmc-6.11.0-win64.msi），模型库为同目录下的 core-models.jar。
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
LOGS="$HERE/logs"
WORK="${WORK:-$HERE/.work}"
mkdir -p "$LOGS" "$WORK/harness-original" "$WORK/harness-planted"

# 验证入口 PagingHarness 分别对原始版本和植入版本编译；-XDstringConcat=inline 避免 invokedynamic 字符串拼接
javac -J-Duser.language=en -g -XDstringConcat=inline -cp "$ORIGINAL" \
  -d "$WORK/harness-original" "$HERE/harness/PagingHarness.java"
javac -J-Duser.language=en -g -XDstringConcat=inline -cp "$PLANTED" \
  -d "$WORK/harness-planted" "$HERE/harness/PagingHarness.java"
H_ORIG="$(cygpath -m "$WORK/harness-original")"
H_PLANT="$(cygpath -m "$WORK/harness-planted")"

# 业务异常 BusinessException 是有意抛出的，因此统一关闭“未捕获异常”检查
COMMON=(--disable-uncaught-exception-check)

run() {
  local name="$1" classpath="$2" cls="$3" fn="$4"
  shift 4
  echo "=== $name"
  {
    echo "\$ jbmc $cls --classpath $classpath --function $fn ${COMMON[*]} $*"
    "$JBMC" "$cls" --classpath "$classpath" --function "$fn" "${COMMON[@]}" "$@"
  } > "$LOGS/$name.txt" 2>&1
  grep -E ': FAILURE|VERIFICATION' "$LOGS/$name.txt"
}

M=com.campusmarket
# 一、原始代码
run 01_原始_BarChart.niceCeiling "$ORIGINAL" $M.ui.admin.BarChart \
  $M.ui.admin.BarChart.niceCeiling --unwind 64 --unwinding-assertions --trace
run 02_原始_PageResult.totalPages "$ORIGINAL" $M.model.PageResult \
  $M.model.PageResult.totalPages --unwind 5
run 03_原始_PagingHarness "$H_ORIG;$ORIGINAL" PagingHarness PagingHarness.check --unwind 5 --trace
run 04_原始_ItemStatus.canTransitTo "$ORIGINAL" $M.model.ItemStatus \
  $M.model.ItemStatus.canTransitTo --unwind 10
run 05_原始_Guards.requireOwner "$ORIGINAL" $M.service.Guards $M.service.Guards.requireOwner --unwind 5
run 06_原始_Guards.requireAdmin "$ORIGINAL" $M.service.Guards $M.service.Guards.requireAdmin --unwind 5
run 07_原始_Reservation.isExpiredAt "$ORIGINAL" $M.model.Reservation \
  $M.model.Reservation.isExpiredAt --unwind 5
run 08_原始_LogService.record "$ORIGINAL" $M.service.LogService $M.service.LogService.record --unwind 5

# 二、植入缺陷后的代码
run 11_植入_LogService.record "$PLANTED" $M.service.LogService $M.service.LogService.record --unwind 5
run 12_植入_PagingHarness "$H_PLANT;$PLANTED" PagingHarness PagingHarness.check --unwind 5
run 13_植入_StatsService.platformStats "$PLANTED" $M.service.StatsService \
  $M.service.StatsService.platformStats --unwind 8

# 三、修复后的代码
run 21_修复后_BarChart.niceCeiling "$FIXED" $M.ui.admin.BarChart \
  $M.ui.admin.BarChart.niceCeiling --unwind 64 --unwinding-assertions
