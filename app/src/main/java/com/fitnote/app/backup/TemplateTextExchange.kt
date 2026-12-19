package com.fitnote.app.backup

/**
 * Plain-text template exchange format used by the "导入/导出模板" dialog.
 *
 * Encoding:
 *   <template name>：
 *   <action name>×<target sets>组
 *   ...
 *   (blank line)
 *   <next template name>：
 *   ...
 *
 * Importing maps actions by exact (trimmed) name; unknown names can be created or mapped in the
 * preview dialog, reusing the same transactional importer as the JSON document path.
 * The parser keeps accepting legacy lines such as "卧推 4", "卧推 4组" and "卧推 x 4 sets".
 */
object TemplateTextFormat {
    private const val MAX_TEXT_CHARS = 2_000_000
    private val actionLine = Regex(
        """^(.+?)(?:\s*[×xX*]\s*|\s+)(\d{1,2})\s*(?:组|sets?)?$""",
        RegexOption.IGNORE_CASE
    )
    private val palette = listOf("#378BFF", "#18B68C", "#F59E42", "#E56388", "#8B6CE8", "#5CA8A8")

    fun encode(document: TemplateExchangeDocument): String =
        document.templates.joinToString("\n\n") { template ->
            buildString {
                append(template.name.trim())
                append('：')
                template.actions.forEach { action ->
                    append('\n')
                    append(action.name.trim())
                    append('×')
                    append(action.targetSets.coerceIn(1, 20))
                    append('组')
                }
            }
        }

    fun parse(raw: String): TemplateExchangeDocument {
        require(raw.length <= MAX_TEXT_CHARS) { "模板文本超过 2 MB 限制" }
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
        val blocks = mutableListOf<Pair<String, List<Pair<String, Int>>>>()
        var currentName: String? = null
        var currentActions = mutableListOf<Pair<String, Int>>()

        fun flush() {
            val name = currentName?.trim()
            if (!name.isNullOrEmpty()) blocks += name to currentActions
            currentName = null
            currentActions = mutableListOf()
        }

        normalized.split('\n').forEachIndexed { index, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) {
                flush()
                return@forEachIndexed
            }
            if (currentName == null) {
                currentName = line.trim().trimEnd('：', ':').trim()
                return@forEachIndexed
            }
            val match = actionLine.matchEntire(line)
                ?: throw IllegalArgumentException("第 ${index + 1} 行“$line”格式不正确，应为“动作名×组数”")
            val name = match.groupValues[1].trim()
            val sets = match.groupValues[2].toIntOrNull()
                ?: throw IllegalArgumentException("第 ${index + 1} 行缺少有效组数")
            require(name.isNotEmpty()) { "第 ${index + 1} 行缺少动作名称" }
            require(sets in 1..20) { "第 ${index + 1} 行组数需为 1–20" }
            require(currentActions.none { it.first.equals(name, ignoreCase = true) }) {
                "模板“$currentName”中动作“$name”重复"
            }
            currentActions += name to sets
        }
        flush()
        require(blocks.isNotEmpty()) { "没有识别到模板内容" }
        val seenNames = mutableSetOf<String>()
        blocks.forEach { (name, _) ->
            require(seenNames.add(name.lowercase())) { "模板名称“$name”重复" }
        }

        val actionsByKey = linkedMapOf<String, ExchangedAction>()
        val documentActions = mutableListOf<ExchangedAction>()
        val templates = blocks.mapIndexed { templateIndex, (name, actions) ->
            require(actions.isNotEmpty()) { "模板“$name”至少需要一个动作" }
            ExchangedTemplate(
                id = "text-template-$templateIndex",
                name = name,
                color = palette[templateIndex % palette.size],
                actions = actions.mapIndexed { actionIndex, (actionName, sets) ->
                    val key = actionName.lowercase()
                    val definition = actionsByKey.getOrPut(key) {
                        ExchangedAction(
                            id = "text-action-${documentActions.size + 1}",
                            name = actionName,
                            bodyweightMode = "EXTERNAL"
                        ).also { documentActions += it }
                    }
                    ExchangedTemplateAction(
                        actionId = definition.id,
                        name = definition.name,
                        targetSets = sets
                    )
                }
            )
        }
        return TemplateExchangeDocument(actions = documentActions, templates = templates)
    }
}