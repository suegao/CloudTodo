package com.cloudtodo.android.domain.model

/**
 * 清单图标数据（自动生成，请勿手改）
 * 来源: Unicode 官方 emoji-test.txt
 *   https://unicode.org/Public/emoji/latest/emoji-test.txt
 * 版本: Unicode 18.0 (2026-04-30, 当前最新) · 仅收录单码点 fully-qualified emoji
 */
object EmojiIcons {
    const val VERSION = "Unicode 18.0 (2026-04-30)"

    data class Category(val name: String, val icons: List<String>)

    val categories: List<Category> = listOf(
        Category("常用", listOf("📋", "💼", "🏠", "🛒", "📚", "💪", "🎯", "✈️", "🎂", "💰", "🔧", "🎵", "⭐", "❤️", "📌", "🕐", "✅", "🔥", "💡", "📅", "🗂️", "📝", "🎓", "🧭")),
        Category("表情", listOf("😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "🙃", "🫠", "🫫", "😉", "😊", "😇", "🥰")),
        Category("人物", listOf("👋", "🤚", "🖖", "🫱", "🫲", "🫳", "🫴", "🫷", "🫸", "👌", "🤌", "🤏")),
        Category("自然动物", listOf("🐵", "🐒", "🦍", "🦧", "🐶", "🐕", "🦮", "🐩", "🐺", "🦊", "🦝", "🐱", "🐈", "🦁", "🐯", "🐅")),
        Category("食物", listOf("🍇", "🍈", "🍉", "🍊", "🍋", "🍌", "🍍", "🥭", "🍎", "🍏", "🍐", "🍑", "🍒", "🍓", "🫐", "🥝")),
        Category("旅行", listOf("🌍", "🌎", "🌏", "🌐", "🗾", "🧭", "🛘", "🌋", "🗻", "🧱", "🪨", "🪵")),
        Category("活动", listOf("🎃", "🎄", "🎆", "🎇", "🧨", "🎈", "🎉", "🎊", "🎋", "🎍", "🎎", "🎏")),
        Category("物品", listOf("👓", "🥽", "🥼", "🦺", "👔", "👕", "👖", "🧣", "🧤", "🧥", "🧦", "👗", "👘", "🥻", "🩱", "🩲", "🩳", "👙", "👚", "🪭")),
        Category("符号", listOf("🏧", "🚮", "🚰", "🚹", "🚺", "🚻", "🚼", "🚾", "🛂", "🛃", "🛄", "🛅", "🚸", "🚫", "🚳", "🚭")),
    )

    val allIcons: List<String> = categories.flatMap { it.icons }.distinct()
}
