package app.telemax.unified

/** Sample-data repository. Replace with authorized service adapters only when available. */
class UnifiedChatRepository {
    val chats = listOf(
        UnifiedChat("tg-family", "Семья", "Мама: Позвони, когда освободишься", "12:48", Messenger.TELEGRAM, 2, true),
        UnifiedChat("max-work", "Рабочая группа", "Алексей: Отправил документы", "12:32", Messenger.MAX, 1, true),
        UnifiedChat("tg-design", "Design Team", "Мария: Новый вариант готов", "11:56", Messenger.TELEGRAM),
        UnifiedChat("max-anna", "Анна", "Хорошо, договорились", "Вчера", Messenger.MAX),
        UnifiedChat("tg-saved", "Избранное", "Заметка на завтра", "Вчера", Messenger.TELEGRAM)
    )
    private val messages = mapOf(
        "tg-family" to listOf(
            UnifiedMessage("1", "tg-family", "Мама", "Ты сегодня сможешь позвонить?", "12:44"),
            UnifiedMessage("2", "tg-family", "Вы", "Да, освобожусь после работы.", "12:46", true),
            UnifiedMessage("3", "tg-family", "Мама", "Позвони, когда освободишься", "12:48")
        ),
        "max-work" to listOf(
            UnifiedMessage("1", "max-work", "Алексей", "Подготовил документы к встрече.", "12:28"),
            UnifiedMessage("2", "max-work", "Вы", "Принял, посмотрю.", "12:30", true),
            UnifiedMessage("3", "max-work", "Алексей", "Отправил документы", "12:32")
        )
    )
    fun messagesFor(chatId: String): List<UnifiedMessage> = messages[chatId].orEmpty()
}
