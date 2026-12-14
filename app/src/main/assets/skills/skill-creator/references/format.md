# 文件约定
SKILL.md 为必需入口，第一行用 # 标题，紧接着写适用情景。可选 tool.js、CHANGELOG.md 和 references、templates、tests 下的文本。目录由写入自动创建。
tests/cases.json 是 1 至 5 个字符串输入和期望输出的数组，例如 [{"input":"hello","expected":"HELLO"}]。由手机用同一脚本验证。纯 Markdown 用人工案例检查，不需要测试脚本。
