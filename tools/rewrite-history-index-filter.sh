#!/bin/sh
# 把历史里的旧 bootstrap 统一到 KEEP 版本，作为 filter-branch 的 --index-filter 使用。
# 用法（仓库根目录）：FILTER_BRANCH_SQUELCH_WARNING=1 git filter-branch -f \
#   --index-filter "sh $PWD/tools/rewrite-history-index-filter.sh" -- --all
#
# 对象大小一律用 git cat-file -s 取；verify-pack -v 的 size 列给的是 delta 大小。
set -e

PATHSPEC=app/src/main/assets/bootstrap-aarch64.zip
OLD_A=708f3d388005b65c9ad34a727e901ba7f9ce450d   # 32,176,084 字节
OLD_B=572c2ba92141e996d8c0bbcb8510839ee26be7eb   # 33,485,088 字节
KEEP=ee5d3753d1cf305c968640da4dee46895984cd80    # 33,484,104 字节

# filter-branch 会把「正在重写的那个提交」的索引放到 GIT_INDEX_FILE，
# git ls-files / git update-index 都遵守它，所以这里读写的正是该提交的索引。
cur=$(git ls-files -s -- "$PATHSPEC" | awk '{print $2}')
if [ "$cur" = "$OLD_A" ] || [ "$cur" = "$OLD_B" ]; then
    git update-index --cacheinfo 100644,"$KEEP","$PATHSPEC"
fi
