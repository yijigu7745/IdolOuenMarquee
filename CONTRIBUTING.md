# 贡献指南（Git 提交规范）

本仓库遵循 **Conventional Commits** 提交规范，并在此基础上强制要求**模型标识（Model）字段**。完整模板见仓库根目录 `.gitmessage`，建议执行以下命令启用提交信息模板：

```bash
git config commit.template .gitmessage
```

## 一、提交信息结构

```text
<type>(<scope>): <subject>

[正文 body：分条列出改动点]

[页脚 footer：Model 字段（必填）、Closes/Fixes、BREAKING CHANGE]
```

## 二、头部（Header）

- **type**（必填）：`feat` / `fix` / `docs` / `style` / `refactor` / `perf` / `test` / `build` / `ci` / `chore` / `revert`
- **scope**（可选）：受影响模块，如 `widget` / `ui` / `appwidget` / `island` / `data`
- **subject**（必填）：中文、不超过 50 字、简洁陈述改动结果、句末不加句号

## 三、正文（Body）

- 分条列出改动点，每条写明「文件/模块 + 具体改了什么 + 为什么改」；
- 按重要性排序，每行不超过 72 字，避免笼统表述。

## 四、页脚（Footer）

### 1. Model 字段【必填】

每次提交**必须**在页脚中记录生成该提交内容所使用的大模型名称或标识：

```text
Model: GLM-5.3-Flash
```

- **格式**：`Model: <模型名称或标识>`，采用 Git trailer 标准格式（`字段名: 值`），可被 `git interpret-trailers` / `git log --trailer` 解析；
- **位置**：提交信息页脚（footer），即正文之后、以空行分隔的最后一段，与其他页脚字段并列；
- **必填要求**：所有后续提交必须包含该字段，缺失视为不符合提交规范；
- **取值规则**：
  - 提交内容由 AI 生成或辅助生成时，填写实际使用的模型标识，如 `Model: GLM-5.3-Flash`、`Model: GPT-5`、`Model: Claude-Sonnet-4.5`；
  - 纯人工编写提交填 `Model: human`；
  - 多模型协作时可用逗号分隔（如 `Model: GLM-5.3-Flash, human-review`），或在必要时写多行 `Model:` 说明各自贡献的部分。

### 2. 其他字段（按需）

- 关联 Issue：`Closes #<编号>` 或 `Fixes #<编号>`；
- 不兼容变更：`BREAKING CHANGE: <说明及迁移方式>`。

## 五、完整示例

```text
fix(widget): 播放暂停不再重置滚动位置

- Provider 的播放/暂停等刷新不再无条件 updateStatic 画静态帧
- 静态帧(offset=0)与服务连续动画帧交替导致文字快速来回跳变
- MarqueeWidgetService 新增 isRunning 标志，onCreate/onDestroy 维护

Model: GLM-5.3-Flash
Closes #12
```

## 六、提交前检查与执行约束

- 执行 `git status` 与 `git diff` 核对全部改动，只提交与当前任务相关的文件；
- 排除临时文件、构建产物、调试代码及敏感信息（密钥、token、账号密码）；
- 不要用 `git add -A` / `git add .` 盲目暂存，逐个指定文件；
- 不要 amend、rebase 或 force push，不要改动已有提交历史；
- 工作区无改动或改动与任务无关时，不要创建空提交。
