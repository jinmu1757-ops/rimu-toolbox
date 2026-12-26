#!/usr/bin/env python3
"""生成型 Kotlin 源码的静态自检（0.2.40）。

沙盒没有 Android SDK，无法跑 Gradle，这里覆盖历次编译失败的真实根因：
  - 嵌套 /* */ 注释（Kotlin 注释可嵌套，文档里写 weapon/*/calc.js 会吞掉整个文件）
  - 引号 / 括号不配对、字符串字面量内部裸引号、重复 import、双逗号
  - Double 参数位置的裸整数字面量（Int 不能隐式转 Double）
用法：python3 tools/check_kotlin.py [工程根目录]
"""
import glob
import os
import re
import sys

root = sys.argv[1] if len(sys.argv) > 1 else os.getcwd()
files = sorted(glob.glob(os.path.join(root, 'app/src/main/java/**/*.kt'), recursive=True))
fail = []


def scan_comments(path):
    """栈式扫描，Kotlin 的块注释可嵌套；返回 (闭合?, 最大嵌套深度, 首个嵌套行)"""
    s = open(path, encoding='utf-8').read()
    i, n, line = 0, len(s), 1
    depth, maxd, first_nested, in_str = 0, 0, None, None
    while i < n:
        c = s[i]
        nxt = s[i + 1] if i + 1 < n else ''
        if c == '\n':
            line += 1
        if depth == 0 and in_str:
            if c == '\\':
                i += 2
                continue
            if c == in_str:
                in_str = None
            i += 1
            continue
        if depth == 0 and not in_str:
            if c in ('"', "'"):
                in_str = c
                i += 1
                continue
        if c == '/' and nxt == '*':
            depth += 1
            maxd = max(maxd, depth)
            if depth > 1 and first_nested is None:
                first_nested = line
            i += 2
            continue
        if depth > 0 and c == '*' and nxt == '/':
            depth -= 1
            i += 2
            continue
        i += 1
    return depth == 0, maxd, first_nested


for f in files:
    raw = open(f, encoding='utf-8').read()
    ok, maxd, fn = scan_comments(f)
    if not ok:
        fail.append(f'{f}: 未闭合块注释（最大嵌套 {maxd}，首个嵌套行 {fn}）')
    if maxd > 1:
        fail.append(f'{f}: 出现嵌套块注释（行 {fn}），文档里避免 /* 通配写法')

    x = re.sub(r'"(?:[^"\\]|\\.)*"', '""', raw)
    x = re.sub(r'//[^\n]*', '', x)
    x = re.sub(r'/\*.*?\*/', '', x, flags=re.S)
    if x.count('{') != x.count('}') or x.count('(') != x.count(')'):
        fail.append(f'{f}: 括号不配对')
    # 先剥掉字符串再数注释符号，避免日志文案里出现 /* 造成误报
    stripped = re.sub(r'"(?:[^"\\]|\\.)*"', '""', raw)
    if stripped.count('/*') != stripped.count('*/'):
        fail.append(f'{f}: 注释符号数量不等')

    imports = [l.strip()[7:] for l in raw.splitlines() if l.startswith('import ')]
    for k, v in __import__('collections').Counter(imports).items():
        if v > 1:
            fail.append(f'{f}: 重复 import {k}')

    in_t = False
    for no, l in enumerate(raw.splitlines(), 1):
        if '"""' in l:
            if l.count('"""') % 2:
                in_t = not in_t
            continue
        if in_t:
            continue
        q = [j for j, ch in enumerate(l) if ch == '"' and (j == 0 or l[j - 1] != '\\')]
        if len(q) % 2:
            fail.append(f'{f}:{no}: 引号不配对')
        # 形如 xxx = "....", 的整行字符串字面量：内部不得有未转义的 "。
        # 0.3 曾把 session_id + ";" + ... 直接写进更新日志 body，提前闭合字符串，
        # 引发一片 Syntax error；引号数量奇偶恰好相等，旧的成对检查抓不到。
        t = l.strip()
        if '= "' in t and t.endswith('",'):
            body = t.split('= "', 1)[1][:-2]
            k = 0
            while k < len(body):
                if body[k] == '\\':
                    k += 2
                    continue
                if body[k] == '"':
                    fail.append(f'{f}:{no}: 字符串字面量内部出现未转义的 "')
                    break
                k += 1
        if re.search(r',\s*,\s*$', l):
            fail.append(f'{f}:{no}: 双逗号')
        for m in re.finditer(r'BExpr\.Const\((-?\d+)\)', l):
            fail.append(f'{f}:{no}: 裸整数 {m.group(1)} 需带 .0')
        for m in re.finditer(r'\b[bt]\("[^"]*", ([^,]+), ([^)]*)\)', l):
            for v in [m.group(1)] + m.group(2).split(', '):
                if re.fullmatch(r'-?\d+', v.strip()):
                    fail.append(f'{f}:{no}: 裸整数 {v.strip()} 需带 .0')
        for m in re.finditer(r'BExpr\.Refine\(doubleArrayOf\(([^)]*)\)\)', l):
            for v in m.group(1).split(', '):
                if re.fullmatch(r'-?\d+', v.strip()):
                    fail.append(f'{f}:{no}: 裸整数 {v.strip()} 需带 .0')

if fail:
    print('FAIL')
    for x in fail:
        print(' ', x)
    sys.exit(1)
print(f'PASS {len(files)} 个 kt 文件')
