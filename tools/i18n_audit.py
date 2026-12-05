# -*- coding: utf-8 -*-
"""i18n 完整性审计（只读）。

检查项：
  1. 各语言键集是否对称（含 zh_CN 特有缺失）
  2. MessageFormat 占位符 {0} 是否跨语言一致
  3. en / ru 值里是否残留汉字；zh_CN 值里是否残留繁体字
  4. 是否存在「值等于键名」的未翻译条目
  5. 代码引用但资源缺失的键；资源有但代码未用的死键
  6. 硬编码中文但资源里已有同文案键的重复实现（半国际化）
  7. help.* 帮助页 HTML 标签是否闭合

用法： python tools/i18n_audit.py [--strict]
  --strict 时有 FAIL 级问题则以退出码 1 结束，便于接入 CI。
"""
import glob
import io
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
I18N = os.path.join(ROOT, "src", "main", "resources", "i18n")
LANGS = ["zh_CN", "zh_TW", "en", "ru"]
CJK = re.compile(r"[\u4e00-\u9fff]")
# 繁体专用字（简中里不会出现），用于反向检查 zh_CN 是否混入繁体
TRAD_ONLY = set("們個這說會時後裡邊過還進對開關門問題輸贏讓給張為發從眾東樂買賣單雙養內寫農衝決況則剛創刪別製動務勢區醫華協衛廠歷壓參變號員響團圖壞塊堅牆聲殼處備復夠頭夾奪奮獎婦媽娛嬰孫學寧寶實審宮寬賓尋導壽將層屬歲崗島嶺峽幣師帶幫廣慶庫應廟廢異棄彈歸當憶憂懷態總戀恆惡惱悅驚懼慘慣願懶戲戰戶執擴掃揚擾搶護報擔擇掛據揮損換擺搖撐敵數斷舊顯術機殺雜權條來極構槍標欄樹樣檔橋檢樓橫歡歐毀氣漢潔測濟淺濃溫滿濾濱漏演潛滅燈靈災點煉爛烈煩燒熱愛爸牽狀獨狹獅獵豬貓獻畫病症痛監蓋盤盲碼磚破礎硬確礙碎碰碗禮票禁福離種積稱穩究突窗競答管箭箱類粉粗糊緊紫累細織終紹經結給絡絕統繼綠緩編緣縮網罰罪群羽職聚聰肉肝股肥胃膽胡膠胸腳臉騰")


def parse_props(path):
    data, key, buf = {}, None, ""
    for line in io.open(path, encoding="utf-8"):
        s = line.rstrip("\n")
        if not s.strip() or s.lstrip()[:1] in ("#", "!"):
            if key:
                data[key] = buf
            key, buf = None, ""
            continue
        if s[:1] in (" ", "\t") and key:
            buf += s.strip()
            continue
        if key:
            data[key] = buf
        m = re.match(r"^([^=:\s]+)\s*[=:]\s*(.*)$", s)
        key, buf = (m.group(1), m.group(2)) if m else (None, "")
    if key:
        data[key] = buf
    return data


def strip_comments(src):
    src = re.sub(r"/\*.*?\*/", "", src, flags=re.S)
    return "\n".join(line.split("//")[0] for line in src.split("\n"))


def java_files():
    return sorted(glob.glob(os.path.join(ROOT, "src", "main", "java", "**", "*.java"), recursive=True))


def main():
    strict = "--strict" in sys.argv
    fail = []

    bundles = {l: parse_props(os.path.join(I18N, "messages_%s.properties" % l)) for l in LANGS}
    allkeys = set().union(*[set(b) for b in bundles.values()])

    print("== 1. 键集对称性 ==")
    for l in LANGS:
        miss = sorted(allkeys - set(bundles[l]))
        print("  %-6s keys=%-4d missing=%s" % (l, len(bundles[l]), miss or "-"))
        if miss:
            fail.append("%s 缺少 %d 个键" % (l, len(miss)))

    print("\n== 2. 占位符一致性 ==")
    bad = 0
    for k in allkeys:
        sig = {}
        for l in LANGS:
            v = bundles[l].get(k)
            sig[l] = tuple(sorted(set(re.findall(r"\{(\d+)\}", v)))) if v is not None else None
        if len({s for s in sig.values() if s is not None}) > 1:
            bad += 1
            print("  ", k, sig)
    print("  不一致:", bad)
    if bad:
        fail.append("占位符不一致 %d 处" % bad)

    print("\n== 2b. MessageFormat 单引号风险（带占位符的值里未转义的 ' ） ==")
    quote_risk = 0
    for l in LANGS:
        for k, v in bundles[l].items():
            if not re.search(r"\{\d+\}", v):
                continue
            # 成对的 '' 是转义，单独出现的 ' 会吞掉 {n}
            if re.search(r"(?<!')'(?!')", v):
                quote_risk += 1
                print("  [%s] %s = %s" % (l, k, v[:90]))
    print("  风险条目:", quote_risk)
    if quote_risk:
        fail.append("存在 MessageFormat 单引号风险 %d 处" % quote_risk)

    print("\n== 3. 语言串味 ==")
    leak = 0
    for l in ("en", "ru"):
        for k, v in bundles[l].items():
            if CJK.search(v):
                leak += 1
                print("  [%s] %s = %s" % (l, k, v[:80]))
    for k, v in bundles["zh_CN"].items():
        hit = sorted({c for c in v if c in TRAD_ONLY})
        if hit:
            leak += 1
            print("  [zh_CN 混入繁体] %s %s" % (k, "".join(hit)))
    print("  合计:", leak)

    print("\n== 4. 值等于键名 ==")
    n = 0
    for l in LANGS:
        for k, v in bundles[l].items():
            if v.strip() == k:
                n += 1
                print("  [%s] %s" % (l, k))
    print("  合计:", n)
    if n:
        fail.append("存在未翻译键 %d 个" % n)

    print("\n== 5. 键的引用情况 ==")
    used, prefixes, literals = set(), set(), set()
    for f in java_files():
        src = strip_comments(io.open(f, encoding="utf-8").read())
        used |= set(re.findall(r'\bt\(\s*"([^"]+)"', src))
        # 三元表达式里的键：t(cond ? "a" : "b")
        for m in re.finditer(r"\bt\(([^;]*?)\)", src, re.S):
            literals |= set(re.findall(r'"([a-zA-Z][a-zA-Z0-9_.]*)"', m.group(1)))
        prefixes |= set(re.findall(r'\bt\(\s*"([a-zA-Z.]+)"\s*\+', src))
        prefixes |= set(re.findall(r'"([a-zA-Z.]+)"\s*\+\s*(?:name\(\)|lang|mode|variant)', src))
    referenced = used | literals
    missing = sorted(k for k in used - allkeys if not any(k == p or k.startswith(p) for p in prefixes))
    dead = sorted(k for k in allkeys - referenced if not any(k.startswith(p) for p in prefixes))
    print("  代码字面键 %d / 资源键 %d / 动态前缀 %s" % (len(used), len(allkeys), sorted(prefixes)))
    print("  代码引用但资源缺失:", missing or "-")
    print("  资源有但代码未直接引用（可能经三元/变量间接使用）:", dead or "-")
    if missing:
        fail.append("代码引用了不存在的键 %d 个" % len(missing))

    print("\n== 6. 半国际化：已有译文键却仍写死中文 ==")
    by_value = {}
    for k, v in bundles["zh_CN"].items():
        by_value.setdefault(v.strip(), []).append(k)
    rows = []
    for f in java_files():
        rel = os.path.relpath(f, ROOT)
        raw = io.open(f, encoding="utf-8").read()
        # 文件级豁免：棋具汉字、中文记谱等本就应该保持中文的内容
        if "i18n-ignore-file" in raw.split("\n", 3)[0] or "i18n-ignore-file" in raw[:400]:
            continue
        for no, line in enumerate(raw.split("\n"), 1):
            if "i18n-ignore" in line:
                continue
            for m in re.finditer(r'"((?:[^"\\]|\\.)*)"', strip_comments(line)):
                v = m.group(1).strip()
                if v in by_value:
                    rows.append((rel, no, v, by_value[v][0]))
    print("  条目:", len(rows))
    byfile = {}
    for rel, no, v, k in rows:
        byfile.setdefault(rel, []).append((no, v, k))
    for rel, items in sorted(byfile.items(), key=lambda x: -len(x[1])):
        print("   %s (%d)  例: L%d %s -> %s" % (rel, len(items), items[0][0], items[0][1], items[0][2]))

    print("\n== 7. help.* HTML 标签闭合 ==")
    for l in LANGS:
        for k, v in bundles[l].items():
            if "<html" not in v:
                continue
            for tag in ("html", "body", "ul", "table"):
                o = len(re.findall(r"<%s[ >]" % tag, v))
                c = len(re.findall(r"</%s>" % tag, v))
                if o != c:
                    print("  [%s] %s <%s> %d/%d" % (l, k, tag, o, c))
                    fail.append("%s/%s 标签不平衡" % (l, k))

    print("\n== 结论 ==")
    if fail:
        for f in fail:
            print("  FAIL:", f)
        sys.exit(1 if strict else 0)
    print("  PASS")


if __name__ == "__main__":
    main()
