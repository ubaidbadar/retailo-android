package app.retailo.shop.data

/** UTF-8 comma separated records, including Excel's escaped quotes and multi-line cells. */
fun readCsv(raw: String): List<Map<String,String>> {
    require(raw.length <= 2_000_000) { "Choose a CSV under 2 MB." }
    val rows = mutableListOf<List<String>>()
    val row = mutableListOf<String>()
    val word = StringBuilder()
    var quoted = false
    var i = 0
    val text = raw.removePrefix("\uFEFF") + "\n"
    while (i < text.length) {
        val ch = text[i++]
        when {
            ch == '"' && quoted && text.getOrNull(i) == '"' -> { word.append('"'); i++ }
            ch == '"' -> quoted = !quoted
            !quoted && (ch == ',' || ch == '\n' || ch == '\r') -> {
                row.add(word.toString().trim())
                require(row.size <= 50) { "Use at most 50 columns." }
                word.clear()
                if (ch != ',') {
                    if (row.any { it.isNotBlank() }) rows.add(row.toList())
                    row.clear()
                    require(rows.size <= 5001) { "Use at most 5,000 records." }
                }
            }
            else -> word.append(ch)
        }
    }
    require(!quoted && rows.size > 1) { "Check quotes, headers and rows in the CSV." }
    val header = rows.first().map { it.lowercase().replace(" ","").replace("_","") }
    require(header.distinct().size == header.size) { "Duplicate column names." }
    return rows.drop(1).mapIndexed { n, cells ->
        require(cells.size == header.size) { "Check the columns on row ${n+2}." }
        header.zip(cells).toMap()
    }
}
