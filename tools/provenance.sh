#!/usr/bin/env bash
# 度量「ZhiCode 工程有多少代码仍与 IQ Code 逐行相同」。
set -uo pipefail

PROJECT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUR="$PROJECT_ROOT/app/src/main/java"
OFF="${IQCODE_ORIGINAL:-$(cd "$PROJECT_ROOT/.." && pwd)/IQ-Code-Android}/app/src/main/java"

if [ ! -d "$OFF" ]; then
    echo "找不到原版 IQ Code: $OFF" >&2
    echo "可用 IQCODE_ORIGINAL=<path> 指定其工程根。" >&2
    exit 2
fi

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

# 去掉缩进差异与空行
squash() { tr -s ' \t' ' ' | sed 's/^ //; s/ $//' | grep -v '^$'; }

# 只抹命名与品牌，不动代码形态
normalize() {
    sed -e 's/com\.zhizhu\.zhicode/com.iqge/g' \
        -e 's/com\.termux\.app\.zhicode/com.termux.app.iqcode/g' \
        -e 's/ZhiCodeEngine/IQCodeEngine/g' \
        -e 's/ZhiSandboxTool/IQSandboxTool/g' \
        -e 's/ZhiDebugTool/IQDebugTool/g' \
        -e 's/zhisandbox/iqsandbox/g' -e 's/zhidebug/iqdebug/g' \
        -e 's/ZHICODE_SANDBOX/IQGE_SANDBOX/g' \
        -e 's/ZhiCode/IQCode/g' -e 's/Zhi/IQ/g' \
        -e 's/蜘蛛/IQ Code/g' "$1"   # 历史别名：本工程早期版本自称「蜘蛛」，旧提交里仍留着它
}

REPORT="$WORK/report.txt"
: > "$REPORT"

# 改了文件名的类：这些走后面的配对表（PAIRS），
RENAMED_BASENAMES="SandboxGuestHost.java SandboxGuestDebug.java SandboxFrida.java FridaEnv.java
SandboxBoard.java SandboxOverlay.java SandboxKeeper.java SandboxShell.java
SandboxRpcService.java SandboxPrefs.java SandboxConsole.java SandboxRpc.java
SandboxProcess.java ZhiSandbox.java
ZhiSandboxTool.java ZhiDebugTool.java
ZhiCodeEngine.java ZhiTool.java ZhiFileProvider.java"

is_renamed() {
    local base="$1"
    for candidate in $RENAMED_BASENAMES; do
        [ "$base" = "$candidate" ] && return 0
    done
    return 1
}

cd "$OUR"
while IFS= read -r rel; do
    if is_renamed "$(basename "$rel")"; then
        continue
    fi
    case "$rel" in
        com/zhizhu/zhicode/*)     counterpart="com/iqge/${rel#com/zhizhu/zhicode/}" ;;
        com/termux/app/zhicode/*) counterpart="com/termux/app/iqcode/${rel#com/termux/app/zhicode/}" ;;
        *)                        counterpart="$rel" ;;
    esac

    normalize "$OUR/$rel" | squash > "$WORK/ours.txt"
    ours=$(wc -l < "$WORK/ours.txt")

    if [ -f "$OFF/$counterpart" ]; then
        squash < "$OFF/$counterpart" > "$WORK/theirs.txt"
        theirs=$(wc -l < "$WORK/theirs.txt")
        shared=$(diff --unchanged-group-format='%=' --old-group-format='' \
                      --new-group-format='' --changed-group-format='' \
                      "$WORK/theirs.txt" "$WORK/ours.txt" | grep -c .)
        shared=${shared:-0}
    else
        theirs=0; shared=0
    fi
    echo "$rel|$counterpart|$theirs|$ours|$shared" >> "$REPORT"
done < <(find . -name '*.java' -o -name '*.kt' | sed 's#^\./##')

# 单独处理「改了文件名」的类：按英文名配对后重新比对。
PAIRS="
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|SandboxGuestHost.java|SandboxAgentBridge.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|SandboxGuestDebug.java|SandboxProcessDebug.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|SandboxFrida.java|SandboxFridaBridge.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|FridaEnv.java|FridaRuntimeManager.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|SandboxBoard.java|SandboxDashboardActivity.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|SandboxOverlay.java|SandboxFloatingController.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|SandboxKeeper.java|SandboxGuardService.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|SandboxShell.java|SandboxTermuxBridge.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|SandboxRpcService.java|SandboxControlProvider.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|SandboxPrefs.java|SandboxSettingsStore.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|SandboxConsole.java|SandboxDebugLog.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|SandboxRpc.java|SandboxHostClient.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|SandboxProcess.java|SandboxProcessRole.java
com/zhizhu/zhicode/sandbox|com/iqge/sandbox|ZhiSandbox.java|IQSandboxEngine.java
com/termux/app/zhicode/tools|com/termux/app/iqcode/tools|ZhiSandboxTool.java|IQSandboxTool.java
com/termux/app/zhicode/tools|com/termux/app/iqcode/tools|ZhiDebugTool.java|IQDebugTool.java
com/termux/app/zhicode/core|com/termux/app/iqcode/core|ZhiCodeEngine.java|IQCodeEngine.java
com/termux/app/zhicode/tools|com/termux/app/iqcode/tools|ZhiTool.java|IQTool.java
com/zhizhu/zhicode|com/iqge|ZhiFileProvider.java|IqFileProvider.java
"

pair_renamed_in() {
    local ourDir="$1" theirDir="$2" ourName="$3" theirName="$4"
    local ourFile="$OUR/$ourDir/$ourName"
    local theirFile="$OFF/$theirDir/$theirName"
    [ -f "$ourFile" ] && [ -f "$theirFile" ] || return 0
    normalize "$ourFile" | squash > "$WORK/ours.txt"
    squash < "$theirFile" > "$WORK/theirs.txt"
    local shared
    shared=$(diff --unchanged-group-format='%=' --old-group-format='' \
                   --new-group-format='' --changed-group-format='' \
                   "$WORK/theirs.txt" "$WORK/ours.txt" | grep -c .)
    echo "$ourDir/$ourName|$theirDir/$theirName|$(wc -l < "$WORK/theirs.txt")|$(wc -l < "$WORK/ours.txt")|${shared:-0}" >> "$REPORT"
}

while IFS='|' read -r ourDir theirDir ourName theirName; do
    [ -n "$ourDir" ] || continue
    pair_renamed_in "$ourDir" "$theirDir" "$ourName" "$theirName"
done <<< "$PAIRS"

# ------------------------------------------------------------ 漏算自检
unpaired=0
warn() {
    unpaired=$((unpaired + 1))
    printf '⚠ %s\n' "$1" >&2
}

# (a) 两份名单必须一致。
for name in $RENAMED_BASENAMES; do
    if ! printf '%s\n' "$PAIRS" | grep -q "|$name|"; then
        warn "改名的 $name 在 RENAMED_BASENAMES 里但没有 PAIRS 配对，它的重合度被静默算成 0"
    fi
done

# (b) 配对表指向的文件必须真的存在。
while IFS='|' read -r ourDir theirDir ourName theirName; do
    [ -n "$ourDir" ] || continue
    [ -f "$OUR/$ourDir/$ourName" ] || warn "PAIRS 里的本工程文件不存在: $ourDir/$ourName"
    [ -f "$OFF/$theirDir/$theirName" ] || warn "PAIRS 里的原版文件不存在: $theirDir/$theirName"
done <<< "$PAIRS"

# (c) 没进跳过名单、映射后也找不到对应文件的行：去掉 Zhi/IQ 前后缀再找一次。
#     找到就说明它其实是个改了名的文件。
while IFS='|' read -r rel counterpart theirs ours shared; do
    [ -n "$rel" ] || continue
    [ "$theirs" = "0" ] && [ "$ours" != "0" ] || continue
    base=$(basename "$rel")
    dir=$(dirname "$rel")
    stem="${base%.*}"
    ext="${base##*.}"
    for prefix in Zhi IQ; do
        candidate="$dir/$prefix$stem.$ext"
        if [ -f "$OFF/$candidate" ]; then
            warn "未配对: $rel —— 按品牌前缀找得到原版 $candidate，应当加进 PAIRS"
            break
        fi
    done
done < "$REPORT"

if [ "$unpaired" -gt 0 ]; then
    echo >&2
    echo "⚠ 共 $unpaired 处，上面的重合度数字不可信（被低估）。修好再重跑。" >&2
fi

awk -F'|' '
function area(path) {
  if (path ~ /^com\/termux\/(terminal|view|shared)\//)      return "Termux 上游（非 IQ Code）"
  if (path ~ /zhicode\/sandbox\//)                          return "沙箱宿主层"
  if (path ~ /zhicode\/compose\//)                           return "Compose 界面层"
  if (path ~ /termux\/app\/zhicode\/tools\//)                return "Agent 工具"
  if (path ~ /termux\/app\/zhicode\/core\//)                 return "Agent 核心"
  if (path ~ /termux\/app\/zhicode\/background\//)           return "后台保活"
  if (path ~ /termux\/app\/zhicode\//)                       return "Termux 集成层"
  return "其它"
}
{
  a = area($1)
  files[a]++; ours[a] += $4; shared[a] += $5; theirs[a] += $3
  total_files++; total_ours += $4; total_shared += $5
  if ($5 > 0) iqcode_lines += $5
}
END {
  printf "%-28s %6s %10s %14s\n", "归属区域", "文件", "行数", "仍与 IQCode 相同"
  for (a in files)
    printf "%-28s %6d %10d %14d\n", a, files[a], ours[a], shared[a]
  printf "%-28s %6d %10d %14d\n", "合计", total_files, total_ours, total_shared
  printf "\n"
  termux_upstream = shared["Termux 上游（非 IQ Code）"]
  printf "已是我们自己的:        %d 行\n", total_ours - total_shared
  printf "逐行相同合计:          %d 行\n", total_shared
  printf "  其中 Termux 上游:     %d 行（Termux 自己的代码，与独立性无关）\n", termux_upstream
  printf "  真正属于 IQ Code:     %d 行\n", total_shared - termux_upstream
}
' "$REPORT"

# 「逐行相同」这个数字本身不够用：它把 `import android.os.Process;`、`}`、`return out;`
CLASSIFY='
  BEGIN {
    kw = "(^|[^A-Za-z0-9_])(if|for|while|return|throw|catch|switch|case|else|new|instanceof|try|finally|break|continue|do)([^A-Za-z0-9_]|$)"
  }
  {
    line = $0
    if (line ~ /^[{}();,\[\] ]*$/ || line ~ /^import / || line ~ /^package / || line ~ /^\*/ || line ~ /^\/\*/) {
      print "S|" line; next
    }
    if (line ~ /"[^"]*"/) { print "L|" line; next }
    if (line ~ /static final [A-Za-z0-9_<>\[\]]+ [A-Z][A-Z0-9_]* = /) {
      print "D|" line; next
    }
    # 「标识符紧跟点号或括号、且以分号结尾」= 一条调用语句（`foo();`、`requests.cancel(w);`）。
    # 要求紧跟点号/括号是为了不误伤声明：`void onUsage(long a, long b);` 里 void 后面是空格。
    if (line ~ kw || line ~ /&&/ || line ~ /\|\|/ || line ~ /->/ \
        || line ~ /(^|[^=!<>])=([^=]|$)/ \
        || line ~ /\.(put|get|add|set|remove|append|write|read|apply|of|run|call)\(/ \
        || (line ~ /^[ \t]*[a-z][A-Za-z0-9_]*[.(]/ && line ~ /;[ \t]*$/) \
        || line ~ /^[ \t]*synchronized[ \t]*\(.*\)[ \t]*\{$/ \
        || line ~ /(\+\+|--)/) {
      print "T|" line; next
    }
    print "D|" line
  }
'

# ------------------------------------------------------------ 跨组件协议串
PROTO_CALLS="put putOpt get getJSONObject getJSONArray getString getInt has isNull remove setRequestProperty opt optString optInt optBoolean optLong optDouble optJSONObject optJSONArray"
PROTO_AUDIT="$PROJECT_ROOT/build/provenance-protocol-strings.txt"
PROTO_LIST="$WORK/protocol-strings.txt"
: > "$WORK/string-files.tsv"
while IFS= read -r f; do
    case "$f" in
        ./com/termux/terminal/*|./com/termux/view/*|./com/termux/shared/*) continue ;;
    esac
# 每个串连**出现位置**一起记：K = 协议位置（后面跟着白名单里的调用名或 case），- = 其他。
    normalize "$f" | awk -v file="${f#./}" -v calls="$PROTO_CALLS" '
        BEGIN {
          n = split(calls, W, " ")
          for (i = 1; i <= n; i++) WL[W[i]] = 1
        }
# seg = 行首（或上一个串之后）到本引号之间的原文。
        function protoPos(seg,   head, p, name) {
          if (seg ~ /(^|[^A-Za-z0-9_])case[ \t]+$/) return "case"
          if (!match(seg, /\([^()]*$/)) return ""
          p = RSTART
          head = substr(seg, 1, p - 1)
          if (!match(head, /[A-Za-z_][A-Za-z0-9_]*$/)) return ""
          name = substr(head, RSTART, RLENGTH)
          return (name in WL) ? name : ""
        }
        {
          while (match($0, /"[^"]*"/)) {
            rs = RSTART; rl = RLENGTH
            s = substr($0, rs, rl)
            name = protoPos(substr($0, 1, rs - 1))
            printf "%s\t%s\t%s\t%s\n", s, file, (name == "" ? "-" : "K"), (name == "" ? "-" : name)
            $0 = substr($0, rs + rl)
          }
        }' >> "$WORK/string-files.tsv"
done < <(find . -name '*.java' -o -name '*.kt')

# 判为「协议串」要三个条件同时成立 —— 少任何一个都会把不该扣的行扣掉：
sort -u "$WORK/string-files.tsv" | awk -F'\t' '
    {
      occ[$1]++
      if (!(($1 SUBSEP $2) in fseen)) {
        fseen[$1 SUBSEP $2] = 1
        nf[$1]++
        files[$1] = files[$1] (files[$1] == "" ? "" : " ") $2
      }
      if ($3 == "K") where[$1] = where[$1] (where[$1] == "" ? "" : " ") $2 ":" $4
      else notproto[$1] = 1
    }
    END {
      for (s in occ) {
        # 先把转义序列摘掉再找字母数字：否则 `"\n"`（21 个文件里都出现）会因为那个 n
        # 被当成「含字母的名字」而被扣 —— 它其实和 `","` 一样是分隔符。
        plain = s
        gsub(/\\[^"\\]/, "", plain)
        ok = (s != "\"\"" && s ~ /^"[ -~]*"$/ && plain ~ /[A-Za-z0-9]/)
        if (ok && nf[s] >= 2)
          printf "P\t%s\t%d\t%s\tfiles\t-\t%d\n", s, nf[s], files[s], occ[s]
        else if (ok && !(s in notproto))
          printf "P\t%s\t%d\t%s\tposition\t%s\t%d\n", s, nf[s], files[s], where[s], occ[s]
        else
          printf "X\t%s\t%d\t%s\t-\t-\t%d\n", s, nf[s], files[s], occ[s]
      }
    }' | sort > "$WORK/strings-classified.tsv"

awk -F'\t' '$1 == "P" { print $2 }' "$WORK/strings-classified.tsv" > "$PROTO_LIST"

mkdir -p "$(dirname "$PROTO_AUDIT")"
singles=$(awk -F'\t' '$1 == "X" && $3 == 1 { n++ } END { print n + 0 }' "$WORK/strings-classified.tsv")
{
    echo "# 被判为「跨组件协议串」的字符串字面量（默认运行即写，供核对）"
    echo "# 三个条件（非空 + 全 ASCII + 含字母数字）之外，两选一："
    echo "#   [files]    在本工程 >=2 个文件里出现 —— 两个组件按同一个名字对齐。"
    echo "#   [position] 只在一个文件里出现，但**每一处**都在协议位置上 —— 另一端是模型 API /"
    echo "#              HTTP 头 / 环境变量 / 磁盘文档格式，改不得（判据 v2 新增，见 provenance.sh）。"
    printf '# 协议位置的调用名白名单: %s\n' "$PROTO_CALLS"
    echo "# 这些串所在的残留行会从「逐行相同」里扣除。若某一行本该改、却出现在此，就是这条规则太松。"
    echo "#"
    echo "# == 一类 [files]: 串 <TAB> 文件数 <TAB> 出现的文件 =="
    awk -F'\t' '$1 == "P" && $5 == "files" { printf "%s\t%d\t%s\n", $2, $3, $4 }' "$WORK/strings-classified.tsv" | sort -k2,2nr
    echo "#"
    echo "# == 二类 [position]: 串 <TAB> 出现处数 <TAB> 文件:调用名 =="
    echo "#    这一类的每一处都要能看出「在哪个文件的哪个调用里」——「值被当成键扣掉」一眼可查。"
    awk -F'\t' '$1 == "P" && $5 == "position" { printf "%s\t%d\t%s\n", $2, $7, $6 }' "$WORK/strings-classified.tsv" | sort -k2,2nr
    echo "#"
    echo "# 下面是**没有被扣**的串（中文文案 / 空串 / 纯符号 / 只在文案位置出现的英文串）。"
    echo "# 它们留在净相同行里，也就是仍然要重写或被论证 —— 列在这里是为了让人能检查"
    echo "# 「是不是有协议串被漏掉了」。"
    echo "# 列: 串 <TAB> 文件数 <TAB> 出现的文件"
    awk -F'\t' '$1 == "X" && $3 >= 2 { printf "%s\t%d\t%s\n", $2, $3, $4 }' "$WORK/strings-classified.tsv" | sort -k2,2nr
    printf '# 另有 %s 个串只在一个文件里出现、也不在协议位置上（本工程自己的一次性词汇，\n' "$singles"
    echo "#   不逐条列出：它们上千条，列出来只会淹没有用信息）。"
} > "$PROTO_AUDIT"

# 始终执行：产出语句行与声明行全文，SHAPE 模式也用它。
STATEMENT_LINES="$PROJECT_ROOT/build/provenance-statement-lines.txt"
DECLARATION_LINES="$PROJECT_ROOT/build/provenance-declaration-lines.txt"
PROTO_LINES="$PROJECT_ROOT/build/provenance-literal-protocol.txt"
USER_LINES="$PROJECT_ROOT/build/provenance-literal-usertext.txt"
mkdir -p "$(dirname "$STATEMENT_LINES")"
: > "$STATEMENT_LINES"
: > "$DECLARATION_LINES"
: > "$PROTO_LINES"
: > "$USER_LINES"
: > "$WORK/comp-counts.txt"
    while IFS='|' read -r rel counterpart theirs ours shared; do
        [ -n "$rel" ] || continue
        case "$rel" in
            com/termux/terminal/*|com/termux/view/*|com/termux/shared/*) continue ;;
        esac
        [ -f "$OUR/$rel" ] && [ -f "$OFF/$counterpart" ] || continue
        normalize "$OUR/$rel" | squash > "$WORK/comp-ours.txt"
        squash < "$OFF/$counterpart" > "$WORK/comp-theirs.txt"
        diff --unchanged-group-format='%=' --old-group-format='' \
             --new-group-format='' --changed-group-format='' \
             "$WORK/comp-theirs.txt" "$WORK/comp-ours.txt" \
            | awk "$CLASSIFY" > "$WORK/comp-classified.txt"
        # 五个数：骨架 / 字面量 / 声明 / 语句 / 其中可扣的字面量行（跨组件协议串）。
        # 第五个数是 L 的**子集**，不是另加一桶 —— 合计仍然是前四个之和。
        awk -F'|' -v proto="$PROTO_LIST" '
            BEGIN { while ((getline s < proto) > 0) PROTO[s] = 1 }
# 该行算「跨组件协议串行」吗：它必须至少含一个字符串，且**每一个**字符串
            function deductibleL(text,   n, s, ok) {
              n = 0; ok = 1
              while (match(text, /"[^"]*"/)) {
                n++
                s = substr(text, RSTART, RLENGTH)
                if (!(s in PROTO)) { ok = 0; break }
                text = substr(text, RSTART + RLENGTH)
              }
              return (n > 0 && ok)
            }
            {
              if ($1 == "S") s++
              else if ($1 == "L") { l++; if (deductibleL(substr($0, 3))) p++ }
              else if ($1 == "D") d++
              else t++
            }
            END { printf "%d %d %d %d %d\n", s + 0, l + 0, d + 0, t + 0, p + 0 }
            ' "$WORK/comp-classified.txt" >> "$WORK/comp-counts.txt"
        if [ "${PROVENANCE_COMPOSITION:-0}" = "1" ] || [ "${PROVENANCE_SHAPE:-0}" = "1" ]; then
            # 语句桶全文要按文件分段留下名字。没有文件名的清单是没法逐条核对的 ——
            # 「这句话到底是从哪来的」是看这份清单的唯一理由。
            grep '^T|' "$WORK/comp-classified.txt" | cut -d'|' -f2- > "$WORK/comp-statements.txt"
            if [ -s "$WORK/comp-statements.txt" ]; then
                printf '=== %s\n' "$rel" >> "$STATEMENT_LINES"
                cat "$WORK/comp-statements.txt" >> "$STATEMENT_LINES"
            fi
        fi
# 声明桶也留一份全文。理由与语句桶不同：语句桶是为了逐条判「能不能换个写法」，
        if [ "${PROVENANCE_DECLARATIONS:-0}" = "1" ]; then
            grep '^D|' "$WORK/comp-classified.txt" | cut -d'|' -f2- > "$WORK/comp-declarations.txt"
            if [ -s "$WORK/comp-declarations.txt" ]; then
                printf '=== %s\n' "$rel" >> "$DECLARATION_LINES"
                cat "$WORK/comp-declarations.txt" >> "$DECLARATION_LINES"
            fi
        fi
# 字面量桶要**分两类**留下：可扣的（协议串）与不可扣的（用户可见文案）。
        if [ "${PROVENANCE_LITERALS:-0}" = "1" ]; then
# 这两个临时文件必须**每轮清空**：awk 用的是 `>>` 追加，
            : > "$WORK/lit-proto.txt"
            : > "$WORK/lit-user.txt"
            awk -F'|' -v proto="$PROTO_LIST" '
                BEGIN { while ((getline s < proto) > 0) PROTO[s] = 1 }
                function allProto(text,   n, s, ok) {
                  n = 0; ok = 1
                  while (match(text, /"[^"]*"/)) {
                    n++
                    s = substr(text, RSTART, RLENGTH)
                    if (!(s in PROTO)) { ok = 0; break }
                    text = substr(text, RSTART + RLENGTH)
                  }
                  return (n > 0 && ok)
                }
                $1 == "L" {
                  text = substr($0, 3)
                  if (allProto(text)) print "P|" text >> pfile
                  else print "U|" text >> ufile
                }
                ' pfile="$WORK/lit-proto.txt" ufile="$WORK/lit-user.txt" "$WORK/comp-classified.txt"
            if [ -s "$WORK/lit-proto.txt" ]; then
                printf '=== %s\n' "$rel" >> "$PROTO_LINES"
                cat "$WORK/lit-proto.txt" >> "$PROTO_LINES"
            fi
            if [ -s "$WORK/lit-user.txt" ]; then
                printf '=== %s\n' "$rel" >> "$USER_LINES"
                cat "$WORK/lit-user.txt" >> "$USER_LINES"
            fi
        fi
    done < "$REPORT"

    awk '{ s += $1; l += $2; d += $3; t += $4; p += $5 }
         END {
           printf "\n残留构成（只看非 Termux 上游的文件）：\n"
           printf "  骨架行（括号分号 / import / javadoc）:      %5d 行\n", s
           printf "  含字面量的行（协议键名与用户可见文案）:      %5d 行\n", l
           printf "  声明行（字段、签名、注解、静态常量）:        %5d 行\n", d
           printf "  语句行（有判断与动作 —— 最该重写的地方）:    %5d 行\n", t
           printf "  合计:                                        %5d 行\n", s + l + d + t
           printf "\n  可以扣掉的（不构成「留着别人的代码」）：\n"
           printf "    骨架行（任何 Java 文件都长这样）:           %5d 行\n", s
           printf "    跨组件协议串行（>=2 个文件，或每一处都在协议位置）:  %5d 行\n", p
           printf "    可扣合计:                                  %5d 行\n", s + p
           printf "  净相同行（合计 - 可扣 = 还差多少）:          %5d 行\n", s + l + d + t - s - p
         }' "$WORK/comp-counts.txt"
    printf '  协议串审计（每个被扣的串出现在哪几个文件）: %s\n' "$PROTO_AUDIT"
    if [ "${PROVENANCE_COMPOSITION:-0}" = "1" ] || [ "${PROVENANCE_SHAPE:-0}" = "1" ]; then
# 去重后那一个数：原版里大量「语句行」是同一个写法被反复写（十几个同形 getter、
        dedup=$(grep -v '^=== ' "$STATEMENT_LINES" | sort -u | grep -c .)
# 注意：格式串必须用单引号、参数跟在空格之后。写成 printf "…", "$x" 时那个逗号
        printf '  其中去重后只有:                              %5d 种\n' "${dedup:-0}"
        printf '  「语句行」全文（按文件分段）: %s\n' "$STATEMENT_LINES"
    fi

# 声明桶也留一份全文。理由与语句桶不同：语句桶是为了逐条判「能不能换个写法」，
    if [ "${PROVENANCE_DECLARATIONS:-0}" = "1" ]; then
        decl=$(grep -v '^=== ' "$DECLARATION_LINES" | grep -c .)
        printf '  声明行全文（按文件分段）: %s\n' "$DECLARATION_LINES"
        printf '    共 %d 行\n' "${decl:-0}"
    fi

# 字面量桶的两份清单。为什么必须分两份：协议串与用户可见文案的处置**相反** ——
    if [ "${PROVENANCE_LITERALS:-0}" = "1" ]; then
        np=$(grep -v '^=== ' "$PROTO_LINES" | grep -c .)
        nu=$(grep -v '^=== ' "$USER_LINES" | grep -c .)
        printf '  字面量桶 · 可扣的协议串行: %s\n' "$PROTO_LINES"
        printf '    共 %d 行（已从净相同行扣除，**不该动**）\n' "${np:-0}"
        printf '  字面量桶 · 不可扣的其余行: %s\n' "$USER_LINES"
        printf '    共 %d 行（含用户可见文案与模型可见提示词 —— 这是还能往下压的部分）\n' "${nu:-0}"
    fi

# ------------------------------------------------------------ 形状收敛度量
# 统计可收敛的重复形状；是否为同一模板需人读判断。
SHAPE_OF='
  function shapeOf(line,   out, pre, w, rest, nxt, r) {
    HADCALL = 0
    # 1) 去掉字符串字面量的内容（保留引号，看得出「这里有个字符串参数」）
    gsub(/"[^"]*"/, "\"\"", line)
    # 2) 一趟扫标识符，扫过的部分不回扫 —— 否则 <T>/<v> 里的字母会被再当成标识符
    out = ""
    while (match(line, /[A-Za-z_][A-Za-z0-9_]*/)) {
      pre  = substr(line, 1, RSTART - 1)
      w    = substr(line, RSTART, RLENGTH)
      rest = substr(line, RSTART + RLENGTH)
      nxt  = substr(rest, 1, 1)
      if (w in KW)                      r = w    # 关键字原样
      else if (nxt == "(") { r = w; HADCALL = 1 }   # 方法/构造器名：形状的实质；顺便标记「这行真的在调用」
      else if (w ~ /^[A-Z][A-Z0-9_]*$/) r = w    # 常量（IDLE / UTF_8 / ACTION_VIEW）
      else if (w ~ /^[A-Z]/)            r = "<T>" # 类型
      else                              r = "<v>" # 变量/字段
      out = out pre r
      line = rest
    }
    out = out line
    # 3) 数字 → #。必须放在标识符那一趟**之后**：若先换成 <n>，那个 n 会被当成变量名
    gsub(/[0-9]+/, "#", out)
    gsub(/[ \t]+/, " ", out)
    sub(/^ /, "", out)
    sub(/ $/, "", out)
    return out
  }

# 「能计数的窗口」= 出现 >=3 次、且窗口里至少有一行**真的在调用方法**（HADCALL）。
  function countable(L, g, j,   m, wk) {
    if (j < 1 || j + L - 1 > C[g]) return 0
    wk = WK[L SUBSEP g SUBSEP j]
    if (wk == "" || W[wk] < 3) return 0
    for (m = 0; m < L; m++) if (HAS[g, j + m]) return 1
    return 0
  }

  BEGIN {
    n = split("if else for while do return throw catch switch case default new instanceof break continue try finally class interface extends implements public private protected static final void int long boolean double float char byte short true false null this super throws synchronized abstract native package import enum assert in volatile transient strictfp", kw, " ")
    for (i = 1; i <= n; i++) KW[kw[i]] = 1
  }
  /^=== / { f = substr($0, 5); nf++; F[nf] = f; next }
# HAS[f,c]：这一行在归一化前是否真的调用了方法 —— 由 shapeOf 通过 HADCALL 带出来
  { c = ++C[f]; S[f, c] = shapeOf($0); HAS[f, c] = HADCALL; ORI[f, c] = $0 }
  END {
    # ---- 单行形状：只统计，不计入收益
    for (i = 1; i <= nf; i++) {
      g = F[i]
      for (j = 1; j <= C[g]; j++) single[S[g, j]]++
    }
    for (k in single) {
      if (single[k] >= 2) { repShapes++; repLines += single[k] }
      else { onceShapes++; onceLines += single[k] }
    }

# ---- 只出现一次的形状，逐行导出（附文件名与原文）。
    if (uniqout != "") {
      for (i = 1; i <= nf; i++) {
        g = F[i]
        for (j = 1; j <= C[g]; j++) {
          if (single[S[g, j]] == 1) print g "\t" ORI[g, j] >> uniqout
        }
      }
    }

    # ---- 连续 2~4 行窗口计数；key 存下来供后面复用，避免重复拼接
    for (i = 1; i <= nf; i++) {
      g = F[i]
      for (L = 2; L <= 4; L++) {
        for (j = 1; j + L - 1 <= C[g]; j++) {
          key = S[g, j]
          for (m = 2; m <= L; m++) key = key SUBSEP S[g, j + m - 1]
          wk = L SUBSEP key
          if (!(wk in LW)) { LW[wk] = L; SHAPE[wk] = key }
          W[wk]++
          WK[L SUBSEP g SUBSEP j] = wk
          for (m = 0; m < L; m++) if (HAS[g, j + m]) HASW[wk] = 1
          fk = wk SUBSEP g
          if (!(fk in seenFile)) { seenFile[fk] = 1; WFILE[wk]++ }
        }
      }
    }

    # ---- 极大窗口的贪心汇总：只算「不被更长的计数窗口包含」的那些，且每个形状只计一次
    total = 0; maximalShapes = 0
    for (i = 1; i <= nf; i++) {
      g = F[i]
      for (j = 1; j <= C[g]; j++) {
        for (L = 4; L >= 2; L--) {
          if (!countable(L, g, j)) continue
          # 被更长的计数窗口包住（左边多一行、或右边多一行）就不算极大
          if (L < 4 && (countable(L + 1, g, j - 1) || countable(L + 1, g, j))) continue
          wk = WK[L SUBSEP g SUBSEP j]
          if (wk in counted) continue
          counted[wk] = 1
          sv = (L - 1) * W[wk] - (L + 2)
          if (sv > 0) { total += sv; maximalShapes++ }
        }
      }
    }

    # ---- 候选明细（供 shell 排序）。只列出现 >= 3 次的。
    excluded = 0
    for (wk in W) {
      if (W[wk] < 3) continue
      L = LW[wk]
      sv = (L - 1) * W[wk] - (L + 2)
      if (sv < 0) sv = 0
      body = (wk in HASW) ? 1 : 0
      if (!body) excluded++
      shape = SHAPE[wk]
      gsub(SUBSEP, " ;; ", shape)
      printf "%d\t%d\t%d\t%d\t%d\t%s\n", L, W[wk], WFILE[wk], sv, body, shape >> detail
    }

    printf "语句行总数: %d 行 / %d 个文件\n", onceLines + repLines, nf
    printf "  属于「出现 >=2 次的单行形状」: %5d 行（%d 种）—— 单行重复不省行，只看模板化程度\n", repLines, repShapes
    printf "  只出现一次的独立形状:          %5d 行（%d 种）\n", onceLines, onceShapes
    printf "\n估算可省语句行上限: %d 行（来自 %d 个极大模板形状，彼此不重叠）\n", total, maximalShapes
    printf "  另有 %d 个重复窗口已排除：它们全是赋值/声明，没有共同的「体」可提取\n", excluded
    printf "省行公式: (窗口行数 - 1) x 出现次数 - (窗口行数 + 2)\n"
  }
'

# 用法: PROVENANCE_SHAPE=1 bash tools/provenance.sh；加 PROVENANCE_SHAPE_UNIQUE=1 另外导出只出现一次的形状清单。
if [ "${PROVENANCE_SHAPE:-0}" = "1" ]; then
    SHAPE_OUT="$PROJECT_ROOT/build/provenance-shapes.txt"
    UNIQUE_OUT="$PROJECT_ROOT/build/provenance-unique-shapes.txt"
    SHAPE_TOP="${PROVENANCE_SHAPE_TOP:-10}"
    DETAIL="$WORK/shape-candidates.tsv"
    : > "$DETAIL"
    mkdir -p "$(dirname "$SHAPE_OUT")"
    UNIQ_VAR=""
    if [ "${PROVENANCE_SHAPE_UNIQUE:-0}" = "1" ]; then
        : > "$UNIQUE_OUT"
        UNIQ_VAR="$UNIQUE_OUT"
    fi

    echo
    echo "形状收敛度量（与文件无关，只看「同一件事被写了几遍」）："
    awk -v detail="$DETAIL" -v uniqout="$UNIQ_VAR" "$SHAPE_OF" "$STATEMENT_LINES"
    echo
    echo "重复出现的多行模板（窗口 4 / 3 / 2 行，各取前 $SHAPE_TOP 项）："
    printf "%8s %4s %6s %6s  %s\n" "可省" "行数" "出现" "文件" "模板形状（<T>=类型 <v>=变量 #=数字）"
    for L in 4 3 2; do
        awk -F'\t' -v L="$L" '$1 == L && $5 == 1 { printf "%8d %4d %6d %6d  %s\n", $4, $1, $2, $3, $6 }' "$DETAIL" \
            | sort -k1,1nr | head -"$SHAPE_TOP"
    done
    echo
    echo "  每一行都是一处「可以收敛成 helper」的地方，「可省」是估算值。"
    echo "  两个局限（别当承诺看）："
    echo "   1) 窗口取自 diff 的未变块，可能跨过已被改写的行 —— 邻接性是近似的，"
    echo "      动手前必须读源文件确认这几行真的连在一起。"
    echo "   2) 只出现一次的形状里，惯用法与真正独有的逻辑混在一起；"
    echo "      「这段能不能换个写法」度量分不出来。"
    echo "   所以上面那个上限是天花板，不是可完成的工作量。"
    {
        echo "# 形状收敛度量（PROVENANCE_SHAPE=1 bash tools/provenance.sh）"
        echo "# 列: 窗口行数<TAB>出现次数<TAB>涉及文件数<TAB>估算可省行数<TAB>是否模板(1/0)<TAB>形状"
        echo "# 局限见 tools/provenance.sh 里的注释：邻接性是近似的；合计是上限。"
        sort -k4,4nr "$DETAIL"
    } > "$SHAPE_OUT"
    printf '  候选明细全文: %s\n' "$SHAPE_OUT"
    if [ -n "$UNIQ_VAR" ]; then
        printf '  只出现一次的形状（逐行，可逐条读）: %s\n' "$UNIQUE_OUT"
    fi
fi

# 按**语句行**排序的清单 —— 这才是排批次该看的那一列。
if [ "${PROVENANCE_ALGORITHM:-0}" = "1" ]; then
    echo
    echo "按「语句行」排序（重合行里有判断与动作的那些 —— 最该重写的地方）："
    printf "%7s %7s %7s %7s %8s  %s\n" "语句" "声明" "骨架" "字面量" "语句占比" "文件"
    while IFS='|' read -r rel counterpart theirs ours shared; do
        [ -n "$rel" ] || continue
        case "$rel" in
            com/termux/terminal/*|com/termux/view/*|com/termux/shared/*) continue ;;
        esac
        [ -f "$OUR/$rel" ] && [ -f "$OFF/$counterpart" ] || continue
        normalize "$OUR/$rel" | squash > "$WORK/alg-ours.txt"
        squash < "$OFF/$counterpart" > "$WORK/alg-theirs.txt"
        diff --unchanged-group-format='%=' --old-group-format='' \
             --new-group-format='' --changed-group-format='' \
             "$WORK/alg-theirs.txt" "$WORK/alg-ours.txt" \
            | awk "$CLASSIFY" > "$WORK/alg-classified.txt"
        printf '%s %s\n' "$rel" \
            "$(awk -F'|' '{ c[$1]++ } END { printf "%d %d %d %d", c["T"]+0, c["D"]+0, c["S"]+0, c["L"]+0 }' \
                "$WORK/alg-classified.txt")"
    done < "$REPORT" | awk '
        { t = $2; if (t <= 0) next
          total = t + $3 + $4 + $5
          printf "%7d %7d %7d %7d %7.0f%%  %s\n", t, $3, $4, $5, t * 100 / total, $1 }
    ' | sort -k1,1nr
    echo
    echo "注：语句 / 声明 / 骨架 / 字面量 四桶的规则见 CLASSIFY（composition 模式共用同一份）。"
    echo "    「语句」相同的行通常仍不是抄，而是「写同一件事的唯一写法」；要下判断得看全文 ——"
    echo "    PROVENANCE_COMPOSITION=1 输出的那一份就是这些行的全文。"
fi

# 逐个文件的清单。默认不输出，因为日常只需要上面那张汇总表；
if [ "${PROVENANCE_PER_FILE:-0}" = "1" ]; then
    echo
    echo "按重合行数排序（只列仍与 IQ Code 逐行相同的文件）："
    printf "%7s %7s %7s %8s  %s\n" "相同" "原版" "现在" "重合率" "文件"
    awk -F'|' '$5 > 0 { printf "%7d %7d %7d %7.1f%%  %s\n", $5, $3, $4, $5 * 100 / $4, $1 }' "$REPORT" \
        | sort -k1,1nr
fi
