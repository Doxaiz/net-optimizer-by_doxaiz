package com.doxaiz.netoptimizer.core.net

import com.doxaiz.netoptimizer.core.traffic.ComparisonEndpoint

fun main() {
    val invalid = listOf("010.0.0.1", "001.1.2.3", "1.2.3.04", "1.2.3.4.", "0x7f.1", "0X7F000001", "0x7f.0.0.1", "127.1", "999.1.2.3", "::ffff:010.0.0.1", "[::ffff:010.0.0.1]", "fe80::1%wlan0")
    invalid.forEach { check(CustomTarget.parse(it, "443") == null) { "Ambiguous address accepted: $it" } }
    val accepted = mapOf("0.0.0.0" to "0.0.0.0", "255.255.255.255" to "255.255.255.255", " 1.1.1.1 " to "1.1.1.1", "example.com." to "example.com.", "0x7f.example" to "0x7f.example", "[2001:db8::1]" to "2001:db8::1", "::ffff:192.0.2.1" to "::ffff:192.0.2.1", "пример.рф" to "xn--e1afmkfd.xn--p1ai")
    accepted.forEach { (input, output) ->
        check(CustomTarget.parse(input, "443")?.host == output) { "Unexpected parse result: $input" }
        check(ComparisonEndpoint.parse(input, "443")?.host == output)
    }
    repeat(256) { n ->
        check(CustomTarget.parse("$n.$n.$n.$n", "443")?.host == "$n.$n.$n.$n")
        check(CustomTarget.parse("0$n.1.2.3", "443") == null)
    }
    for (badPort in listOf("", "0", "65536", "-1")) check(CustomTarget.parse("example.com", badPort) == null)
    println("IPv4 decimal boundary sweep: 256 valid and 256 zero-padded cases; ambiguous numeric forms rejected without DNS")
}
