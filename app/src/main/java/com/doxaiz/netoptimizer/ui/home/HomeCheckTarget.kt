package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.net.PingTarget

/** These are public websites, not game, chat or application servers. */
internal enum class HomeCheckTarget(val label: String, val host: String) {
    YANDEX("Яндекс", "yandex.ru"),
    TELEGRAM("Telegram", "telegram.org"),
    SUPERCELL("Supercell", "supercell.com");

    fun pingTarget() = PingTarget(label, host, 443, "сайт")

    companion object {
        fun restore(value: String?): HomeCheckTarget = entries.firstOrNull { it.name == value } ?: YANDEX
    }
}
