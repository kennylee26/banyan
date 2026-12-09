#!/usr/bin/env python3
"""检查 Java 单元测试方法体的 given / when / then 三段注释。

规则来源：~/Documents/CloudCode/dev-configs/my-code-spec/testing.md 的「测试方法体：三段式注释」。

用法：
    python3 scripts/check-test-layout.py [路径...]

路径可以是文件或目录；不传时检查当前目录下所有 src/test 里的 *Test.java。

规则：
- 每个 @Test / @ParameterizedTest / @RepeatedTest 方法体内必须出现三段注释。
- 顺序固定 given -> when -> then，同一段不得重复。
- 允许省略空段（例如只有 given + when）。
- 方法体内一段都没有 -> 报错。
- 只有 given、没有 when 与 then -> 报错（方法里没有断言）。
"""

import re
import sys
from pathlib import Path

TEST_ANNOTATION = re.compile(r"@(?:Test|ParameterizedTest|RepeatedTest)\b")
SECTION = re.compile(r"//\s*(given|when|then)\b")
ORDER = {"given": 0, "when": 1, "then": 2}


def java_files(targets):
    """展开目标路径为 Java 测试文件。"""
    if not targets:
        targets = ["."]
    files = []
    for target in targets:
        path = Path(target)
        if path.is_file():
            files.append(path)
        elif path.is_dir():
            files.extend(sorted(f for f in path.rglob("*Test.java") if "src/test" in f.as_posix()))
    return files


def method_bodies(text):
    """产出 (起始行号, 方法体文本)。按字符扫描，跳过字符串与注释。"""
    i = 0
    n = len(text)
    line = 1
    depth = 0
    pending = False
    pending_line = 0
    body_start = None
    body_start_line = 0
    body_base = 0
    in_block_comment = False

    while i < n:
        ch = text[i]
        nxt = text[i + 1] if i + 1 < n else ""

        if ch == "\n":
            line += 1
            i += 1
            continue

        if in_block_comment:
            if ch == "*" and nxt == "/":
                in_block_comment = False
                i += 2
                continue
            i += 1
            continue

        # 行注释：跳过到行尾，但先看这一段是不是三段注释
        if ch == "/" and nxt == "/":
            end = text.find("\n", i)
            if end == -1:
                end = n
            if body_start is not None:
                body_lines.append((line, text[i:end]))
            i = end
            continue

        if ch == "/" and nxt == "*":
            in_block_comment = True
            i += 2
            continue

        if ch == '"' or ch == "'":
            quote = ch
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == quote:
                    i += 1
                    break
                if text[i] == "\n":
                    line += 1
                i += 1
            continue

        # 注解：字符串与注释已排除，剩下的 @Test 只可能出现在声明位置
        if ch == "@":
            match = TEST_ANNOTATION.match(text, i)
            if match:
                pending = True
                pending_line = line
                i = match.end()
                continue

        if ch == "{":
            if body_start is None and pending:
                body_base = depth
                body_start = i + 1
                body_start_line = line
                body_lines = []
                pending = False
            depth += 1
            i += 1
            continue

        if ch == "}":
            depth -= 1
            if body_start is not None and depth == body_base:
                yield body_start_line, list(body_lines)
                body_start = None
            i += 1
            continue

        i += 1


def check_file(path):
    """返回 (方法数, 错误列表)。"""
    text = path.read_text(encoding="utf-8")
    errors = []
    count = 0
    for start_line, body_lines in method_bodies(text):
        count += 1
        seen = []
        for line_no, comment in body_lines:
            match = SECTION.match(comment.strip())
            if match:
                seen.append((line_no, match.group(1)))

        tags = [tag for _, tag in seen]
        if not tags:
            errors.append(f"{path}:{start_line} 方法体没有任何 given/when/then 分段注释")
            continue
        if len(tags) != len(set(tags)):
            errors.append(f"{path}:{start_line} 分段注释重复：{tags}")
        if [ORDER[t] for t in tags] != sorted(ORDER[t] for t in tags):
            errors.append(f"{path}:{start_line} 分段顺序不是 given -> when -> then：{tags}")
        if tags == ["given"]:
            errors.append(f"{path}:{start_line} 只有 given，没有 when/then，方法里没有断言")
    return count, errors


def main():
    files = java_files(sys.argv[1:])
    total = 0
    all_errors = []
    for path in files:
        count, errors = check_file(path)
        total += count
        all_errors.extend(errors)

    for error in all_errors:
        print(error)
    print(f"\n检查 {len(files)} 个文件、{total} 个测试方法，发现 {len(all_errors)} 处问题。")
    sys.exit(1 if all_errors else 0)


if __name__ == "__main__":
    main()
