package com.doxaiz.netoptimizer.core.net

/** One observation-based suggestion; not a diagnosis, live measurement, or guaranteed fix. */
internal fun speedQuickAdvice(result: SpeedResult): String? {
    val hints = SpeedDiagnostics.hints(result).toSet()
    return when {
        SpeedHint.LOADED_TCP_INCREASE in hints && SpeedHint.UPLOAD_LOADED_TCP_INCREASE in hints ->
            "В тесте TCP-задержка выросла при обмене. Приостановите загрузки и повторите тест."
        SpeedHint.LOADED_TCP_INCREASE in hints ->
            "В тесте TCP-задержка выросла при скачивании. Приостановите загрузки и повторите тест."
        SpeedHint.UPLOAD_LOADED_TCP_INCREASE in hints ->
            "В тесте TCP-задержка выросла при отдаче. Приостановите отправку файлов и повторите тест."
        SpeedHint.SLOW_DOWNLOAD in hints && SpeedHint.SLOW_UPLOAD in hints ->
            "В тесте скачивание ниже 2, отдача ниже 1 Мбит/с. Проверьте загрузки и повторите тест."
        SpeedHint.SLOW_DOWNLOAD in hints ->
            "В тесте скачивание ниже 2 Мбит/с. Проверьте загрузки и повторите тест."
        SpeedHint.SLOW_UPLOAD in hints ->
            "В тесте отдача ниже 1 Мбит/с. Проверьте отправку файлов и повторите тест."
        SpeedHint.HIGH_IDLE_TCP in hints ->
            "Задержка до тестового адреса была высокой. Повторите тест; это не пинг игры."
        else -> null
    }
}
