package com.albumflow.domain

/**
 * 自然排序：把字符串里的连续数字按数值比较，其余按小写字符比较。
 *
 * 保证 001.jpg < 002.jpg < 010.jpg，而不是字典序的 001 < 002 < 010 之外的
 * 001 < 010 < 002（字典序会这样排）。
 */
object NaturalOrder {

    fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                val si = digitEnd(a, i)
                val sj = digitEnd(b, j)
                val na = stripLeadingZeros(a, i, si)
                val nb = stripLeadingZeros(b, j, sj)
                if (na.length != nb.length) return na.length - nb.length
                val byValue = na.compareTo(nb)
                if (byValue != 0) return byValue
                // 数值相同则短的数字串在前："1" < "01"
                if ((si - i) != (sj - j)) return (si - i) - (sj - j)
                i = si
                j = sj
            } else {
                val byChar = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (byChar != 0) return byChar
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }

    private fun digitEnd(s: String, from: Int): Int {
        var k = from
        while (k < s.length && s[k].isDigit()) k++
        return k
    }

    private fun stripLeadingZeros(s: String, from: Int, to: Int): String {
        var k = from
        while (k < to - 1 && s[k] == '0') k++
        return s.substring(k, to)
    }
}
