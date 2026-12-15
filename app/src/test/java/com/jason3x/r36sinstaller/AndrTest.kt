package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.dtb.AndrFlow
import org.junit.Assert.*
import org.junit.Test

class AndrTest {
    @Test fun parsesRealProfileList() {
        val l = AndrFlow.parse(javaClass.classLoader!!.getResource("andr36oid-profiles.txt")!!.readText())
        assertTrue(l.size > 15)
        assertEquals("R36S - Panel 0", l.first { it.id == "Panels/Panel0" }.name)
        assertTrue(l.first { it.id == "Devices/R45H" }.experimental)
        assertTrue(l.first { it.id == "Experimental/EE-G80-Panel8" }.hidden)
        assertEquals(listOf("R36S V12 clone"), l.first { it.id == "Devices/EE-G80-Panel8" }.also)
    }
}
