package app.retailo.shop
import app.retailo.shop.data.readCsv
import org.junit.Assert.*
import org.junit.Test

class CsvTest {
    @Test fun quotedFieldsAndPhone() {
        val data = readCsv("\uFEFFName,Phone\r\n\"Paint, Co\",03001234567\r\n").single()
        assertEquals("Paint, Co",data["name"])
        assertEquals("03001234567",data["phone"])
    }
    @Test(expected = IllegalArgumentException::class) fun missingCells() {
        readCsv("name,phone\nTest")
    }
}
